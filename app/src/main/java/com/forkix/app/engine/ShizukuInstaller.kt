package com.forkix.app.engine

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
 * Handset silent installer bridge backed by Shizuku `pm` sessions.
 */
object ShizukuInstaller {
    private const val PERMISSION_REQUEST_CODE = 2048

    fun isAvailable(): Boolean =
        runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean =
        runCatching {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    suspend fun requestPermission(): Boolean = withContext(Dispatchers.Main) {
        if (!isAvailable()) return@withContext false
        if (hasPermission()) return@withContext true
        suspendCancellableCoroutine { continuation ->
            val callback = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    if (requestCode != PERMISSION_REQUEST_CODE) return
                    Shizuku.removeRequestPermissionResultListener(this)
                    if (continuation.isActive) {
                        continuation.resume(grantResult == PackageManager.PERMISSION_GRANTED)
                    }
                }
            }
            Shizuku.addRequestPermissionResultListener(callback)
            runCatching {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            }.onFailure {
                Shizuku.removeRequestPermissionResultListener(callback)
                if (continuation.isActive) continuation.resume(false)
            }
            continuation.invokeOnCancellation {
                Shizuku.removeRequestPermissionResultListener(callback)
            }
        }
    }

    private fun openShell(command: String): Process {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        method.isAccessible = true
        return method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
    }

    private fun Process.readCombinedOutput(): Triple<Int, String, String> {
        val stdOut = inputStream.bufferedReader().readText().trim()
        val stdErr = errorStream.bufferedReader().readText().trim()
        val exit = waitFor()
        return Triple(exit, stdOut, stdErr)
    }

    suspend fun installParts(@Suppress("UNUSED_PARAMETER") context: Context, parts: List<File>): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(hasPermission()) { "No se concedió el permiso de Shizuku" }
                require(parts.isNotEmpty()) { "No hay archivos APK para instalar" }

                val userScope = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) " --user current" else ""
                if (parts.size == 1) {
                    val apk = parts.first()
                    val proc = openShell("pm install -r$userScope -S ${apk.length()}")
                    proc.outputStream.use { out -> apk.inputStream().use { it.copyTo(out) } }
                    val (exit, stdOut, stdErr) = proc.readCombinedOutput()
                    if (exit != 0 || stdOut.contains("Failure", ignoreCase = true)) {
                        val detail = listOf(stdOut, stdErr).filter { it.isNotBlank() }.joinToString(" ")
                        error(detail.ifBlank { "La instalación con Shizuku falló ($exit)" })
                    }
                    return@runCatching
                }

                val totalBytes = parts.sumOf { it.length() }
                val createProc = openShell("pm install-create -r$userScope -S $totalBytes")
                val (createExit, createOut, createErr) = createProc.readCombinedOutput()
                val sessionId = Regex("""\[(\d+)]""").find(createOut)?.groupValues?.get(1)
                    ?: error((createOut.ifBlank { createErr }).ifBlank { "No se pudo crear la sesión de instalación ($createExit)" })

                try {
                    parts.forEachIndexed { index, splitFile ->
                        val splitLabel = if (index == 0) "base.apk" else "split_$index.apk"
                        val writeProc = openShell("pm install-write -S ${splitFile.length()} $sessionId $splitLabel -")
                        writeProc.outputStream.use { out -> splitFile.inputStream().use { it.copyTo(out) } }
                        val (writeExit, writeOut, writeErr) = writeProc.readCombinedOutput()
                        if (writeExit != 0 || writeOut.contains("Failure", ignoreCase = true)) {
                            error((writeOut.ifBlank { writeErr }).ifBlank { "No se pudo escribir el APK en la sesión ($writeExit)" })
                        }
                    }

                    val commitProc = openShell("pm install-commit $sessionId")
                    val (commitExit, commitOut, commitErr) = commitProc.readCombinedOutput()
                    if (commitExit != 0 || commitOut.contains("Failure", ignoreCase = true)) {
                        error((commitOut.ifBlank { commitErr }).ifBlank { "No se pudo confirmar la instalación ($commitExit)" })
                    }
                } catch (err: Throwable) {
                    runCatching { openShell("pm install-abandon $sessionId").waitFor() }
                    throw err
                }
            }
        }
}
