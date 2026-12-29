package com.forkix.app.engine

import android.content.Context
import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.ResolvedReleaseAsset
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.network.FallbackDns
import com.forkix.app.data.network.HttpClientProvider
import com.forkix.app.data.repo.CatalogRepository
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

sealed interface AppInstallProgress {
    data object Idle : AppInstallProgress
    data object Resolving : AppInstallProgress
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : AppInstallProgress {
        val fraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data object VerifyingSignature : AppInstallProgress
    data class ReadyToInstall(val versionTag: String, val filePath: String) : AppInstallProgress
    data object Installing : AppInstallProgress
    data object Installed : AppInstallProgress
    data class Failed(val reason: String) : AppInstallProgress

    val isActiveDownload: Boolean
        get() = this is Resolving || this is Downloading || this is VerifyingSignature
}

class ApkDownloadManager(
    private val context: Context,
    private val repo: CatalogRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _states = MutableStateFlow<Map<String, AppInstallProgress>>(emptyMap())
    val states: StateFlow<Map<String, AppInstallProgress>> = _states.asStateFlow()

    private val _leftoverApkCount = MutableStateFlow(0)
    val leftoverApkCount: StateFlow<Int> = _leftoverApkCount.asStateFlow()

    data class CompletedApk(
        val appId: String,
        val appName: String,
        val file: File,
        val versionTag: String = "",
    )

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeFiles = ConcurrentHashMap<String, File>()
    private val activeAppNames = ConcurrentHashMap<String, String>()
    private val completedApkFiles = ConcurrentHashMap<String, CompletedApk>()
    private val pkgToAppId = ConcurrentHashMap<String, String>()
    private val installWatchdogs = ConcurrentHashMap<String, Job>()
    @Volatile
    private var lastForegroundPushMs: Long = 0L

    init {
        refreshLeftoverApkCount()
        scope.launch {
            DownloadServiceControlBus.stopAll.collect {
                cancelAllDownloads()
            }
        }
        scope.launch {
            InstallEvents.events.collect { ev ->
                val id = ev.appId.ifBlank { pkgToAppId[ev.packageName].orEmpty() }
                if (id.isNotBlank()) installWatchdogs.remove(id)?.cancel()
                when (ev) {
                    is InstallEvent.Success -> updateStateByEvent(ev.appId, ev.packageName, AppInstallProgress.Installed)
                    is InstallEvent.PendingUserAction -> {
                        val cached = if (id.isNotBlank()) findCachedApk(id) else null
                        if (cached != null && id.isNotBlank()) {
                            setState(id, AppInstallProgress.ReadyToInstall(versionTag = "", filePath = cached.absolutePath))
                        } else if (id.isNotBlank()) {
                            setState(id, AppInstallProgress.Idle)
                        }
                    }
                    is InstallEvent.Failure -> {
                        // Keep the cached APK on disk so users can tap Install/Retry without re-downloading.
                        updateStateByEvent(ev.appId, ev.packageName, AppInstallProgress.Failed(ev.message))
                    }
                }
                refreshLeftoverApkCount()
            }
        }
    }

    private fun apksDir(): File = File(context.cacheDir, "apks")

    companion object {
        private val unsafeFileChars = Regex("[^A-Za-z0-9._-]")
        private const val INSTALL_CALLBACK_TIMEOUT_MS = 5 * 60 * 1000L

        // Catalog and Radar IDs can contain '/' or ':', which would split the cache path into folders.
        fun cacheKey(appId: String): String = appId.replace(unsafeFileChars, "_")

        fun sanitizeToken(raw: String): String =
            raw.trim().replace(unsafeFileChars, "_").take(32)

        fun buildCachedFileName(appId: String, versionTag: String, abiId: String, assetName: String): String {
            val safeVer = sanitizeToken(versionTag).ifBlank { "latest" }
            val safeAbi = sanitizeToken(abiId).ifBlank { "auto" }
            val safeAsset = assetName.replace(unsafeFileChars, "_").ifBlank { "app.apk" }
            return "${cacheKey(appId)}__v_${safeVer}__abi_${safeAbi}__$safeAsset"
        }

        fun matchesCachedFileName(
            fileName: String,
            appId: String,
            expectedVersion: String = "",
            expectedAbi: String = "",
        ): Boolean {
            if (!fileName.endsWith(".apk", ignoreCase = true)) return false
            val prefix = "${cacheKey(appId)}_"
            if (!fileName.startsWith(prefix)) return false
            val expVer = sanitizeToken(expectedVersion)
            if (expVer.isNotBlank() && !fileName.contains("__v_${expVer}__")) return false
            val expAbi = sanitizeToken(expectedAbi)
            if (expAbi.isNotBlank() && expAbi != "auto" && fileName.contains("__abi_") && !fileName.contains("__abi_${expAbi}__")) {
                return false
            }
            return true
        }
    }

    @Volatile
    var useShizuku: Boolean = false

    fun findCachedApk(
        appId: String,
        expectedVersion: String = "",
        expectedAbi: String = repo.abiPreference.id,
    ): File? {
        val activePaths = activeFiles.values.mapTo(HashSet()) { it.absolutePath }
        return apksDir().listFiles()
            ?.filter {
                it.isFile &&
                    it.length() > 0L &&
                    it.absolutePath !in activePaths &&
                    matchesCachedFileName(it.name, appId, expectedVersion, expectedAbi)
            }
            ?.maxByOrNull { it.lastModified() }
    }

    fun refreshLeftoverApkCount() {
        val activePaths = activeFiles.values.mapTo(HashSet()) { it.absolutePath }
        val count = apksDir().listFiles()
            ?.count { it.isFile && it.name.endsWith(".apk", ignoreCase = true) && it.absolutePath !in activePaths }
            ?: 0
        _leftoverApkCount.value = count
    }

    fun deleteAllLeftoverApks(): Pair<Int, Long> {
        val activePaths = activeFiles.values.mapTo(HashSet()) { it.absolutePath }
        val files = apksDir().listFiles()
            ?.filter { it.isFile && it.name.endsWith(".apk", ignoreCase = true) && it.absolutePath !in activePaths }
            .orEmpty()
        var deleted = 0
        var freedBytes = 0L
        files.forEach { file ->
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deleted++
                freedBytes += len
            }
        }
        completedApkFiles.clear()
        refreshLeftoverApkCount()
        return deleted to freedBytes
    }

