package app.handset.store.data.radar

import app.handset.store.data.local.HandsetDao
import app.handset.store.data.local.OrbitRepoEntity
import app.handset.store.data.model.EffortLevel
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.StoreCategory
import app.handset.store.data.model.TrustTier
import app.handset.store.data.model.UpgradeCategory
import app.handset.store.data.network.HttpClientProvider
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale

enum class RadarSourceKind(val label: String) {
    GITHUB("GITHUB"),
    GITLAB("GITLAB"),
    CODEBERG("CODEBERG"),
    FDROID("F-DROID"),
    WEB("WEB"),
}

@Serializable
data class RadarBackupEntry(
    val name: String,
    val repoUrl: String,
    val packageName: String = "",
    val includePreReleases: Boolean = false,
)

data class RadarDiscoveryPreset(
    val name: String,
    val author: String,
    val repoUrl: String,
    val packageName: String,
    val description: String,
)

/**
 * Custom upstream repository tracker (Radar): resolves APK releases directly from
 * GitHub, GitLab, Codeberg, and F-Droid repositories without a central server.
 */
class RadarRepository(private val dao: HandsetDao) {
    private val json = HttpClientProvider.json

    val discoveryPresets: List<RadarDiscoveryPreset> = listOf(
        RadarDiscoveryPreset("Obtainium", "ImranR98", "https://github.com/ImranR98/Obtainium", "dev.imranr.obtainium", "Get Android app updates straight from release pages"),
        RadarDiscoveryPreset("Image Toolbox", "T8RIN", "https://github.com/T8RIN/ImageToolbox", "ru.tech.imageresizershrinker", "All-in-one Material You image editor, OCR, and PDF converter"),
        RadarDiscoveryPreset("RikkaHub", "rikkahub", "https://github.com/rikkahub/rikkahub", "me.rerere.rikkahub", "Native multi-LLM chat client with MCP support"),
        RadarDiscoveryPreset("Fossify File Manager", "FossifyOrg", "https://github.com/FossifyOrg/File-Manager", "org.fossify.filemanager", "Clean open-source file manager without ads"),
        RadarDiscoveryPreset("Grayjay", "futo-org", "https://github.com/futo-org/grayjay-android", "com.futo.platformplayer", "Creator-first streaming app following channels across platforms"),
        RadarDiscoveryPreset("Breezy Weather", "breezy-weather", "https://github.com/breezy-weather/breezy-weather", "org.breezyweather", "Material weather companion powered by open providers"),
        RadarDiscoveryPreset("Seal", "JunkFood02", "https://github.com/JunkFood02/Seal", "com.junkfood.seal", "yt-dlp powered media downloader for Android"),
        RadarDiscoveryPreset("Shizuku", "RikkaApps", "https://github.com/RikkaApps/Shizuku", "moe.shizuku.privileged.api", "Use system APIs directly without root"),
    )

    fun observeRadarEntries(): Flow<List<OrbitRepoEntity>> = dao.observeOrbitRepos()

    fun toAppItem(e: OrbitRepoEntity): HandsetAppItem {
        val slug = parseSlug(e.repoUrl) ?: e.repoUrl
        val shortAuthor = e.author.ifBlank { slug.substringBefore('/').ifBlank { "Radar" } }
        return HandsetAppItem(
            id = e.id,
            name = e.name,
            packageName = e.packageName,
            author = shortAuthor,
            summary = e.description.ifBlank { "Tracked in Radar ($slug)" },
            iconUrl = e.iconUrl,
            category = StoreCategory.UTILITY,
            upgradeCategory = UpgradeCategory.OPEN_SOURCE,
            version = e.latestVersion.ifBlank { "Latest" },
            sizeLabel = e.sizeLabel,
            repoSlug = slug,
            downloadUrl = e.downloadUrl.ifBlank { "#" },
            releaseKeyword = "",
            screenshots = emptyList(),
            replaces = emptyList(),
            replacesLabel = "",
            effort = EffortLevel.NEEDS_SIDELOAD,
            tradeoffGain = "Direct upstream releases tracked privately in Radar.",
            tradeoffLoss = "Added manually from upstream repository.",
            trustTier = TrustTier.VERIFIED_SOURCE,
            signingFingerprint = "",
            savingsKey = null,
            shortCode = "rdr",
            license = "Upstream",
            permissionsNote = "Custom tracked repository.",
            cartridgeName = "Radar",
            isCurated = false,
            isRecommended = false,
        )
    }

