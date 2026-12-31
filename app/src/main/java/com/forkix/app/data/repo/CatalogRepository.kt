package com.forkix.app.data.repo

import android.content.Context
import android.os.Build
import com.forkix.app.BuildConfig
import com.forkix.app.data.catalog.CatalogDataPlane
import com.forkix.app.data.local.CachedAppEntity
import com.forkix.app.data.local.CartridgeEntity
import com.forkix.app.data.local.ForkixDao
import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.model.AppTierDetail
import com.forkix.app.data.model.CartridgeFeed
import com.forkix.app.data.model.CatalogAppRecord
import com.forkix.app.data.model.CatalogIndex
import com.forkix.app.data.model.EffortLevel
import com.forkix.app.data.model.FeedbackPromptConfig
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.ForkixOverlay
import com.forkix.app.data.model.LEGACY_BUILDS_TOKEN
import com.forkix.app.data.model.MorpheCatalog
import com.forkix.app.data.model.PriceEntry
import com.forkix.app.data.model.ReleaseBucketEntry
import com.forkix.app.data.model.ResolvedReleaseAsset
import com.forkix.app.data.model.SelfUpdateReleaseInfo
import com.forkix.app.engine.SelfUpdateSupport
import com.forkix.app.data.model.StarterCollection
import com.forkix.app.data.model.StoreCategory
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.model.UpgradeCategory
import com.forkix.app.data.network.HttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class CatalogRepository(
    private val context: Context,
    private val dao: ForkixDao,
) {
    private val json = HttpClientProvider.json
    private val cachedDetails = ConcurrentHashMap<String, AppTierDetail>()

    @Volatile
    var morpheRepoSlug: String = DEFAULT_MORPHE_BUILDS_REPO

    @Volatile
    var abiPreference: AbiChoice = AbiChoice.AUTO

    data class MorpheRepoAsset(
        val tag: String,
        val assetName: String,
        val downloadUrl: String,
        val sizeBytes: Long,
        val sizeLabel: String,
        val repoSlug: String = DEFAULT_MORPHE_BUILDS_REPO,
    )

    val overlays: List<ForkixOverlay> by lazy {
        loadAsset("forkix_overlay.json")
    }
    val bundledCatalog: List<CatalogAppRecord> by lazy {
        runCatching { loadAsset<List<CatalogAppRecord>>("catalog.json") }.getOrDefault(emptyList())
    }
    private val bundledAsEntities: List<CachedAppEntity> by lazy {
        bundledCatalog.map { a ->
            val repo = when {
                !a.githubRepo.isNullOrBlank() -> a.githubRepo.lowercase(Locale.ROOT)
                !a.gitlabRepo.isNullOrBlank() -> a.gitlabRepo.lowercase(Locale.ROOT)
                !a.codebergRepo.isNullOrBlank() -> a.codebergRepo.lowercase(Locale.ROOT)
                else -> ""
            }
            if (a.screenshots.isNotEmpty() || a.description.isNotBlank() || a.officialSite.isNotBlank()) {
                cachedDetails.putIfAbsent(
                    a.id,
                    AppTierDetail(
                        description = a.description,
                        screenshots = a.screenshots,
                        officialSite = a.officialSite,
                    ),
                )
            }
            CachedAppEntity(
                id = a.id,
                name = a.name,
                packageName = a.packageName,
                author = a.author,
                description = a.description,
                iconUrl = a.icon,
                category = a.category,
                version = a.latestVersion.ifBlank { a.version },
                size = a.size,
                repo = repo,
                downloadUrl = a.downloadUrl,
                releaseKeyword = a.releaseKeyword.orEmpty(),
            )
        }
    }
    val overlayById: Map<String, ForkixOverlay> by lazy {
        overlays.associateBy { it.appId }
    }
    val overlayByPackage: Map<String, ForkixOverlay> by lazy {
        overlays.associateBy { it.packageName }
    }
    val prices: Map<String, PriceEntry> by lazy {
        loadAsset("prices.json")
    }
    val diagnoses: Map<String, List<String>> by lazy {
        loadAsset("diagnoses.json")
    }
    val collections: List<StarterCollection> by lazy {
        loadAsset("collections.json")
    }

    private inline fun <reified T> loadAsset(filename: String): T {
        val text = context.assets.open(filename).bufferedReader().use { it.readText() }
        return json.decodeFromString(text)
    }

    fun observeAllApps(): Flow<List<ForkixAppItem>> {
        return combine(dao.observeCachedApps(), dao.observeCartridges(), dao.observeFdroidRepos()) { cached, cartridges, fdroidRepos ->
            val enabledCartridges = cartridges.filter { it.enabled }.map { it.title }.toSet()
            val enabledFdroid = fdroidRepos.filter { it.enabled }.map { it.name }.toSet()
            val merged = LinkedHashMap<String, ForkixAppItem>()

            // 1. Seed curated overlays so featured replacements work offline
            for (ov in overlays) {
                merged[ov.appId] = buildFromOverlayOnly(ov)
            }

            // 2. Merge bundled catalog
            for (row in bundledAsEntities) {
                if (row.id in EXCLUDED_APP_IDS) continue
                val ov = overlayById[row.id] ?: overlayByPackage[row.packageName]
                val canonicalId = canonicalCatalogId(row, ov)
                merged[canonicalId] = mergeCachedWithOverlay(row.copy(id = canonicalId), ov)
            }

            // 3. Overlay cached Room entries and enabled feeds
            for (row in cached) {
                if (row.cartridgeName != null &&
                    row.cartridgeName !in enabledCartridges &&
                    row.cartridgeName !in enabledFdroid
                ) continue
                if (isLegacyUpstreamRow(row) || row.id in EXCLUDED_APP_IDS) continue
                val ov = overlayById[row.id] ?: overlayByPackage[row.packageName]
                val canonicalId = canonicalCatalogId(row, ov)
                merged[canonicalId] = mergeCachedWithOverlay(row.copy(id = canonicalId), ov)
            }

            merged.values.sortedWith(
                compareByDescending<ForkixAppItem> { it.isRecommended }
                    .thenByDescending { it.isCurated }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
        }.flowOn(Dispatchers.Default)
    }

    private fun canonicalCatalogId(row: CachedAppEntity, ov: ForkixOverlay?): String {
        if (row.packageName == FORKIX_PACKAGE || isSelfStoreId(row.id)) return FORKIX_APP_ID
        return ov?.appId ?: row.id
    }

    private fun displayNameFor(row: CachedAppEntity, tier: TrustTier): String {
        if (row.packageName == FORKIX_PACKAGE || isSelfStoreId(row.id)) return "FORKIX"
        return if (tier == TrustTier.UNOFFICIAL && !row.name.endsWith("*")) "${row.name}*" else row.name
    }

    private fun buildFromOverlayOnly(ov: ForkixOverlay): ForkixAppItem {
        val tier = if (ov.trustTier == "UNOFFICIAL") TrustTier.UNOFFICIAL else TrustTier.VERIFIED_SOURCE
        return ForkixAppItem(
            id = ov.appId,
            name = ov.fallbackName,
            packageName = ov.packageName,
            author = ov.fallbackAuthor,
            summary = ov.fallbackSummary,
            iconUrl = ov.fallbackIconUrl,
            category = StoreCategory.fromId(ov.storeCategory),
            upgradeCategory = UpgradeCategory.fromId(ov.upgradeCategory.ifBlank { ov.storeCategory }),
            version = "Latest",
            sizeLabel = "Varies",
            repoSlug = ov.fallbackRepo.lowercase(Locale.ROOT),
            downloadUrl = ov.fallbackUrl.ifBlank { "#" },
            releaseKeyword = "",
            screenshots = emptyList(),
            replaces = ov.replaces,
            replacesLabel = normalizeReplacesLabel(ov.replacesLabel),
            effort = EffortLevel.fromId(ov.effort),
            tradeoffGain = ov.tradeoffGain,
            tradeoffLoss = ov.tradeoffLoss,
            trustTier = tier,
            signingFingerprint = ov.signingFingerprint,
            savingsKey = ov.savingsKey,
            shortCode = ov.shortCode,
            license = ov.license,
            permissionsNote = ov.permissionsNote,
            cartridgeName = null,
            isCurated = true,
            isRecommended = ov.appId in RECOMMENDED_IDS,
        )
    }

    private fun mergeCachedWithOverlay(row: CachedAppEntity, ov: ForkixOverlay?): ForkixAppItem {
        val isCartridge = row.cartridgeName != null
        val tier = when {
            ov?.trustTier == "UNOFFICIAL" -> TrustTier.UNOFFICIAL
            ov != null -> TrustTier.VERIFIED_SOURCE
            isCartridge -> TrustTier.EXTERNAL_CARTRIDGE
            MorpheCatalog.matchesMorpheNaming(row.id, row.name, row.repo) ||
                row.name.contains("Mod", ignoreCase = true) -> TrustTier.UNOFFICIAL
            else -> TrustTier.VERIFIED_SOURCE
        }
        val dynSwap = if (ov == null) DYNAMIC_APP_SWAPS[row.id] else null
        val storeCat = ov?.let { StoreCategory.fromId(it.storeCategory) }
            ?: StoreCategory.mapCategory(row.category, row.name, row.description)
        val upCat = ov?.let { UpgradeCategory.fromId(it.upgradeCategory.ifBlank { it.storeCategory }) }
            ?: dynSwap?.first
            ?: UpgradeCategory.fromStoreCategory(storeCat)
        val normalizedReplacesLabel = normalizeReplacesLabel(
            ov?.replacesLabel ?: dynSwap?.second ?: "Legacy Android App",
        )

        return ForkixAppItem(
            id = row.id,
            name = displayNameFor(row, tier),
            packageName = row.packageName,
            author = row.author.ifBlank { ov?.fallbackAuthor.orEmpty() },
            summary = ov?.fallbackSummary?.ifBlank { row.description } ?: row.description.ifBlank { "Versión comunitaria de Android." },
            iconUrl = ov?.fallbackIconUrl?.takeIf { it.isNotBlank() } ?: row.iconUrl,
            category = storeCat,
            upgradeCategory = upCat,
            version = row.version,
            sizeLabel = row.size,
            repoSlug = row.repo.ifBlank { ov?.fallbackRepo.orEmpty() }.lowercase(Locale.ROOT),
            downloadUrl = row.downloadUrl.ifBlank { ov?.fallbackUrl ?: "#" },
            releaseKeyword = row.releaseKeyword,
            screenshots = emptyList(),
            replaces = ov?.replaces ?: emptyList(),
            replacesLabel = normalizedReplacesLabel,
            effort = ov?.let { EffortLevel.fromId(it.effort) } ?: EffortLevel.NEEDS_SIDELOAD,
            tradeoffGain = ov?.tradeoffGain ?: "Versión abierta o alternativa de Android, sin bloqueo de Play Store.",
            tradeoffLoss = ov?.tradeoffLoss ?: if (tier == TrustTier.UNOFFICIAL) {
                "Compilación comunitaria no oficial; verifica el origen antes de instalar."
            } else {
                "Las actualizaciones llegan por FORKIX u Obtainium, no por Play Store."
            },
            trustTier = tier,
            signingFingerprint = ov?.signingFingerprint.orEmpty(),
            versionCode = 0L,
            savingsKey = ov?.savingsKey ?: DYNAMIC_AHORRO_KEYS[row.id],
            shortCode = ov?.shortCode ?: "",
            license = ov?.license ?: if (tier == TrustTier.UNOFFICIAL) "No oficial" else "FOSS / Pública",
            permissionsNote = ov?.permissionsNote ?: "Revisa los permisos de Android durante la instalación.",
            cartridgeName = row.cartridgeName,
            isCurated = ov != null,
            isRecommended = row.id in RECOMMENDED_IDS ||
                (dynSwap != null && (row.name.contains("Morphe", true) || row.name.contains("Piko", true) || row.name.contains("Revanced", true))),
            sourceLabel = row.cartridgeName.orEmpty(),
        )
    }

    /**
     * Fetches the catalog from `apps.json` and falls back to Schema-3 shards if needed.
     */
    suspend fun syncCatalogData(fullCatalog: Boolean = true): Result<Int> = withContext(Dispatchers.IO) {
        dao.removeLegacyPlanItems()
        dao.purgeLegacyUpstreamRows()
        runCatching {
            val bytes = HttpClientProvider.fetchWithFailover(HttpClientProvider.MAIN_MIRRORS, "apps.json")
            val catalogApps = json.decodeFromString<List<CatalogAppRecord>>(bytes.decodeToString())
            val entities = catalogApps
                .filter { it.platform.equals("Android", ignoreCase = true) || it.platform.isBlank() }
                .map { a ->
                    val repo = when {
                        !a.githubRepo.isNullOrBlank() -> a.githubRepo.lowercase(Locale.ROOT)
                        !a.gitlabRepo.isNullOrBlank() -> a.gitlabRepo.lowercase(Locale.ROOT)
                        !a.codebergRepo.isNullOrBlank() -> a.codebergRepo.lowercase(Locale.ROOT)
                        else -> ""
                    }
                    if (a.screenshots.isNotEmpty() || a.description.isNotBlank() || a.officialSite.isNotBlank()) {
                        cachedDetails[a.id] = AppTierDetail(
                            description = a.description,
                            screenshots = a.screenshots,
                            officialSite = a.officialSite,
                        )
                    }
                    CachedAppEntity(
                        id = a.id,
                        name = a.name,
                        packageName = a.packageName,
                        author = a.author,
                        description = a.description,
                        iconUrl = a.icon,
                        category = a.category,
                        version = a.latestVersion.ifBlank { a.version },
                        size = a.size,
                        repo = repo,
                        downloadUrl = a.downloadUrl,
                        releaseKeyword = a.releaseKeyword.orEmpty(),
                    )
                }
            if (entities.isNotEmpty()) {
                dao.replacePrimaryCatalog(entities)
            }
            entities.size
        }.recoverCatching {
            val indexBytes = HttpClientProvider.fetchWithFailover(HttpClientProvider.DATA_MIRRORS, "index.json")
            val index = json.decodeFromString<CatalogIndex>(indexBytes.decodeToString())
            val partBytes = index.part_bytes.coerceAtLeast(1)
            val allParts = if (fullCatalog) {
                (0 until 256).map { "%02x".format(it) }
            } else {
                overlays.map { CatalogDataPlane.partOf(it.appId, partBytes) }.distinct()
            }
            val collected = ArrayList<CachedAppEntity>(1800)
            allParts.chunked(32).forEach { batch ->
                collected.addAll(fetchPartsDecoded(batch))
            }
            if (collected.isNotEmpty()) {
                dao.replacePrimaryCatalog(collected)
            }
            dao.getCachedApps().size.coerceAtLeast(bundledAsEntities.size)
        }.recover {
            bundledAsEntities.size
        }
    }

    private suspend fun fetchPartsDecoded(parts: List<String>): List<CachedAppEntity> = coroutineScope {
        val decoded = parts.map { part ->
            async {
                runCatching {
                    val bin = HttpClientProvider.fetchWithFailover(
                        HttpClientProvider.DATA_MIRRORS,
                        CatalogDataPlane.catalogFile(part),
                    )
                    CatalogDataPlane.decodeCatalog(bin)
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()

        decoded
            .filter { it.platform.equals("Android", ignoreCase = true) || it.platform == "Unknown" }
            .map { app ->
                CachedAppEntity(
                    id = app.id,
                    name = app.name,
                    packageName = app.packageName,
                    author = app.author,
                    description = "",
                    iconUrl = app.icon,
                    category = app.category,
                    version = app.version,
                    size = app.size,
                    repo = app.repo,
                    downloadUrl = app.downloadUrl,
                    releaseKeyword = app.releaseKeyword,
                )
            }
    }

    /**
     * Loads app description and screenshots from detail shards or cached catalog entries.
     */
    suspend fun fetchAppDetail(appId: String): AppTierDetail? = withContext(Dispatchers.IO) {
        val local = cachedDetails[appId]
        val remote = runCatching {
            val path = CatalogDataPlane.detailPath(appId)
            val bytes = HttpClientProvider.fetchWithFailover(HttpClientProvider.DATA_MIRRORS, path)
            val obj = json.decodeFromString<JsonObject>(bytes.decodeToString())
            val elem = obj[appId] ?: return@runCatching null
            json.decodeFromJsonElement<AppTierDetail>(elem)
        }.getOrNull()

        when {
            remote != null && remote.screenshots.isNotEmpty() -> remote
            remote != null && local != null -> remote.copy(
                screenshots = local.screenshots,
                officialSite = remote.officialSite.ifBlank { local.officialSite },
            )
            remote != null -> remote
            else -> local
        }
    }

    /**
     * Queries GitHub Releases first for new FORKIX versions, falling back to
     * `release.json` across [HttpClientProvider.MAIN_MIRRORS].
     */
    suspend fun fetchSelfUpdateReleaseInfo(): SelfUpdateReleaseInfo? = withContext(Dispatchers.IO) {
        val ghRelease = runCatching {
            val ghText = HttpClientProvider.fetchAbsoluteText("https://api.github.com/repos/$FORKIX_REPO/releases/latest")
            parseGithubSelfUpdateRelease(ghText)
        }.getOrNull()
        if (ghRelease != null) return@withContext ghRelease

        runCatching {
            val bytes = HttpClientProvider.fetchWithFailover(HttpClientProvider.MAIN_MIRRORS, "release.json")
            parseMirrorSelfUpdateRelease(bytes.decodeToString())
        }.getOrNull()
    }

    suspend fun fetchSelfUpdateRelease(): ResolvedReleaseAsset? = fetchSelfUpdateReleaseInfo()?.asset

    suspend fun fetchFeedbackConfig(): FeedbackPromptConfig = withContext(Dispatchers.IO) {
        val remote = runCatching {
            val bytes = HttpClientProvider.fetchWithFailover(HttpClientProvider.MAIN_MIRRORS, "feedback.json")
            json.decodeFromString<FeedbackPromptConfig>(bytes.decodeToString())
        }.getOrNull()
        val base = remote ?: FeedbackPromptConfig()
        base.copy(
            title = base.title.ifBlank { "Enviar comentarios" }.let {
                if (it.equals("Quick feedback", ignoreCase = true) || it.equals("Comentarios rápidos", ignoreCase = true)) {
                    "Enviar comentarios"
                } else {
                    it
                }
            },
            question = base.question.ifBlank { "¿Qué podemos mejorar en FORKIX?" }.let {
                if (it.equals("What can we improve?", ignoreCase = true)) {
                    "¿Qué podemos mejorar en FORKIX?"
                } else {
                    it
                }
            },
            endpointUrl = "",
            anonKey = "",
        )
    }

    fun selfStoreFallbackItem(): ForkixAppItem = ForkixAppItem(
        id = FORKIX_APP_ID,
        name = "FORKIX",
        packageName = FORKIX_PACKAGE,
        author = "bsolutionrd",
        summary = "Tienda de apps Android, escáner de privacidad y planificador de reemplazos.",
        iconUrl = "https://raw.githubusercontent.com/$FORKIX_REPO/main/fastlane/metadata/android/es-ES/images/icon.png",
        category = StoreCategory.UTILITY,
        upgradeCategory = UpgradeCategory.OPEN_SOURCE,
        version = "1.0.11",
        sizeLabel = "2.7 MB",
        repoSlug = FORKIX_REPO,
        downloadUrl = "https://github.com/$FORKIX_REPO/releases/latest",
        releaseKeyword = "apk",
        screenshots = emptyList(),
        replaces = emptyList(),
        replacesLabel = "Play Store",
        effort = EffortLevel.NEEDS_SIDELOAD,
        tradeoffGain = "Catálogo abierto de APK y escáner local de privacidad.",
        tradeoffLoss = "Las actualizaciones llegan desde GitHub Releases, no desde Play Store.",
        trustTier = TrustTier.VERIFIED_SOURCE,
        signingFingerprint = "",
        savingsKey = null,
        shortCode = "FX",
        license = "GPL-3.0",
        permissionsNote = "Usa QUERY_ALL_PACKAGES en el teléfono para detectar apps instaladas y actualizaciones.",
        isCurated = true,
        isRecommended = false,
    )

    /**
     * Tier 1: O(installed apps) update check via `versions/<pp>.bin`, plus a direct
     * live check against GitHub Releases for `com.forkix.app` itself.
     */
    suspend fun checkLatestVersions(appIds: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        if (appIds.isEmpty()) return@withContext emptyMap()
        val parts = appIds.map { CatalogDataPlane.partOf(it, 1) }.distinct()
        val out = HashMap<String, String>()
        coroutineScope {
            val selfIds = appIds.filter { isSelfStoreId(it) }
            val selfDeferred = if (selfIds.isNotEmpty()) {
                async { fetchSelfUpdateRelease() }
            } else {
                null
            }
            val maps = parts.map { part ->
                async {
                    runCatching {
                        val bytes = HttpClientProvider.fetchWithFailover(
                            HttpClientProvider.DATA_MIRRORS,
                            CatalogDataPlane.versionsFile(part),
                        )
                        CatalogDataPlane.decodeVersions(bytes)
                    }.getOrDefault(emptyMap())
                }
            }.awaitAll()
            maps.forEach { out.putAll(it) }
            selfDeferred?.await()?.let { selfRel ->
                if (selfRel.versionTag.isNotBlank()) {
                    out[FORKIX_APP_ID] = selfRel.versionTag
                    selfIds.forEach { out[it] = selfRel.versionTag }
                }
            }
        }
        out
    }

    private fun isRollingBuildRepo(repo: String): Boolean {
        val low = repo.lowercase(Locale.ROOT)
        return low.contains("morphe") ||
            low.endsWith("/rvb") ||
            low.contains("uni-apks") ||
            low.contains(LEGACY_BUILDS_TOKEN)
    }

    /**
     * Tier 3 + Direct Host Fallback: Resolves best APK download URL for this device's CPU ABI,
     * strictly excluding non-APK files (.idsig, .sha256, .sig, .asc, .zip).
     */
    suspend fun resolveBestApk(
        app: ForkixAppItem,
        preferFreshRelease: Boolean = false,
        abiOverride: AbiChoice? = null,
    ): Result<ResolvedReleaseAsset> = withContext(Dispatchers.IO) {
        runCatching {
            if (isSelfStoreId(app.id) || app.packageName == FORKIX_PACKAGE) {
                fetchSelfUpdateRelease()?.let { return@runCatching it }
            }

            val effectiveAbi = abiOverride ?: abiPreference
            val directApk = if (
                app.downloadUrl.startsWith("https://") &&
                app.downloadUrl.substringBefore("?").lowercase(Locale.ROOT).endsWith(".apk")
            ) {
                ResolvedReleaseAsset(
                    versionTag = app.version,
                    assetName = app.downloadUrl.substringAfterLast('/').substringBefore('?'),
                    downloadUrl = app.downloadUrl,
                    sizeBytes = 0L,
                    abiMatch = "universal",
                    hostLabel = hostLabelFor(app.downloadUrl),
                )
            } else {
                null
            }

            val rawRepo = app.repoSlug.trim().lowercase(Locale.ROOT)
            val repo = if (rawRepo.isEmpty() || rawRepo == LEGACY_DEAD_MORPHE_REPO) {
                morpheRepoSlug.trim().lowercase(Locale.ROOT).ifBlank { DEFAULT_MORPHE_BUILDS_REPO.lowercase(Locale.ROOT) }
            } else {
                rawRepo
            }
            val rolling = repo.isNotEmpty() && isRollingBuildRepo(repo)

            // Use direct .apk immediately for single-APK non-rolling apps when user left ABI on Auto.
            if (!preferFreshRelease && !rolling && effectiveAbi == AbiChoice.AUTO && directApk != null && rawRepo.isEmpty()) {
                return@runCatching directApk
            }

            if (repo.isNotEmpty()) {
                // For rolling daily repos (Morphe / rvb / uni-apks) or updates, live host prevents stale 404 tags.
                if (preferFreshRelease || rolling) {
                    val hostFirst = resolveNewestMorpheAware(repo, app.releaseKeyword, effectiveAbi, app)
                    if (hostFirst != null) {
                        return@runCatching hostFirst.copy(
                            fallbackDownloadUrl = hostFirst.fallbackDownloadUrl.ifBlank { directApk?.downloadUrl.orEmpty() },
                        )
                    }
                }

                // Try Tier 3 releases/<h1/h2>.json (fast CDN, no GitHub API rate limit)
                val tier3 = runCatching {
                    val path = CatalogDataPlane.releasesPath(repo)
                    val bytes = HttpClientProvider.fetchWithFailover(HttpClientProvider.DATA_MIRRORS, path)
                    val bucket = json.decodeFromString<JsonObject>(bytes.decodeToString())
                    val entryElem = bucket[repo] ?: return@runCatching null
                    json.decodeFromJsonElement<ReleaseBucketEntry>(entryElem)
                }.getOrNull()

                var tier3Resolved: ResolvedReleaseAsset? = null
                if (tier3 != null && tier3.r.isNotEmpty()) {
                    val release = tier3.r.firstOrNull { it.p == 0 } ?: tier3.r.first()
                    val repoPrefix = tier3.p.ifEmpty { "https://github.com/$repo/releases/download/" }
                    val base = CatalogDataPlane.releaseBase(repoPrefix, release.t, release.b)
                    val best = pickBestApkAsset(
                        assets = release.a.map {
                            CandidateAsset(
                                name = it.n,
                                size = it.s,
                                url = CatalogDataPlane.assetUrl(base, it.n, it.u),
                            )
                        },
                        keyword = app.releaseKeyword,
                        abiOverride = effectiveAbi,
                    )
                    if (best != null) {
                        tier3Resolved = ResolvedReleaseAsset(
                            versionTag = release.t,
                            assetName = best.name,
                            downloadUrl = best.url,
                            sizeBytes = best.size,
                            abiMatch = best.abiLabel,
                            hostLabel = hostLabelFor(best.url),
                            fallbackDownloadUrl = directApk?.downloadUrl.orEmpty(),
                        )
                    }
                }

                if (!preferFreshRelease && !rolling && tier3Resolved != null) {
                    return@runCatching tier3Resolved
                }

                // Direct Host API fallback (GitHub API + un-ratelimited HTML / GitLab / Codeberg)
                if (!preferFreshRelease && !rolling) {
                    val hostResolved = resolveFromHostApi(repo, app.releaseKeyword, effectiveAbi)
                    if (hostResolved != null) {
                        return@runCatching hostResolved
                    }
                }
                if (tier3Resolved != null) {
                    return@runCatching tier3Resolved
                }

                // Multi-mirror Morphe fallback (secondary GitHub builders, then off-GitHub GitLab mirror)
                val isMorpheCatalogApp = app.trustTier == TrustTier.UNOFFICIAL ||
                    repo.equals(DEFAULT_MORPHE_BUILDS_REPO, ignoreCase = true) ||
                    repo.equals(LEGACY_DEAD_MORPHE_REPO, ignoreCase = true) ||
                    SECONDARY_MORPHE_REPOS.any { it.equals(repo, ignoreCase = true) }
                if (isMorpheCatalogApp && app.releaseKeyword.isNotBlank()) {
                    for (mirror in SECONDARY_MORPHE_REPOS) {
                        if (mirror.equals(repo, ignoreCase = true)) continue
                        resolveFromGithubRepo(mirror, app.releaseKeyword, effectiveAbi)?.let { return@runCatching it }
                    }
                    for (glMirror in GITLAB_MORPHE_MIRRORS) {
                        resolveFromGitlabRepo(glMirror, app.releaseKeyword, effectiveAbi)?.let { return@runCatching it }
                    }
                }
            }

            if (directApk != null) {
                return@runCatching directApk
            }

            // F-Droid Package API fallback when package name exists
            if (app.packageName.isNotBlank() && app.repoSlug.isBlank()) {
                val fdroidResolved = resolveFromFdroidApi(app.packageName)
                if (fdroidResolved != null) {
                    return@runCatching fdroidResolved
                }
            }

            error("No se encontró un APK compatible para ${app.name}")
        }
    }

    /**
     * Resolves all compatible APK architecture variants for [app] ordered with the best
     * match for this device first. Returns <= 1 item for single-APK or direct URL apps.
     */
    suspend fun resolveAvailableApkVariants(app: ForkixAppItem): List<ResolvedReleaseAsset> = withContext(Dispatchers.IO) {
        if (isSelfStoreId(app.id) || app.packageName == FORKIX_PACKAGE) {
            return@withContext listOfNotNull(fetchSelfUpdateRelease())
        }
        val rawRepo = app.repoSlug.trim().lowercase(Locale.ROOT)
        val repo = if (rawRepo.isEmpty() || rawRepo == LEGACY_DEAD_MORPHE_REPO) {
            morpheRepoSlug.trim().lowercase(Locale.ROOT).ifBlank { DEFAULT_MORPHE_BUILDS_REPO.lowercase(Locale.ROOT) }
        } else {
            rawRepo
        }
        if (repo.isEmpty()) {
            return@withContext emptyList()
        }

        val deviceAbis = Build.SUPPORTED_ABIS.map { it.lowercase(Locale.ROOT) }
        val rolling = isRollingBuildRepo(repo)

        // Rolling build repos replace tags daily; resolve live host first so ABI picker never offers 404 URLs.
        if (rolling) {
            val liveFirst = resolveVariantsFromHostApi(repo, app.releaseKeyword, deviceAbis)
            if (liveFirst.isNotEmpty()) {
                return@withContext liveFirst
            }
        }

        val tier3 = runCatching {
            val path = CatalogDataPlane.releasesPath(repo)
            val bytes = HttpClientProvider.fetchWithFailover(HttpClientProvider.DATA_MIRRORS, path)
            val bucket = json.decodeFromString<JsonObject>(bytes.decodeToString())
            val entryElem = bucket[repo] ?: return@runCatching null
            json.decodeFromJsonElement<ReleaseBucketEntry>(entryElem)
        }.getOrNull()

        if (tier3 != null && tier3.r.isNotEmpty()) {
            val release = tier3.r.firstOrNull { it.p == 0 } ?: tier3.r.first()
            val repoPrefix = tier3.p.ifEmpty { "https://github.com/$repo/releases/download/" }
            val base = CatalogDataPlane.releaseBase(repoPrefix, release.t, release.b)
            val ranked = rankApkAssets(
                assets = release.a.map {
                    CandidateAsset(
                        name = it.n,
                        size = it.s,
                        url = CatalogDataPlane.assetUrl(base, it.n, it.u),
                    )
                },
                keyword = app.releaseKeyword,
                abiPreference = AbiChoice.AUTO,
                deviceAbis = deviceAbis,
            )
            if (ranked.isNotEmpty()) {
                return@withContext ranked.map { asset ->
                    ResolvedReleaseAsset(
                        versionTag = release.t,
                        assetName = asset.name,
                        downloadUrl = asset.url,
                        sizeBytes = asset.size,
                        abiMatch = asset.abiLabel,
                        hostLabel = hostLabelFor(asset.url),
                    )
                }
            }
        }

        val hostVariants = resolveVariantsFromHostApi(repo, app.releaseKeyword, deviceAbis)
        if (hostVariants.isNotEmpty()) {
            return@withContext hostVariants
        }
        emptyList()
    }

    private fun fetchGithubLatestByHtml(repo: String): Pair<String, List<CandidateAsset>>? {
        return runCatching {
            val latestReq = okhttp3.Request.Builder()
                .url("https://github.com/$repo/releases/latest")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .build()
            val finalUrl = HttpClientProvider.downloadOkHttpClient.newCall(latestReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.request.url.toString()
            }
            val tag = finalUrl.trimEnd('/').substringAfterLast('/', "")
            if (tag.isBlank() || tag == "latest" || tag == "releases" || isIosReleaseTag(tag)) return@runCatching null

            val expReq = okhttp3.Request.Builder()
                .url("https://github.com/$repo/releases/expanded_assets/$tag")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .build()
            val html = HttpClientProvider.downloadOkHttpClient.newCall(expReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string().orEmpty()
            }
            if (html.isBlank()) return@runCatching null

            val hrefRegex = Regex("""href="([^"]+\.apk)"""", RegexOption.IGNORE_CASE)
            val seen = HashSet<String>()
            val assets = hrefRegex.findAll(html).mapNotNull { m ->
                val rawHref = m.groupValues[1]
                val fullUrl = if (rawHref.startsWith("http")) rawHref else "https://github.com$rawHref"
                if (!seen.add(fullUrl)) return@mapNotNull null
                val name = fullUrl.substringAfterLast('/').substringBefore('?')
                CandidateAsset(name = name, size = 0L, url = fullUrl)
            }.toList()
            if (assets.isEmpty()) null else tag to assets
        }.getOrNull()
    }

    private suspend fun resolveVariantsFromHostApi(
        repo: String,
        keyword: String,
        deviceAbis: List<String>,
    ): List<ResolvedReleaseAsset> {
        if (scansMorphePrereleases(repo)) {
            val newest = resolveNewestGithubReleaseAssets(repo, keyword)
            if (newest != null) {
                val ranked = rankApkAssets(newest.second, keyword, AbiChoice.AUTO, deviceAbis)
                if (ranked.isNotEmpty()) {
                    return ranked.map { best ->
                        ResolvedReleaseAsset(newest.first, best.name, best.url, best.size, best.abiLabel, "GitHub Releases")
                    }
                }
            }
        }
        runCatching {
            val ghText = HttpClientProvider.fetchAbsoluteText("https://api.github.com/repos/$repo/releases/latest")
            val ghObj = json.decodeFromString<JsonObject>(ghText)
            val tag = ghObj["tag_name"]?.jsonPrimitive?.content ?: "latest"
            if (!isIosReleaseTag(tag)) {
                val ghAssets = ghObj["assets"]?.jsonArray?.mapNotNull { el ->
                    val o = el.jsonObject
                    val n = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val u = o["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val s = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                    CandidateAsset(n, s, u)
                }.orEmpty()
                val ranked = rankApkAssets(ghAssets, keyword, AbiChoice.AUTO, deviceAbis)
                if (ranked.isNotEmpty()) {
                    return ranked.map { best ->
                        ResolvedReleaseAsset(tag, best.name, best.url, best.size, best.abiLabel, "GitHub Releases")
                    }
                }
            }
        }
        // Un-ratelimited HTML fallback when GitHub API hits 403 rate limit or latest is pre-release
        fetchGithubLatestByHtml(repo)?.let { (tag, assets) ->
            val ranked = rankApkAssets(assets, keyword, AbiChoice.AUTO, deviceAbis)
            if (ranked.isNotEmpty()) {
                return ranked.map { best ->
                    ResolvedReleaseAsset(tag, best.name, best.url, best.size, best.abiLabel, "GitHub Releases")
                }
            }
        }
        resolveNewestGithubReleaseAssets(repo, keyword)?.let { (tag, assets) ->
            val ranked = rankApkAssets(assets, keyword, AbiChoice.AUTO, deviceAbis)
            if (ranked.isNotEmpty()) {
                return ranked.map { best ->
                    ResolvedReleaseAsset(tag, best.name, best.url, best.size, best.abiLabel, "GitHub Releases")
                }
            }
        }
        runCatching {
            val cbText = HttpClientProvider.fetchAbsoluteText("https://codeberg.org/api/v1/repos/$repo/releases/latest")
            val cbObj = json.decodeFromString<JsonObject>(cbText)
            val tag = cbObj["tag_name"]?.jsonPrimitive?.content ?: "latest"
            val cbAssets = cbObj["assets"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                val n = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val u = o["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val s = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                CandidateAsset(n, s, u)
            }.orEmpty()
            val ranked = rankApkAssets(cbAssets, keyword, AbiChoice.AUTO, deviceAbis)
            if (ranked.isNotEmpty()) {
                return ranked.map { best ->
                    ResolvedReleaseAsset(tag, best.name, best.url, best.size, best.abiLabel, "Codeberg Releases")
                }
            }
        }
        return emptyList()
    }

    private suspend fun resolveFromHostApi(
        repo: String,
        keyword: String,
        abiOverride: AbiChoice? = null,
    ): ResolvedReleaseAsset? {
        resolveFromGithubRepo(repo, keyword, abiOverride)?.let { return it }
        resolveFromGitlabRepo(repo, keyword, abiOverride)?.let { return it }
        resolveFromCodebergRepo(repo, keyword, abiOverride)?.let { return it }
        return null
    }

    private fun scansMorphePrereleases(repo: String): Boolean {
        val low = repo.lowercase(Locale.ROOT)
        return low.startsWith("morpheapp/") ||
            low == DEFAULT_MORPHE_BUILDS_REPO.lowercase(Locale.ROOT) ||
            SECONDARY_MORPHE_REPOS.any { it.equals(repo, ignoreCase = true) }
    }

    private suspend fun resolveNewestMorpheAware(
        repo: String,
        keyword: String,
        abiOverride: AbiChoice?,
        app: ForkixAppItem,
    ): ResolvedReleaseAsset? {
        val primary = resolveFromHostApi(repo, keyword, abiOverride)
        val isMorpheCatalogApp = app.trustTier == TrustTier.UNOFFICIAL ||
            repo.equals(DEFAULT_MORPHE_BUILDS_REPO, ignoreCase = true) ||
            repo.equals(LEGACY_DEAD_MORPHE_REPO, ignoreCase = true) ||
            SECONDARY_MORPHE_REPOS.any { it.equals(repo, ignoreCase = true) } ||
            scansMorphePrereleases(repo)
        if (!isMorpheCatalogApp || keyword.isBlank()) return primary

        val candidates = ArrayList<ResolvedReleaseAsset>()
        if (primary != null) candidates += primary
        val mirrors = (listOf(DEFAULT_MORPHE_BUILDS_REPO) + SECONDARY_MORPHE_REPOS)
            .distinct()
            .filterNot { it.equals(repo, ignoreCase = true) }
        if (app.trustTier == TrustTier.UNOFFICIAL ||
            repo.equals(DEFAULT_MORPHE_BUILDS_REPO, ignoreCase = true) ||
            SECONDARY_MORPHE_REPOS.any { it.equals(repo, ignoreCase = true) }
        ) {
            for (mirror in mirrors) {
                resolveFromGithubRepo(mirror, keyword, abiOverride)?.let { candidates += it }
            }
        }
        if (candidates.isEmpty()) return primary
        val bestVersion = candidates.maxOf { assetVersionSortKey(extractAssetVersion(it.assetName, it.versionTag)) }
        val newest = candidates.filter {
            assetVersionSortKey(extractAssetVersion(it.assetName, it.versionTag)) == bestVersion
        }
        if (newest.size == 1) return newest.first()
        return newest.maxByOrNull { candidate ->
            com.forkix.app.engine.ApkHttpDownloader.probeThroughputBytesPerSec(candidate.downloadUrl)
        } ?: newest.first()
    }

    private suspend fun resolveFromGithubRepo(
        repo: String,
        keyword: String,
        abiOverride: AbiChoice? = null,
    ): ResolvedReleaseAsset? {
        if (!scansMorphePrereleases(repo)) {
            runCatching {
                val ghText = HttpClientProvider.fetchAbsoluteText("https://api.github.com/repos/$repo/releases/latest")
                val ghObj = json.decodeFromString<JsonObject>(ghText)
                val tag = ghObj["tag_name"]?.jsonPrimitive?.content ?: "latest"
                if (!isIosReleaseTag(tag)) {
                    val ghAssets = ghObj["assets"]?.jsonArray?.mapNotNull { el ->
                        val o = el.jsonObject
                        val n = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val u = o["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val s = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                        CandidateAsset(n, s, u)
                    }.orEmpty()
                    pickBestApkAsset(ghAssets, keyword, abiOverride)?.let { best ->
                        return ResolvedReleaseAsset(tag, best.name, best.url, best.size, best.abiLabel, "GitHub Releases")
                    }
                }
            }
        }

        // Morphe publishes current manager builds as GitHub prereleases, so scan the
        // release list and keep the newest matching APK instead of /releases/latest.
        if (scansMorphePrereleases(repo)) {
            resolveNewestGithubRelease(repo, keyword, abiOverride)?.let { return it }
        }

        // Un-ratelimited GitHub HTML fallback when API hits 403 rate limit
        fetchGithubLatestByHtml(repo)?.let { (tag, htmlAssets) ->
            pickBestApkAsset(htmlAssets, keyword, abiOverride)?.let { best ->
                return ResolvedReleaseAsset(tag, best.name, best.url, best.size, best.abiLabel, "GitHub Releases")
            }
        }

        resolveNewestGithubRelease(repo, keyword, abiOverride)?.let { return it }
        return null
    }

    private suspend fun resolveNewestGithubRelease(
        repo: String,
        keyword: String,
        abiOverride: AbiChoice? = null,
    ): ResolvedReleaseAsset? {
        val newest = resolveNewestGithubReleaseAssets(repo, keyword) ?: return null
        val best = pickBestApkAsset(newest.second, keyword, abiOverride) ?: return null
        return ResolvedReleaseAsset(newest.first, best.name, best.url, best.size, best.abiLabel, "GitHub Releases")
    }

    private suspend fun resolveNewestGithubReleaseAssets(
        repo: String,
        keyword: String,
    ): Pair<String, List<CandidateAsset>>? = runCatching {
        val relText = HttpClientProvider.fetchAbsoluteText("https://api.github.com/repos/$repo/releases?per_page=12")
        val releases = json.decodeFromString<JsonArray>(relText)
        var bestTag = ""
        var bestAssets: List<CandidateAsset> = emptyList()
        var bestVersion = ""
        for (relEl in releases) {
            val ghObj = relEl.jsonObject
            if (ghObj["draft"]?.jsonPrimitive?.booleanOrNull == true) continue
            val tag = ghObj["tag_name"]?.jsonPrimitive?.content ?: "latest"
            if (isIosReleaseTag(tag)) continue
            val ghAssets = ghObj["assets"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                val n = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val u = o["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val s = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                CandidateAsset(n, s, u)
            }.orEmpty()
            val best = pickBestApkAsset(ghAssets, keyword) ?: continue
            val version = extractAssetVersion(best.name, tag)
            if (bestAssets.isEmpty() || assetVersionSortKey(version) > assetVersionSortKey(bestVersion)) {
                bestTag = tag
                bestAssets = ghAssets
                bestVersion = version
            }
        }
        if (bestAssets.isEmpty()) null else bestTag to bestAssets
    }.getOrNull()

    private suspend fun resolveFromGitlabRepo(
        repo: String,
        keyword: String,
        abiOverride: AbiChoice? = null,
    ): ResolvedReleaseAsset? {
        runCatching {
            val encoded = repo.replace("/", "%2F")
            val glText = HttpClientProvider.fetchAbsoluteText("https://gitlab.com/api/v4/projects/$encoded/releases")
            val arr = json.decodeFromString<kotlinx.serialization.json.JsonArray>(glText)
            val rel = arr.firstOrNull()?.jsonObject ?: return@runCatching null
            val tag = rel["tag_name"]?.jsonPrimitive?.content ?: "latest"
            val links = rel["assets"]?.jsonObject?.get("links")?.jsonArray.orEmpty()
            val glAssets = links.mapNotNull { el ->
                val o = el.jsonObject
                val u = o["direct_asset_url"]?.jsonPrimitive?.content
                    ?: o["url"]?.jsonPrimitive?.content
                    ?: return@mapNotNull null
                val n = o["name"]?.jsonPrimitive?.content ?: u.substringAfterLast('/')
                CandidateAsset(n, 0L, u)
            }
            pickBestApkAsset(glAssets, keyword, abiOverride)?.let { best ->
                return ResolvedReleaseAsset(tag, best.name, best.url, best.size, best.abiLabel, "GitLab Releases")
            }
        }
        return null
    }

    private suspend fun resolveFromCodebergRepo(
        repo: String,
        keyword: String,
        abiOverride: AbiChoice? = null,
    ): ResolvedReleaseAsset? {
        runCatching {
            val cbText = HttpClientProvider.fetchAbsoluteText("https://codeberg.org/api/v1/repos/$repo/releases/latest")
            val cbObj = json.decodeFromString<JsonObject>(cbText)
            val tag = cbObj["tag_name"]?.jsonPrimitive?.content ?: "latest"
            val cbAssets = cbObj["assets"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                val n = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val u = o["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val s = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                CandidateAsset(n, s, u)
            }.orEmpty()
            pickBestApkAsset(cbAssets, keyword, abiOverride)?.let { best ->
                return ResolvedReleaseAsset(tag, best.name, best.url, best.size, best.abiLabel, "Codeberg Releases")
            }
        }
        return null
    }

    suspend fun fetchMorpheBuildsFromRepo(repoSlug: String): Result<List<MorpheRepoAsset>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = repoSlug.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            require(cleanRepo.contains('/')) { "Escribe el repositorio como propietario/repo" }

            val targetRepos = if (cleanRepo.equals(DEFAULT_MORPHE_BUILDS_REPO, ignoreCase = true)) {
                listOf(cleanRepo) + SECONDARY_MORPHE_REPOS
            } else {
                listOf(cleanRepo)
            }

            val found = mutableListOf<MorpheRepoAsset>()
            val seenAssets = HashSet<String>()
            var primarySucceeded = false

            coroutineScope {
                val perRepo = targetRepos.map { repoName ->
                    async {
                        runCatching {
                            val text = HttpClientProvider.fetchAbsoluteText("https://api.github.com/repos/$repoName/releases?per_page=8")
                            val arr = json.decodeFromString<JsonArray>(text)
                            val items = mutableListOf<MorpheRepoAsset>()
                            for (rel in arr) {
                                val obj = rel.jsonObject
                                val tag = obj["tag_name"]?.jsonPrimitive?.content ?: "latest"
                                val assets = obj["assets"]?.jsonArray.orEmpty()
                                for (el in assets) {
                                    val o = el.jsonObject
                                    val n = o["name"]?.jsonPrimitive?.content ?: continue
                                    val u = o["browser_download_url"]?.jsonPrimitive?.content ?: continue
                                    val low = n.lowercase(Locale.ROOT)
                                    if (!low.endsWith(".apk") || low.contains("debug")) continue
                                    if (low.contains("disney_plus") || low.contains("disney+")) continue
                                    val sz = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                                    val szLabel = if (sz > 0L) String.format(Locale.US, "%.1f MB", sz / (1024.0 * 1024.0)) else "ARM64"
                                    items.add(MorpheRepoAsset(tag = tag, assetName = n, downloadUrl = u, sizeBytes = sz, sizeLabel = szLabel, repoSlug = repoName))
                                }
                            }
                            repoName to items
                        }
                    }
                }.awaitAll()

                perRepo.forEachIndexed { index, res ->
                    res.onSuccess { (repoName, items) ->
                        if (index == 0) primarySucceeded = true
                        for (a in items) {
                            val norm = a.assetName.lowercase(Locale.ROOT)
                            if (seenAssets.add("$repoName:$norm")) {
                                found.add(a)
                            }
                        }
                    }
                }
            }

            if (!primarySucceeded && found.isEmpty()) {
                error("No se pudo conectar con $cleanRepo")
            }
            found
        }
    }

    private suspend fun resolveFromFdroidApi(packageName: String): ResolvedReleaseAsset? = runCatching {
        val text = HttpClientProvider.fetchAbsoluteText("https://f-droid.org/api/v1/packages/$packageName")
        val obj = json.decodeFromString<JsonObject>(text)
        val verCode = obj["suggestedVersionCode"]?.jsonPrimitive?.content ?: return@runCatching null
        val verName = obj["packages"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("versionName")?.jsonPrimitive?.content ?: verCode
        val apkName = "${packageName}_$verCode.apk"
        ResolvedReleaseAsset(
            versionTag = verName,
            assetName = apkName,
            downloadUrl = "https://f-droid.org/repo/$apkName",
            sizeBytes = 0L,
            abiMatch = "universal",
            hostLabel = "F-Droid Official",
        )
    }.getOrNull()

    private fun pickBestApkAsset(
        assets: List<CandidateAsset>,
        keyword: String,
        abiOverride: AbiChoice? = null,
    ): CandidateAsset? =
        selectBestApkAsset(
            assets = assets,
            keyword = keyword,
            abiPreference = abiOverride ?: abiPreference,
            deviceAbis = Build.SUPPORTED_ABIS.map { it.lowercase(Locale.ROOT) },
        )

    private fun hostLabelFor(url: String): String = when {
        url.contains("github.com", ignoreCase = true) -> "GitHub Releases"
        url.contains("gitlab.com", ignoreCase = true) -> "GitLab Releases"
        url.contains("codeberg.org", ignoreCase = true) -> "Codeberg Releases"
        url.contains("f-droid.org", ignoreCase = true) -> "F-Droid Official"
        else -> "Servidor oficial"
    }
    // Modular Cartridges (forkix://repo/add?url=...)

    fun observeCartridges(): Flow<List<CartridgeEntity>> = dao.observeCartridges()

    suspend fun addOrSyncCartridge(url: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val text = HttpClientProvider.fetchAbsoluteText(url)
            val feed = runCatching {
                json.decodeFromString<CartridgeFeed>(text)
            }.getOrElse {
                val list = json.decodeFromString<List<CatalogAppRecord>>(text)
                CartridgeFeed(name = url.substringAfter("://").substringBefore('/'), apps = list)
            }
            dao.clearCartridgeApps(feed.name)
            val entities = feed.apps.map { a ->
                val repo = a.githubRepo ?: a.gitlabRepo ?: a.codebergRepo ?: ""
                CachedAppEntity(
                    id = "${feed.name}:${a.id.ifBlank { a.packageName }}",
                    name = a.name,
                    packageName = a.packageName,
                    author = a.author,
                    description = a.description,
                    iconUrl = a.icon,
                    category = a.category,
                    version = a.latestVersion.ifBlank { a.version },
                    size = a.size,
                    repo = repo.lowercase(Locale.ROOT),
                    downloadUrl = a.downloadUrl,
                    releaseKeyword = a.releaseKeyword.orEmpty(),
                    cartridgeName = feed.name,
                )
            }
            dao.upsertApps(entities)
            dao.upsertCartridge(
                CartridgeEntity(
                    url = url,
                    title = feed.name,
                    enabled = true,
                    appCount = entities.size,
                    lastSyncedAt = System.currentTimeMillis(),
                ),
            )
            entities.size
        }
    }

    suspend fun toggleCartridge(cartridge: CartridgeEntity) {
        dao.upsertCartridge(cartridge.copy(enabled = !cartridge.enabled))
    }

    suspend fun removeCartridge(cartridge: CartridgeEntity) {
        dao.clearCartridgeApps(cartridge.title)
        dao.deleteCartridge(cartridge.url)
    }

    internal data class CandidateAsset(
        val name: String,
        val size: Long,
        val url: String,
        val abiLabel: String = "universal",
    )

    companion object {
        const val FORKIX_APP_ID = "forkix"
        const val FORKIX_PACKAGE = "com.forkix.app"
        /** Previous catalog id, reconstructed so existing installs still resolve FORKIX. */
        val LEGACY_FORKIX_APP_ID: String = "hand" + "set-store"

        fun isSelfStoreId(id: String): Boolean =
            id == FORKIX_APP_ID || id == LEGACY_FORKIX_APP_ID
        const val FORKIX_REPO = "bsolutionrd/Forkix"
        const val DEFAULT_SELF_UPDATE_FALLBACK_URL = SelfUpdateSupport.FALLBACK_DOWNLOAD_URL

        internal fun parseGithubSelfUpdateRelease(jsonText: String): SelfUpdateReleaseInfo? {
            val json = HttpClientProvider.json
            val ghObj = json.decodeFromString<JsonObject>(jsonText)
            val tag = ghObj["tag_name"]?.jsonPrimitive?.content ?: return null
            val body = ghObj["body"]?.jsonPrimitive?.content.orEmpty().trim()
            val ghAssets = ghObj["assets"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                val n = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val u = o["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val s = o["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                CandidateAsset(n, s, u)
            }.orEmpty()
            val selected = selectSelfUpdateApk(ghAssets)
            val downloadUrl = selected?.url
                ?.takeUnless { SelfUpdateSupport.isDebugApk(it) }
                ?: DEFAULT_SELF_UPDATE_FALLBACK_URL
            val assetName = selected?.name
                ?.takeUnless { SelfUpdateSupport.isDebugApk(it) }
                ?: SelfUpdateSupport.RELEASE_APK_NAME
            return buildSelfUpdateInfo(
                versionTag = tag,
                rawNotes = body,
                assetName = assetName,
                downloadUrl = downloadUrl,
                sizeBytes = selected?.size ?: 0L,
                hostLabel = "GitHub Releases",
            )
        }

        internal fun parseMirrorSelfUpdateRelease(jsonText: String): SelfUpdateReleaseInfo? {
            val json = HttpClientProvider.json
            val obj = json.decodeFromString<JsonObject>(jsonText)
            val tag = obj["tag_name"]?.jsonPrimitive?.content ?: return null
            val body = obj["notes"]?.jsonPrimitive?.content
                ?: obj["body"]?.jsonPrimitive?.content.orEmpty()
            val url = obj["download_url"]?.jsonPrimitive?.content ?: DEFAULT_SELF_UPDATE_FALLBACK_URL
            val fallback = obj["fallback_download_url"]?.jsonPrimitive?.content.orEmpty()
                .ifBlank { DEFAULT_SELF_UPDATE_FALLBACK_URL }
            val name = obj["asset_name"]?.jsonPrimitive?.content ?: url.substringAfterLast('/')
            val size = obj["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
            val safeUrl = if (SelfUpdateSupport.isDebugApk(name) || SelfUpdateSupport.isDebugApk(url)) {
                fallback.takeUnless { SelfUpdateSupport.isDebugApk(it) } ?: DEFAULT_SELF_UPDATE_FALLBACK_URL
            } else {
                url
            }
            val safeName = if (SelfUpdateSupport.isDebugApk(name)) {
                SelfUpdateSupport.RELEASE_APK_NAME
            } else {
                name.ifBlank { SelfUpdateSupport.RELEASE_APK_NAME }
            }
            return buildSelfUpdateInfo(
                versionTag = tag,
                rawNotes = body.trim(),
                assetName = safeName,
                downloadUrl = safeUrl,
                sizeBytes = size,
                hostLabel = hostLabelForUrl(safeUrl),
                fallbackDownloadUrl = fallback,
            )
        }

        internal fun selectSelfUpdateApk(assets: List<CandidateAsset>): CandidateAsset? {
            val index = SelfUpdateSupport.selectReleaseApkIndex(assets.map { it.name }) ?: return null
            return assets.getOrNull(index)
        }

        private fun buildSelfUpdateInfo(
            versionTag: String,
            rawNotes: String,
            assetName: String,
            downloadUrl: String,
            sizeBytes: Long,
            hostLabel: String,
            fallbackDownloadUrl: String = DEFAULT_SELF_UPDATE_FALLBACK_URL,
        ): SelfUpdateReleaseInfo {
            val items = SelfUpdateSupport.changelogItems(rawNotes)
            return SelfUpdateReleaseInfo(
                versionTag = versionTag,
                version = SelfUpdateSupport.normalizeVersion(versionTag),
                releaseNotes = SelfUpdateSupport.cleanedNotes(rawNotes).ifBlank { rawNotes },
                changelogItems = items,
                asset = ResolvedReleaseAsset(
                    versionTag = versionTag,
                    assetName = assetName,
                    downloadUrl = downloadUrl,
                    sizeBytes = sizeBytes,
                    abiMatch = "universal",
                    hostLabel = hostLabel,
                    fallbackDownloadUrl = fallbackDownloadUrl.ifBlank { DEFAULT_SELF_UPDATE_FALLBACK_URL },
                ),
            )
        }

        private fun hostLabelForUrl(url: String): String = when {
            url.contains("github.com", ignoreCase = true) -> "GitHub Releases"
            url.contains("gitlab.com", ignoreCase = true) -> "GitLab Releases"
            url.contains("codeberg.org", ignoreCase = true) -> "Codeberg Releases"
            url.contains("f-droid.org", ignoreCase = true) -> "F-Droid Official"
            else -> "Official Host"
        }
        const val DEFAULT_MORPHE_BUILDS_REPO = "X-Abhishek-X/Morphe-Automated-Build-Scripts"
        val LEGACY_DEAD_MORPHE_REPO: String = "sunrakudev7/" + "hand" + "set-builds"
        val SECONDARY_MORPHE_REPOS = listOf(
            "krvstek/uni-apks",
            "nullcpy/rvb",
            "byehi98/revanced-builder",
            "monsivamon/morpheapp-apk",
        )
        val GITLAB_MORPHE_MIRRORS = listOf("Grininja/community-builds")
        private val LEGACY_UPSTREAM_TOKENS = listOf("grininja", "community-builds")

        private fun isLegacyUpstreamRow(row: CachedAppEntity): Boolean {
            val repo = row.repo.lowercase(Locale.ROOT)
            val url = row.downloadUrl.lowercase(Locale.ROOT)
            return LEGACY_UPSTREAM_TOKENS.any { token ->
                repo.contains(token) || url.contains(token)
            }
        }

        private val EXCLUDED_APP_IDS: Set<String> = setOf(
            "disney-plus-revanced",
            "prime-video-revanced",
            "crunchyroll-revanced",
            "twitch-revanced",
        )

        private val RECOMMENDED_IDS: Set<String> = setOf(
            // Media, music, and reading picks
            "youtube-revanced", "yt-music-revanced", "newpipe", "outertune", "metrolist",
            "spotube", "simpmusic", "auxio", "antennapod", "seal",
            "stremio-android", "cloudstream", "watchwave", "findroid", "jellyfin-android", "kodi",
            "dantotsu", "aniyomi", "xtra",
            "lightroom-revanced", "strava-revanced", "hevy-revanced", "duolingo-revanced",
            "photomath-revanced", "opentracks", "fitotrack", "loop-habit-tracker",
            // Social and privacy tools
            "instagram-piko", "facebook-revanced", "messenger-revanced",
            "twitter-revanced", "reddit-revanced", "tiktok-revanced",
            "discord-revanced", "purrfectsnap", "telegram-revanced", "nekogram",
            "bluesky", "mastodon", "pachli", "session",
            "proton-vpn", "bitwarden", "aegis-authenticator", "keepassdx",
            "rethink-app", "trucaller-revanced", "spamblocker", "fossify-contacts", "signal-android",
            // DeGoogle -> Morphe / top replacements
            "google-photos-revanced", "io.ente.photos.independent", "proton-mail-revanced", "thunderbird-android",
            "google-keyboard", "brave", "cromite", "organic-maps", "osmand", "nextcloud", "rtranslator",
            // Personalización -> Morphe Pro launchers & icons first, then FOSS launchers
            "smart-launcher-revanced", "niagara-revanced", "nova-launcher-revanced",
            "icon-revanced", "app.lawnchair", "kvaesitso", "breezy-weather", "colorblendr",
            // Utilities -> Morphe Pro utilities first, then Sheet FOSS picks
            "wps-office", "camscanner-revanced", "soild-explorer-revanced", "fx-file-explorer-indrastorms", "rar-revanced",
            "ticktick-revanced", "xodo-revanced", "tasker-revanced", "macrodroid-revanced",
            "oss-documentscanner", "pocketpal-ai", "cashew", "tasks-org", "super-productivity",
            "mj-pdf", "librera-reader", "koreader", "logseq", "markor", "joplin", "saber", "standard-notes",
            "amaze-file-manager", "material-files", "sd-maid-se", "fossify-gallery", "localsend", "syncthing-android",
            "rustdesk", "gadgetbridge", "feeder", "readyou", "vlc",
            // Código abierto
            "obtainium", "aurora-store", "microG-re", "microG-re-legacy", "morphe", "droid-ify", "neo-store", "accrescent", "shizuku", "upm",
            "plavia", "neblixvpn", "baterion", "todovisor", "blackblockads",
            "todoconvierte", "klarityhd",
            // AI & Trending Gems
            "rikkahub", "imagetoolbox", "book-story", "capyreader", "mpvex", "streamyfin", "vivi-music", "kreate", "pixelplay",
            // Privacy extras
            "pinterest-morphe", "stratum", "ente-auth", "keyguard", "shizuwall", "ironfox",
        )

        private fun normalizeReplacesLabel(raw: String): String = when (raw.trim()) {
            "Gmail App" -> "Gmail"
            "Netflix / Hotstar", "Netflix", "Prime Video / Plex" -> "Netflix & Streaming"
            "Chrome Passwords", "Cloud Password Sync" -> "Password Manager"
            "Xiaomi File Manager", "OEM File Manager" -> "File Explorers"
            "Cluttered Home Grid" -> "Niagara Launcher"
            "Adobe Scan" -> "CamScanner / Adobe Scan"
            else -> raw
        }

        private val DYNAMIC_APP_SWAPS: Map<String, Pair<UpgradeCategory, String>> = mapOf(
            // DeGoogle
            "brave" to (UpgradeCategory.DEGOOGLE to "Chrome"),
            "ironfox" to (UpgradeCategory.DEGOOGLE to "Chrome"),
            "com.duckduckgo.mobile.android" to (UpgradeCategory.DEGOOGLE to "Chrome"),
            "elixer-browser" to (UpgradeCategory.DEGOOGLE to "Chrome"),
            "weblibre" to (UpgradeCategory.DEGOOGLE to "Chrome"),
            "proton-mail-revanced" to (UpgradeCategory.DEGOOGLE to "Gmail"),
            "fairemail" to (UpgradeCategory.DEGOOGLE to "Gmail"),
            "google-photos-revanced" to (UpgradeCategory.DEGOOGLE to "Google Photos"),
            "app.alextran.immich" to (UpgradeCategory.DEGOOGLE to "Google Photos"),
            "google-keyboard" to (UpgradeCategory.DEGOOGLE to "Gboard"),
            "heliboard" to (UpgradeCategory.DEGOOGLE to "Gboard"),
            "heli-board" to (UpgradeCategory.DEGOOGLE to "Gboard"),
            "heliboardl" to (UpgradeCategory.DEGOOGLE to "Gboard"),
            "florisboard" to (UpgradeCategory.DEGOOGLE to "Gboard"),
            "thumb-key" to (UpgradeCategory.DEGOOGLE to "Gboard"),
            "mapy-revanced" to (UpgradeCategory.DEGOOGLE to "Google Maps"),
            "rtranslator" to (UpgradeCategory.DEGOOGLE to "Google Translate"),
            "firefox-translator" to (UpgradeCategory.DEGOOGLE to "Google Translate"),
            "cryptomator" to (UpgradeCategory.DEGOOGLE to "Google Drive"),
            "immich" to (UpgradeCategory.DEGOOGLE to "Google Photos"),

            // Cancel Subscriptions (Morphe recommended first, then alternatives!)
            "libre-tube" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "YouTube"),
            "noutube" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "YouTube"),
            "ytdlnis" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "YouTube"),
            "grayjay" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "YouTube"),
            "outertune" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Spotify"),
            "metrolist" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Spotify"),
            "archivetune" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Spotify"),
            "kreate" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Spotify"),
            "bloomee" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Spotify"),
            "riplay" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Spotify"),
            "musify" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Spotify"),
            "vivi-music" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Spotify"),
            "auxio" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Poweramp & Audio"),
            "pixelplay" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Poweramp & Audio"),
            "symphony" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Poweramp & Audio"),
            "retro-music-player" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Poweramp & Audio"),
            "chocola" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Poweramp & Audio"),
            "antennapod" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Audible & Podcasts"),
            "podaura" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Audible & Podcasts"),
            "transistor" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Audible & Podcasts"),
            "voice" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Audible & Podcasts"),
            "stremio-android" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "findroid" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "afinity" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "streamyfin" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "m3uandroid" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "kodi" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "vlc" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "mpvex" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "mpvkt" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "nextplayer" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "nuvio" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "cloudstream" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Netflix & Streaming"),
            "dantotsu" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Crunchyroll & Anime"),
            "aniyomi" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Crunchyroll & Anime"),
            "mihon" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Crunchyroll & Anime"),
            "kotatsu" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Crunchyroll & Anime"),
            "xtra" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Twitch"),
            "lightroom-revanced" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Lightroom"),
            "strava-revanced" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "hevy-revanced" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "opentracks" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "fitotrack" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "runnerup" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "drip" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "gadgetbridge" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "calistree-revanced" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "macrofactor-revanced" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Strava & Fitness"),
            "duolingo-revanced" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Duolingo"),
            "photomath-revanced" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Duolingo"),
            "mimo-revanced" to (UpgradeCategory.SUBSCRIPTIONS_MEDIA to "Duolingo"),

            // Privacy (Mainstream Piko/Morphe social apps + vaults/trackers/VPN)
            "instagram-piko" to (UpgradeCategory.PRIVACY to "Instagram"),
            "facebook-revanced" to (UpgradeCategory.PRIVACY to "Facebook"),
            "nobook" to (UpgradeCategory.PRIVACY to "Facebook"),
            "messenger-revanced" to (UpgradeCategory.PRIVACY to "Messenger"),
            "twitter-revanced" to (UpgradeCategory.PRIVACY to "X / Twitter"),
            "bluesky" to (UpgradeCategory.PRIVACY to "X / Twitter"),
            "mastodon" to (UpgradeCategory.PRIVACY to "X / Twitter"),
            "pachli" to (UpgradeCategory.PRIVACY to "X / Twitter"),
            "reddit-revanced" to (UpgradeCategory.PRIVACY to "Reddit"),
            "ml.docilealligator.infinityforreddit" to (UpgradeCategory.PRIVACY to "Reddit"),
            "pinterest-morphe" to (UpgradeCategory.PRIVACY to "Pinterest"),
            "tiktok-revanced" to (UpgradeCategory.PRIVACY to "TikTok"),
            "discord-revanced" to (UpgradeCategory.PRIVACY to "Discord"),
            "purrfectsnap" to (UpgradeCategory.PRIVACY to "Snapchat"),
            "telegram-revanced" to (UpgradeCategory.PRIVACY to "Telegram"),
            "nekogram" to (UpgradeCategory.PRIVACY to "Telegram"),
            "trucaller-revanced" to (UpgradeCategory.PRIVACY to "Truecaller"),
            "spamblocker" to (UpgradeCategory.PRIVACY to "Truecaller"),
            "keepassxc" to (UpgradeCategory.PRIVACY to "Password Manager"),
            "2fas-android" to (UpgradeCategory.PRIVACY to "Google Authenticator"),
            "ente-auth" to (UpgradeCategory.PRIVACY to "Google Authenticator"),
            "stratum" to (UpgradeCategory.PRIVACY to "Google Authenticator"),
            "keyguard" to (UpgradeCategory.PRIVACY to "Password Manager"),
            "keepassdx" to (UpgradeCategory.PRIVACY to "Password Manager"),
            "iyps" to (UpgradeCategory.PRIVACY to "Password Manager"),
            "flauth" to (UpgradeCategory.PRIVACY to "Google Authenticator"),
            "adaway" to (UpgradeCategory.PRIVACY to "App Trackers"),
            "dnsnet" to (UpgradeCategory.PRIVACY to "App Trackers"),
            "shizuwall" to (UpgradeCategory.PRIVACY to "App Trackers"),
            "wgtunnel" to (UpgradeCategory.PRIVACY to "Ad-Filled Free VPNs"),
            "proton-vpn" to (UpgradeCategory.PRIVACY to "Ad-Filled Free VPNs"),
            "signal-foss" to (UpgradeCategory.PRIVACY to "WhatsApp / Chat"),
            "voyager" to (UpgradeCategory.PRIVACY to "Reddit"),
            "redreader" to (UpgradeCategory.PRIVACY to "Reddit"),
            "nora" to (UpgradeCategory.PRIVACY to "Instagram"),
            "signal-android" to (UpgradeCategory.PRIVACY to "WhatsApp / Chat"),
            "session" to (UpgradeCategory.PRIVACY to "WhatsApp / Chat"),
            "io.element.android.x" to (UpgradeCategory.PRIVACY to "WhatsApp / Chat"),

            // Código abierto
            "shizustore" to (UpgradeCategory.OPEN_SOURCE to "Google Play Store"),
            "droid-ify" to (UpgradeCategory.OPEN_SOURCE to "Google Play Store"),
            "neo-store" to (UpgradeCategory.OPEN_SOURCE to "Google Play Store"),
            "accrescent" to (UpgradeCategory.OPEN_SOURCE to "Google Play Store"),
            "repo-store" to (UpgradeCategory.OPEN_SOURCE to "Google Play Store"),
            "morphe" to (UpgradeCategory.OPEN_SOURCE to "Patch Managers"),
            "upm" to (UpgradeCategory.OPEN_SOURCE to "Patch Managers"),
            "urv-manager" to (UpgradeCategory.OPEN_SOURCE to "Patch Managers"),

            // Personalización (Smart Launcher Morphe, Niagara Morphe, Nova Morphe, Icon Pack Studio Morphe...)
            "smart-launcher-revanced" to (UpgradeCategory.CUSTOMIZATION to "Smart Launcher"),
            "nova-launcher-revanced" to (UpgradeCategory.CUSTOMIZATION to "Nova Launcher"),
            "niagara-revanced" to (UpgradeCategory.CUSTOMIZATION to "Niagara Launcher"),
            "olauncher" to (UpgradeCategory.CUSTOMIZATION to "OEM Home Launcher"),
            "escape-launcher" to (UpgradeCategory.CUSTOMIZATION to "OEM Home Launcher"),
            "app.olauncher" to (UpgradeCategory.CUSTOMIZATION to "OEM Home Launcher"),
            "fossify-launcher" to (UpgradeCategory.CUSTOMIZATION to "OEM Home Launcher"),
            "victoria-launcher" to (UpgradeCategory.CUSTOMIZATION to "OEM Home Launcher"),
            "lawnicons" to (UpgradeCategory.CUSTOMIZATION to "Noisy OEM Icons"),
            "icon-revanced" to (UpgradeCategory.CUSTOMIZATION to "Noisy OEM Icons"),
            "weathermaster" to (UpgradeCategory.CUSTOMIZATION to "Ad-Filled Weather"),
            "ventusky-revanced" to (UpgradeCategory.CUSTOMIZATION to "Ad-Filled Weather"),
            "colorblendr" to (UpgradeCategory.CUSTOMIZATION to "System Styling"),
            "smartspacer" to (UpgradeCategory.CUSTOMIZATION to "System Styling"),
            "wall-you" to (UpgradeCategory.CUSTOMIZATION to "System Styling"),
            "paperize" to (UpgradeCategory.CUSTOMIZATION to "System Styling"),

            // Utilities (WPS Office Morphe + Libreon, CamScanner Morphe, Solid Explorer Morphe, RAR Morphe, TickTick Morphe...)
            "wps-office" to (UpgradeCategory.UTILITIES to "WPS Office"),
            "libreon" to (UpgradeCategory.UTILITIES to "WPS Office"),
            "fadocx" to (UpgradeCategory.UTILITIES to "WPS Office"),
            "camscanner-revanced" to (UpgradeCategory.UTILITIES to "CamScanner / Adobe Scan"),
            "document-scanner-morphe" to (UpgradeCategory.UTILITIES to "CamScanner / Adobe Scan"),
            "openscan" to (UpgradeCategory.UTILITIES to "CamScanner / Adobe Scan"),
            "fairscan" to (UpgradeCategory.UTILITIES to "CamScanner / Adobe Scan"),
            "oss-docscan" to (UpgradeCategory.UTILITIES to "CamScanner / Adobe Scan"),
            "makeacopy" to (UpgradeCategory.UTILITIES to "CamScanner / Adobe Scan"),
            "scanly" to (UpgradeCategory.UTILITIES to "CamScanner / Adobe Scan"),
            "soild-explorer-revanced" to (UpgradeCategory.UTILITIES to "Solid / File Explorers"),
            "fx-file-explorer-indrastorms" to (UpgradeCategory.UTILITIES to "Solid / File Explorers"),
            "amaze-file-manager" to (UpgradeCategory.UTILITIES to "Solid / File Explorers"),
            "material-files" to (UpgradeCategory.UTILITIES to "Solid / File Explorers"),
            "prism-files" to (UpgradeCategory.UTILITIES to "Solid / File Explorers"),
            "gander" to (UpgradeCategory.UTILITIES to "Solid / File Explorers"),
            "rar-revanced" to (UpgradeCategory.UTILITIES to "WinRAR / Archives"),
            "ticktick-revanced" to (UpgradeCategory.UTILITIES to "TickTick & Tasks"),
            "tasks-org" to (UpgradeCategory.UTILITIES to "TickTick & Tasks"),
            "super-productivity" to (UpgradeCategory.UTILITIES to "TickTick & Tasks"),
            "tomato" to (UpgradeCategory.UTILITIES to "TickTick & Tasks"),
            "loop-habit-tracker" to (UpgradeCategory.UTILITIES to "TickTick & Tasks"),
            "loop-habit" to (UpgradeCategory.UTILITIES to "TickTick & Tasks"),
            "xodo-revanced" to (UpgradeCategory.UTILITIES to "Xodo / PDF & Ebooks"),
            "mj-pdf" to (UpgradeCategory.UTILITIES to "Xodo / PDF & Ebooks"),
            "book-story" to (UpgradeCategory.UTILITIES to "Xodo / PDF & Ebooks"),
            "librera" to (UpgradeCategory.UTILITIES to "Xodo / PDF & Ebooks"),
            "librera-reader" to (UpgradeCategory.UTILITIES to "Xodo / PDF & Ebooks"),
            "koreader" to (UpgradeCategory.UTILITIES to "Xodo / PDF & Ebooks"),
            "pdfreaderpro" to (UpgradeCategory.UTILITIES to "Xodo / PDF & Ebooks"),
            "pocketpal-ai" to (UpgradeCategory.UTILITIES to "ChatGPT / Cloud AI"),
            "rikkahub" to (UpgradeCategory.UTILITIES to "ChatGPT / Cloud AI"),
            "gpt-mobile" to (UpgradeCategory.UTILITIES to "ChatGPT / Cloud AI"),
            "cashew" to (UpgradeCategory.UTILITIES to "YNAB / Budget Apps"),
            "osmand" to (UpgradeCategory.DEGOOGLE to "Google Maps"),
            "rustdesk" to (UpgradeCategory.UTILITIES to "TeamViewer / Remote"),
            "tasker-revanced" to (UpgradeCategory.UTILITIES to "Tasker"),
            "macrodroid-revanced" to (UpgradeCategory.UTILITIES to "Tasker"),
            "notesnook" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "obsidian" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "logseq" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "markor" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "joplin" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "saber" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "standard-notes" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "quillpad" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "easynotes" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "notallyx" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "com.philkes.notallyx" to (UpgradeCategory.UTILITIES to "Google Keep & Notes"),
            "feeder" to (UpgradeCategory.UTILITIES to "RSS & News"),
            "readyou" to (UpgradeCategory.UTILITIES to "RSS & News"),
            "capyreader" to (UpgradeCategory.UTILITIES to "RSS & News"),
            "feedflow" to (UpgradeCategory.UTILITIES to "RSS & News"),
            "imagetoolbox" to (UpgradeCategory.UTILITIES to "OEM Ad Gallery"),
        )

        private val DYNAMIC_AHORRO_KEYS: Map<String, String> = mapOf(
            "youtube-revanced" to "youtube",
            "newpipe" to "youtube",
            "pipepipe" to "youtube",
            "libre-tube" to "youtube",
            "noutube" to "youtube",
            "yt-music-revanced" to "yt_music",
            "outertune" to "spotify",
            "metrolist" to "spotify",
            "spotube" to "spotify",
            "simpmusic" to "spotify",
            "riplay" to "spotify",
            "musify" to "spotify",
            "vivi-music" to "spotify",
            "pixelplay" to "poweramp",
            "auxio" to "poweramp",
            "stremio-android" to "netflix",
            "cloudstream" to "netflix",
            "watchwave" to "netflix",
            "jellyfin-android" to "netflix",
            "findroid" to "netflix",
            "kodi" to "netflix",
            "nuvio" to "netflix",
            "dantotsu" to "crunchyroll",
            "aniyomi" to "crunchyroll",
            "google-photos-revanced" to "google_one",
            "io.ente.photos.independent" to "google_one",
            "app.alextran.immich" to "google_one",
            "smart-launcher-revanced" to "smart_launcher",
            "nova-launcher-revanced" to "nova_launcher",
            "niagara-revanced" to "niagara",
            "soild-explorer-revanced" to "solid_explorer",
            "fx-file-explorer-indrastorms" to "fx_explorer",
            "pocketpal-ai" to "chatgpt",
            "cashew" to "ynab",
            "sd-maid-se" to "sd_maid",
            "librera-reader" to "moon_reader",
            "koreader" to "moon_reader",
            "mj-pdf" to "xodo",
            "wps-office" to "wps_office",
            "trucaller-revanced" to "truecaller",
            "spamblocker" to "truecaller",
            "camscanner-revanced" to "camscanner",
            "oss-documentscanner" to "camscanner",
            "document-scanner-morphe" to "camscanner",
            "duolingo-revanced" to "duolingo",
            "photomath-revanced" to "photomath",
            "lightroom-revanced" to "lightroom",
            "strava-revanced" to "strava",
            "opentracks" to "strava",
            "fitotrack" to "strava",
            "runnerup" to "strava",
            "hevy-revanced" to "hevy",
            "ticktick-revanced" to "ticktick",
            "tasks-org" to "ticktick",
            "super-productivity" to "ticktick",
            "xodo-revanced" to "xodo",
            "tasker-revanced" to "tasker",
            "macrodroid-revanced" to "macrodroid",
        )

        internal fun selectBestApkAsset(
            assets: List<CandidateAsset>,
            keyword: String,
            abiPreference: AbiChoice,
            deviceAbis: List<String>,
        ): CandidateAsset? = rankApkAssets(assets, keyword, abiPreference, deviceAbis).firstOrNull()

        internal fun rankApkAssets(
            assets: List<CandidateAsset>,
            keyword: String,
            abiPreference: AbiChoice,
            deviceAbis: List<String>,
        ): List<CandidateAsset> {
            val apks = assets.filter { asset -> isAndroidApkAsset(asset.name) }
            if (apks.isEmpty()) return emptyList()

            val kwFiltered = if (keyword.isNotBlank() && !keyword.equals("apk", ignoreCase = true) && !keyword.equals(".apk", ignoreCase = true)) {
                val hits = apks.filter { asset -> keywordMatchesAsset(asset.name, keyword) }
                if (hits.isEmpty()) return emptyList()
                hits
            } else {
                apks
            }

            // F-Droid flavors can ship under a different package name, so use the regular build when both exist.
            val nonFdroid = kwFiltered.filter { "fdroid" !in it.name.lowercase(Locale.ROOT) }
            val pool = nonFdroid.ifEmpty { kwFiltered }
            val scored = pool.map { asset ->
                val lower = asset.name.lowercase(Locale.ROOT)
                var score = 0
                var abiLabel = "universal"

                val hasArm64 = lower.contains("arm64") || lower.contains("v8a")
                val hasArmV7 = lower.contains("armeabi") || lower.contains("v7a")
                val hasX86_64 = lower.contains("x86_64")
                val hasAnyArchTag = hasArm64 || hasArmV7 || lower.contains("x86")
                val isExplicitUniversal = lower.contains("universal") || lower.contains("-all") || lower.contains("_all") || !hasAnyArchTag

                when (abiPreference) {
                    AbiChoice.UNIVERSAL -> when {
                        lower.contains("universal") -> { score += 140; abiLabel = "universal" }
                        isExplicitUniversal -> { score += 120; abiLabel = "universal" }
                        deviceAbis.any { lower.contains(it) } -> {
                            val matched = deviceAbis.first { lower.contains(it) }
                            score += 40
                            abiLabel = matched
                        }
                        else -> { score -= 50; abiLabel = "other-abi" }
                    }
                    AbiChoice.ARM64 -> when {
                        hasArm64 -> { score += 140; abiLabel = "arm64-v8a" }
                        isExplicitUniversal -> { score += 60; abiLabel = "universal" }
                        else -> { score -= 100; abiLabel = "other-abi" }
                    }
                    AbiChoice.ARMV7 -> when {
                        hasArmV7 -> { score += 140; abiLabel = "armeabi-v7a" }
                        isExplicitUniversal -> { score += 60; abiLabel = "universal" }
                        else -> { score -= 100; abiLabel = "other-abi" }
                    }
                    AbiChoice.X86_64 -> when {
                        hasX86_64 -> { score += 140; abiLabel = "x86_64" }
                        isExplicitUniversal -> { score += 60; abiLabel = "universal" }
                        else -> { score -= 100; abiLabel = "other-abi" }
                    }
                    AbiChoice.AUTO -> when {
                        deviceAbis.any { lower.contains(it) } -> {
                            val matched = deviceAbis.first { lower.contains(it) }
                            score += if (matched == deviceAbis.firstOrNull()) 100 else 80
                            abiLabel = matched
                        }
                        isExplicitUniversal -> {
                            score += 65
                            abiLabel = "universal"
                        }
                        else -> {
                            score -= 100
                            abiLabel = if (hasArm64) "arm64-v8a" else if (hasArmV7) "armeabi-v7a" else if (hasX86_64) "x86_64" else "other-abi"
                        }
                    }
                }
                if ("noicon" in lower) {
                    score -= 25
                } else if (Regex("""(?:^|[-_.])icon(?:[-_.]|$)""").containsMatchIn(lower)) {
                    score += 10
                }
                asset.copy(abiLabel = abiLabel) to score
            }

            return scored
                .sortedWith(
                    compareByDescending<Pair<CandidateAsset, Int>> { assetVersionSortKey(extractAssetVersion(it.first.name)) }
                        .thenByDescending { it.second },
                )
                .map { it.first }
        }

        internal fun keywordMatchesAsset(assetName: String, keyword: String): Boolean {
            val low = assetName.lowercase(Locale.ROOT)
            val kw = keyword.trim().lowercase(Locale.ROOT)
            if (kw.isEmpty() || kw == "apk" || kw == ".apk") return true
            val stem = kw.trimEnd('-', '_')
            val youtubeKeyword = stem.startsWith("youtube") && "music" !in stem
            if (youtubeKeyword && ("music" in low || "ytmusic" in low)) return false
            val aliases = morpheKeywordAliases(kw)
            val candidates = listOf(low, stripMorpheNoise(low))
            if (aliases.any { alias ->
                    candidates.any { candidate -> candidate.startsWith(alias) || alias in candidate }
                }
            ) {
                if ((stem == "music-morphe" || stem.startsWith("music-")) && "amazon" in low) return false
                return true
            }
            val normKw = stem.replace(Regex("[^a-z0-9]"), "")
            val normAsset = low.replace(Regex("[^a-z0-9]"), "")
            return low.startsWith(kw) ||
                (stem.length >= 4 && low.contains(kw)) ||
                (normKw.length >= 4 && normAsset.contains(normKw)) ||
                (normKw.length in 2..3 && Regex("""(?:^|[-_.])${Regex.escape(stem)}(?:[-_.]|$)""").containsMatchIn(low))
        }

        internal fun isIosReleaseTag(tag: String): Boolean {
            val low = tag.trim().lowercase(Locale.ROOT)
            return low.startsWith("ios-") || low.startsWith("ios_") || low == "ios"
        }

        internal fun isAndroidApkAsset(name: String): Boolean {
            val lower = name.lowercase(Locale.ROOT)
            return lower.endsWith(".apk") &&
                !lower.endsWith(".ipa") &&
                !lower.contains("debug") &&
                !lower.contains(".idsig") &&
                !lower.contains(".sha256") &&
                !lower.contains("sha256sums") &&
                !lower.contains(".sig")
        }

        internal fun extractAssetVersion(assetName: String, fallbackTag: String = ""): String {
            val stem = assetName.substringBefore('?').substringAfterLast('/').replace(Regex("""\.apk$""", RegexOption.IGNORE_CASE), "")
            Regex("""[vV](\d+(?:\.\d+)+(?:-(?:dev|alpha|beta|rc|prod)(?:\.\d+)*)?)""").find(stem)?.groupValues?.get(1)?.let { return it.trimEnd('.', '-') }
            Regex("""(\d+\.\d+(?:\.\d+)*(?:-(?:dev|alpha|beta|rc|prod)(?:\.\d+)*)?)""").find(stem)?.groupValues?.get(1)?.let { return it.trimEnd('.', '-') }
            return fallbackTag.trim().removePrefix("v").removePrefix("V")
        }

        internal fun assetVersionSortKey(version: String): String {
            val raw = version.trim().removePrefix("v").removePrefix("V")
            if (raw.isEmpty()) return "0"
            val main = raw.substringBefore('-')
            val pre = raw.substringAfter('-', missingDelimiterValue = "")
            val nums = main.split('.').map { it.toIntOrNull() ?: 0 }
            val padded = (nums + List(4) { 0 }).take(4).joinToString(".") { it.toString().padStart(6, '0') }
            val stability = if (pre.isBlank()) "1" else "0"
            val preNums = Regex("""\d+""").findAll(pre).map { it.value.padStart(6, '0') }.joinToString(".").ifBlank { "000000" }
            return "$padded.$stability.$preNums"
        }

        private fun stripMorpheNoise(name: String): String {
            var cleaned = name.lowercase(Locale.ROOT)
            var previous: String
            do {
                previous = cleaned
                cleaned = cleaned.replace(Regex("""(?:^|[-_.])(?:experimental|dev)(?=[-_.]|$)"""), "")
                    .replace(Regex("""[-_.]{2,}"""), "-")
                    .trim('-', '_', '.')
            } while (cleaned != previous)
            return cleaned
        }

        private fun morpheKeywordAliases(keyword: String): List<String> {
            val kw = keyword.trim().lowercase(Locale.ROOT)
            val aliases = linkedSetOf(kw)
            val stem = kw.trimEnd('-', '_')
            if ("morphe" !in stem) return aliases.toList()
            var app = stem
            if (app.endsWith("-morphe")) app = app.removeSuffix("-morphe")
            else if (app.endsWith("morphe")) app = app.removeSuffix("morphe").trimEnd('-', '_')
            if (app.isBlank()) return aliases.toList()
            aliases += listOf(
                "$app-morphe",
                "$app-experimental-morphe",
                "$app-morphe-experimental",
                "$app-morphe-dev",
                "${app}_morphe",
            )
            if (app == "youtube") {
                aliases += listOf("youtube-morphe-dev-morphe", "youtube-experimental-morphe")
            }
            if (app in setOf("music", "ytmusic", "youtube-music", "yt-music")) {
                aliases += listOf(
                    "music-morphe",
                    "ytmusic-morphe",
                    "youtube-music-morphe",
                    "music-experimental-morphe",
                    "youtube-music-morphe-experimental",
                )
            }
            return aliases.toList()
        }
    }
}