    fun takeCompletedApk(pkg: String): CompletedApk? = completedApkFiles.remove(pkg)

    private fun setState(appId: String, state: AppInstallProgress) {
        _states.update { it + (appId to state) }
    }

    private fun updateStateByEvent(appId: String, pkg: String, state: AppInstallProgress) {
        val id = appId.ifBlank { pkgToAppId[pkg] } ?: return
        setState(id, state)
    }

    // If the system installer never sends a result, drop out of Installing instead of hanging at 98%.
    private fun armInstallWatchdog(appId: String) {
        installWatchdogs.remove(appId)?.cancel()
        installWatchdogs[appId] = scope.launch {
            delay(INSTALL_CALLBACK_TIMEOUT_MS)
            if (_states.value[appId] == AppInstallProgress.Installing) {
                setState(
                    appId,
                    AppInstallProgress.Failed("Android no confirmó la instalación. Revisa el cajón de apps e inténtalo de nuevo."),
                )
            }
            installWatchdogs.remove(appId)
        }
    }

    fun cancelDownload(appId: String) {
        installWatchdogs.remove(appId)?.cancel()
        activeJobs.remove(appId)?.cancel()
        activeFiles.remove(appId)?.delete()
        activeAppNames.remove(appId)
        setState(appId, AppInstallProgress.Idle)
        syncForegroundNotification(force = true)
        refreshLeftoverApkCount()
    }

    fun cancelAllDownloads() {
        val ids = activeJobs.keys.toList()
        ids.forEach { id ->
            installWatchdogs.remove(id)?.cancel()
            activeJobs.remove(id)?.cancel()
            activeFiles.remove(id)?.delete()
            activeAppNames.remove(id)
            setState(id, AppInstallProgress.Idle)
        }
        installWatchdogs.clear()
        _states.update { current ->
            current.mapValues { (_, st) ->
                if (st.isActiveDownload || st is AppInstallProgress.Installing) AppInstallProgress.Idle else st
            }
        }
        DownloadForegroundService.stop(context)
        refreshLeftoverApkCount()
    }

