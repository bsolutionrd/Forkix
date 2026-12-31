package com.forkix.app.engine

import android.content.Context
import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.ResolvedReleaseAsset
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.repo.CatalogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

sealed interface AppInstallProgress {
    data object Idle : AppInstallProgress
    data object Resolving : AppInstallProgress
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSecond: Long = 0L,
        val etaSeconds: Long = -1L,
    ) : AppInstallProgress {
        val fraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data object VerifyingSignature : AppInstallProgress
    data class ReadyToInstall(val versionTag: String, val filePath: String) : AppInstallProgress
    data object Installing : AppInstallProgress
    data object Installed : AppInstallProgress
    data class Failed(val reason: String, val technicalDetail: String = "") : AppInstallProgress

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
                        if (id.isNotBlank()) {
                            setState(
                                id,
                                AppInstallProgress.ReadyToInstall(
                                    versionTag = InstallSessionMachine.TAP_TO_INSTALL,
                                    filePath = cached?.absolutePath.orEmpty(),
                                ),
                            )
                        }
                    }
                    is InstallEvent.Failure -> {
                        // Keep the cached APK on disk so users can tap Install/Retry without re-downloading.
                        val message = ev.message.ifBlank { InstallSessionMachine.CANCELLED_MESSAGE }
                        updateStateByEvent(
                            ev.appId,
                            ev.packageName,
                            AppInstallProgress.Failed(message, ev.technicalDetail),
                        )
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

    @Volatile
    var maxConcurrentDownloads: Int = ApkHttpDownloader.DEFAULT_MAX_CONCURRENT_DOWNLOADS
        set(value) {
            field = value.coerceIn(1, 4)
        }

    private val inFlightDownloads = AtomicInteger(0)
    private val downloadSlotLock = Any()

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

    fun clearFailed(appId: String) {
        if (appId.isBlank()) return
        _states.update { current ->
            if (current[appId] is AppInstallProgress.Failed) current + (appId to AppInstallProgress.Idle) else current
        }
    }

    fun clearStaleInstallFailures(
        catalogApps: List<ForkixAppItem>,
        installedMatches: List<com.forkix.app.engine.InstalledAppMatch>,
        otherUserPackages: Set<String>,
    ) {
        val matchesById = installedMatches.associateBy { it.app.id }
        val appsById = catalogApps.associateBy { it.id }
        _states.value.forEach { (appId, progress) ->
            val failed = progress as? AppInstallProgress.Failed ?: return@forEach
            val app = appsById[appId]
            val match = matchesById[appId]
            val installed = match != null
            val mismatch = match?.signatureMismatch == true
            val otherUser = app != null &&
                InstalledCatalogLookup.candidatePackages(app).any { it in otherUserPackages }
            if (CatalogInstallState.shouldClearFailed(
                    CatalogInstallState.presence(installed, mismatch, otherUser),
                    failed.reason,
                )
            ) {
                clearFailed(appId)
            }
        }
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

    private fun assertLiveInstallCompatible(app: ForkixAppItem, apkFile: File) {
        val candidates = InstalledCatalogLookup.candidatePackages(app)
        if (PackagePresence.anyCandidatePresentForOtherUser(context, candidates.filter { pkg ->
                pkg == app.packageName || pkg.startsWith("app.morphe.") || pkg.startsWith("app.revanced.")
            })
        ) {
            error(InstallFailureMessages.OTHER_USER)
        }
        val livePkg = DeviceScannerEngine.liveInstalledPackage(context, app)
        if (livePkg.isNullOrBlank()) return
        val apkCerts = SignatureVerifier.extractApkCerts(context, apkFile)
        val installedCerts = InstalledAppInspector.installedCerts(context, livePkg)
        val installedCheck = ApkIntegrity.verifyInstalledSignature(
            apkCurrent = apkCerts?.currentSha256.orEmpty(),
            installedCurrent = installedCerts?.currentSha256.orEmpty(),
            apkHistory = apkCerts?.historySha256.orEmpty(),
            installedHistory = installedCerts?.historySha256.orEmpty(),
        )
        if (installedCheck.blocked) {
            error(InstallFailureMessages.OTHER_SOURCE)
        }
        if (app.packageName.isNotBlank() && livePkg != app.packageName) {
            error(InstallFailureMessages.OTHER_SOURCE)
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
        val downloading = primary.value as? AppInstallProgress.Downloading
        DownloadForegroundService.updateProgress(
            context = context,
            appName = appName,
            downloadedBytes = downloading?.downloadedBytes ?: 0L,
            totalBytes = downloading?.totalBytes ?: 0L,
            activeCount = activeEntries.size,
            bytesPerSecond = downloading?.bytesPerSecond ?: 0L,
            etaSeconds = downloading?.etaSeconds ?: -1L,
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
            val thisJob = coroutineContext[Job]
            try {
                val cachedCandidate = if (!forceRedownload && preResolved == null) {
                    findCachedApk(
                        appId = app.id,
                        expectedVersion = targetVer,
                        expectedAbi = repo.abiPreference.id,
                    ) ?: findCachedApk(app.id)
                } else {
                    null
                }
                val cachedFile = cachedCandidate?.takeIf { candidate ->
                    val expected = app.sha256
                    val actual = if (expected.isBlank()) "" else ApkIntegrity.sha256Hex(candidate)
                    CachedApkReuse.canReuse(
                        fileExists = candidate.exists(),
                        fileLength = candidate.length(),
                        expectedSha256 = expected,
                        actualSha256 = actual,
                    )
                }

                val finalApkFile: File
                val resolvedVersionTag: String
                if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0L) {
                    finalApkFile = cachedFile
                    resolvedVersionTag = targetVer
                    assertLiveInstallCompatible(app, cachedFile)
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

                    var streamedSha256 = ""
                    suspend fun streamWithThrottledUi(url: String, dest: File, sizeHint: Long) {
                        acquireDownloadSlot()
                        try {
                            val downloaded = ApkHttpDownloader.download(url, dest, sizeHint) { progress ->
                                setState(
                                    app.id,
                                    AppInstallProgress.Downloading(
                                        downloadedBytes = progress.downloadedBytes,
                                        totalBytes = progress.totalBytes,
                                        bytesPerSecond = progress.bytesPerSecond,
                                        etaSeconds = progress.etaSeconds,
                                    ),
                                )
                                syncForegroundNotification(force = false)
                            }
                            streamedSha256 = downloaded.sha256
                        } finally {
                            releaseDownloadSlot()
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
                            val canHeal = preResolved != null || !preferFreshRelease ||
                                primaryErr is HttpDownloadStatusException ||
                                primaryErr is ApkHttpDownloader.HttpStatusException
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
                    val hashCheck = ApkIntegrity.verifyHash(completedPart, expectedHash, streamedSha256)
                    if (!hashCheck.skipped && !hashCheck.matched) {
                        error("El SHA-256 del APK no coincide con el del catálogo.")
                    }
                    assertLiveInstallCompatible(app, completedPart)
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
                val archiveInfo = runCatching {
                    SignatureVerifier.readArchive(context, finalApkFile)
                }.getOrNull()
                val archivePackage = archiveInfo?.packageName.orEmpty()
                val archiveCode = if (archiveInfo != null) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        archiveInfo.longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        archiveInfo.versionCode.toLong()
                    }
                } else {
                    0L
                }
                if (archivePackage.isBlank()) {
                    error(ApkPackageGuard.UNREADABLE)
                }
                if (app.packageName.isNotBlank() && !ApkPackageGuard.packagesMatch(app.packageName, archivePackage)) {
                    val message = ApkPackageGuard.mismatchMessage(app.packageName, archivePackage)
                    val technical = ApkPackageGuard.technicalDetail(
                        expected = app.packageName,
                        actual = archivePackage,
                        versionCode = archiveCode,
                        versionName = archiveInfo?.versionName.orEmpty(),
                    )
                    InstallDiagnostics.record(
                        appId = app.id,
                        appName = cleanName,
                        version = resolvedVersionTag,
                        sessionId = -1,
                        status = "PACKAGE_MISMATCH",
                        statusCode = InstallFailureMessages.STATUS_FAILURE_INVALID,
                        message = message,
                        technical = technical,
                    )
                    InstallEvents.emit(
                        InstallEvent.Failure(
                            packageName = app.packageName,
                            message = message,
                            appId = app.id,
                            statusCode = InstallFailureMessages.STATUS_FAILURE_INVALID,
                            technicalDetail = technical,
                        ),
                    )
                    error("$message ($technical)")
                }
                val effectivePackage = ApkPackageGuard.sessionPackageName(app.packageName, archivePackage)
                if (effectivePackage.isNotBlank()) {
                    pkgToAppId[effectivePackage] = app.id
                }

                completedApkFiles[effectivePackage.ifBlank { app.id }] = CompletedApk(
                    appId = app.id,
                    appName = cleanName,
                    file = finalApkFile,
                    versionTag = resolvedVersionTag,
                )

                if (notifyWhenReady && !AppVisibility.inForeground) {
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
                    userInitiated = true,
                    autoUpdate = false,
                ).getOrThrow()
                armInstallWatchdog(app.id)
            } catch (ce: CancellationException) {
                partFile?.delete()
                // Un trabajo cancelado no puede pisar el estado del intento nuevo.
                if (activeJobs[app.id] == null || activeJobs[app.id] == thisJob) {
                    val current = _states.value[app.id]
                    if (current is AppInstallProgress.Installing) {
                        setState(
                            app.id,
                            AppInstallProgress.Failed(
                                "La instalación se interrumpió antes de que Android respondiera.",
                                "CancellationException",
                            ),
                        )
                    } else if (current !is AppInstallProgress.Failed) {
                        setState(app.id, AppInstallProgress.Idle)
                    }
                }
                throw ce
            } catch (t: Throwable) {
                partFile?.delete()
                val message = t.message ?: "La descarga falló"
                setState(app.id, AppInstallProgress.Failed(message))
                InstallDiagnostics.record(
                    appId = app.id,
                    appName = cleanName,
                    version = targetVer,
                    sessionId = -1,
                    status = "FAILURE",
                    statusCode = InstallFailureMessages.STATUS_FAILURE,
                    message = message,
                )
            } finally {
                if (activeJobs[app.id] == thisJob) {
                    activeJobs.remove(app.id)
                    activeFiles.remove(app.id)
                    activeAppNames.remove(app.id)
                }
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

    private suspend fun acquireDownloadSlot() {
        while (true) {
            synchronized(downloadSlotLock) {
                if (inFlightDownloads.get() < maxConcurrentDownloads) {
                    inFlightDownloads.incrementAndGet()
                    return
                }
            }
            delay(80L)
        }
    }

    private fun releaseDownloadSlot() {
        inFlightDownloads.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    private class HttpDownloadStatusException(val statusCode: Int, message: String) : IllegalStateException(message)
}
