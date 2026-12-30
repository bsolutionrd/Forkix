package com.forkix.app.engine

import com.forkix.app.data.network.FallbackDns
import com.forkix.app.data.network.HttpClientProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

/**
 * Único motor de descarga de APK de FORKIX.
 * Lo usan la tienda, Perez Systems, Morphe, F-Droid externo, lote, automáticas,
 * historial de versiones, autoactualización, VirusTotal e inspección.
 */
object ApkHttpDownloader {

    const val BUFFER_BYTES = 512 * 1024
    const val PARALLEL_SEGMENTS = 4
    const val MIN_PARALLEL_BYTES = 3L * 1024L * 1024L
    const val PROGRESS_INTERVAL_MS = 250L
    const val DEFAULT_MAX_CONCURRENT_DOWNLOADS = 2

    data class Progress(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSecond: Long = 0L,
        val etaSeconds: Long = -1L,
    )

    data class Result(
        val file: File,
        val sha256: String,
        val bytes: Long,
    )

    class HttpStatusException(val statusCode: Int, message: String) : IllegalStateException(message)

    fun splitRanges(totalLength: Long, segments: Int): List<LongRange> {
        require(totalLength > 0L) { "totalLength must be positive" }
        val parts = segments.coerceIn(1, 16)
        if (parts == 1 || totalLength < parts) {
            return listOf(0L until totalLength)
        }
        val chunk = totalLength / parts
        return (0 until parts).map { index ->
            val start = index * chunk
            val endExclusive = if (index == parts - 1) totalLength else (index + 1) * chunk
            start until endExclusive
        }
    }