    private fun syncForegroundNotification(force: Boolean = false) {
        val snapshot = _states.value
        val activeEntries = snapshot.entries.filter { it.value.isActiveDownload }
        if (activeEntries.isEmpty()) {
            DownloadForegroundService.stop(context)
            return
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastForegroundPushMs < 650L) return
        lastForegroundPushMs = now

        val primary = activeEntries.firstOrNull { it.value is AppInstallProgress.Downloading } ?: activeEntries.first()
        val appName = activeAppNames[primary.key] ?: primary.key
        val (done, total) = when (val st = primary.value) {
            is AppInstallProgress.Downloading -> st.downloadedBytes to st.totalBytes
            else -> 0L to 0L
        }
        DownloadForegroundService.updateProgress(
            context = context,
            appName = appName,
            downloadedBytes = done,
            totalBytes = total,
            activeCount = activeEntries.size,
        )
    }

    fun setResolving(appId: String) {
        setState(appId, AppInstallProgress.Resolving)
    }

    fun clearResolving(appId: String) {
        _states.update { current ->
            if (current[appId] == AppInstallProgress.Resolving) current + (appId to AppInstallProgress.Idle) else current
        }
    }

    fun openCachedApkWithSystemInstaller(app: ForkixAppItem, expectedVersion: String = ""): Boolean {
        val file = findCachedApk(
            appId = app.id,
            expectedVersion = expectedVersion.ifBlank { app.version },
            expectedAbi = repo.abiPreference.id,
        ) ?: findCachedApk(app.id) ?: return false
        return AppInstallManager.installWithSystemInstaller(context, file)
    }

