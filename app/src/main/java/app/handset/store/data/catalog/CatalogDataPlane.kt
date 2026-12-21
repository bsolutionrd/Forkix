package app.handset.store.data.catalog

import app.handset.store.data.network.HttpClientProvider
import kotlinx.serialization.Serializable
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Handset native catalog shard codec & SHA-256 partition addressing (Format HS1).
 */
object CatalogDataPlane {

    const val FORMAT = "HS1"

    @Serializable
    data class CatalogApp(
        val id: String,
        val name: String,
        val icon: String = "",
        val category: String = "",
        val author: String = "",
        val packageName: String = "",
        val repo: String = "",
        val version: String = "",
        val size: String = "",
        val platform: String = "Android",
        val downloadUrl: String = "",
        val releaseKeyword: String = "",
    )

    private fun sha256Hex(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    fun partOf(key: String, partBytes: Int = 1): String =
        sha256Hex(key).substring(0, (partBytes * 2).coerceIn(2, 64))

    fun shardOf(key: String): Pair<String, String> {
        val hex = sha256Hex(key)
        return hex.substring(0, 2) to hex.substring(2, 4)
    }

    fun detailPath(key: String): String = shardOf(key).let { (a, b) -> "detail/$a/$b.json" }

    fun releasesPath(repo: String): String = shardOf(repo).let { (a, b) -> "releases/$a/$b.json" }

    fun catalogPath(id: String, partBytes: Int = 1): String = catalogFile(partOf(id, partBytes))

    fun catalogFile(part: String): String = "catalog/$part.hs1"

    fun versionsPath(id: String, partBytes: Int = 1): String = versionsFile(partOf(id, partBytes))

    fun versionsFile(part: String): String = "versions/$part.json"

    fun decodeCatalog(bytes: ByteArray): List<CatalogApp> {
        val text = if (bytes.size >= 4 &&
            bytes[0] == 'H'.code.toByte() &&
            bytes[1] == 'S'.code.toByte() &&
            bytes[2] == '1'.code.toByte() &&
            bytes[3] == '\n'.code.toByte()
        ) {
            GZIPInputStream(ByteArrayInputStream(bytes, 4, bytes.size - 4)).bufferedReader(Charsets.UTF_8).readText()
        } else {
            bytes.decodeToString()
        }
        return HttpClientProvider.json.decodeFromString<List<CatalogApp>>(text)
    }

    fun decodeVersions(bytes: ByteArray): Map<String, String> =
        HttpClientProvider.json.decodeFromString<Map<String, String>>(bytes.decodeToString())

    fun releaseBase(repoPrefix: String, tag: String, releaseBase: String): String = when {
        releaseBase.isEmpty() -> if (repoPrefix.isEmpty()) "" else "$repoPrefix$tag/"
        releaseBase.startsWith("http") -> releaseBase
        else -> repoPrefix + releaseBase
    }

    fun assetUrl(base: String, assetName: String, storedUrl: String): String =
        storedUrl.ifEmpty { base + assetName }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
