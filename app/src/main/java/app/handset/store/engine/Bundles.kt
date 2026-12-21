package app.handset.store.engine

import android.content.Context
import android.os.Build
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlin.math.abs

/**
 * Handset split-package helper for resolving base and split APKs inside XAPK, APKS, APKM, and ZIP archives.
 */
object Bundles {

    private val densityTable = linkedMapOf(
        "ldpi" to 120,
        "mdpi" to 160,
        "tvdpi" to 213,
        "hdpi" to 240,
        "xhdpi" to 320,
        "xxhdpi" to 480,
        "xxxhdpi" to 640,
    )

    private val densityTokens = listOf(
        "xxxhdpi", "xxhdpi", "xhdpi", "tvdpi", "nodpi", "anydpi", "hdpi", "mdpi", "ldpi",
    )

    private val abiTokens = listOf(
        "arm64-v8a", "armeabi-v7a", "armeabi", "x86-64", "x86",
    )

    fun abiOf(fileName: String): String? {
        val normalized = fileName.lowercase(Locale.ROOT).replace('_', '-')
        return abiTokens.firstOrNull { token ->
            val idx = normalized.indexOf(token)
            if (idx < 0) {
                false
            } else {
                val leftOk = idx == 0 || !normalized[idx - 1].isLetterOrDigit()
                val rightIdx = idx + token.length
                val rightOk = rightIdx >= normalized.length || !normalized[rightIdx].isLetterOrDigit()
                leftOk && rightOk
            }
        }
    }

    fun dpiOf(fileName: String): String? {
        val normalized = fileName.lowercase(Locale.ROOT)
        return densityTokens.firstOrNull { token ->
            Regex("""(^|[^a-z])${Regex.escape(token)}([^a-z]|$)""").containsMatchIn(normalized)
        }
    }

    fun choose(entryNames: List<String>, supportedAbis: List<String>, targetDpi: Int): List<String> {
        val normalizedAbis = supportedAbis.map { it.lowercase(Locale.ROOT).replace('_', '-') }.toSet()
        val abiFiltered = entryNames.filter { entry ->
            val entryAbi = abiOf(entry)
            entryAbi == null || entryAbi in normalizedAbis
        }

        val specificDensities = abiFiltered
            .mapNotNull(::dpiOf)
            .filter { it != "nodpi" && it != "anydpi" }
            .toSet()

        val preferredDensity = specificDensities.minByOrNull { label ->
            val dpi = densityTable[label] ?: targetDpi
            abs(dpi - targetDpi)
        }

        val densityFiltered = if (preferredDensity == null) {
            abiFiltered
        } else {
            abiFiltered.filter { entry ->
                val d = dpiOf(entry)
                d == null || d == "nodpi" || d == "anydpi" || d == preferredDensity
            }
        }

        return densityFiltered.sortedWith(
            compareBy<String> { name ->
                val lower = name.lowercase(Locale.ROOT)
                when {
                    lower == "base.apk" -> 0
                    "split" in lower || "config." in lower || "config_" in lower -> 2
                    else -> 1
                }
            }.thenBy { it },
        )
    }

    fun parts(context: Context, archiveFile: File): List<File> {
        if (isValidSingleApk(context, archiveFile)) {
            return listOf(archiveFile)
        }
        if (!hasZipSignature(archiveFile)) {
            return emptyList()
        }

        val archiveEntries = readArchiveEntryNames(archiveFile)
        val hasNestedApks = archiveEntries.any { sanitizedApkLeaf(it) != null }
        val looksLikeMisnamedApk = !hasNestedApks && archiveEntries.any { entry ->
            entry.substringAfterLast('/').substringAfterLast('\\')
                .equals("AndroidManifest.xml", ignoreCase = true)
        }
        if (looksLikeMisnamedApk) {
            val renamed = File(archiveFile.parentFile, "${archiveFile.nameWithoutExtension}.apk")
            if (renamed.absolutePath != archiveFile.absolutePath &&
                (!renamed.exists() || renamed.length() != archiveFile.length())
            ) {
                archiveFile.copyTo(renamed, overwrite = true)
            }
            renamed.setReadable(true, false)
            return if (isValidSingleApk(context, renamed)) listOf(renamed) else emptyList()
        }

        val parentDir = archiveFile.parentFile ?: return emptyList()
        val stagingDir = File(parentDir, "splits-${archiveFile.nameWithoutExtension}-${archiveFile.length()}")
            .apply { mkdirs() }
        parentDir.listFiles { child ->
            child.isDirectory &&
                child.name.startsWith("splits-${archiveFile.nameWithoutExtension}-") &&
                child.name != stagingDir.name
        }?.forEach { stale -> stale.deleteRecursively() }

        val existingParts = stagingDir
            .listFiles { child -> child.isFile && child.extension.equals("apk", ignoreCase = true) }
            ?.toList()
            .orEmpty()
        val extracted = if (existingParts.isNotEmpty()) existingParts else extractArchiveApks(archiveFile, stagingDir)
        if (extracted.isEmpty()) return emptyList()

        val selectedNames = choose(
            entryNames = extracted.map { it.name },
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            targetDpi = context.resources.displayMetrics.densityDpi,
        ).toSet()

        return extracted
            .filter { it.name in selectedNames }
            .ifEmpty { extracted }
            .sortedBy { if (it.name.equals("base.apk", ignoreCase = true)) 0 else 1 }
    }

    private fun isValidSingleApk(context: Context, file: File): Boolean =
        runCatching {
            context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)?.packageName != null
        }.getOrDefault(false)

    private fun sanitizedApkLeaf(entryName: String): String? {
        if (entryName.endsWith('/')) return null
        val leaf = entryName.substringAfterLast('/').substringAfterLast('\\')
        if (leaf.isBlank() || ".." in leaf || !leaf.endsWith(".apk", ignoreCase = true)) {
            return null
        }
        return leaf
    }

    private fun hasZipSignature(file: File): Boolean = runCatching {
        FileInputStream(file).use { input ->
            val header = ByteArray(2)
            input.read(header) == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
        }
    }.getOrDefault(false)

    private fun readArchiveEntryNames(file: File): List<String> = runCatching {
        ZipFile(file).use { zip ->
            zip.entries().asSequence().map { it.name }.toList()
        }
    }.getOrElse {
        runCatching {
            ZipInputStream(BufferedInputStream(FileInputStream(file))).use { zin ->
                buildList {
                    var next = zin.nextEntry
                    while (next != null) {
                        add(next.name)
                        zin.closeEntry()
                        next = zin.nextEntry
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun extractArchiveApks(archive: File, destDir: File): List<File> {
        fun copyEntry(entryName: String, writer: (File) -> Unit): File? {
            val leaf = sanitizedApkLeaf(entryName) ?: return null
            val target = File(destDir, leaf)
            writer(target)
            target.setReadable(true, false)
            return target.takeIf { it.length() > 0L }
        }

        val viaZipFile = runCatching {
            ZipFile(archive).use { zip ->
                val list = ArrayList<File>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    copyEntry(entry.name) { target ->
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(target).use { output -> input.copyTo(output) }
                        }
                    }?.let(list::add)
                }
                list
            }
        }.getOrNull()

        if (!viaZipFile.isNullOrEmpty()) return viaZipFile

        return runCatching {
            ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zin ->
                buildList {
                    var entry = zin.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            copyEntry(entry.name) { target ->
                                FileOutputStream(target).use { output -> zin.copyTo(output) }
                            }?.let(::add)
                        }
                        zin.closeEntry()
                        entry = zin.nextEntry
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