    suspend fun addOrUpdateRepo(
        rawUrl: String,
        customName: String = "",
        customPackage: String = "",
        includePre: Boolean = false,
    ): Result<OrbitRepoEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = normalizeRepoUrl(rawUrl)
            val kind = detectKind(cleanUrl)
            val slug = parseSlug(cleanUrl) ?: error("Invalid repository URL or owner/repo")
            val legacyId = "orbit:${slug.lowercase(Locale.ROOT)}"
            val radarId = "radar:${slug.lowercase(Locale.ROOT)}"
            val existing = dao.getOrbitRepos().firstOrNull { it.id == radarId || it.id == legacyId }
            val resolved = probeLatestRelease(kind, slug, includePre)

            val name = customName.trim().ifBlank {
                existing?.name ?: resolved?.repoTitle?.ifBlank { null } ?: slug.substringAfter('/')
            }
            val author = slug.substringBefore('/').ifBlank { "Upstream" }
            val defaultPackage = if (kind == RadarSourceKind.FDROID) slug else ""
            val packageName = customPackage.trim()
                .ifBlank { existing?.packageName.orEmpty() }
                .ifBlank { defaultPackage }
            val entity = OrbitRepoEntity(
                id = existing?.id ?: radarId,
                name = name,
                author = author,
                repoUrl = cleanUrl,
                sourceKind = kind.label,
                packageName = packageName,
                latestVersion = resolved?.version ?: existing?.latestVersion ?: "Latest",
                sizeLabel = resolved?.sizeLabel ?: existing?.sizeLabel.orEmpty(),
                downloadUrl = resolved?.apkUrl ?: existing?.downloadUrl.orEmpty(),
                iconUrl = resolved?.iconUrl ?: existing?.iconUrl.orEmpty(),
                description = resolved?.description ?: existing?.description.orEmpty(),
                includePreReleases = includePre,
                releaseDate = resolved?.date ?: existing?.releaseDate.orEmpty(),
                notes = resolved?.notes ?: existing?.notes.orEmpty(),
                addedAt = existing?.addedAt ?: System.currentTimeMillis(),
                lastCheckedAt = System.currentTimeMillis(),
            )
            dao.upsertOrbitRepo(entity)
            entity
        }
    }

    suspend fun refreshAll(): Int = withContext(Dispatchers.IO) {
        val current = dao.getOrbitRepos()
        if (current.isEmpty()) return@withContext 0
        var updated = 0
        coroutineScope {
            current.map { entry ->
                async {
                    val kind = RadarSourceKind.entries.firstOrNull { it.label == entry.sourceKind } ?: detectKind(entry.repoUrl)
                    val slug = parseSlug(entry.repoUrl) ?: return@async
                    val probe = probeLatestRelease(kind, slug, entry.includePreReleases) ?: return@async
                    val next = entry.copy(
                        latestVersion = probe.version.ifBlank { entry.latestVersion },
                        sizeLabel = probe.sizeLabel.ifBlank { entry.sizeLabel },
                        downloadUrl = probe.apkUrl.ifBlank { entry.downloadUrl },
                        iconUrl = probe.iconUrl.ifBlank { entry.iconUrl },
                        description = probe.description.ifBlank { entry.description },
                        releaseDate = probe.date.ifBlank { entry.releaseDate },
                        notes = probe.notes.ifBlank { entry.notes },
                        lastCheckedAt = System.currentTimeMillis(),
                    )
                    dao.upsertOrbitRepo(next)
                    updated++
                }
            }.awaitAll()
        }
        updated
    }

    suspend fun removeRepo(id: String) = withContext(Dispatchers.IO) {
        dao.deleteOrbitRepo(id)
    }

    suspend fun fillPackageNameIfBlank(id: String, packageName: String) = withContext(Dispatchers.IO) {
        if (packageName.isBlank()) return@withContext
        val existing = dao.getOrbitRepos().firstOrNull { it.id == id } ?: return@withContext
        if (existing.packageName.isBlank()) {
            dao.upsertOrbitRepo(existing.copy(packageName = packageName))
        }
    }

    suspend fun togglePreRelease(entry: OrbitRepoEntity): OrbitRepoEntity {
        val toggled = !entry.includePreReleases
        return addOrUpdateRepo(entry.repoUrl, entry.name, entry.packageName, toggled).getOrElse {
            val copy = entry.copy(includePreReleases = toggled)
            dao.upsertOrbitRepo(copy)
            copy
        }
    }

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val entries = dao.getOrbitRepos().map {
            RadarBackupEntry(
                name = it.name,
                repoUrl = it.repoUrl,
                packageName = it.packageName,
                includePreReleases = it.includePreReleases,
            )
        }
        json.encodeToString(entries)
    }

    suspend fun importJson(raw: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val list = json.decodeFromString<List<RadarBackupEntry>>(raw)
            var count = 0
            list.forEach { item ->
                if (addOrUpdateRepo(item.repoUrl, item.name, item.packageName, item.includePreReleases).isSuccess) {
                    count++
                }
            }
            count
        }
    }

    private data class ProbeResult(
        val version: String,
        val apkUrl: String,
        val sizeLabel: String,
        val date: String,
        val notes: String,
        val description: String = "",
        val iconUrl: String = "",
        val repoTitle: String = "",
    )

    private suspend fun probeLatestRelease(
        kind: RadarSourceKind,
        slug: String,
        includePre: Boolean,
    ): ProbeResult? = when (kind) {
        RadarSourceKind.GITHUB -> probeGitHub(slug, includePre)
        RadarSourceKind.CODEBERG -> probeCodeberg(slug, includePre)
        RadarSourceKind.GITLAB -> probeGitLab(slug)
        RadarSourceKind.FDROID -> probeFDroid(slug)
        RadarSourceKind.WEB -> null
    }

    private suspend fun probeGitHub(slug: String, includePre: Boolean): ProbeResult? = runCatching {
        val parts = slug.split("/")
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1]
        val resp = HttpClientProvider.client.get("https://api.github.com/repos/$owner/$repo/releases?per_page=10") {
            header("Accept", "application/vnd.github+json")
            header("User-Agent", "HandsetStore/1.0")
        }
        if (!resp.status.isSuccess()) return null
        val arr = json.decodeFromString<JsonArray>(resp.bodyAsText())
        val chosen = arr.firstOrNull { el ->
            val obj = el.jsonObject
            val draft = obj["draft"]?.jsonPrimitive?.booleanOrNull == true
            val pre = obj["prerelease"]?.jsonPrimitive?.booleanOrNull == true
            val hasApk = obj["assets"]?.jsonArray?.any { asset ->
                val n = asset.jsonObject["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)
                n.endsWith(".apk") || n.endsWith(".apks") || n.endsWith(".xapk") || n.endsWith(".apkm")
            } == true
            !draft && (includePre || !pre) && hasApk
        }?.jsonObject ?: return null

        val tag = chosen["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val notes = chosen["body"]?.jsonPrimitive?.contentOrNull.orEmpty().take(1500)
        val date = chosen["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10)
        val assets = chosen["assets"]?.jsonArray.orEmpty().map { it.jsonObject }
        val apkAsset = pickBestAsset(assets)
        val url = apkAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val sizeBytes = apkAsset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L
        val avatar = "https://github.com/$owner.png?size=160"

        ProbeResult(
            version = tag.ifBlank { "Latest" },
            apkUrl = url,
            sizeLabel = formatBytes(sizeBytes),
            date = date,
            notes = notes,
            iconUrl = avatar,
            repoTitle = repo,
        )
    }.getOrNull()

    private suspend fun probeCodeberg(slug: String, includePre: Boolean): ProbeResult? = runCatching {
        val resp = HttpClientProvider.client.get("https://codeberg.org/api/v1/repos/$slug/releases?limit=8") {
            header("User-Agent", "HandsetStore/1.0")
        }
        if (!resp.status.isSuccess()) return null
        val arr = json.decodeFromString<JsonArray>(resp.bodyAsText())
        val chosen = arr.firstOrNull { el ->
            val obj = el.jsonObject
            val pre = obj["prerelease"]?.jsonPrimitive?.booleanOrNull == true
            (includePre || !pre) && obj["assets"]?.jsonArray?.isNotEmpty() == true
        }?.jsonObject ?: return null
        val tag = chosen["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val assets = chosen["assets"]?.jsonArray.orEmpty().map { it.jsonObject }
        val apkAsset = pickBestAsset(assets)
        val url = apkAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull.orEmpty()
        val sizeBytes = apkAsset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L
        ProbeResult(
            version = tag.ifBlank { "Latest" },
            apkUrl = url,
            sizeLabel = formatBytes(sizeBytes),
            date = chosen["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10),
            notes = chosen["body"]?.jsonPrimitive?.contentOrNull.orEmpty().take(1500),
            repoTitle = slug.substringAfter('/'),
        )
    }.getOrNull()

    private suspend fun probeGitLab(slug: String): ProbeResult? = runCatching {
        val encoded = java.net.URLEncoder.encode(slug, "UTF-8")
        val resp = HttpClientProvider.client.get("https://gitlab.com/api/v4/projects/$encoded/releases?per_page=5")
        if (!resp.status.isSuccess()) return null
        val arr = json.decodeFromString<JsonArray>(resp.bodyAsText())
        val chosen = arr.firstOrNull()?.jsonObject ?: return null
        val tag = chosen["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val links = chosen["assets"]?.jsonObject?.get("links")?.jsonArray.orEmpty().map { it.jsonObject }
        val url = links.firstOrNull {
            val n = it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)
            val u = it["direct_asset_url"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)
            n.endsWith(".apk") || u.endsWith(".apk")
        }?.get("direct_asset_url")?.jsonPrimitive?.contentOrNull.orEmpty()
        ProbeResult(
            version = tag.ifBlank { "Latest" },
            apkUrl = url,
            sizeLabel = "",
            date = chosen["released_at"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10),
            notes = chosen["description"]?.jsonPrimitive?.contentOrNull.orEmpty().take(1500),
            repoTitle = slug.substringAfter('/'),
        )
    }.getOrNull()

    private suspend fun probeFDroid(pkg: String): ProbeResult? = runCatching {
        val resp = HttpClientProvider.client.get("https://f-droid.org/api/v1/packages/$pkg")
        if (!resp.status.isSuccess()) return null
        val obj = json.decodeFromString<JsonObject>(resp.bodyAsText())
        val suggested = obj["suggestedVersionCode"]?.jsonPrimitive?.longOrNull ?: 0L
        val pkgs = obj["packages"]?.jsonArray.orEmpty().map { it.jsonObject }
        val pick = pkgs.firstOrNull { it["versionCode"]?.jsonPrimitive?.longOrNull == suggested } ?: pkgs.firstOrNull() ?: return null
        val ver = pick["versionName"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val vc = pick["versionCode"]?.jsonPrimitive?.longOrNull ?: return null
        ProbeResult(
            version = ver.ifBlank { "Latest" },
            apkUrl = "https://f-droid.org/repo/${pkg}_${vc}.apk",
            sizeLabel = "",
            date = "",
            notes = "",
            iconUrl = "https://f-droid.org/repo/$pkg/en-US/icon.png",
            repoTitle = pkg.substringAfterLast('.'),
        )
    }.getOrNull()

    private fun pickBestAsset(assets: List<JsonObject>): JsonObject? {
        val apks = assets.filter {
            val n = it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)
            n.endsWith(".apk") || n.endsWith(".apks") || n.endsWith(".xapk") || n.endsWith(".apkm")
        }
        // F-Droid flavors can ship under a different package name, so use the regular build when both exist.
        val nonFdroid = apks.filter {
            "fdroid" !in it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)
        }
        val pool = nonFdroid.ifEmpty { apks }
        return pool.firstOrNull { "arm64" in (it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)) }
            ?: pool.firstOrNull { "universal" in (it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)) }
            ?: pool.firstOrNull { "armeabi" !in (it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)) }
            ?: pool.firstOrNull()
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    companion object {
        fun normalizeRepoUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            return when {
                trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                trimmed.count { it == '/' } == 1 && '.' !in trimmed -> "https://github.com/$trimmed"
                else -> "https://$trimmed"
            }
        }

        fun detectKind(url: String): RadarSourceKind {
            val lower = url.lowercase(Locale.ROOT)
            return when {
                "github.com" in lower -> RadarSourceKind.GITHUB
                "gitlab.com" in lower -> RadarSourceKind.GITLAB
                "codeberg.org" in lower -> RadarSourceKind.CODEBERG
                "f-droid.org" in lower -> RadarSourceKind.FDROID
                else -> RadarSourceKind.WEB
            }
        }

        fun parseSlug(url: String): String? {
            val clean = url.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
            val lower = clean.lowercase(Locale.ROOT)
            if ("f-droid.org" in lower) {
                return clean.substringAfterLast("/packages/").substringBefore('/').takeIf { it.isNotBlank() }
            }
            val path = clean.substringAfter('/', "")
            val segs = path.split('/').filter { it.isNotBlank() }
            if (segs.size >= 2) return "${segs[0]}/${segs[1]}"
            if (!clean.contains('.') && clean.count { it == '/' } == 1) return clean
            return null
        }
    }
}