    fun startDownloadAndInstall(
        app: ForkixAppItem,
        forceRedownload: Boolean = false,
        preferFreshRelease: Boolean = false,
        expectedVersion: String = "",
        preferSystemUi: Boolean = false,
        preResolved: ResolvedReleaseAsset? = null,
        downloadOnly: Boolean = false,
        notifyWhenReady: Boolean = true,
    ) {
        activeJobs.remove(app.id)?.cancel()
        if (app.packageName.isNotBlank()) {
            pkgToAppId[app.packageName] = app.id
        }
        val cleanName = app.name.removeSuffix("*")
        activeAppNames[app.id] = cleanName
        val targetVer = expectedVersion.ifBlank { preResolved?.versionTag.orEmpty() }.ifBlank { app.version }
        setState(app.id, AppInstallProgress.Resolving)

        val job = scope.launch {
            var partFile: File? = null
            try {
                val cachedFile = if (!forceRedownload && preResolved == null) {
                    findCachedApk(
                        appId = app.id,
                        expectedVersion = targetVer,
                        expectedAbi = repo.abiPreference.id,
                    )
                } else {
                    null
                }

                val finalApkFile: File
                val resolvedVersionTag: String
                if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0L) {
                    finalApkFile = cachedFile
                    resolvedVersionTag = targetVer
                } else {
                    syncForegroundNotification(force = true)
                    var resolved = preResolved ?: repo.resolveBestApk(
                        app = app,
                        preferFreshRelease = preferFreshRelease,
                    ).getOrThrow()

                    val apkDir = apksDir().apply { mkdirs() }
                    val effectiveAbi = preResolved?.abiMatch?.ifBlank { repo.abiPreference.id } ?: repo.abiPreference.id
                    var finalName = buildCachedFileName(
                        appId = app.id,
                        versionTag = resolved.versionTag.ifBlank { targetVer },
                        abiId = effectiveAbi,
                        assetName = resolved.assetName,
                    )
                    var finalTarget = File(apkDir, finalName)
                    partFile = File(apkDir, "$finalName.part")
                    activeFiles[app.id] = partFile

                    suspend fun streamWithThrottledUi(url: String, dest: File, sizeHint: Long) {
                        val lastUiMs = longArrayOf(0L)
                        downloadStreaming(url, dest, sizeHint) { done, total ->
                            coroutineContext.ensureActive()
                            val now = System.currentTimeMillis()
                            val atEnd = total > 0L && done >= total
                            if (atEnd || now - lastUiMs[0] >= 150L) {
                                lastUiMs[0] = now
                                setState(app.id, AppInstallProgress.Downloading(done, total))
                                syncForegroundNotification(force = false)
                            }
                        }
                    }

                    setState(app.id, AppInstallProgress.Downloading(0L, resolved.sizeBytes))
                    syncForegroundNotification(force = true)
                    try {
                        streamWithThrottledUi(resolved.downloadUrl, partFile, resolved.sizeBytes)
                    } catch (primaryErr: Throwable) {
                        if (primaryErr is CancellationException) throw primaryErr
                        partFile.delete()

                        val fallbackUrl = resolved.fallbackDownloadUrl
                        val triedFallback = if (fallbackUrl.isNotBlank() && fallbackUrl != resolved.downloadUrl) {
                            runCatching {
                                setState(app.id, AppInstallProgress.Downloading(0L, resolved.sizeBytes))
                                syncForegroundNotification(force = true)
                                streamWithThrottledUi(fallbackUrl, partFile, resolved.sizeBytes)
                            }.onFailure { if (it is CancellationException) throw it }.isSuccess
                        } else {
                            false
                        }

                        if (!triedFallback) {
                            // Self-heal stale 404/403 URLs (common when Tier 3 or catalog.json tag was rotated upstream)
                            val canHeal = preResolved != null || !preferFreshRelease || primaryErr is HttpDownloadStatusException
                            if (!canHeal) throw primaryErr

                            setState(app.id, AppInstallProgress.Resolving)
                            val abiOverride = preResolved?.abiMatch
                                ?.takeIf { it.isNotBlank() && it != "other-abi" }
                                ?.let { AbiChoice.fromId(it) }
                            val refreshed = runCatching {
                                repo.resolveBestApk(
                                    app = app,
                                    preferFreshRelease = true,
                                    abiOverride = abiOverride,
                                ).getOrThrow()
                            }.getOrNull() ?: throw primaryErr

                            if (refreshed.downloadUrl == resolved.downloadUrl && refreshed.fallbackDownloadUrl.isBlank()) {
                                throw primaryErr
                            }
                            resolved = refreshed
                            finalName = buildCachedFileName(
                                appId = app.id,
                                versionTag = resolved.versionTag.ifBlank { targetVer },
                                abiId = resolved.abiMatch.ifBlank { effectiveAbi },
                                assetName = resolved.assetName,
                            )
                            finalTarget = File(apkDir, finalName)
                            val newPart = File(apkDir, "$finalName.part")
                            partFile = newPart
                            activeFiles[app.id] = newPart
                            setState(app.id, AppInstallProgress.Downloading(0L, resolved.sizeBytes))
                            syncForegroundNotification(force = true)
                            streamWithThrottledUi(resolved.downloadUrl, newPart, resolved.sizeBytes)
                        }
                    }

                    resolvedVersionTag = resolved.versionTag.ifBlank { targetVer }
                    val completedPart = partFile ?: error("Falta el archivo descargado")

                    coroutineContext.ensureActive()
                    setState(app.id, AppInstallProgress.VerifyingSignature)
                    syncForegroundNotification(force = true)
                    if (app.trustTier == TrustTier.VERIFIED_SOURCE && app.signingFingerprint.isNotBlank()) {
                        val sig = SignatureVerifier.verify(context, completedPart, app.signingFingerprint)
                        if (sig.actualSha256 == "UNREADABLE") {
                            error("No se pudo leer la firma del APK; se canceló por seguridad.")
                        }
                        if (sig.hasExpectedPin && !sig.matchesExpected) {
                            error("La firma del APK no coincide con la huella esperada.")
                        }
                    }
                    val expectedHash = app.sha256.ifBlank { null }
                    val hashCheck = ApkIntegrity.verifyHash(completedPart, expectedHash)
                    if (!hashCheck.skipped && !hashCheck.matched) {
                        error("El SHA-256 del APK no coincide con el del catálogo.")
                    }
                    val apkCerts = SignatureVerifier.extractApkCerts(context, completedPart)
                    val installedPkgForCerts = InstalledCatalogLookup.candidatePackages(app).firstOrNull { pkg ->
                        InstalledAppInspector.installedCerts(context, pkg) != null
                    }
                    val installedCerts = installedPkgForCerts?.let {
                        InstalledAppInspector.installedCerts(context, it)
                    }
                    val installedCheck = ApkIntegrity.verifyInstalledSignature(
                        apkCurrent = apkCerts?.currentSha256.orEmpty(),
                        installedCurrent = installedCerts?.currentSha256.orEmpty(),
                        apkHistory = apkCerts?.historySha256.orEmpty(),
                        installedHistory = installedCerts?.historySha256.orEmpty(),
                    )
                    if (installedCheck.blocked) {
                        error(InstallFailureMessages.OTHER_SOURCE)
                    }
                    if (app.packageName.isNotBlank()) {
                        val installedPkg = InstalledCatalogLookup.candidatePackages(app).firstOrNull { pkg ->
                            runCatching {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    context.packageManager.getPackageInfo(
                                        pkg,
                                        android.content.pm.PackageManager.PackageInfoFlags.of(0),
                                    )
                                } else {
                                    @Suppress("DEPRECATION")
                                    context.packageManager.getPackageInfo(pkg, 0)
                                }
                                true
                            }.getOrDefault(false)
                        }
                        if (installedPkg != null && installedPkg != app.packageName) {
                            error(InstallFailureMessages.OTHER_SOURCE)
                        }
                    }
                    val archiveInfo = SignatureVerifier.readArchive(context, completedPart)
                    val apkCode = if (archiveInfo != null) {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                            archiveInfo.longVersionCode
                        } else {
                            @Suppress("DEPRECATION")
                            archiveInfo.versionCode.toLong()
                        }
                    } else {
                        0L
                    }
                    if (app.packageName.isNotBlank() && apkCode > 0L) {
                        val installedCode = runCatching {
                            val pi = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                context.packageManager.getPackageInfo(
                                    app.packageName,
                                    android.content.pm.PackageManager.PackageInfoFlags.of(0),
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                context.packageManager.getPackageInfo(app.packageName, 0)
                            }
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                pi.longVersionCode
                            } else {
                                @Suppress("DEPRECATION")
                                pi.versionCode.toLong()
                            }
                        }.getOrDefault(0L)
                        if (installedCode > 0L && apkCode < installedCode) {
                            error(InstallFailureMessages.DOWNGRADE)
                        }
                    }

