package app.handset.store.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.network.FallbackDns
import app.handset.store.data.network.HttpClientProvider
import app.handset.store.data.repo.CatalogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class VtView { KEY, READY, SCANNING, RESULTS, ERROR }
enum class VtTargetKind { DOWNLOADED_APK, INSTALLED_APK, REMOTE_APK }

data class VtScanTarget(
    val kind: VtTargetKind,
    val label: String,
    val detail: String,
    val filePath: String? = null,
)

data class VtStats(
    val harmless: Int,
    val malicious: Int,
    val suspicious: Int,
    val undetected: Int,
    val timeout: Int,
) {
    val flagged: Int get() = malicious + suspicious
    val total: Int get() = harmless + malicious + suspicious + undetected + timeout
}

data class VtEngineVerdict(
    val engine: String,
    val category: String,
    val result: String?,
)

data class VtResult(
    val kind: VtTargetKind,
    val sha256: String,
    val stats: VtStats,
    val engines: List<VtEngineVerdict>,
    val freshAnalysis: Boolean,
    val permalink: String,
)

/**
 * VirusTotal v3 check:
 * 1) Resolve local cached APK, installed base.apk, or remote release APK.
 * 2) Compute SHA-256 and query `/files/{hash}` before uploading.
 * 3) If unseen (404), upload via `/files` (or `/files/upload_url` if >= 32 MB) and poll `/analyses/{id}`.
 */
object VirusTotalScanner {
    private const val VT_BASE = "https://www.virustotal.com/api/v3"
    private const val LARGE_FILE_THRESHOLD = 32L * 1024L * 1024L

