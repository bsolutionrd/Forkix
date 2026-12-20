package app.handset.store.engine

import android.content.Context
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.TrustTier
import app.handset.store.data.network.FallbackDns
import app.handset.store.data.network.HttpClientProvider
import app.handset.store.data.repo.CatalogRepository
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

sealed interface AppInstallProgress {
    data object Idle : AppInstallProgress
    data object Resolving : AppInstallProgress
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : AppInstallProgress {
        val fraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data object VerifyingSignature : AppInstallProgress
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
    )

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeFiles = ConcurrentHashMap<String, File>()
    private val completedApkFiles = ConcurrentHashMap<String, CompletedApk>()
    private val pkgToAppId = ConcurrentHashMap<String, String>()
    private val installWatchdogs = ConcurrentHashMap<String, Job>()

    init {
        refreshLeftoverApkCount()
        scope.launch {
            InstallEvents.events.collect { ev ->
                val id = ev.appId.ifBlank { pkgToAppId[ev.packageName].orEmpty() }
                if (id.isNotBlank()) installWatchdogs.remove(id)?.cancel()
                when (ev) {
                    is InstallEvent.Success -> updateStateByEvent(ev.appId, ev.packageName, AppInstallProgress.Installed)
                    is InstallEvent.Failure -> {
                        completedApkFiles.remove(ev.packageName)?.file?.delete()
                        if (ev.appId.isNotBlank()) {
                            completedApkFiles.entries.firstOrNull { it.value.appId == ev.appId }?.let { entry ->
                                entry.value.file.delete()
                                completedApkFiles.remove(entry.key)
                            }
                        }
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
    }

    @Volatile
    var useShizuku: Boolean = false

    fun findCachedApk(appId: String): File? {
        val activePaths = activeFiles.values.mapTo(HashSet()) { it.absolutePath }
        val prefix = "${cacheKey(appId)}_"
        return apksDir().listFiles()
            ?.firstOrNull {
                it.isFile &&
                    it.length() > 0L &&
                    it.name.startsWith(prefix) &&
                    it.name.endsWith(".apk", ignoreCase = true) &&
                    it.absolutePath !in activePaths
            }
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
                    AppInstallProgress.Failed("Android didn't confirm the install. Check the app drawer, then try again."),
                )
            }
            installWatchdogs.remove(appId)
        }
    }

    fun cancelDownload(appId: String) {
        installWatchdogs.remove(appId)?.cancel()
        activeJobs.remove(appId)?.cancel()
        activeFiles.remove(appId)?.delete()
        setState(appId, AppInstallProgress.Idle)
        refreshLeftoverApkCount()
    }

    fun cancelAllDownloads() {
        val ids = activeJobs.keys.toList()
        ids.forEach { id ->
            installWatchdogs.remove(id)?.cancel()
            activeJobs.remove(id)?.cancel()
            activeFiles.remove(id)?.delete()
            setState(id, AppInstallProgress.Idle)
        }
        installWatchdogs.clear()
        _states.update { current ->
            current.mapValues { (_, st) ->
                if (st.isActiveDownload || st is AppInstallProgress.Installing) AppInstallProgress.Idle else st
            }
        }
        refreshLeftoverApkCount()
    }

    fun startDownloadAndInstall(app: HandsetAppItem) {
        activeJobs.remove(app.id)?.cancel()
        if (app.packageName.isNotBlank()) {
            pkgToAppId[app.packageName] = app.id
        }
        setState(app.id, AppInstallProgress.Resolving)

        val job = scope.launch {
            var targetFile: File? = null
            try {
                val resolved = repo.resolveBestApk(app).getOrThrow()

                val apkDir = File(context.cacheDir, "apks").apply { mkdirs() }
                val safeName = resolved.assetName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                targetFile = File(apkDir, "${cacheKey(app.id)}_$safeName")
                activeFiles[app.id] = targetFile

                setState(app.id, AppInstallProgress.Downloading(0L, resolved.sizeBytes))
                try {
                    downloadStreaming(resolved.downloadUrl, targetFile, resolved.sizeBytes) { done, total ->
                        coroutineContext.ensureActive()
                        setState(app.id, AppInstallProgress.Downloading(done, total))
                    }
                } catch (primaryErr: Throwable) {
                    if (primaryErr is CancellationException || resolved.fallbackDownloadUrl.isBlank()) {
                        throw primaryErr
                    }
                    targetFile.delete()
                    setState(app.id, AppInstallProgress.Downloading(0L, resolved.sizeBytes))
                    downloadStreaming(resolved.fallbackDownloadUrl, targetFile, resolved.sizeBytes) { done, total ->
                        coroutineContext.ensureActive()
                        setState(app.id, AppInstallProgress.Downloading(done, total))
                    }
                }

                coroutineContext.ensureActive()
                val archivePackage = runCatching {
                    context.packageManager.getPackageArchiveInfo(targetFile.absolutePath, 0)?.packageName
                }.getOrNull().orEmpty()
                val effectivePackage = archivePackage.ifBlank { app.packageName }
                if (effectivePackage.isNotBlank()) {
                    pkgToAppId[effectivePackage] = app.id
                }
                setState(app.id, AppInstallProgress.VerifyingSignature)
                if (app.trustTier == TrustTier.VERIFIED_SOURCE && app.signingFingerprint.isNotBlank()) {
                    val sig = SignatureVerifier.verify(context, targetFile, app.signingFingerprint)
                    if (sig.actualSha256 == "UNREADABLE") {
                        error("APK signature could not be read; aborted for safety.")
                    }
                }

                coroutineContext.ensureActive()
                setState(app.id, AppInstallProgress.Installing)
                completedApkFiles[effectivePackage.ifBlank { app.packageName }] = CompletedApk(
                    appId = app.id,
                    appName = app.name.removeSuffix("*"),
                    file = targetFile,
                )
                AppInstallManager.installApk(
                    context = context,
                    apkFile = targetFile,
                    expectedPackage = effectivePackage,
                    useShizuku = useShizuku,
                    appId = app.id,
                ).getOrThrow()
                armInstallWatchdog(app.id)
            } catch (ce: CancellationException) {
                targetFile?.delete()
                setState(app.id, AppInstallProgress.Idle)
                throw ce
            } catch (t: Throwable) {
                targetFile?.delete()
                setState(app.id, AppInstallProgress.Failed(t.message ?: "Download failed"))
            } finally {
                activeJobs.remove(app.id)
                activeFiles.remove(app.id)
                refreshLeftoverApkCount()
            }
        }
        activeJobs[app.id] = job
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
        throw lastError ?: IllegalStateException("Download failed")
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

        HttpClientProvider.downloadClient.prepareGet(url) {
            header(HttpHeaders.UserAgent, "Handset-Android/1.0")
            if (requestOffset > 0L) {
                header(HttpHeaders.Range, "bytes=$requestOffset-")
            }
        }.execute { response ->
            if (response.status.value == 416) {
                dest.delete()
                throw HttpDownloadStatusException(416, "Range reset needed (HTTP 416)")
            }
            if (!response.status.isSuccess()) {
                throw HttpDownloadStatusException(
                    response.status.value,
                    "HTTP ${response.status.value} downloading APK",
                )
            }
            val resuming = response.status == HttpStatusCode.PartialContent && requestOffset > 0L
            val startBytes = if (resuming) requestOffset else 0L
            val remainingLength = response.contentLength() ?: 0L
            val total = when {
                resuming && remainingLength > 0L -> startBytes + remainingLength
                !resuming && remainingLength > 0L -> remainingLength
                else -> knownSize
            }
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(16 * 1024)
            var downloaded = startBytes
            if (downloaded > 0L) {
                onProgress(downloaded, total)
            }
            FileOutputStream(dest, resuming).use { out ->
                try {
                    while (!channel.isClosedForRead) {
                        coroutineContext.ensureActive()
                        val read = channel.readAvailable(buffer, 0, buffer.size)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                } catch (ce: CancellationException) {
                    runCatching { channel.cancel(ce) }
                    throw ce
                }
            }
        }
    }
}