                    // Remove older cached APK versions for this appId once the new file is complete & verified.
                    val keyPrefix = "${cacheKey(app.id)}_"
                    apkDir.listFiles()?.forEach { existing ->
                        if (existing.isFile &&
                            existing.name.startsWith(keyPrefix) &&
                            existing.name.endsWith(".apk", ignoreCase = true) &&
                            existing.absolutePath != finalTarget.absolutePath
                        ) {
                            existing.delete()
                        }
                    }
                    if (finalTarget.exists()) finalTarget.delete()
                    if (!completedPart.renameTo(finalTarget)) {
                        completedPart.copyTo(finalTarget, overwrite = true)
                        completedPart.delete()
                    }
                    partFile = null
                    finalApkFile = finalTarget
                }

                coroutineContext.ensureActive()
                val archivePackage = runCatching {
                    context.packageManager.getPackageArchiveInfo(finalApkFile.absolutePath, 0)?.packageName
                }.getOrNull().orEmpty()
                val effectivePackage = archivePackage.ifBlank { app.packageName }
                if (effectivePackage.isNotBlank()) {
                    pkgToAppId[effectivePackage] = app.id
                }

                completedApkFiles[effectivePackage.ifBlank { app.id }] = CompletedApk(
                    appId = app.id,
                    appName = cleanName,
                    file = finalApkFile,
                    versionTag = resolvedVersionTag,
                )

                if (notifyWhenReady) {
                    // Notify the user so even if they're in another app they can tap "Ready to install".
                    DownloadForegroundService.showReadyToInstallNotification(
                        context = context,
                        appId = app.id,
                        appName = cleanName,
                        versionTag = resolvedVersionTag,
                        apkPath = finalApkFile.absolutePath,
                    )
                }

                if (downloadOnly) {
                    setState(
                        app.id,
                        AppInstallProgress.ReadyToInstall(
                            versionTag = resolvedVersionTag,
                            filePath = finalApkFile.absolutePath,
                        ),
                    )
                    return@launch
                }

                setState(app.id, AppInstallProgress.Installing)
                AppInstallManager.installApk(
                    context = context,
                    apkFile = finalApkFile,
                    expectedPackage = effectivePackage,
                    useShizuku = useShizuku,
                    appId = app.id,
                    appName = cleanName,
                    preferSystemUi = preferSystemUi,
                ).getOrThrow()
                armInstallWatchdog(app.id)
            } catch (ce: CancellationException) {
                partFile?.delete()
                setState(app.id, AppInstallProgress.Idle)
                throw ce
            } catch (t: Throwable) {
                partFile?.delete()
                setState(app.id, AppInstallProgress.Failed(t.message ?: "La descarga falló"))
            } finally {
                activeJobs.remove(app.id)
                activeFiles.remove(app.id)
                activeAppNames.remove(app.id)
                syncForegroundNotification(force = true)
                refreshLeftoverApkCount()
            }
        }
        activeJobs[app.id] = job
    }

    /**
     * Descarga y verifica un APK reutilizando reintentos, fallback y caché, sin lanzar el instalador.
     */
    suspend fun downloadApkAwait(
        app: ForkixAppItem,
        expectedVersion: String = "",
    ): Result<File> {
        val cached = findCachedApk(
            appId = app.id,
            expectedVersion = expectedVersion.ifBlank { app.version },
            expectedAbi = repo.abiPreference.id,
        ) ?: findCachedApk(app.id, expectedVersion = expectedVersion)
        if (cached != null && cached.exists() && cached.length() > 0L) {
            return Result.success(cached)
        }

        startDownloadAndInstall(
            app = app,
            preferFreshRelease = true,
            expectedVersion = expectedVersion,
            downloadOnly = true,
            notifyWhenReady = false,
        )
        val terminal = withTimeoutOrNull(8 * 60 * 1000L) {
            states.first { snapshot ->
                when (snapshot[app.id]) {
                    is AppInstallProgress.ReadyToInstall,
                    is AppInstallProgress.Failed,
                    -> true
                    else -> false
                }
            }[app.id]
        }
        if (terminal == null) {
            cancelDownload(app.id)
            return Result.failure(IllegalStateException("La descarga tardó demasiado"))
        }
        return when (terminal) {
            is AppInstallProgress.ReadyToInstall -> {
                val file = File(terminal.filePath)
                if (file.exists() && file.length() > 0L) {
                    Result.success(file)
                } else {
                    Result.failure(IllegalStateException("El APK descargado no está disponible"))
                }
            }
            is AppInstallProgress.Failed -> Result.failure(IllegalStateException(terminal.reason))
            else -> Result.failure(IllegalStateException("La descarga no terminó"))
        }
    }

    private class HttpDownloadStatusException(val statusCode: Int, message: String) : IllegalStateException(message)

    private fun isRetryableDownloadFailure(t: Throwable): Boolean = when (t) {
        is CancellationException -> false
        is HttpDownloadStatusException -> t.statusCode == 408 || t.statusCode == 429 || t.statusCode >= 500
        else -> true
    }

    private suspend fun downloadStreaming(
        url: String,
        dest: File,
        knownSize: Long,
        onProgress: (Long, Long) -> Unit,
    ) {
        val maxAttempts = 3
        var lastError: Throwable? = null
        for (attempt in 1..maxAttempts) {
            coroutineContext.ensureActive()
            if (attempt > 1) {
                FallbackDns.clearCache()
                delay(1_200L)
            }
            try {
                downloadAttempt(url, dest, knownSize, onProgress)
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                if (attempt >= maxAttempts || !isRetryableDownloadFailure(t)) {
                    throw t
                }
            }
        }
        throw lastError ?: IllegalStateException("La descarga falló")
    }

    private suspend fun downloadAttempt(
        url: String,
        dest: File,
        knownSize: Long,
        onProgress: (Long, Long) -> Unit,
    ) {
        val existingBytes = if (dest.exists()) dest.length() else 0L
        if (knownSize > 0L && existingBytes == knownSize) {
            onProgress(existingBytes, knownSize)
            return
        }
        val requestOffset = if (existingBytes > 0L && (knownSize <= 0L || existingBytes < knownSize)) {
            existingBytes
        } else {
            if (existingBytes > 0L) dest.delete()
            0L
        }

        // Parallel 4-stream range transfer on fresh downloads >= 3 MB when server supports byte ranges.
        if (requestOffset == 0L && (knownSize == 0L || knownSize >= 3L * 1024L * 1024L)) {
            val probe = probeRangeSupport(url)
            if (probe != null && probe.acceptsRanges && probe.totalLength >= 3L * 1024L * 1024L) {
                val multiRes = runCatching {
                    downloadMultiSegment(
                        url = probe.finalUrl,
                        dest = dest,
                        totalLength = probe.totalLength,
                        segments = 4,
                        onProgress = onProgress,
                    )
                }
                if (multiRes.isSuccess) return
                val err = multiRes.exceptionOrNull()
                if (err is CancellationException) throw err
                dest.delete()
            }
        }

        downloadSingleStream(
            url = url,
            dest = dest,
            knownSize = knownSize,
            requestOffset = requestOffset,
            onProgress = onProgress,
        )
    }

    private data class RangeProbe(
        val finalUrl: String,
        val totalLength: Long,
        val acceptsRanges: Boolean,
    )

    private fun probeRangeSupport(url: String): RangeProbe? = runCatching {
        val req = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", "FORKIX/1.0")
            .header("Accept-Encoding", "identity")
            .build()
        HttpClientProvider.downloadOkHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 403 || resp.code == 404 || resp.code == 410) {
                throw HttpDownloadStatusException(resp.code, "HTTP ${resp.code} al descargar el APK")
            }
            if (!resp.isSuccessful) return@use null
            val len = resp.header("Content-Length")?.toLongOrNull() ?: 0L
            val ranges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
            RangeProbe(resp.request.url.toString(), len, ranges)
        }
    }.getOrElse { err ->
        if (err is HttpDownloadStatusException) throw err
        null
    }

    private suspend fun downloadMultiSegment(
        url: String,
        dest: File,
        totalLength: Long,
        segments: Int,
        onProgress: (Long, Long) -> Unit,
    ) = coroutineScope {
        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.delete()
        RandomAccessFile(dest, "rw").use { it.setLength(totalLength) }

        val chunkSize = totalLength / segments
        val progressCounter = AtomicLong(0L)
        val bufferPoolSize = 128 * 1024

        val tasks = (0 until segments).map { index ->
            val start = index * chunkSize
            val end = if (index == segments - 1) totalLength - 1L else ((index + 1) * chunkSize) - 1L
            async(Dispatchers.IO) {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "FORKIX/1.0")
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=$start-$end")
                    .build()
                HttpClientProvider.downloadOkHttpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 403 || resp.code == 404 || resp.code == 410) {
                        throw HttpDownloadStatusException(resp.code, "HTTP ${resp.code} al descargar el APK")
                    }
                    if (resp.code != 206) {
                        error("El servidor no respetó la descarga por rangos (HTTP ${resp.code})")
                    }
                    val expectedLen = (end - start) + 1L
                    val body = resp.body ?: error("La respuesta llegó vacía")
                    val buf = ByteArray(bufferPoolSize)
                    var written = 0L
                    RandomAccessFile(dest, "rw").use { raf ->
                        raf.seek(start)
                        body.byteStream().use { input ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buf)
                                if (read <= 0) break
                                raf.write(buf, 0, read)
                                written += read
                                val totalDone = progressCounter.addAndGet(read.toLong())
                                onProgress(totalDone, totalLength)
                            }
                        }
                    }
                    if (written != expectedLen) {
                        error("Segmento incompleto $index ($written / $expectedLen)")
                    }
                }
            }
        }
        tasks.awaitAll()
        onProgress(totalLength, totalLength)
    }

    private suspend fun downloadSingleStream(
        url: String,
        dest: File,
        knownSize: Long,
        requestOffset: Long,
        onProgress: (Long, Long) -> Unit,
    ) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "FORKIX/1.0")
            .header("Accept-Encoding", "identity")
            .apply {
                if (requestOffset > 0L) {
                    header("Range", "bytes=$requestOffset-")
                }
            }
            .build()

        HttpClientProvider.downloadOkHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 416) {
                dest.delete()
                throw HttpDownloadStatusException(416, "Hay que reiniciar la descarga por rangos (HTTP 416)")
            }
            if (!resp.isSuccessful) {
                throw HttpDownloadStatusException(
                    resp.code,
                    "HTTP ${resp.code} al descargar el APK",
                )
            }
            val resuming = resp.code == 206 && requestOffset > 0L
            val startBytes = if (resuming) requestOffset else 0L
            val remainingLength = resp.body?.contentLength()?.takeIf { it > 0L } ?: 0L
            val total = when {
                resuming && remainingLength > 0L -> startBytes + remainingLength
                !resuming && remainingLength > 0L -> remainingLength
                else -> knownSize
            }
            val body = resp.body ?: error("La respuesta llegó vacía")
            val buffer = ByteArray(256 * 1024)
            var downloaded = startBytes
            if (downloaded > 0L) {
                onProgress(downloaded, total)
            }
            BufferedOutputStream(FileOutputStream(dest, resuming), 256 * 1024).use { out ->
                body.byteStream().use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                    out.flush()
                }
            }
            onProgress(downloaded, total)
        }
    }
}