    private val vtClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(FallbackDns)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()
    }

    fun resolveTarget(
        context: Context,
        app: HandsetAppItem,
        downloader: ApkDownloadManager,
    ): VtScanTarget {
        downloader.findCachedApk(app.id)?.let { cached ->
            return VtScanTarget(
                kind = VtTargetKind.DOWNLOADED_APK,
                label = "Downloaded APK",
                detail = cached.name,
                filePath = cached.absolutePath,
            )
        }
        if (app.packageName.isNotBlank()) {
            val installedApk = runCatching {
                val pm = context.packageManager
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(app.packageName, 0)
                }
                info.applicationInfo?.sourceDir
            }.getOrNull()
            if (!installedApk.isNullOrBlank()) {
                val f = File(installedApk)
                if (f.exists() && f.canRead()) {
                    return VtScanTarget(
                        kind = VtTargetKind.INSTALLED_APK,
                        label = "Installed APK",
                        detail = "${app.packageName} (base.apk)",
                        filePath = f.absolutePath,
                    )
                }
            }
        }
        return VtScanTarget(
            kind = VtTargetKind.REMOTE_APK,
            label = "Release APK",
            detail = app.downloadUrl.ifBlank { app.repoSlug.ifBlank { app.id } },
        )
    }

    suspend fun scan(
        context: Context,
        app: HandsetAppItem,
        target: VtScanTarget,
        apiKey: String,
        repo: CatalogRepository,
        onStep: (message: String, progress: Float) -> Unit,
    ): VtResult = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        require(key.isNotBlank()) { "Add your VirusTotal API key first." }

        var tempFile: File? = null
        try {
            val scanFile: File = when (target.kind) {
                VtTargetKind.DOWNLOADED_APK, VtTargetKind.INSTALLED_APK -> {
                    val path = target.filePath ?: error("APK file unavailable")
                    File(path).also { require(it.exists() && it.canRead()) { "Could not read APK file" } }
                }
                VtTargetKind.REMOTE_APK -> {
                    onStep("Resolving release APK URL...", 0.08f)
                    val resolved = repo.resolveBestApk(app).getOrThrow()
                    val vtDir = File(context.cacheDir, "vt_scan").apply { mkdirs() }
                    val safeName = resolved.assetName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val out = File(vtDir, "${System.currentTimeMillis()}_$safeName")
                    tempFile = out
                    onStep("Downloading ${resolved.assetName} for scan...", 0.14f)
                    downloadToFile(resolved.downloadUrl, out) { frac ->
                        onStep("Downloading APK (${(frac * 100).toInt()}%)...", 0.14f + frac * 0.28f)
                    }
                    out
                }
            }

            onStep("Calculating SHA-256 digest...", 0.44f)
            val hash = sha256(scanFile)

            onStep("Checking existing VirusTotal report...", 0.52f)
            lookupReport(hash, key, target.kind)?.let { existing ->
                onStep("Report ready", 1f)
                return@withContext existing
            }

            onStep("No report yet. Uploading APK to VirusTotal...", 0.60f)
            val analysisId = uploadApk(scanFile, key)

            val result = pollAnalysis(analysisId, key, hash, target.kind) { msg, pct ->
                onStep(msg, pct)
            }
            onStep("Report ready", 1f)
            result
        } finally {
            runCatching { tempFile?.delete() }
        }
    }

    private fun downloadToFile(url: String, dest: File, onProgress: (Float) -> Unit) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Handset-Android/1.0")
            .build()
        vtClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
            val body = resp.body ?: error("Empty download response")
            val total = body.contentLength()
            var written = 0L
            val buf = ByteArray(64 * 1024)
            body.byteStream().use { input ->
                FileOutputStream(dest).use { out ->
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        out.write(buf, 0, read)
                        written += read
                        if (total > 0L) onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun lookupReport(hash: String, key: String, kind: VtTargetKind): VtResult? {
        val (code, obj) = vtGet("/files/$hash", key)
        if (code == 404) return null
        if (code !in 200..299) error(apiError(code, "VirusTotal lookup failed (HTTP $code)"))
        val attrs = obj.obj("data").obj("attributes")
        return VtResult(
            kind = kind,
            sha256 = hash,
            stats = parseStats(attrs.obj("last_analysis_stats")),
            engines = parseEngines(attrs.obj("last_analysis_results")),
            freshAnalysis = false,
            permalink = "https://www.virustotal.com/gui/file/$hash",
        )
    }

    private fun uploadApk(file: File, key: String): String {
        var uploadUrl = "$VT_BASE/files"
        if (file.length() >= LARGE_FILE_THRESHOLD) {
            val (code, obj) = vtGet("/files/upload_url", key)
            if (code !in 200..299) error(apiError(code, "Failed to get VirusTotal upload URL (HTTP $code)"))
            uploadUrl = obj.str("data") ?: error("VirusTotal did not return an upload URL")
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                file.name,
                file.asRequestBody("application/vnd.android.package-archive".toMediaType()),
            )
            .build()
        val req = Request.Builder()
            .url(uploadUrl)
            .post(body)
            .header("x-apikey", key)
            .header("Accept", "application/json")
            .build()
        val (code, obj) = vtClient.newCall(req).execute().use { resp ->
            resp.code to parseJsonSafe(resp.body?.string().orEmpty())
        }
        if (code !in 200..299) error(apiError(code, "VirusTotal upload failed (HTTP $code)"))
        return obj.obj("data").str("id") ?: error("VirusTotal did not return an analysis ID")
    }

    private suspend fun pollAnalysis(
        analysisId: String,
        key: String,
        hash: String,
        kind: VtTargetKind,
        onStep: (String, Float) -> Unit,
    ): VtResult {
        repeat(18) { attempt ->
            val pct = (0.66f + attempt * 0.017f).coerceAtMost(0.96f)
            onStep(
                if (attempt == 0) "Waiting for security engines..." else "Collecting engine verdicts (${attempt + 1}/18)...",
                pct,
            )
            delay(if (attempt < 3) 5000L else 10000L)
            val (code, obj) = vtGet("/analyses/$analysisId", key)
            if (code !in 200..299) error(apiError(code, "Analysis polling failed (HTTP $code)"))
            val attrs = obj.obj("data").obj("attributes")
            if (attrs.str("status") == "completed") {
                return VtResult(
                    kind = kind,
                    sha256 = hash,
                    stats = parseStats(attrs.obj("stats")),
                    engines = parseEngines(attrs.obj("results")),
                    freshAnalysis = true,
                    permalink = "https://www.virustotal.com/gui/file/$hash",
                )
            }
        }
        error("VirusTotal is still analyzing this build. Try again in a moment.")
    }

    private fun vtGet(path: String, key: String): Pair<Int, JsonObject> {
        val req = Request.Builder()
            .url("$VT_BASE$path")
            .header("x-apikey", key)
            .header("Accept", "application/json")
            .build()
        return vtClient.newCall(req).execute().use { resp ->
            resp.code to parseJsonSafe(resp.body?.string().orEmpty())
        }
    }

    private fun parseJsonSafe(raw: String): JsonObject {
        val t = raw.trim()
        if (t.isEmpty()) return JsonObject(emptyMap())
        if (t.startsWith("<")) error("VirusTotal returned HTML instead of JSON")
        return runCatching {
            HttpClientProvider.json.parseToJsonElement(t).jsonObject
        }.getOrElse {
            error("Unexpected VirusTotal response")
        }
    }

    private fun apiError(code: Int, fallback: String): String = when {
        code == 401 || code == 403 -> "API key rejected by VirusTotal. Check your key."
        code == 404 -> "No VirusTotal report found."
        code == 429 -> "VirusTotal quota reached (free keys allow 4 requests/min)."
        code >= 500 -> "VirusTotal servers are busy right now. Try again shortly."
        else -> fallback
    }

    private fun JsonObject.obj(k: String): JsonObject = this[k] as? JsonObject ?: JsonObject(emptyMap())
    private fun JsonObject.int(k: String): Int = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull

    private fun parseStats(o: JsonObject): VtStats = VtStats(
        harmless = o.int("harmless"),
        malicious = o.int("malicious"),
        suspicious = o.int("suspicious"),
        undetected = o.int("undetected"),
        timeout = o.int("timeout"),
    )

    private fun parseEngines(o: JsonObject): List<VtEngineVerdict> =
        o.mapNotNull { (k, el) ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            VtEngineVerdict(
                engine = obj.str("engine_name") ?: k,
                category = obj.str("category") ?: "",
                result = obj.str("result"),
            )
        }
}
