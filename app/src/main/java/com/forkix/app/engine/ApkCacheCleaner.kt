package com.forkix.app.engine

import java.io.File

/**
 * Limpieza de APK viejos y archivos temporales de caché.
 */
object ApkCacheCleaner {

    data class Result(
        val deletedFiles: Int,
        val freedBytes: Long,
    ) {
        val freedLabel: String
            get() {
                val mb = freedBytes / (1024.0 * 1024.0)
                return if (mb >= 0.1) String.format(java.util.Locale.US, "%.1f MB", mb)
                else "${freedBytes} B"
            }
    }

    fun collectDeletable(
        files: List<File>,
        nowMs: Long,
        maxAgeMs: Long,
        keepNewestPerPrefix: Boolean = true,
    ): List<File> {
        val existing = files.filter { it.isFile }
        val stale = existing.filter { nowMs - it.lastModified() >= maxAgeMs }
        if (!keepNewestPerPrefix) return stale
        val newestByPrefix = existing
            .groupBy { prefixOf(it.name) }
            .mapValues { (_, group) -> group.maxByOrNull { it.lastModified() } }
        return stale.filter { file -> newestByPrefix[prefixOf(file.name)] != file }
    }

    fun delete(files: List<File>): Result {
        var deleted = 0
        var bytes = 0L
        files.forEach { file ->
            val len = file.length()
            if (file.exists() && file.delete()) {
                deleted++
                bytes += len
            }
        }
        return Result(deletedFiles = deleted, freedBytes = bytes)
    }

    private fun prefixOf(name: String): String =
        name.substringBefore("__v_").ifBlank { name }
}
