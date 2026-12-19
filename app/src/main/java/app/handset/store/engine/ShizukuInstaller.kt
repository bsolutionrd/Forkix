package app.handset.store.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.coroutines.resume

/**
 * Optional silent installer backed by Shizuku `pm install` for single APKs and split bundles.
 * Third-party GPL-3.0 credits: see NOTICE.
 */
object ShizukuInstaller {
    private const val SHIZUKU_REQ_CODE = 1044

    fun isAvailable(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    suspend fun requestPermission(): Boolean = withContext(Dispatchers.Main) {
        if (!isAvailable()) return@withContext false
        if (hasPermission()) return@withContext true
        suspendCancellableCoroutine { cont ->
            val listener = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    if (requestCode != SHIZUKU_REQ_CODE) return
                    Shizuku.removeRequestPermissionResultListener(this)
                    if (cont.isActive) cont.resume(grantResult == PackageManager.PERMISSION_GRANTED)
                }
            }
            Shizuku.addRequestPermissionResultListener(listener)
            runCatching { Shizuku.requestPermission(SHIZUKU_REQ_CODE) }.onFailure {
                Shizuku.removeRequestPermissionResultListener(listener)
                if (cont.isActive) cont.resume(false)
            }
            cont.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(listener) }
        }
    }

    private fun sh(cmd: String): Process = Shizuku::class.java
        .getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        .apply { isAccessible = true }
        .invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process

    suspend fun installParts(ctx: Context, parts: List<File>): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(hasPermission()) { "Shizuku permission missing" }
            val userFlag = if (Build.VERSION.SDK_INT >= 30) " --user current" else ""
            if (parts.size == 1) {
                val f = parts[0]
                val p = sh("pm install -r$userFlag -S ${f.length()}")
                p.outputStream.use { out -> f.inputStream().use { it.copyTo(out) } }
                val out = p.inputStream.bufferedReader().readText().trim()
                val err = p.errorStream.bufferedReader().readText().trim()
                val code = p.waitFor()
                if (code != 0 || "Failure" in out) {
                    error((out + " " + err).trim().ifEmpty { "Shizuku install failed ($code)" })
                }
            } else {
                val total = parts.sumOf { it.length() }
                val create = sh("pm install-create -r$userFlag -S $total")
                val cout = create.inputStream.bufferedReader().readText()
                val ccode = create.waitFor()
                val sid = Regex("""\[(\d+)]""").find(cout)?.groupValues?.get(1)
                    ?: error(cout.trim().ifEmpty { "pm install-create failed ($ccode)" })
                try {
                    parts.forEachIndexed { idx, file ->
                        val splitName = if (idx == 0) "base.apk" else "split$idx.apk"
                        val write = sh("pm install-write -S ${file.length()} $sid $splitName -")
                        write.outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
                        val wout = write.inputStream.bufferedReader().readText()
                        val wcode = write.waitFor()
                        if (wcode != 0 || "Failure" in wout) error(wout.trim().ifEmpty { "pm install-write failed" })
                    }
                    val commit = sh("pm install-commit $sid")
                    val commitOut = commit.inputStream.bufferedReader().readText()
                    val commitCode = commit.waitFor()
                    if (commitCode != 0 || "Failure" in commitOut) error(commitOut.trim().ifEmpty { "pm install-commit failed" })
                } catch (t: Throwable) {
                    runCatching { sh("pm install-abandon $sid").waitFor() }
                    throw t
                }
            }
        }
    }
}