    fun formatSpeed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return ""
        return if (bytesPerSecond >= 1024L * 1024L) {
            String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSecond / (1024f * 1024f))
        } else {
            String.format(java.util.Locale.US, "%d KB/s", (bytesPerSecond / 1024L).coerceAtLeast(1L))
        }
    }

    fun formatEta(etaSeconds: Long): String {
        if (etaSeconds < 0L) return ""
        if (etaSeconds < 60L) return "${etaSeconds}s"
        val minutes = etaSeconds / 60L
        val seconds = etaSeconds % 60L
        return if (minutes < 60L) "${minutes}m ${seconds}s" else "${minutes / 60L}h ${minutes % 60L}m"
    }

    suspend fun download(
        url: String,
        dest: File,
        knownSize: Long = 0L,
        onProgress: (Progress) -> Unit = {},
    ): Result {
        val maxAttempts = 3
        var lastError: Throwable? = null
        for (attempt in 1..maxAttempts) {
            coroutineContext.ensureActive()
            if (attempt > 1) {
                FallbackDns.clearCache()
                delay(1_200L)
            }
            try {
                return downloadOnce(url, dest, knownSize, onProgress)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                if (attempt >= maxAttempts || !isRetryable(t)) throw t
            }
        }
        throw lastError ?: IllegalStateException("La descarga falló")
    }

    fun probeThroughputBytesPerSec(url: String, sampleBytes: Int = 256 * 1024): Long {
        val started = System.nanoTime()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-${sampleBytes - 1}")
            .build()
        return runCatching {
            HttpClientProvider.downloadOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) return@use 0L
                val body = resp.body ?: return@use 0L
                val buf = ByteArray(64 * 1024)
                var readTotal = 0
                body.byteStream().use { input ->
                    while (readTotal < sampleBytes) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        readTotal += n
                    }
                }
                val elapsedNs = (System.nanoTime() - started).coerceAtLeast(1L)
                (readTotal.toLong() * 1_000_000_000L) / elapsedNs
            }
        }.getOrDefault(0L)
    }

    private suspend fun downloadOnce(
        url: String,
        dest: File,
        knownSize: Long,
        onProgress: (Progress) -> Unit,
    ): Result {
        dest.parentFile?.mkdirs()
        val existingBytes = if (dest.exists()) dest.length() else 0L
        if (knownSize > 0L && existingBytes == knownSize) {
            val hash = sha256File(dest)
            onProgress(Progress(existingBytes, knownSize, 0L, 0L))
            return Result(dest, hash, existingBytes)
        }

        val reporter = ProgressReporter(onProgress)
        val requestOffset = if (existingBytes > 0L && (knownSize <= 0L || existingBytes < knownSize)) {
            existingBytes
        } else {
            if (existingBytes > 0L) dest.delete()
            0L
        }

        if (requestOffset == 0L && (knownSize == 0L || knownSize >= MIN_PARALLEL_BYTES)) {
            val probe = probeRangeSupport(url)
            if (probe != null && probe.acceptsRanges && probe.totalLength >= MIN_PARALLEL_BYTES) {
                val multi = runCatching {
                    downloadMultiSegment(probe.finalUrl, dest, probe.totalLength, PARALLEL_SEGMENTS, reporter)
                }
                if (multi.isSuccess) {
                    val hash = sha256File(dest)
                    reporter.emit(probe.totalLength, probe.totalLength, force = true)
                    return Result(dest, hash, probe.totalLength)
                }
                val err = multi.exceptionOrNull()
                if (err is CancellationException) throw err
                dest.delete()
                sidecar(dest).delete()
            }
        }

        return downloadSingleStream(url, dest, knownSize, requestOffset, reporter)
    }

    private data class RangeProbe(
        val finalUrl: String,
        val totalLength: Long,
        val acceptsRanges: Boolean,
    )

    private fun probeRangeSupport(url: String): RangeProbe? = runCatching {
        val head = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "identity")
            .build()
        HttpClientProvider.downloadOkHttpClient.newCall(head).execute().use { resp ->
            if (resp.code == 403 || resp.code == 404 || resp.code == 410) {
                throw HttpStatusException(resp.code, "HTTP ${resp.code} al descargar el APK")
            }
            if (resp.isSuccessful) {
                val len = resp.header("Content-Length")?.toLongOrNull() ?: 0L
                val ranges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                if (len > 0L) {
                    return@use RangeProbe(resp.request.url.toString(), len, ranges || true)
                }
            }
        }
        val rangeReq = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-0")
            .build()
        HttpClientProvider.downloadOkHttpClient.newCall(rangeReq).execute().use { resp ->
            if (resp.code == 403 || resp.code == 404 || resp.code == 410) {
                throw HttpStatusException(resp.code, "HTTP ${resp.code} al descargar el APK")
            }
            val contentRange = resp.header("Content-Range").orEmpty()
            val total = contentRange.substringAfterLast('/').toLongOrNull()
                ?: resp.header("Content-Length")?.toLongOrNull()
                ?: 0L
            val accepts = resp.code == 206 ||
                resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
            if (total <= 0L) null else RangeProbe(resp.request.url.toString(), total, accepts)
        }
    }.getOrElse { err ->
        if (err is HttpStatusException) throw err
        null
    }

    private suspend fun downloadMultiSegment(
        url: String,
        dest: File,
        totalLength: Long,
        segments: Int,
        reporter: ProgressReporter,
    ) = coroutineScope {
        dest.parentFile?.mkdirs()
        val meta = sidecar(dest)
        val ranges = splitRanges(totalLength, segments)
        val resume = dest.exists() && dest.length() == totalLength && meta.exists()
        if (!resume) {
            if (dest.exists()) dest.delete()
            RandomAccessFile(dest, "rw").use { it.setLength(totalLength) }
            meta.writeText(ranges.joinToString("\n") { "${it.first}:0" })
        }
        val completed = loadCompleted(meta, ranges)
        val progressCounter = AtomicLong(completed.values.sum())
        reporter.emit(progressCounter.get(), totalLength, force = true)

        val tasks = ranges.mapIndexed { index, range ->
            async(Dispatchers.IO) {
                val already = completed[index] ?: 0L
                val expected = range.last - range.first + 1
                if (already >= expected) return@async
                val start = range.first + already
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=$start-${range.last}")
                    .build()
                HttpClientProvider.downloadOkHttpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 403 || resp.code == 404 || resp.code == 410) {
                        throw HttpStatusException(resp.code, "HTTP ${resp.code} al descargar el APK")
                    }
                    if (resp.code != 206) {
                        error("El servidor no respetó la descarga por rangos (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: error("La respuesta llegó vacía")
                    val buf = ByteArray(BUFFER_BYTES)
                    var written = already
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
                                reporter.emit(totalDone, totalLength)
                            }
                        }
                    }
                    if (written != expected) {
                        error("Segmento incompleto $index ($written / $expected)")
                    }
                    synchronized(meta) {
                        val next = loadCompleted(meta, ranges).toMutableMap()
                        next[index] = expected
                        meta.writeText(next.entries.joinToString("\n") { "${ranges[it.key].first}:${it.value}" })
                    }
                }
            }
        }
        tasks.awaitAll()
        meta.delete()
        reporter.emit(totalLength, totalLength, force = true)
    }

    private suspend fun downloadSingleStream(
        url: String,
        dest: File,
        knownSize: Long,
        requestOffset: Long,
        reporter: ProgressReporter,
    ): Result {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "identity")
            .apply {
                if (requestOffset > 0L) header("Range", "bytes=$requestOffset-")
            }
            .build()

        HttpClientProvider.downloadOkHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 416) {
                dest.delete()
                throw HttpStatusException(416, "Hay que reiniciar la descarga por rangos (HTTP 416)")
            }
            if (!resp.isSuccessful) {
                throw HttpStatusException(resp.code, "HTTP ${resp.code} al descargar el APK")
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
            val digest = MessageDigest.getInstance("SHA-256")
            if (startBytes > 0L && dest.exists()) {
                dest.inputStream().use { input ->
                    val buf = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                    }
                }
            }
            val buffer = ByteArray(BUFFER_BYTES)
            var downloaded = startBytes
            if (downloaded > 0L) reporter.emit(downloaded, total, force = true)
            BufferedOutputStream(FileOutputStream(dest, resuming), BUFFER_BYTES).use { out ->
                body.byteStream().use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        reporter.emit(downloaded, total)
                    }
                    out.flush()
                }
            }
            reporter.emit(downloaded, total, force = true)
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            return Result(dest, hash, downloaded)
        }
    }

    private fun sidecar(dest: File): File = File(dest.absolutePath + ".ranges")

    private fun loadCompleted(meta: File, ranges: List<LongRange>): Map<Int, Long> {
        if (!meta.exists()) return emptyMap()
        val byStart = ranges.mapIndexed { index, range -> range.first to index }.toMap()
        val out = HashMap<Int, Long>()
        meta.readLines().forEach { line ->
            val start = line.substringBefore(':').toLongOrNull() ?: return@forEach
            val done = line.substringAfter(':').toLongOrNull() ?: return@forEach
            val index = byStart[start] ?: return@forEach
            out[index] = done
        }
        return out
    }

    private fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun isRetryable(t: Throwable): Boolean = when (t) {
        is CancellationException -> false
        is HttpStatusException -> t.statusCode == 408 || t.statusCode == 429 || t.statusCode >= 500
        else -> true
    }

    private class ProgressReporter(
        private val onProgress: (Progress) -> Unit,
    ) {
        private var lastEmitMs = 0L
        private var lastBytes = 0L
        private var lastSpeedMs = 0L
        private var speedBps = 0L

        @Synchronized
        fun emit(done: Long, total: Long, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastEmitMs < PROGRESS_INTERVAL_MS) return
            if (lastSpeedMs == 0L) {
                lastSpeedMs = now
                lastBytes = done
            } else {
                val dt = (now - lastSpeedMs).coerceAtLeast(1L)
                val delta = (done - lastBytes).coerceAtLeast(0L)
                val instant = (delta * 1000L) / dt
                speedBps = if (speedBps == 0L) instant else ((speedBps * 7L) + instant) / 8L
                lastSpeedMs = now
                lastBytes = done
            }
            lastEmitMs = now
            val eta = if (speedBps > 0L && total > done) ((total - done) / speedBps) else -1L
            onProgress(Progress(done, total, speedBps, eta))
        }
    }

    private const val USER_AGENT = "FORKIX/1.1.3"
}
