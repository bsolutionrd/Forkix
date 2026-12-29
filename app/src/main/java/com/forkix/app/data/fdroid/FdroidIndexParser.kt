package com.forkix.app.data.fdroid

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Parser de índices F-Droid index-v1.json e index-v2 (JSON).
 */
object FdroidIndexParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class RepoApp(
        val packageName: String,
        val name: String,
        val summary: String,
        val versionName: String,
        val apkName: String,
        val iconUrl: String,
        val sizeBytes: Long,
        val sha256: String,
        val repoLabel: String,
        val downloadUrl: String,
        val versionCode: Long = 0L,
    )

    data class ParsedIndex(
        val repoName: String,
        val fingerprint: String,
        val apps: List<RepoApp>,
        val format: String,
    )

    fun parse(raw: String, repoBaseUrl: String, repoLabel: String): ParsedIndex {
        val root = json.parseToJsonElement(raw).jsonObject
        return if (root.containsKey("packages") && root["packages"] is JsonObject &&
            (root["packages"] as JsonObject).values.any { it is JsonObject && (it as JsonObject).containsKey("metadata") }
        ) {
            parseV2(root, repoBaseUrl, repoLabel)
        } else {
            parseV1(root, repoBaseUrl, repoLabel)
        }
    }

    fun parseV1(root: JsonObject, repoBaseUrl: String, repoLabel: String): ParsedIndex {
        val repo = root["repo"] as? JsonObject
        val repoName = repo.string("name").ifBlank { repoLabel }
        val fingerprint = repo.string("fingerprint")
        val appsMeta = (root["apps"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val packages = root["packages"] as? JsonObject ?: JsonObject(emptyMap())
        val base = repoBaseUrl.trimEnd('/')
        val apps = appsMeta.mapNotNull { app ->
            val pkg = app.string("packageName")
            if (pkg.isBlank()) return@mapNotNull null
            val versions = (packages[pkg] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            val latest = versions.maxByOrNull { it["versionCode"]?.jsonPrimitive?.longOrNull ?: 0L }
                ?: return@mapNotNull null
            val apkName = latest.string("apkName")
            val hash = latest.string("hash").ifBlank { latest.string("sha256") }
            RepoApp(
                packageName = pkg,
                name = app.string("name").ifBlank { pkg },
                summary = app.string("summary").ifBlank { app.string("description") },
                versionName = latest.string("versionName").ifBlank { latest.string("versionCode") },
                apkName = apkName,
                iconUrl = iconV1(base, pkg, app.string("icon")),
                sizeBytes = latest["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                sha256 = hash,
                repoLabel = repoLabel.ifBlank { repoName },
                downloadUrl = if (apkName.isBlank()) "" else "$base/$apkName",
                versionCode = latest["versionCode"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }
        return ParsedIndex(repoName = repoName, fingerprint = fingerprint, apps = apps, format = "v1")
    }

    fun parseV2(root: JsonObject, repoBaseUrl: String, repoLabel: String): ParsedIndex {
        val repo = root["repo"] as? JsonObject
        val repoName = localized(repo?.get("name")).ifBlank { repoLabel }
        val fingerprint = repo.string("fingerprint")
        val packages = root["packages"] as? JsonObject ?: JsonObject(emptyMap())
        val base = repoBaseUrl.trimEnd('/')
        val apps = packages.mapNotNull { (pkg, value) ->
            val obj = value as? JsonObject ?: return@mapNotNull null
            val metadata = obj["metadata"] as? JsonObject
            val versions = obj["versions"] as? JsonObject ?: return@mapNotNull null
            val latest = versions.values.mapNotNull { it as? JsonObject }
                .maxByOrNull { versionCodeOf(it) }
                ?: return@mapNotNull null
            val file = latest["file"] as? JsonObject
            val apkName = file.string("name").trimStart('/')
            val sha = file.string("sha256")
            val manifest = latest["manifest"] as? JsonObject
            RepoApp(
                packageName = pkg,
                name = localized(metadata?.get("name")).ifBlank { pkg },
                summary = localized(metadata?.get("summary")).ifBlank { localized(metadata?.get("description")) },
                versionName = manifest.string("versionName").ifBlank { versionCodeOf(latest).toString() },
                apkName = apkName,
                iconUrl = iconV2(base, metadata),
                sizeBytes = file?.get("size")?.jsonPrimitive?.longOrNull ?: 0L,
                sha256 = sha,
                repoLabel = repoLabel.ifBlank { repoName },
                downloadUrl = if (apkName.isBlank()) "" else "$base/$apkName",
                versionCode = versionCodeOf(latest),
            )
        }
        return ParsedIndex(repoName = repoName, fingerprint = fingerprint, apps = apps, format = "v2")
    }

    fun fingerprintMatches(expected: String, actual: String): Boolean {
        val a = expected.trim().replace(":", "").replace(" ", "")
        val b = actual.trim().replace(":", "").replace(" ", "")
        if (a.isBlank()) return true
        if (b.isBlank()) return false
        return a.equals(b, ignoreCase = true)
    }

    private fun versionCodeOf(version: JsonObject): Long {
        val manifest = version["manifest"] as? JsonObject
        return manifest?.get("versionCode")?.jsonPrimitive?.longOrNull
            ?: version["versionCode"]?.jsonPrimitive?.longOrNull
            ?: 0L
    }

    private fun iconV1(base: String, pkg: String, icon: String): String {
        if (icon.startsWith("http")) return icon
        if (icon.isNotBlank()) return "$base/icons/$icon"
        return "$base/icons/$pkg.png"
    }

    private fun iconV2(base: String, metadata: JsonObject?): String {
        val icon = metadata?.get("icon")
        val name = when (icon) {
            is JsonObject -> localized(icon["name"]).ifBlank {
                (icon.values.firstOrNull() as? JsonObject)?.string("name").orEmpty()
            }
            is JsonPrimitive -> icon.contentOrNull.orEmpty()
            else -> ""
        }
        if (name.startsWith("http")) return name
        if (name.isNotBlank()) return "$base/${name.trimStart('/')}"
        return ""
    }

    private fun localized(element: kotlinx.serialization.json.JsonElement?): String {
        return when (element) {
            is JsonPrimitive -> element.contentOrNull.orEmpty()
            is JsonObject -> element["es-ES"]?.jsonPrimitive?.contentOrNull
                ?: element["es"]?.jsonPrimitive?.contentOrNull
                ?: element["en-US"]?.jsonPrimitive?.contentOrNull
                ?: element.values.firstOrNull()?.let { localized(it) }
                ?: ""
            else -> ""
        }
    }

    private fun JsonObject?.string(key: String): String =
        this?.get(key)?.jsonPrimitive?.contentOrNull.orEmpty()
}
