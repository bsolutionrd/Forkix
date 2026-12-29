package com.forkix.app.engine

import com.forkix.app.data.catalog.CatalogDataPlane
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.ReleaseBucketEntry
import com.forkix.app.data.network.HttpClientProvider
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

data class AppVersionEntry(
    val versionTag: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0L,
    val assetName: String = "",
)

object VersionHistory {
    suspend fun load(app: ForkixAppItem): List<AppVersionEntry> {
        val fromCatalog = loadFromCatalogReleases(app)
        if (fromCatalog.isNotEmpty()) return fromCatalog
        return loadFromOrigin(app)
    }

    private suspend fun loadFromCatalogReleases(app: ForkixAppItem): List<AppVersionEntry> {
        val repo = app.repoSlug.trim()
        if (repo.isBlank()) return emptyList()
        return runCatching {
            val path = CatalogDataPlane.releasesPath(repo)
            val bytes = HttpClientProvider.fetchWithFailover(HttpClientProvider.DATA_MIRRORS, path)
            val bucket = HttpClientProvider.json.decodeFromString<JsonObject>(bytes.decodeToString())
            val entryElem = bucket[repo] ?: bucket[repo.lowercase()] ?: return@runCatching emptyList()
            val entry = HttpClientProvider.json.decodeFromJsonElement<ReleaseBucketEntry>(entryElem)
            val prefix = entry.p.ifEmpty { "https://github.com/$repo/releases/download/" }
            entry.r.mapNotNull { release ->
                val asset = release.a.firstOrNull { it.n.endsWith(".apk", true) } ?: release.a.firstOrNull()
                    ?: return@mapNotNull null
                val base = CatalogDataPlane.releaseBase(prefix, release.t, release.b)
                AppVersionEntry(
                    versionTag = release.t.ifBlank { release.n },
                    downloadUrl = CatalogDataPlane.assetUrl(base, asset.n, asset.u),
                    sizeBytes = asset.s,
                    assetName = asset.n,
                )
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun loadFromOrigin(app: ForkixAppItem): List<AppVersionEntry> {
        val repo = app.repoSlug.trim()
        if (repo.isBlank() || !repo.contains('/')) return emptyList()
        val url = when {
            app.downloadUrl.contains("codeberg.org", true) ->
                "https://codeberg.org/api/v1/repos/$repo/releases?limit=12"
            app.downloadUrl.contains("gitlab.com", true) ->
                "https://gitlab.com/api/v4/projects/${java.net.URLEncoder.encode(repo, "UTF-8")}/releases?per_page=12"
            else -> "https://api.github.com/repos/$repo/releases?per_page=12"
        }
        return runCatching {
            val text = HttpClientProvider.fetchAbsoluteText(url)
            parseGithubLike(text)
        }.getOrDefault(emptyList())
    }

    fun parseGithubLike(raw: String): List<AppVersionEntry> {
        val arr = runCatching {
            HttpClientProvider.json.parseToJsonElement(raw)
        }.getOrNull() ?: return emptyList()
        val list = arr as? kotlinx.serialization.json.JsonArray ?: return emptyList()
        return list.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val tag = obj["tag_name"]?.toString()?.trim('"')
                ?: obj["tag"]?.toString()?.trim('"')
                ?: return@mapNotNull null
            val assets = obj["assets"] as? kotlinx.serialization.json.JsonArray
            val apk = assets?.mapNotNull { it as? JsonObject }?.firstOrNull {
                it["name"]?.toString()?.contains(".apk") == true
            }
            val download = apk?.get("browser_download_url")?.toString()?.trim('"')
                ?: apk?.get("url")?.toString()?.trim('"')
                ?: return@mapNotNull null
            AppVersionEntry(
                versionTag = tag,
                downloadUrl = download,
                assetName = apk?.get("name")?.toString()?.trim('"').orEmpty(),
            )
        }
    }
}
