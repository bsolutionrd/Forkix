package com.forkix.app.ui

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forkix.app.BuildConfig
import com.forkix.app.MainActivity
import com.forkix.app.data.local.BookmarkEntity
import com.forkix.app.data.local.CartridgeEntity
import com.forkix.app.data.local.ForkixDatabase
import com.forkix.app.data.local.RadarRepoEntity
import com.forkix.app.data.local.PlanItemEntity
import com.forkix.app.data.local.UserPreferences
import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.model.AppColorMode
import com.forkix.app.data.model.AppThemeStyle
import com.forkix.app.data.model.AppTierDetail
import com.forkix.app.data.model.EffortLevel
import com.forkix.app.data.model.FeedbackPromptConfig
import com.forkix.app.data.model.FeedbackPromptState
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.network.CatalogSource
import com.forkix.app.data.model.PriceEntry
import com.forkix.app.data.model.ResolvedReleaseAsset
import com.forkix.app.data.model.SelfUpdatePrompt
import com.forkix.app.data.model.SelfUpdateReleaseInfo
import com.forkix.app.data.model.StarterCollection
import com.forkix.app.data.model.StoreCategory
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.model.UpgradeCategory
import com.forkix.app.data.radar.RadarRepository
import com.forkix.app.data.repo.CatalogRepository
import com.forkix.app.data.repo.QuizInput
import com.forkix.app.data.repo.ReceiptEngine
import com.forkix.app.data.repo.ReceiptResult
import com.forkix.app.engine.ApkDownloadManager
import com.forkix.app.engine.AppInstallManager
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.engine.CatalogInstallState
import com.forkix.app.engine.DeviceScanReport
import com.forkix.app.engine.DeviceScannerEngine
import com.forkix.app.engine.DownloadForegroundService
import com.forkix.app.engine.InstallEvent
import com.forkix.app.engine.InstallEvents
import com.forkix.app.engine.InstalledAppMatch
import com.forkix.app.engine.InstalledCatalogLookup
import com.forkix.app.engine.SelfUpdateSupport
import com.forkix.app.engine.ShizukuInstaller
import com.forkix.app.engine.UpdateCheckWorker
import com.forkix.app.ui.theme.ForkixHaptics
import com.forkix.app.ui.theme.ForkixSoundEvent
import com.forkix.app.ui.theme.ForkixSounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class MainTab { HOME, MORPHE, UPGRADE, PLAN, RADAR, UPDATES, SETTINGS }

object PlanProgressHelper {
    fun resolvePlanApps(
        planItems: List<PlanItemEntity>,
        appsById: Map<String, ForkixAppItem>,
        installedPackageNames: Set<String>,
    ): List<Pair<ForkixAppItem, Boolean>> {
        return planItems.mapNotNull { entity ->
            val app = appsById[entity.appId] ?: return@mapNotNull null
            val isInstalled = app.packageName.isNotBlank() && app.packageName in installedPackageNames
            app to (entity.completed || isInstalled)
        }
    }
}

object UpdatesLayoutHelper {
    fun partitionReadyUpdates(matches: List<InstalledAppMatch>): Pair<InstalledAppMatch?, List<InstalledAppMatch>> {
        val ready = matches.filter { it.hasUpdate && !it.isPendingBuild }
        val selfMatch = ready.firstOrNull { it.app.packageName == CatalogRepository.FORKIX_PACKAGE }
        val others = if (selfMatch == null) ready else ready.filterNot { it.app.packageName == CatalogRepository.FORKIX_PACKAGE }
        return selfMatch to others
    }
}

object FeedbackGateHelper {
    fun shouldShowFeedback(
        config: FeedbackPromptConfig?,
        launchCount: Int,
        handledId: String,
        hasSelfUpdatePrompt: Boolean,
    ): Boolean {
        if (config == null || !config.enabled || hasSelfUpdatePrompt) return false
        if (launchCount < config.minLaunches.coerceAtLeast(1)) return false
        return handledId != config.id
    }
}

@Serializable
data class LocalBackupPayload(
    val bookmarks: List<String> = emptyList(),
    val planAppIds: List<String> = emptyList(),
    val completedAppIds: List<String> = emptyList(),
)

@Immutable
data class ApkCleanupPrompt(
    val appId: String,
    val appName: String,
    val filePath: String,
    val sizeBytes: Long,
)

@Immutable
data class InstallIssuePrompt(
    val app: ForkixAppItem?,
    val appName: String,
    val packageName: String,
    val message: String,
    val isSignatureConflict: Boolean,
    val hasCachedApk: Boolean,
)

@Immutable
data class AbiPickPrompt(
    val app: ForkixAppItem,
    val variants: List<ResolvedReleaseAsset>,
)

@Immutable
data class SharePayload(
    val title: String,
    val deepLink: String,
    val webLink: String,
)

@Immutable
data class PermissionWarningPrompt(
    val app: ForkixAppItem,
    val permissions: List<String>,
)

@Immutable
data class ForkixUiState(
    val activeTab: MainTab = MainTab.HOME,
    val selectedCategory: StoreCategory = StoreCategory.UTILITY,
    val detailApp: ForkixAppItem? = null,
    val detailOrigin: String? = null,
    val detailRemote: AppTierDetail? = null,
    val allApps: List<ForkixAppItem> = emptyList(),
    val radarEntries: List<RadarRepoEntity> = emptyList(),
    val planItems: List<PlanItemEntity> = emptyList(),
    val bookmarks: Set<String> = emptySet(),
    val cartridges: List<CartridgeEntity> = emptyList(),
    val installedMatches: List<InstalledAppMatch> = emptyList(),
    val installedPackageNames: Set<String> = emptySet(),
    val installedVersionsByPackage: Map<String, String> = emptyMap(),
    val otherUserPackageNames: Set<String> = emptySet(),
    val downloadStates: Map<String, AppInstallProgress> = emptyMap(),
    val currency: String = "INR",
    val languageTag: String = "es",
    val showOnboardingSetup: Boolean = false,
    val includeUnofficialInTotal: Boolean = true,
    val unofficialAck: Boolean = false,
    val reducedMotion: Boolean = false,
    val soundEffects: Boolean = true,
    val soundVolume: Float = 0.72f,
    val soundRespectSilent: Boolean = true,
    val soundScrollTicks: Boolean = true,
    val useShizuku: Boolean = false,
    val autoUpdatesEnabled: Boolean = false,
    val autoUpdateMorphe: Boolean = false,
    val autoUpdatesWifiOnly: Boolean = true,
    val catalogAlertsEnabled: Boolean = true,
    val themeStyle: AppThemeStyle = AppThemeStyle.MATERIAL,
    val colorMode: AppColorMode = AppColorMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val abiPreference: AbiChoice = AbiChoice.AUTO,
    val maxConcurrentDownloads: Int = 2,
    val virusTotalApiKey: String = "",
    val vtApp: ForkixAppItem? = null,
    val inspectApp: ForkixAppItem? = null,
    val showSettings: Boolean = false,
    val isRefreshingRadar: Boolean = false,
    val morpheRepoSlug: String = CatalogRepository.DEFAULT_MORPHE_BUILDS_REPO,
    val isSyncingMorphe: Boolean = false,
    val morpheSyncStatus: String = "",
    val morpheLiveAssetCount: Int = 0,
    val showScanSheet: Boolean = false,
    val activeScanSweep: DeviceScanReport? = null,
    val draftScanConfig: ReceiptResult? = null,
    val activeReceipt: ReceiptResult? = null,
    val animateReceipt: Boolean = false,
    val recentlyRemovedPlan: Pair<PlanItemEntity, String>? = null,
    val lastQuiz: QuizInput = QuizInput(),
    val pendingUnofficialApp: ForkixAppItem? = null,
    val pendingApkCleanup: ApkCleanupPrompt? = null,
    val installIssuePrompt: InstallIssuePrompt? = null,
    val pendingAbiPick: AbiPickPrompt? = null,
    val pendingSwitchApp: ForkixAppItem? = null,
    val leftoverApkCount: Int = 0,
    val sharedPlanPreview: List<ForkixAppItem>? = null,
    val selfUpdatePrompt: SelfUpdatePrompt? = null,
    val selfUpdateChecking: Boolean = false,
    val feedbackPrompt: FeedbackPromptState? = null,
    val showOnboardingScanPrompt: Boolean = false,
    val showBeginnerTutorial: Boolean = false,
    val isUpdatingAll: Boolean = false,
    val isSyncing: Boolean = false,
    val syncStatusText: String = "Catálogo local listo",
    val toastMessage: String? = null,
    val toastCopyText: String? = null,
    val autoUpdatesChargingOnly: Boolean = false,
    val catalogOffline: Boolean = false,
    val ratings: Map<String, com.forkix.app.data.reviews.ReviewsClient.RatingSummary> = emptyMap(),
    val privacyGrades: Map<String, String> = emptyMap(),
    val fdroidRepos: List<com.forkix.app.data.local.FdroidRepoEntity> = emptyList(),
    val discoverFeed: com.forkix.app.data.discover.DiscoverFeed = com.forkix.app.data.discover.DiscoverCatalog.FALLBACK,
    val showDiscover: Boolean = false,
    val showWishlist: Boolean = false,
    val showExternalScan: Boolean = false,
    val showWhatsNew: Boolean = false,
    val whatsNewItems: List<String> = emptyList(),
    val sharePayload: SharePayload? = null,
    val versionHistoryApp: ForkixAppItem? = null,
    val versionHistory: List<com.forkix.app.engine.AppVersionEntry> = emptyList(),
    val versionHistoryLoading: Boolean = false,
    val detailReviews: com.forkix.app.data.reviews.ReviewsClient.ReviewsResponse? = null,
    val reviewsAvailable: Boolean = false,
    val pendingPermissionWarning: PermissionWarningPrompt? = null,
    val restoreInstallOffer: List<String> = emptyList(),
    val batchSelectedIds: Set<String> = emptySet(),
    val batchQueueVisible: Boolean = false,
    val externalScanItems: List<Pair<com.forkix.app.engine.InstalledAppPrivacy, ForkixAppItem?>> = emptyList(),
    val externalScanRunning: Boolean = false,
    val updateRules: Map<String, com.forkix.app.engine.UpdateIgnorePolicy.Rule> = emptyMap(),
    val lastCleanupLabel: String = "",
    val privacyExplain: String? = null,
) {
    val appsById: Map<String, ForkixAppItem> by lazy(LazyThreadSafetyMode.NONE) {
        allApps.associateBy { it.id }
    }

    val planApps: List<Pair<ForkixAppItem, Boolean>> by lazy(LazyThreadSafetyMode.NONE) {
        PlanProgressHelper.resolvePlanApps(planItems, appsById, installedPackageNames)
    }

    val planTotalCount: Int get() = planApps.size

    val planCompletedCount: Int get() = planApps.count { it.second }

    val remainingUnswappedCount: Int get() = (planTotalCount - planCompletedCount).coerceAtLeast(0)

    val actionableUpdateCount: Int
        get() = installedMatches.count { it.hasUpdate && !it.isPendingBuild }

    val planProgressFraction: Float
        get() = if (planTotalCount > 0) planCompletedCount.toFloat() / planTotalCount.toFloat() else 0f
}

class ForkixViewModel(application: Application) : AndroidViewModel(application) {
    private val db = ForkixDatabase.get(application)
    private val dao = db.dao()
    val prefs = UserPreferences(application)
    val repo = CatalogRepository(application, dao)
    val radarRepo = RadarRepository(dao)
    val downloader = ApkDownloadManager(application, repo)
    val sounds = ForkixSounds(application)
    val haptics = ForkixHaptics(application, sounds)

    private val navState = MutableStateFlow(NavAndModalState())
    private var undoTimerJob: Job? = null
    private var executePlanJob: Job? = null
    private var updateAllJob: Job? = null
    @Volatile
    private var lastLatestVersions: Map<String, String> = emptyMap()
    @Volatile
    private var lastLatestVersionCodes: Map<String, Long> = emptyMap()
    @Volatile
    private var awaitingSwitchInstall: ForkixAppItem? = null

    private data class NavAndModalState(
        val activeTab: MainTab = MainTab.HOME,
        val selectedCategory: StoreCategory = StoreCategory.UTILITY,
        val detailApp: ForkixAppItem? = null,
        val detailOrigin: String? = null,
        val detailRemote: AppTierDetail? = null,
        val vtApp: ForkixAppItem? = null,
        val inspectApp: ForkixAppItem? = null,
        val showSettings: Boolean = false,
        val isRefreshingRadar: Boolean = false,
        val isSyncingMorphe: Boolean = false,
        val morpheSyncStatus: String = "",
        val morpheLiveAssets: List<CatalogRepository.MorpheRepoAsset> = emptyList(),
        val showScanSheet: Boolean = false,
        val activeScanSweep: DeviceScanReport? = null,
        val draftScanConfig: ReceiptResult? = null,
        val activeReceipt: ReceiptResult? = null,
        val commitReceiptOnClose: Boolean = false,
        val animateReceipt: Boolean = false,
        val recentlyRemovedPlan: Pair<PlanItemEntity, String>? = null,
        val lastQuiz: QuizInput = QuizInput(),
        val pendingUnofficialApp: ForkixAppItem? = null,
        val pendingApkCleanup: ApkCleanupPrompt? = null,
        val installIssuePrompt: InstallIssuePrompt? = null,
        val pendingAbiPick: AbiPickPrompt? = null,
        val pendingSwitchApp: ForkixAppItem? = null,
        val otherUserPackageNames: Set<String> = emptySet(),
        val sharedPlanPreview: List<ForkixAppItem>? = null,
        val selfUpdatePrompt: SelfUpdatePrompt? = null,
        val selfUpdateChecking: Boolean = false,
        val feedbackPrompt: FeedbackPromptState? = null,
        val showOnboardingScanPrompt: Boolean = false,
        val showBeginnerTutorial: Boolean = false,
        val isUpdatingAll: Boolean = false,
        val isSyncing: Boolean = false,
        val syncStatusText: String = "Catálogo local listo",
        val installedMatches: List<InstalledAppMatch> = emptyList(),
        val installedPackageNames: Set<String> = emptySet(),
        val installedVersionsByPackage: Map<String, String> = emptyMap(),
        val toastMessage: String? = null,
        val toastCopyText: String? = null,
        val catalogOffline: Boolean = false,
        val ratings: Map<String, com.forkix.app.data.reviews.ReviewsClient.RatingSummary> = emptyMap(),
        val privacyGrades: Map<String, String> = emptyMap(),
        val discoverFeed: com.forkix.app.data.discover.DiscoverFeed = com.forkix.app.data.discover.DiscoverCatalog.FALLBACK,
        val showDiscover: Boolean = false,
        val showWishlist: Boolean = false,
        val showExternalScan: Boolean = false,
        val showWhatsNew: Boolean = false,
        val whatsNewItems: List<String> = emptyList(),
        val sharePayload: SharePayload? = null,
        val versionHistoryApp: ForkixAppItem? = null,
        val versionHistory: List<com.forkix.app.engine.AppVersionEntry> = emptyList(),
        val versionHistoryLoading: Boolean = false,
        val detailReviews: com.forkix.app.data.reviews.ReviewsClient.ReviewsResponse? = null,
        val reviewsAvailable: Boolean = false,
        val pendingPermissionWarning: PermissionWarningPrompt? = null,
        val restoreInstallOffer: List<String> = emptyList(),
        val batchSelectedIds: Set<String> = emptySet(),
        val batchQueueVisible: Boolean = false,
        val externalScanItems: List<Pair<com.forkix.app.engine.InstalledAppPrivacy, ForkixAppItem?>> = emptyList(),
        val externalScanRunning: Boolean = false,
        val lastCleanupLabel: String = "",
        val privacyExplain: String? = null,
        val pendingInstallAfterPermission: ForkixAppItem? = null,
    )

    private data class PrefSnapshot(
        val currency: String = "INR",
        val languageTag: String = "es",
        val onboardedSetup: Boolean = true,
        val includeUnofficial: Boolean = true,
        val unofficialAck: Boolean = false,
        val reducedMotion: Boolean = false,
        val soundEffects: Boolean = true,
        val soundVolume: Float = 0.72f,
        val soundRespectSilent: Boolean = true,
        val soundScrollTicks: Boolean = true,
        val useShizuku: Boolean = false,
        val autoUpdatesEnabled: Boolean = false,
        val autoUpdateMorphe: Boolean = false,
        val autoUpdatesWifiOnly: Boolean = true,
        val autoUpdatesChargingOnly: Boolean = false,
        val catalogAlertsEnabled: Boolean = true,
        val updateRules: Map<String, com.forkix.app.engine.UpdateIgnorePolicy.Rule> = emptyMap(),
        val fdroidRepos: List<com.forkix.app.data.local.FdroidRepoEntity> = emptyList(),
        val vtApiKey: String = "",
        val morpheRepoSlug: String = CatalogRepository.DEFAULT_MORPHE_BUILDS_REPO,
        val themeStyle: AppThemeStyle = AppThemeStyle.MATERIAL,
        val colorMode: AppColorMode = AppColorMode.SYSTEM,
        val dynamicColor: Boolean = false,
        val abiPreference: AbiChoice = AbiChoice.AUTO,
        val maxConcurrentDownloads: Int = 2,
    )

    private val prefFlow = combine<Any?, PrefSnapshot>(
        prefs.currencyFlow,
        prefs.languageFlow,
        prefs.onboardedSetupFlow,
        prefs.includeUnofficialFlow,
        prefs.unofficialAckFlow,
        prefs.reducedMotionFlow,
        prefs.soundEffectsFlow,
        prefs.soundVolumeFlow,
        prefs.soundRespectSilentFlow,
        prefs.soundScrollTicksFlow,
        prefs.useShizukuFlow,
        prefs.virusTotalApiKeyFlow,
        prefs.morpheRepoSlugFlow,
        prefs.themeStyleFlow,
        prefs.abiPreferenceFlow,
        prefs.colorModeFlow,
        prefs.dynamicColorFlow,
        prefs.autoUpdatesEnabledFlow,
        prefs.autoUpdateMorpheFlow,
        prefs.autoUpdatesWifiOnlyFlow,
        prefs.catalogAlertsEnabledFlow,
        prefs.autoUpdatesChargingOnlyFlow,
        prefs.updateRulesFlow,
        dao.observeFdroidRepos(),
        prefs.maxConcurrentDownloadsFlow,
    ) { arr ->
        PrefSnapshot(
            currency = arr[0] as String,
            languageTag = arr[1] as String,
            onboardedSetup = arr[2] as Boolean,
            includeUnofficial = arr[3] as Boolean,
            unofficialAck = arr[4] as Boolean,
            reducedMotion = arr[5] as Boolean,
            soundEffects = arr[6] as Boolean,
            soundVolume = arr[7] as Float,
            soundRespectSilent = arr[8] as Boolean,
            soundScrollTicks = arr[9] as Boolean,
            useShizuku = arr[10] as Boolean,
            vtApiKey = arr[11] as String,
            morpheRepoSlug = arr[12] as String,
            themeStyle = AppThemeStyle.fromId(arr[13] as String),
            abiPreference = AbiChoice.fromId(arr[14] as String),
            colorMode = AppColorMode.fromId(arr[15] as String),
            dynamicColor = arr[16] as Boolean,
            autoUpdatesEnabled = arr[17] as Boolean,
            autoUpdateMorphe = arr[18] as Boolean,
            autoUpdatesWifiOnly = arr[19] as Boolean,
            catalogAlertsEnabled = arr[20] as Boolean,
            autoUpdatesChargingOnly = arr[21] as Boolean,
            updateRules = @Suppress("UNCHECKED_CAST") (arr[22] as Map<String, com.forkix.app.engine.UpdateIgnorePolicy.Rule>),
            fdroidRepos = @Suppress("UNCHECKED_CAST") (arr[23] as List<com.forkix.app.data.local.FdroidRepoEntity>),
            maxConcurrentDownloads = arr[24] as Int,
        )
    }

    private val repoFlow = combine(
        repo.observeAllApps(),
        radarRepo.observeRadarEntries(),
        dao.observePlan(),
        dao.observeBookmarks(),
        dao.observeCartridges(),
    ) { apps, radar, plan, bms, cartridges ->
        Triple(apps to radar, plan to bms, cartridges)
    }

    val uiState: StateFlow<ForkixUiState> = combine(
        navState,
        repoFlow,
        prefFlow,
        downloader.states,
        downloader.leftoverApkCount,
    ) { nav, repoTuple, pref, dlStates, leftoverApks ->
        val (catalogApps, radarEntries) = repoTuple.first
        val (plan, bms) = repoTuple.second
        val cartridges = repoTuple.third

        sounds.enabled = pref.soundEffects
        sounds.volume = pref.soundVolume
        sounds.respectSilent = pref.soundRespectSilent
        sounds.scrollTicksEnabled = pref.soundScrollTicks
        downloader.useShizuku = pref.useShizuku
        downloader.maxConcurrentDownloads = pref.maxConcurrentDownloads
        repo.morpheRepoSlug = pref.morpheRepoSlug
        repo.abiPreference = pref.abiPreference

        val liveAssets = nav.morpheLiveAssets
        val matchedAssetNames = HashSet<String>()
        val enrichedCatalog = if (liveAssets.isEmpty() && pref.morpheRepoSlug.equals(CatalogRepository.DEFAULT_MORPHE_BUILDS_REPO, true)) {
            catalogApps
        } else {
            val isDefaultMode = pref.morpheRepoSlug.equals(CatalogRepository.DEFAULT_MORPHE_BUILDS_REPO, true)
            catalogApps.map { item ->
                val isMorpheRepoItem = item.repoSlug.equals(CatalogRepository.DEFAULT_MORPHE_BUILDS_REPO, true) ||
                    item.repoSlug.equals(CatalogRepository.LEGACY_DEAD_MORPHE_REPO, true) ||
                    item.repoSlug.equals(pref.morpheRepoSlug, true) ||
                    (isDefaultMode && CatalogRepository.SECONDARY_MORPHE_REPOS.any { item.repoSlug.equals(it, true) })
                if (!isMorpheRepoItem) {
                    item
                } else {
                    val normKw = normalizeMorpheToken(item.releaseKeyword)
                    val normId = normalizeMorpheToken(item.id)
                    val matched = if (normKw.isNotBlank() || normId.isNotBlank()) {
                        liveAssets.firstOrNull { asset ->
                            val normAsset = normalizeMorpheToken(asset.assetName)
                            (normKw.isNotBlank() && normAsset.contains(normKw)) ||
                                (normId.isNotBlank() && normAsset.contains(normId)) ||
                                ((item.id == "youtube-revanced" || item.id == "youtube-morphe") && normAsset.startsWith("youtube") && !normAsset.startsWith("youtubemusic")) ||
                                ((item.id == "yt-music-revanced" || item.id == "music-morphe") && (normAsset.startsWith("youtubemusic") || normAsset.startsWith("musicmorphe") || normAsset.startsWith("musicexperimental"))) ||
                                (item.id == "twitter-revanced" && (normAsset.startsWith("xnew") || normAsset.startsWith("twitter") || normAsset.startsWith("xpiko")))
                        }
                    } else null
                    if (matched != null) {
                        matchedAssetNames.add(matched.assetName)
                        item.copy(
                            repoSlug = matched.repoSlug.ifBlank { pref.morpheRepoSlug },
                            version = CatalogRepository.extractAssetVersion(matched.assetName, matched.tag),
                            sizeLabel = matched.sizeLabel,
                            downloadUrl = matched.downloadUrl,
                        )
                    } else if (item.repoSlug.equals(CatalogRepository.LEGACY_DEAD_MORPHE_REPO, true)) {
                        item.copy(repoSlug = pref.morpheRepoSlug)
                    } else {
                        item
                    }
                }
            }
        }
        val isCustomRepo = !pref.morpheRepoSlug.equals(CatalogRepository.DEFAULT_MORPHE_BUILDS_REPO, true)
        val matchedNormBases = matchedAssetNames
            .map { normalizeMorpheAssetBase(it) }
            .filter { it.isNotBlank() }
            .toSet()
        val extraMorpheApps = if (isCustomRepo) {
            liveAssets
                .filter { asset ->
                    val normAsset = normalizeMorpheToken(asset.assetName)
                    val normBase = normalizeMorpheAssetBase(asset.assetName)
                    asset.assetName !in matchedAssetNames &&
                        !normAsset.contains("disney") &&
                        !normAsset.contains("x86") &&
                        normBase.isNotBlank() &&
                        normBase !in matchedNormBases
                }
                .distinctBy { normalizeMorpheAssetBase(it.assetName) }
                .map { asset -> assetToMorpheAppItem(asset, pref.morpheRepoSlug) }
        } else {
            emptyList()
        }

        val radarMapped = radarEntries.map { radarRepo.toAppItem(it) }
        val combinedApps = enrichedCatalog + extraMorpheApps + radarMapped

        ForkixUiState(
            activeTab = nav.activeTab,
            selectedCategory = nav.selectedCategory,
            detailApp = nav.detailApp,
            detailOrigin = nav.detailOrigin,
            detailRemote = nav.detailRemote,
            allApps = combinedApps,
            radarEntries = radarEntries,
            planItems = plan,
            bookmarks = bms.map { it.appId }.toSet(),
            cartridges = cartridges,
            installedMatches = nav.installedMatches,
            installedPackageNames = nav.installedPackageNames,
            installedVersionsByPackage = nav.installedVersionsByPackage,
            otherUserPackageNames = nav.otherUserPackageNames,
            downloadStates = dlStates,
            currency = pref.currency,
            languageTag = pref.languageTag,
            showOnboardingSetup = !pref.onboardedSetup,
            includeUnofficialInTotal = pref.includeUnofficial,
            unofficialAck = pref.unofficialAck,
            reducedMotion = pref.reducedMotion,
            soundEffects = pref.soundEffects,
            soundVolume = pref.soundVolume,
            soundRespectSilent = pref.soundRespectSilent,
            soundScrollTicks = pref.soundScrollTicks,
            useShizuku = pref.useShizuku,
            autoUpdatesEnabled = pref.autoUpdatesEnabled,
            autoUpdateMorphe = pref.autoUpdateMorphe,
            autoUpdatesWifiOnly = pref.autoUpdatesWifiOnly,
            autoUpdatesChargingOnly = pref.autoUpdatesChargingOnly,
            catalogAlertsEnabled = pref.catalogAlertsEnabled,
            catalogOffline = nav.catalogOffline,
            ratings = nav.ratings,
            privacyGrades = nav.privacyGrades,
            fdroidRepos = pref.fdroidRepos,
            discoverFeed = nav.discoverFeed,
            showDiscover = nav.showDiscover,
            showWishlist = nav.showWishlist,
            showExternalScan = nav.showExternalScan,
            showWhatsNew = nav.showWhatsNew,
            whatsNewItems = nav.whatsNewItems,
            sharePayload = nav.sharePayload,
            versionHistoryApp = nav.versionHistoryApp,
            versionHistory = nav.versionHistory,
            versionHistoryLoading = nav.versionHistoryLoading,
            detailReviews = nav.detailReviews,
            reviewsAvailable = nav.reviewsAvailable,
            pendingPermissionWarning = nav.pendingPermissionWarning,
            restoreInstallOffer = nav.restoreInstallOffer,
            batchSelectedIds = nav.batchSelectedIds,
            batchQueueVisible = nav.batchQueueVisible,
            externalScanItems = nav.externalScanItems,
            externalScanRunning = nav.externalScanRunning,
            updateRules = pref.updateRules,
            lastCleanupLabel = nav.lastCleanupLabel,
            privacyExplain = nav.privacyExplain,
            themeStyle = pref.themeStyle,
            colorMode = pref.colorMode,
            dynamicColor = pref.dynamicColor,
            abiPreference = pref.abiPreference,
            maxConcurrentDownloads = pref.maxConcurrentDownloads,
            virusTotalApiKey = pref.vtApiKey,
            vtApp = nav.vtApp,
            inspectApp = nav.inspectApp,
            showSettings = nav.showSettings,
            isRefreshingRadar = nav.isRefreshingRadar,
            morpheRepoSlug = pref.morpheRepoSlug,
            isSyncingMorphe = nav.isSyncingMorphe,
            morpheSyncStatus = nav.morpheSyncStatus,
            morpheLiveAssetCount = nav.morpheLiveAssets.size,
            showScanSheet = nav.showScanSheet,
            activeScanSweep = nav.activeScanSweep,
            draftScanConfig = nav.draftScanConfig,
            activeReceipt = nav.activeReceipt,
            animateReceipt = nav.animateReceipt,
            recentlyRemovedPlan = nav.recentlyRemovedPlan,
            lastQuiz = nav.lastQuiz,
            pendingUnofficialApp = nav.pendingUnofficialApp,
            pendingApkCleanup = nav.pendingApkCleanup,
            installIssuePrompt = nav.installIssuePrompt,
            pendingAbiPick = nav.pendingAbiPick,
            pendingSwitchApp = nav.pendingSwitchApp,
            leftoverApkCount = leftoverApks,
            sharedPlanPreview = nav.sharedPlanPreview,
            selfUpdatePrompt = nav.selfUpdatePrompt,
            selfUpdateChecking = nav.selfUpdateChecking,
            feedbackPrompt = nav.feedbackPrompt,
            showOnboardingScanPrompt = nav.showOnboardingScanPrompt,
            showBeginnerTutorial = nav.showBeginnerTutorial,
            isUpdatingAll = nav.isUpdatingAll,
            isSyncing = nav.isSyncing,
            syncStatusText = nav.syncStatusText,
            toastMessage = nav.toastMessage,
            toastCopyText = nav.toastCopyText,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ForkixUiState())

    val prices: Map<String, PriceEntry> get() = repo.prices
    val collections: List<StarterCollection> get() = repo.collections

    init {
        refreshLocalDeviceState()
        syncCatalog()
        checkLaunchPrompts()
        prepareWhatsNewIfNeeded()
        viewModelScope.launch {
            downloader.states.collect { states ->
                val needsLiveReconcile = states.values.any { progress ->
                    val reason = (progress as? AppInstallProgress.Failed)?.reason.orEmpty()
                    CatalogInstallState.isOtherSourceFailure(reason) ||
                        CatalogInstallState.isOtherUserFailure(reason)
                }
                if (needsLiveReconcile) {
                    refreshLocalDeviceState()
                }
            }
        }
        viewModelScope.launch {
            InstallEvents.events.collect { ev ->
                when (ev) {
                    is InstallEvent.Success -> {
                        sounds.play(ForkixSoundEvent.APP_INSTALL)
                        val pkg = ev.packageName
                        val evAppId = ev.appId
                        val matchingPlanIds = uiState.value.planApps
                            .filter { (app, done) ->
                                !done && (
                                    (evAppId.isNotBlank() && app.id == evAppId) ||
                                        (pkg.isNotBlank() && app.packageName == pkg)
                                    )
                            }
                            .map { it.first.id }
                        matchingPlanIds.forEach { dao.setPlanCompleted(it, true) }
                        val targetVersion = uiState.value.installedMatches
                            .firstOrNull {
                                (evAppId.isNotBlank() && it.app.id == evAppId) ||
                                    (pkg.isNotBlank() && it.app.packageName == pkg)
                            }
                            ?.latestVersion
                            ?.takeIf { !DeviceScannerEngine.isPendingBuildVersion(it) }
                            ?: uiState.value.allApps
                                .firstOrNull {
                                    (evAppId.isNotBlank() && it.id == evAppId) ||
                                        (pkg.isNotBlank() && it.packageName == pkg)
                                }
                                ?.let { lastLatestVersions[it.id] ?: it.version }
                                ?.takeIf { !DeviceScannerEngine.isPendingBuildVersion(it) }
                        if (!targetVersion.isNullOrBlank() && pkg.isNotBlank()) {
                            prefs.markUpdateSatisfied(pkg, targetVersion)
                        }
                        val completed = downloader.takeCompletedApk(pkg)
                        val cleanupItem = completed?.let { it.appId to (it.appName to it.file) }
                            ?: evAppId.takeIf { it.isNotBlank() }?.let { id ->
                                downloader.findCachedApk(id)?.let { file ->
                                    val name = uiState.value.appsById[id]?.name?.removeSuffix("*") ?: id
                                    id to (name to file)
                                }
                            }
                        if (pkg.isNotBlank()) {
                            val targetId = cleanupItem?.first ?: evAppId
                            if (targetId.isNotBlank()) {
                                radarRepo.fillPackageNameIfBlank(targetId, pkg)
                            }
                        }
                        refreshLocalDeviceState()
                    }
                    is InstallEvent.PendingUserAction -> {
                        if (ev.backgroundNotificationPosted || ev.awaitingTap || ev.autoUpdate) {
                            showToast("Toca para instalar")
                        }
                    }
                    is InstallEvent.Failure -> {
                        sounds.play(ForkixSoundEvent.INSTALL_BLOCKED)
                        val pkg = ev.packageName
                        val evAppId = ev.appId
                        val app = uiState.value.allApps.firstOrNull {
                            (evAppId.isNotBlank() && it.id == evAppId) ||
                                (pkg.isNotBlank() && it.packageName == pkg)
                        }
                        val cached = if (app != null) {
                            downloader.findCachedApk(app.id) != null
                        } else if (evAppId.isNotBlank()) {
                            downloader.findCachedApk(evAppId) != null
                        } else {
                            false
                        }
                        val livePkg = app?.let {
                            DeviceScannerEngine.liveInstalledPackage(getApplication(), it)
                        }
                        val otherUser = app != null && livePkg.isNullOrBlank() &&
                            InstalledCatalogLookup.candidatePackages(app).any {
                                com.forkix.app.engine.PackagePresence.presentForOtherUser(getApplication(), it)
                            }
                        val message = if (otherUser || CatalogInstallState.isOtherUserFailure(ev.message)) {
                            com.forkix.app.engine.InstallFailureMessages.OTHER_USER
                        } else {
                            ev.message.ifBlank { com.forkix.app.engine.InstallFailureMessages.GENERIC }
                        }
                        val technical = ev.technicalDetail.ifBlank {
                            "código ${ev.statusCode}"
                        }
                        showToast(message, copyText = technical)
                        navState.update {
                            it.copy(
                                installIssuePrompt = InstallIssuePrompt(
                                    app = app,
                                    appName = when {
                                        pkg == CatalogRepository.FORKIX_PACKAGE ||
                                            app?.packageName == CatalogRepository.FORKIX_PACKAGE ||
                                            CatalogRepository.isSelfStoreId(evAppId) ||
                                            (app != null && CatalogRepository.isSelfStoreId(app.id)) -> "FORKIX"
                                        else -> app?.name?.removeSuffix("*") ?: pkg.ifBlank { evAppId.ifBlank { "App" } }
                                    },
                                    packageName = pkg.ifBlank { app?.packageName.orEmpty() },
                                    message = if (technical.isNotBlank()) "$message\n$technical" else message,
                                    isSignatureConflict = ev.isSignatureConflict && livePkg != null && !otherUser &&
                                        !com.forkix.app.engine.InstallFailureMessages.isPackageMismatch(ev.message),
                                    hasCachedApk = cached,
                                ),
                            )
                        }
                        refreshLocalDeviceState()
                    }
                }
            }
        }
    }

    fun confirmDeleteDownloadedApk() {
        val prompt = navState.value.pendingApkCleanup ?: return
        navState.update { it.copy(pendingApkCleanup = null) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { java.io.File(prompt.filePath).delete() }
            downloader.refreshLeftoverApkCount()
            val mb = String.format(java.util.Locale.US, "%.1f", prompt.sizeBytes / (1024f * 1024f))
            showToast("Se eliminó el APK de ${prompt.appName} ($mb MB liberados)")
        }
    }

    fun cleanDownloadedApks() {
        viewModelScope.launch(Dispatchers.IO) {
            val (deleted, bytes) = downloader.deleteAllLeftoverApks()
            if (deleted > 0) {
                sounds.play(ForkixSoundEvent.APK_DELETE)
                val mb = String.format(java.util.Locale.US, "%.1f", bytes / (1024f * 1024f))
                showToast("Se eliminaron $deleted APK ($mb MB liberados)")
            } else {
                sounds.tap()
                showToast("No quedan APK descargados")
            }
        }
    }

    fun dismissDeleteDownloadedApk() {
        navState.update { it.copy(pendingApkCleanup = null) }
    }

    fun refreshLocalDeviceState() {
        viewModelScope.launch(Dispatchers.IO) {
            val installedMap = DeviceScannerEngine.getInstalledPackagesMap(getApplication())
            val installedKeys = installedMap.keys
            val baseApps = uiState.value.allApps
            val apps = if (baseApps.any { it.packageName == CatalogRepository.FORKIX_PACKAGE }) {
                baseApps
            } else {
                baseApps + repo.selfStoreFallbackItem()
            }
            val satisfied = prefs.getSatisfiedUpdates()
            val matches = com.forkix.app.engine.UpdateIgnorePolicy.filterMatches(
                DeviceScannerEngine.matchInstalledCatalogApps(
                    context = getApplication(),
                    catalogApps = apps,
                    latestVersions = lastLatestVersions,
                    satisfiedUpdates = satisfied,
                    latestVersionCodes = lastLatestVersionCodes,
                ),
                prefs.getUpdateRules(),
            )
            val otherUserPackages = apps.flatMap { InstalledCatalogLookup.candidatePackages(it) }
                .distinct()
                .filter { pkg ->
                    pkg !in installedKeys &&
                        com.forkix.app.engine.PackagePresence.presentForOtherUser(getApplication(), pkg)
                }
                .toSet()
            downloader.clearStaleInstallFailures(apps, matches, otherUserPackages)
            val pendingSwitch = awaitingSwitchInstall
            val switchStillInstalled = pendingSwitch != null &&
                InstalledCatalogLookup.candidatePackages(pendingSwitch).any { it in installedKeys }
            if (pendingSwitch != null && !switchStillInstalled) {
                awaitingSwitchInstall = null
                requestInstall(pendingSwitch, skipPermissionCheck = true)
            }
            val appsById = apps.associateBy { it.id }
            uiState.value.planItems.forEach { entity ->
                val pkg = appsById[entity.appId]?.packageName
                if (!entity.completed && !pkg.isNullOrBlank() && pkg in installedKeys) {
                    dao.setPlanCompleted(entity.appId, true)
                }
            }
            navState.update {
                it.copy(
                    installedPackageNames = installedKeys,
                    installedVersionsByPackage = installedMap,
                    installedMatches = matches,
                    otherUserPackageNames = otherUserPackages,
                )
            }
        }
    }

    fun onPackageInventoryChanged() {
        refreshLocalDeviceState()
    }

    fun syncCatalog() {
        sounds.play(ForkixSoundEvent.PULL_REFRESH)
        viewModelScope.launch {
            navState.update { it.copy(isSyncing = true, syncStatusText = "Sincronizando ${CatalogSource.label}…") }
            val res = repo.syncCatalogData(fullCatalog = true)
            res.onSuccess { count ->
                navState.update { it.copy(isSyncing = false, catalogOffline = false, syncStatusText = "$count apps sincronizadas · ${CatalogSource.label}") }
                prefs.setLastCatalogSyncOk(true)
                rememberCatalogSeenForAlerts()
                refreshLocalDeviceState()
                checkUpdates()
                refreshRatingsAndDiscover()
            }.onFailure {
                navState.update { it.copy(isSyncing = false, catalogOffline = true, syncStatusText = "Sin conexión · catálogo en caché") }
                prefs.setLastCatalogSyncOk(false)
                rememberCatalogSeenForAlerts()
                checkUpdates()
            }
        }
    }

    fun checkUpdates() {
        viewModelScope.launch(Dispatchers.IO) {
            val baseApps = uiState.value.allApps
            val apps = if (baseApps.any { it.packageName == CatalogRepository.FORKIX_PACKAGE }) {
                baseApps
            } else {
                baseApps + repo.selfStoreFallbackItem()
            }
            val installedMap = DeviceScannerEngine.getInstalledPackagesMap(getApplication())
            val installedAppIds = apps.filter { app ->
                com.forkix.app.engine.InstalledCatalogLookup.candidatePackages(app).any { it in installedMap }
            }.map { it.id }
            val versions = repo.checkLatestVersions(installedAppIds)
            if (versions.isNotEmpty()) {
                lastLatestVersions = versions
            }
            val satisfied = prefs.getSatisfiedUpdates()
            val matches = com.forkix.app.engine.UpdateIgnorePolicy.filterMatches(
                DeviceScannerEngine.matchInstalledCatalogApps(
                    context = getApplication(),
                    catalogApps = apps,
                    latestVersions = versions.ifEmpty { lastLatestVersions },
                    satisfiedUpdates = satisfied,
                    latestVersionCodes = lastLatestVersionCodes,
                ),
                prefs.getUpdateRules(),
            )
            val otherUserPackages = apps.flatMap { InstalledCatalogLookup.candidatePackages(it) }
                .distinct()
                .filter { pkg ->
                    pkg !in installedMap.keys &&
                        com.forkix.app.engine.PackagePresence.presentForOtherUser(getApplication(), pkg)
                }
                .toSet()
            downloader.clearStaleInstallFailures(apps, matches, otherUserPackages)
            navState.update {
                it.copy(
                    installedMatches = matches,
                    installedPackageNames = installedMap.keys,
                    installedVersionsByPackage = installedMap,
                    otherUserPackageNames = otherUserPackages,
                )
            }
        }
    }

    fun selectTab(tab: MainTab) {
        sounds.play(ForkixSoundEvent.DOCK_SWITCH)
        haptics.tick(uiState.value.reducedMotion)
        navState.update { it.copy(activeTab = tab, detailApp = null) }
        if (tab == MainTab.UPDATES) {
            checkUpdates()
        } else if (tab == MainTab.RADAR && uiState.value.radarEntries.isNotEmpty()) {
            refreshRadar()
        } else if (tab == MainTab.MORPHE && navState.value.morpheLiveAssets.isEmpty() && !navState.value.isSyncingMorphe) {
            syncMorpheRepo(silent = true)
        }
    }

    fun selectCategory(category: StoreCategory) {
        haptics.tick(uiState.value.reducedMotion)
        navState.update { it.copy(selectedCategory = category) }
    }

    fun openDetail(app: ForkixAppItem, origin: String = "dir") {
        sounds.tap()
        navState.update { it.copy(detailApp = app, detailOrigin = origin, detailRemote = null, detailReviews = null, reviewsAvailable = false) }
        viewModelScope.launch {
            val detail = repo.fetchAppDetail(app.id)
            if (detail != null) {
                navState.update {
                    if (it.detailApp?.id == app.id) it.copy(detailRemote = detail) else it
                }
            }
            val reviews = com.forkix.app.data.reviews.ReviewsClient.fetchReviews(app.id)
            navState.update {
                if (it.detailApp?.id == app.id) {
                    it.copy(detailReviews = reviews, reviewsAvailable = reviews != null)
                } else it
            }
            refreshPrivacyGrade(app)
        }
    }

    fun closeDetail() {
        sounds.tap()
        navState.update { it.copy(detailApp = null, detailOrigin = null, detailRemote = null) }
    }

    fun toggleSoundEffects() {
        val next = !uiState.value.soundEffects
        sounds.enabled = next
        if (next) sounds.toggle()
        viewModelScope.launch {
            prefs.setSoundEffects(next)
        }
    }

    fun toggleDraftPreviewCurrency() {
        val draft = navState.value.draftScanConfig ?: return
        haptics.tick(uiState.value.reducedMotion)
        val userCurrency = uiState.value.currency
        val target = if (draft.currency == userCurrency && userCurrency != "USD") "USD" else userCurrency
        if (target == draft.currency) return
        val updatedDraft = ReceiptEngine.updateReceiptSettings(
            draft,
            repo.prices,
            target,
            uiState.value.includeUnofficialInTotal,
        )
        navState.update { st -> st.copy(draftScanConfig = updatedDraft) }
    }

    fun setCurrency(code: String) {
        haptics.tick(uiState.value.reducedMotion)
        viewModelScope.launch {
            val normalized = com.forkix.app.data.model.CurrencyCatalog.find(code).code
            prefs.setCurrency(normalized)
            navState.value.draftScanConfig?.let { draft ->
                val updatedDraft = ReceiptEngine.updateReceiptSettings(
                    draft,
                    repo.prices,
                    normalized,
                    uiState.value.includeUnofficialInTotal,
                )
                navState.update { st -> st.copy(draftScanConfig = updatedDraft) }
            }
            navState.value.activeReceipt?.let { current ->
                val updated = ReceiptEngine.updateReceiptSettings(
                    current,
                    repo.prices,
                    normalized,
                    uiState.value.includeUnofficialInTotal,
                )
                navState.update { st -> st.copy(activeReceipt = updated, animateReceipt = false) }
            }
        }
    }

    fun setLanguage(tag: String) {
        sounds.tap()
        viewModelScope.launch {
            prefs.setLanguage(tag)
        }
    }

    fun completeOnboardingSetup(
        languageTag: String,
        currencyCode: String,
        themeStyle: AppThemeStyle = uiState.value.themeStyle,
    ) {
        sounds.tap()
        val wasFirstOnboarding = uiState.value.showOnboardingSetup
        val normalizedCurrency = com.forkix.app.data.model.CurrencyCatalog.find(currencyCode).code
        viewModelScope.launch {
            prefs.setLanguageAndCurrencyOnboarded(languageTag, normalizedCurrency, themeStyle.id)
            navState.value.draftScanConfig?.let { draft ->
                val updatedDraft = ReceiptEngine.updateReceiptSettings(
                    draft,
                    repo.prices,
                    normalizedCurrency,
                    uiState.value.includeUnofficialInTotal,
                )
                navState.update { st -> st.copy(draftScanConfig = updatedDraft) }
            }
            navState.value.activeReceipt?.let { current ->
                val updated = ReceiptEngine.updateReceiptSettings(
                    current,
                    repo.prices,
                    normalizedCurrency,
                    uiState.value.includeUnofficialInTotal,
                )
                navState.update { st -> st.copy(activeReceipt = updated, animateReceipt = false) }
            }
            if (wasFirstOnboarding) {
                navState.update { st -> st.copy(showBeginnerTutorial = true) }
            }
        }
    }

    fun openBeginnerTutorial() {
        sounds.tap()
        navState.update { it.copy(activeTab = MainTab.HOME, detailApp = null, showBeginnerTutorial = true) }
    }

    fun dismissBeginnerTutorial() {
        sounds.tap()
        val promptScan = uiState.value.planItems.isEmpty() && !uiState.value.showOnboardingSetup && !tutorialAlreadyPromptedScan
        tutorialAlreadyPromptedScan = true
        navState.update { st ->
            st.copy(
                activeTab = MainTab.HOME,
                showBeginnerTutorial = false,
                showOnboardingScanPrompt = st.showOnboardingScanPrompt || promptScan,
            )
        }
        viewModelScope.launch { prefs.markTutorialSeen() }
    }

    private var tutorialAlreadyPromptedScan = false

    fun dismissOnboardingScanPrompt() {
        sounds.tap()
        navState.update { it.copy(showOnboardingScanPrompt = false) }
    }

    fun acceptOnboardingScanPrompt() {
        sounds.tap()
        navState.update { it.copy(showOnboardingScanPrompt = false, activeTab = MainTab.UPGRADE) }
        startTotalAutoScan()
    }

    fun toggleIncludeUnofficial() {
        viewModelScope.launch {
            val next = !uiState.value.includeUnofficialInTotal
            prefs.setIncludeUnofficial(next)
            navState.value.activeReceipt?.let { current ->
                val updated = ReceiptEngine.updateReceiptSettings(
                    current,
                    repo.prices,
                    uiState.value.currency,
                    next,
                )
                navState.update { st -> st.copy(activeReceipt = updated, animateReceipt = false) }
            }
        }
    }

    fun openManualQuiz() {
        navState.update { it.copy(showScanSheet = true) }
    }

    fun closeScanSheet() {
        navState.update { it.copy(showScanSheet = false) }
    }

    fun cancelScanSweep() {
        navState.update { it.copy(activeScanSweep = null) }
    }

    fun startTotalAutoScan() {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                DeviceScannerEngine.scanDevice(getApplication())
            }
            navState.update {
                it.copy(
                    showScanSheet = false,
                    activeScanSweep = report,
                    lastQuiz = DeviceScannerEngine.reportToQuizInput(report),
                )
            }
        }
    }

    fun onDiagnosticSweepComplete() {
        val report = navState.value.activeScanSweep ?: return
        val state = uiState.value
        val draft = ReceiptEngine.buildFromScanReport(
            report = report,
            appsById = state.appsById,
            prices = repo.prices,
            diagnoses = repo.diagnoses,
            currency = state.currency,
            includeUnofficial = state.includeUnofficialInTotal,
        )
        navState.update {
            it.copy(
                activeScanSweep = null,
                draftScanConfig = draft,
            )
        }
    }

    fun toggleDraftKeep(triggerKey: String) {
        val draft = navState.value.draftScanConfig ?: return
        navState.update { it.copy(draftScanConfig = ReceiptEngine.toggleLineExclusion(draft, triggerKey)) }
    }

    fun selectDraftOption(triggerKey: String, chosenAppId: String) {
        val draft = navState.value.draftScanConfig ?: return
        navState.update {
            it.copy(
                draftScanConfig = ReceiptEngine.selectLineAlternative(draft, triggerKey, chosenAppId, unexclude = true),
            )
        }
    }

    fun finalizeDraftReceipt() {
        val draft = navState.value.draftScanConfig ?: return
        val normalized = ReceiptEngine.updateReceiptSettings(
            ReceiptEngine.finalizeReceipt(draft),
            repo.prices,
            uiState.value.currency,
            uiState.value.includeUnofficialInTotal,
        )
        navState.update {
            it.copy(
                draftScanConfig = null,
                activeReceipt = normalized,
                commitReceiptOnClose = true,
                animateReceipt = true,
            )
        }
    }

    fun dismissDraftConfig() {
        navState.update { it.copy(draftScanConfig = null) }
    }

    fun submitQuiz(quiz: QuizInput) {
        val state = uiState.value
        val draft = ReceiptEngine.buildFromQuiz(
            quiz = quiz,
            appsById = state.appsById,
            prices = repo.prices,
            diagnoses = repo.diagnoses,
            currency = state.currency,
            includeUnofficial = state.includeUnofficialInTotal,
        )
        navState.update {
            it.copy(
                showScanSheet = false,
                lastQuiz = quiz,
                draftScanConfig = draft,
            )
        }
    }

    fun toggleReceiptLine(triggerKey: String) {
        val current = navState.value.activeReceipt ?: return
        navState.update { it.copy(activeReceipt = ReceiptEngine.toggleLineExclusion(current, triggerKey), animateReceipt = false) }
    }

    fun selectReceiptAlternative(triggerKey: String, chosenAppId: String) {
        val current = navState.value.activeReceipt ?: return
        navState.update {
            it.copy(
                activeReceipt = ReceiptEngine.selectLineAlternative(current, triggerKey, chosenAppId),
                animateReceipt = false,
            )
        }
    }

    fun reopenLastReceipt() {
        val st = uiState.value
        val planOnlyApps = st.planApps.map { it.first }
        val r = when {
            planOnlyApps.isNotEmpty() -> ReceiptEngine.buildFromPlanApps(
                planApps = planOnlyApps,
                prices = repo.prices,
                diagnoses = repo.diagnoses,
                currency = st.currency,
                includeUnofficial = st.includeUnofficialInTotal,
            )
            st.activeReceipt != null -> st.activeReceipt
            st.lastQuiz.selectedApps.isNotEmpty() || st.lastQuiz.browser != null -> ReceiptEngine.buildFromQuiz(
                st.lastQuiz,
                st.appsById,
                repo.prices,
                repo.diagnoses,
                st.currency,
                st.includeUnofficialInTotal,
            )
            else -> {
                showToast("Añade apps o escanea el teléfono primero")
                return
            }
        }
        navState.update {
            it.copy(
                activeReceipt = r,
                commitReceiptOnClose = false,
                animateReceipt = false,
            )
        }
    }

    fun closeReceiptAndCommitPlan() {
        val shouldCommit = navState.value.commitReceiptOnClose
        val receipt = navState.value.activeReceipt
        viewModelScope.launch {
            if (shouldCommit && receipt != null) {
                dao.clearPlan()
                val activeIds = receipt.activeLines.map { it.appId }
                if (activeIds.isNotEmpty()) {
                    val base = System.currentTimeMillis()
                    val st = uiState.value
                    dao.insertPlanItems(
                        activeIds.mapIndexed { idx, id ->
                            val pkg = st.appsById[id]?.packageName
                            val alreadyInstalled = !pkg.isNullOrBlank() && pkg in st.installedPackageNames
                            PlanItemEntity(appId = id, completed = alreadyInstalled, addedAt = base + idx)
                        },
                    )
                }
            }
            navState.update {
                it.copy(
                    activeReceipt = null,
                    commitReceiptOnClose = false,
                    animateReceipt = false,
                )
            }
        }
    }

    fun togglePlan(appId: String) {
        haptics.tick(uiState.value.reducedMotion)
        viewModelScope.launch {
            val existing = uiState.value.planItems.firstOrNull { it.appId == appId }
            if (existing != null) removeFromPlanWithUndo(appId)
            else dao.upsertPlanItem(PlanItemEntity(appId = appId))
        }
    }

    fun removeFromPlanWithUndo(appId: String) {
        haptics.tick(uiState.value.reducedMotion)
        val existing = uiState.value.planItems.firstOrNull { it.appId == appId } ?: return
        val name = uiState.value.appsById[appId]?.name?.removeSuffix("*") ?: "App"
        undoTimerJob?.cancel()
        viewModelScope.launch {
            dao.removePlanItem(appId)
            navState.update { it.copy(recentlyRemovedPlan = existing to name) }
        }
        undoTimerJob = viewModelScope.launch {
            delay(3000L)
            navState.update { st ->
                if (st.recentlyRemovedPlan?.first?.appId == appId) st.copy(recentlyRemovedPlan = null) else st
            }
        }
    }

    fun undoRemoveFromPlan() {
        val removed = navState.value.recentlyRemovedPlan ?: return
        undoTimerJob?.cancel()
        haptics.tick(uiState.value.reducedMotion)
        viewModelScope.launch {
            dao.upsertPlanItem(removed.first)
            navState.update { it.copy(recentlyRemovedPlan = null) }
        }
    }

    fun togglePlanCompleted(appId: String) {
        viewModelScope.launch {
            val st = uiState.value
            val current = st.planItems.firstOrNull { it.appId == appId } ?: return@launch
            val pkg = st.appsById[appId]?.packageName
            if (!pkg.isNullOrBlank() && pkg in st.installedPackageNames) {
                if (!current.completed) dao.setPlanCompleted(appId, true)
                showToast("Instalada en el teléfono")
                return@launch
            }
            val next = !current.completed
            dao.setPlanCompleted(appId, next)
            val total = st.planTotalCount
            val done = st.planApps.count { (a, d) -> if (a.id == appId) next else d }
            if (total > 0 && done == total) {
                haptics.celebrate(st.reducedMotion)
            } else {
                haptics.tick(st.reducedMotion)
            }
        }
    }

    fun loadStarterCollection(col: StarterCollection) {
        haptics.heavyClick(uiState.value.reducedMotion)
        viewModelScope.launch {
            val base = System.currentTimeMillis()
            dao.insertPlanItems(
                col.appIds.mapIndexed { idx, id ->
                    PlanItemEntity(appId = id, addedAt = base + idx)
                },
            )
            showToast("Se cargó «${col.title}» en el plan de mejora")
        }
    }

    fun toggleBookmark(appId: String) {
        haptics.tick(uiState.value.reducedMotion)
        viewModelScope.launch {
            if (appId in uiState.value.bookmarks) dao.removeBookmark(appId)
            else dao.addBookmark(BookmarkEntity(appId = appId))
        }
    }

    fun setThemeStyle(style: AppThemeStyle) {
        sounds.tap()
        viewModelScope.launch {
            prefs.setThemeStyle(style.id)
        }
    }

    fun setColorMode(mode: AppColorMode) {
        sounds.tap()
        viewModelScope.launch {
            prefs.setColorMode(mode.id)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        sounds.tap()
        viewModelScope.launch {
            prefs.setDynamicColor(enabled)
        }
    }

    fun setAbiPreference(abi: AbiChoice) {
        sounds.tap()
        repo.abiPreference = abi
        viewModelScope.launch {
            prefs.setAbiPreference(abi.id)
            showToast("ABI del instalador: ${abi.label}")
        }
    }

    fun cycleMaxConcurrentDownloads() {
        val next = when (uiState.value.maxConcurrentDownloads) {
            1 -> 2
            2 -> 3
            3 -> 4
            else -> 1
        }
        sounds.tap()
        downloader.maxConcurrentDownloads = next
        viewModelScope.launch {
            prefs.setMaxConcurrentDownloads(next)
            showToast("Descargas simultáneas: $next")
        }
    }

    fun dismissInstallIssue() {
        sounds.tap()
        navState.update { it.copy(installIssuePrompt = null) }
    }

    fun retryIssueWithSystemInstaller() {
        val issue = navState.value.installIssuePrompt ?: return
        val app = issue.app
        navState.update { it.copy(installIssuePrompt = null) }
        if (app != null) {
            if (!downloader.openCachedApkWithSystemInstaller(app)) {
                requestInstall(app, preferSystemUi = true)
            }
        }
    }

    fun uninstallAndPrepareReinstall() {
        val issue = navState.value.installIssuePrompt ?: return
        navState.update { it.copy(installIssuePrompt = null) }
        if (issue.packageName.isNotBlank()) {
            uninstallApp(issue.packageName)
            showToast("Después de desinstalar, pulsa Instalar para usar el APK guardado")
        }
    }

    fun confirmAbiPick(variant: ResolvedReleaseAsset) {
        val prompt = navState.value.pendingAbiPick ?: return
        navState.update { it.copy(pendingAbiPick = null) }
        sounds.play(ForkixSoundEvent.DOWNLOAD_START)
        downloader.startDownloadAndInstall(
            app = prompt.app,
            preResolved = variant,
        )
    }

    fun dismissAbiPick() {
        sounds.tap()
        navState.update { it.copy(pendingAbiPick = null) }
    }

    fun requestInstall(app: ForkixAppItem, preferSystemUi: Boolean = false, skipPermissionCheck: Boolean = false) {
        if (com.forkix.app.engine.InstallConfirmationLauncher.launchStoredOrNull(getApplication(), app.id)) {
            return
        }
        if (app.trustTier == TrustTier.UNOFFICIAL && !uiState.value.unofficialAck) {
            navState.update { it.copy(pendingUnofficialApp = app) }
            return
        }
        if (!skipPermissionCheck && maybeWarnNewPermissions(app)) return
        downloader.clearFailed(app.id)
        val matched = uiState.value.installedMatches.firstOrNull { it.app.id == app.id }
        val liveInstalled = matched != null ||
            com.forkix.app.engine.PackagePresence.installedForCurrentUser(getApplication(), app.packageName)
        val liveOtherUser = InstalledCatalogLookup.candidatePackages(app)
            .filter { pkg -> pkg == app.packageName || pkg.startsWith("app.morphe.") || pkg.startsWith("app.revanced.") }
            .any { pkg ->
                pkg in uiState.value.otherUserPackageNames ||
                    com.forkix.app.engine.PackagePresence.presentForOtherUser(getApplication(), pkg)
            }
        if (!liveInstalled && liveOtherUser) {
            showToast(com.forkix.app.engine.InstallFailureMessages.OTHER_USER)
            return
        }
        if (liveInstalled && matched?.signatureMismatch == true) {
            navState.update { it.copy(pendingSwitchApp = app) }
            return
        }
        val matchedUpdate = uiState.value.installedMatches.firstOrNull {
            it.app.id == app.id && it.hasUpdate && !it.isPendingBuild
        }
        val targetVersion = matchedUpdate?.latestVersion.orEmpty()
        val isAlreadyInstalled = matched != null ||
            (app.packageName.isNotBlank() && app.packageName in uiState.value.installedPackageNames) ||
            matchedUpdate != null
        val isSelfStore = CatalogRepository.isSelfStoreId(app.id) ||
            app.packageName == CatalogRepository.FORKIX_PACKAGE

        // Updates, reinstalls, cached APKs, or direct-URL apps don't need the architecture picker.
        if (isAlreadyInstalled || isSelfStore || preferSystemUi ||
            app.repoSlug.isBlank() || downloader.findCachedApk(app.id) != null
        ) {
            sounds.play(ForkixSoundEvent.DOWNLOAD_START)
            downloader.startDownloadAndInstall(
                app = app,
                preferFreshRelease = targetVersion.isNotBlank(),
                expectedVersion = targetVersion,
                preferSystemUi = preferSystemUi,
            )
            return
        }

        // Fresh install from a multi-ABI repo: check if multiple architectures exist and show a picker.
        downloader.setResolving(app.id)
        viewModelScope.launch {
            val variants = runCatching { repo.resolveAvailableApkVariants(app) }.getOrDefault(emptyList())
            val uniqueArchs = variants.distinctBy { it.abiMatch }
            if (uniqueArchs.size > 1) {
                downloader.clearResolving(app.id)
                navState.update { it.copy(pendingAbiPick = AbiPickPrompt(app = app, variants = uniqueArchs)) }
            } else {
                sounds.play(ForkixSoundEvent.DOWNLOAD_START)
                downloader.startDownloadAndInstall(
                    app = app,
                    preResolved = variants.firstOrNull(),
                )
            }
        }
    }

    fun launchApp(packageName: String) {
        sounds.tap()
        if (!AppInstallManager.openApp(getApplication(), packageName)) {
            showToast("Esta app no se puede abrir desde el lanzador")
        }
    }

    fun uninstallApp(packageName: String) {
        sounds.tap()
        if (!AppInstallManager.uninstallApp(getApplication(), packageName)) {
            showToast("No se pudo abrir el desinstalador del sistema")
        }
    }

    fun openAppSettings(packageName: String) {
        sounds.tap()
        if (!AppInstallManager.openAppSettings(getApplication(), packageName)) {
            showToast("No se pudo abrir la información de la app")
        }
    }

    fun cancelDownload(appId: String) {
        executePlanJob?.cancel()
        executePlanJob = null
        updateAllJob?.cancel()
        updateAllJob = null
        navState.update { it.copy(isUpdatingAll = false) }
        downloader.cancelDownload(appId)
        showToast("Descarga cancelada")
    }

    fun cancelAllPlanDownloads() {
        executePlanJob?.cancel()
        executePlanJob = null
        updateAllJob?.cancel()
        updateAllJob = null
        navState.update { it.copy(isUpdatingAll = false) }
        downloader.cancelAllDownloads()
        showToast("Descargas detenidas")
    }

    /**
     * Installs [apps] one by one, waiting until each download and Android installer prompt
     * settles (or 90s elapses) before queuing the next item.
     */
    private suspend fun installSequentially(
        apps: List<ForkixAppItem>,
        preferFreshRelease: Boolean = false,
        expectedVersions: Map<String, String> = emptyMap(),
        onSettled: (suspend (ForkixAppItem, AppInstallProgress?) -> Unit)? = null,
    ) {
        for (app in apps) {
            sounds.play(ForkixSoundEvent.DOWNLOAD_START)
            downloader.startDownloadAndInstall(
                app = app,
                preferFreshRelease = preferFreshRelease,
                expectedVersion = expectedVersions[app.id].orEmpty(),
            )
            val settled = kotlinx.coroutines.withTimeoutOrNull(90_000L) {
                downloader.states.first { states ->
                    val st = states[app.id]
                    st != null &&
                        !st.isActiveDownload &&
                        st !is AppInstallProgress.Installing
                }
            }
            onSettled?.invoke(app, settled?.get(app.id))
            refreshLocalDeviceState()
        }
    }

    fun updateAllBatch(matches: List<InstalledAppMatch>) {
        if (updateAllJob?.isActive == true) {
            cancelAllPlanDownloads()
            return
        }
        if (matches.isEmpty()) return
        val nonSelf = matches.filter { it.app.packageName != CatalogRepository.FORKIX_PACKAGE }
        val self = matches.filter { it.app.packageName == CatalogRepository.FORKIX_PACKAGE }
        val ordered = nonSelf + self

        if (!uiState.value.unofficialAck) {
            val firstUnofficial = ordered.firstOrNull { it.app.trustTier == TrustTier.UNOFFICIAL }
            if (firstUnofficial != null) {
                navState.update { it.copy(pendingUnofficialApp = firstUnofficial.app) }
                return
            }
        }

        val latestByAppId = ordered.associate { it.app.id to it.latestVersion }
        updateAllJob = viewModelScope.launch {
            navState.update { it.copy(isUpdatingAll = true) }
            showToast("Actualizando ${ordered.size} apps en cola…")
            try {
                installSequentially(
                    apps = ordered.map { it.app },
                    preferFreshRelease = true,
                    expectedVersions = latestByAppId,
                ) { app, result ->
                    if (result is AppInstallProgress.Installed) {
                        prefs.markUpdateSatisfied(app.packageName, latestByAppId[app.id].orEmpty())
                    }
                }
                checkUpdates()
            } finally {
                navState.update { it.copy(isUpdatingAll = false) }
                updateAllJob = null
            }
        }
    }

    fun confirmUnofficialInstall() {
        val app = navState.value.pendingUnofficialApp ?: return
        viewModelScope.launch {
            prefs.ackUnofficial()
            navState.update { it.copy(pendingUnofficialApp = null) }
            requestInstall(app)
        }
    }

    fun dismissUnofficialInstall() {
        navState.update { it.copy(pendingUnofficialApp = null) }
    }

    fun executePlanBatch() {
        if (executePlanJob?.isActive == true) {
            cancelAllPlanDownloads()
            return
        }
        val installed = uiState.value.installedPackageNames
        val pendingUnchecked = uiState.value.planApps.filter { !it.second }.map { it.first }
        if (pendingUnchecked.isEmpty()) {
            showToast("Todas las apps del plan ya están marcadas.")
            return
        }
        val alreadyOnDevice = pendingUnchecked.filter { it.packageName in installed }
        val toInstall = pendingUnchecked.filter { it.packageName !in installed }
        if (alreadyOnDevice.isNotEmpty()) {
            viewModelScope.launch {
                alreadyOnDevice.forEach { dao.setPlanCompleted(it.id, true) }
            }
        }
        if (toInstall.isEmpty()) {
            showToast("Se marcaron ${alreadyOnDevice.size} apps ya instaladas.")
            return
        }
        if (!uiState.value.unofficialAck) {
            val firstUnofficial = toInstall.firstOrNull { it.trustTier == TrustTier.UNOFFICIAL }
            if (firstUnofficial != null) {
                navState.update { it.copy(pendingUnofficialApp = firstUnofficial) }
                return
            }
        }
        executePlanJob = viewModelScope.launch {
            showToast("Instalando ${toInstall.size} apps en cola…")
            try {
                installSequentially(toInstall) { app, result ->
                    if (result is AppInstallProgress.Installed) {
                        dao.setPlanCompleted(app.id, true)
                    }
                }
            } finally {
                executePlanJob = null
            }
        }
    }

    fun addCartridge(url: String) {
        viewModelScope.launch {
            val res = repo.addOrSyncCartridge(url.trim())
            res.onSuccess { count -> showToast("Repositorio cargado ($count apps)") }
                .onFailure { showToast(it.message ?: "URL de repositorio no válida") }
        }
    }

    fun toggleCartridge(cartridge: CartridgeEntity) {
        viewModelScope.launch { repo.toggleCartridge(cartridge) }
    }

    fun removeCartridge(cartridge: CartridgeEntity) {
        viewModelScope.launch { repo.removeCartridge(cartridge) }
    }

    fun handleDeepLink(intent: Intent?) {
        if (intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_SELF_UPDATE, false) == true) {
            intent.removeExtra(MainActivity.EXTRA_OPEN_SELF_UPDATE)
            openSelfUpdateFromNotification()
        }
        if (intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_UPDATES, false) == true) {
            intent.removeExtra(MainActivity.EXTRA_OPEN_UPDATES)
            selectTab(MainTab.UPDATES)
        }
        val openAppId = intent?.getStringExtra(MainActivity.EXTRA_OPEN_APP_ID).orEmpty()
        if (openAppId.isNotBlank()) {
            intent?.removeExtra(MainActivity.EXTRA_OPEN_APP_ID)
            intent?.removeExtra(MainActivity.EXTRA_OPEN_HOME)
            viewModelScope.launch {
                val app = uiState.value.allApps.firstOrNull { it.id == openAppId }
                    ?: repo.observeAllApps().first().firstOrNull { it.id == openAppId }
                if (app != null) {
                    selectTab(MainTab.HOME)
                    openDetail(app, "notification")
                } else {
                    selectTab(MainTab.HOME)
                }
            }
        } else if (intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_HOME, false) == true) {
            intent.removeExtra(MainActivity.EXTRA_OPEN_HOME)
            selectTab(MainTab.HOME)
        }
        val installAppId = intent?.getStringExtra(DownloadForegroundService.EXTRA_INSTALL_APP_ID).orEmpty()
        val installApkPath = intent?.getStringExtra(DownloadForegroundService.EXTRA_INSTALL_APK_PATH).orEmpty()
        if (installAppId.isNotBlank() || installApkPath.isNotBlank()) {
            if (installAppId.isNotBlank() &&
                com.forkix.app.engine.InstallConfirmationLauncher.launchStoredOrNull(getApplication(), installAppId)
            ) {
                intent?.removeExtra(DownloadForegroundService.EXTRA_INSTALL_APP_ID)
                intent?.removeExtra(DownloadForegroundService.EXTRA_INSTALL_APK_PATH)
                return
            }
            val matchedApp = uiState.value.allApps.firstOrNull { it.id == installAppId }
            if (matchedApp != null) {
                requestInstall(matchedApp)
                return
            } else if (installApkPath.isNotBlank()) {
                val f = java.io.File(installApkPath)
                if (f.exists() && AppInstallManager.installWithSystemInstaller(getApplication(), f)) {
                    return
                }
            }
        }
        val data: Uri = intent?.data ?: return
        if (data.scheme != "forkix") return
        when (data.host) {
            "plan" -> {
                val decoded = ReceiptEngine.decodeShareUri(data.toString(), uiState.value.allApps)
                if (decoded.isNotEmpty()) {
                    navState.update { it.copy(sharedPlanPreview = decoded) }
                }
            }
            "repo" -> {
                val url = data.getQueryParameter("url")
                if (!url.isNullOrBlank()) {
                    addCartridge(url)
                    selectTab(MainTab.UPDATES)
                }
            }
            "app" -> {
                val id = data.lastPathSegment.orEmpty()
                openSharedAppId(id)
            }
            "list" -> {
                val ids = com.forkix.app.data.share.ShareLinks.parseListIds(data.toString())
                ids.firstOrNull()?.let { openSharedAppId(it) }
            }
        }
    }

    fun importSharedPlan(apps: List<ForkixAppItem>) {
        viewModelScope.launch {
            val base = System.currentTimeMillis()
            dao.insertPlanItems(
                apps.mapIndexed { idx, app ->
                    PlanItemEntity(appId = app.id, addedAt = base + idx)
                },
            )
            navState.update { it.copy(sharedPlanPreview = null, activeTab = MainTab.PLAN) }
            showToast("Se cargaron ${apps.size} reemplazos en el plan")
        }
    }

    fun dismissSharedPlan() {
        navState.update { it.copy(sharedPlanPreview = null) }
    }

    @Serializable
    private data class ObtainiumEntry(val id: String, val url: String, val author: String, val name: String)

    @Serializable
    private data class ObtainiumExport(val apps: List<ObtainiumEntry>)

    fun exportObtainiumJson(): String {
        val blockedTokens = listOf("grininja", "community-builds")
        val apps = uiState.value.planApps.map { it.first }
            .filter { item ->
                val raw = "${item.repoSlug} ${item.downloadUrl}".lowercase()
                (item.repoSlug.isNotBlank() || item.downloadUrl.startsWith("https://")) &&
                    blockedTokens.none { raw.contains(it) }
            }
        val entries = apps.map { item ->
            val url = when {
                item.repoSlug.isBlank() -> item.downloadUrl
                item.downloadUrl.contains("codeberg.org", true) -> "https://codeberg.org/${item.repoSlug}"
                item.downloadUrl.contains("gitlab.com", true) -> "https://gitlab.com/${item.repoSlug}"
                else -> "https://github.com/${item.repoSlug}"
            }
            ObtainiumEntry(
                id = item.packageName,
                url = url,
                author = item.author,
                name = item.name.removeSuffix("*"),
            )
        }
        return Json.encodeToString(ObtainiumExport(entries))
    }

    fun exportLocalBackupJson(): String = buildBackupPayloadJson()

    fun importLocalBackupJson(raw: String) {
        restoreBackupJson(raw)
    }

    fun showToast(msg: String, copyText: String? = null) {
        navState.update { it.copy(toastMessage = msg, toastCopyText = copyText) }
    }

    fun clearToast() {
        navState.update { it.copy(toastMessage = null, toastCopyText = null) }
    }

    fun openVirusTotal(app: ForkixAppItem) {
        sounds.tap()
        navState.update { it.copy(vtApp = app) }
    }

    fun closeVirusTotal() {
        sounds.tap()
        navState.update { it.copy(vtApp = null) }
    }

    fun openInspect(app: ForkixAppItem) {
        sounds.tap()
        navState.update { it.copy(inspectApp = app) }
    }

    fun closeInspect() {
        sounds.tap()
        navState.update { it.copy(inspectApp = null) }
    }

    fun openSettings() {
        sounds.tap()
        navState.update { it.copy(activeTab = MainTab.SETTINGS, showSettings = false, detailApp = null) }
    }

    fun closeSettings() {
        sounds.tap()
        navState.update { it.copy(showSettings = false) }
    }

    fun setSoundVolume(vol: Float) {
        sounds.volume = vol.coerceIn(0f, 1f)
        sounds.play(ForkixSoundEvent.VOLUME_ADJUST, preview = true)
        viewModelScope.launch { prefs.setSoundVolume(vol) }
    }

    fun toggleSoundRespectSilent() {
        val next = !uiState.value.soundRespectSilent
        sounds.respectSilent = next
        sounds.tap()
        viewModelScope.launch { prefs.setSoundRespectSilent(next) }
    }

    fun toggleSoundScrollTicks() {
        val next = !uiState.value.soundScrollTicks
        sounds.scrollTicksEnabled = next
        sounds.tap()
        viewModelScope.launch { prefs.setSoundScrollTicks(next) }
    }

    fun setReducedMotion(enabled: Boolean) {
        sounds.tap()
        viewModelScope.launch { prefs.setReducedMotion(enabled) }
    }

    fun toggleAutoUpdates() {
        val next = !uiState.value.autoUpdatesEnabled
        sounds.tap()
        viewModelScope.launch {
            prefs.setAutoUpdatesEnabled(next)
            UpdateCheckWorker.scheduleFromPreferences(getApplication(), replace = true)
            showToast(
                if (next) "Actualizaciones automáticas activadas"
                else "Actualizaciones automáticas desactivadas",
            )
        }
    }

    fun toggleAutoUpdateMorphe() {
        val next = !uiState.value.autoUpdateMorphe
        sounds.tap()
        viewModelScope.launch {
            prefs.setAutoUpdateMorphe(next)
            showToast(
                if (next) "Las apps parcheadas se incluirán en las actualizaciones automáticas"
                else "Las apps parcheadas quedan fuera de las actualizaciones automáticas",
            )
        }
    }

    fun toggleAutoUpdatesWifiOnly() {
        val next = !uiState.value.autoUpdatesWifiOnly
        sounds.tap()
        viewModelScope.launch {
            prefs.setAutoUpdatesWifiOnly(next)
            UpdateCheckWorker.scheduleFromPreferences(getApplication(), replace = true)
            showToast(if (next) "Las descargas automáticas usarán solo Wi-Fi" else "Las descargas automáticas podrán usar datos móviles")
        }
    }

    fun toggleCatalogAlerts() {
        val next = !uiState.value.catalogAlertsEnabled
        sounds.tap()
        viewModelScope.launch {
            prefs.setCatalogAlertsEnabled(next)
            if (next) {
                UpdateCheckWorker.scheduleAndKickoff(getApplication(), replacePeriodic = true)
            }
            showToast(
                if (next) "FORKIX te avisará cuando haya apps o actualizaciones nuevas"
                else "Avisos de FORKIX pausados",
            )
        }
    }

    fun setCatalogAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setCatalogAlertsEnabled(enabled)
            if (enabled) {
                UpdateCheckWorker.scheduleAndKickoff(getApplication(), replacePeriodic = true)
            }
        }
    }

    private suspend fun rememberCatalogSeenForAlerts() {
        val apps = repo.observeAllApps().first().filter { it.cartridgeName == null }
        val catalogIds = apps.map { it.id }.filter { it.isNotBlank() }.toSet()
        val featuredIds = apps.map { it.id }.filter { com.forkix.app.data.model.PerezSystemsApps.isFeatured(it) }.toSet()
        prefs.rememberCatalogSeen(catalogIds, featuredIds)
    }

    fun toggleUseShizuku() {
        val want = !uiState.value.useShizuku
        viewModelScope.launch {
            if (want) {
                if (!ShizukuInstaller.isAvailable()) {
                    sounds.play(ForkixSoundEvent.INSTALL_BLOCKED)
                    showToast("El servicio de Shizuku no está en ejecución")
                    return@launch
                }
                val granted = ShizukuInstaller.requestPermission()
                if (!granted) {
                    sounds.play(ForkixSoundEvent.INSTALL_BLOCKED)
                    showToast("Permiso de Shizuku denegado")
                    return@launch
                }
                sounds.play(ForkixSoundEvent.CHIME)
                prefs.setUseShizuku(true)
                showToast("Instalación silenciosa con Shizuku activada")
            } else {
                sounds.tap()
                prefs.setUseShizuku(false)
                showToast("Usando el instalador del sistema")
            }
        }
    }

    fun addRadarRepo(
        rawUrl: String,
        customName: String = "",
        customPackage: String = "",
        includePre: Boolean = false,
    ) {
        viewModelScope.launch {
            val res = radarRepo.addOrUpdateRepo(rawUrl, customName, customPackage, includePre)
            res.onSuccess { entry ->
                sounds.play(ForkixSoundEvent.RADAR_PING)
                refreshLocalDeviceState()
                showToast("Siguiendo ${entry.name} en el radar")
            }.onFailure { err ->
                sounds.play(ForkixSoundEvent.INSTALL_BLOCKED)
                showToast(err.message ?: "No se pudo resolver el repositorio")
            }
        }
    }

    fun refreshRadar() {
        if (navState.value.isRefreshingRadar) return
        viewModelScope.launch {
            navState.update { it.copy(isRefreshingRadar = true) }
            val count = radarRepo.refreshAll()
            navState.update { it.copy(isRefreshingRadar = false) }
            refreshLocalDeviceState()
            if (count > 0) showToast("Se actualizaron $count repositorios del radar")
        }
    }

    fun removeRadarRepo(id: String) {
        sounds.play(ForkixSoundEvent.APK_DELETE)
        viewModelScope.launch {
            radarRepo.removeRepo(id)
            showToast("Eliminado del radar")
        }
    }

    fun toggleRadarPreRelease(entry: com.forkix.app.data.local.RadarRepoEntity) {
        sounds.tap()
        viewModelScope.launch {
            radarRepo.togglePreRelease(entry)
        }
    }

    fun saveVirusTotalApiKey(key: String) {
        viewModelScope.launch {
            prefs.setVirusTotalApiKey(key)
        }
    }

    fun setMorpheRepoSlug(rawSlug: String) {
        sounds.tap()
        viewModelScope.launch {
            prefs.setMorpheRepoSlug(rawSlug)
            navState.update { it.copy(morpheLiveAssets = emptyList(), morpheSyncStatus = "") }
            syncMorpheRepo(silent = false)
        }
    }

    fun syncMorpheRepo(silent: Boolean = false) {
        if (navState.value.isSyncingMorphe) return
        val slug = uiState.value.morpheRepoSlug
        viewModelScope.launch {
            navState.update { it.copy(isSyncingMorphe = true, morpheSyncStatus = "Comprobando compilaciones Morphe seleccionadas…") }
            val res = repo.fetchMorpheBuildsFromRepo(slug)
            res.onSuccess { assets ->
                navState.update {
                    it.copy(
                        isSyncingMorphe = false,
                        morpheLiveAssets = assets,
                        morpheSyncStatus = if (assets.isEmpty()) "Usando compilaciones Morphe verificadas incluidas" else "Se verificaron ${assets.size} versiones en el catálogo",
                    )
                }
                if (!silent) {
                    sounds.play(ForkixSoundEvent.RADAR_PING)
                    showToast("Catálogo Morphe verificado")
                }
            }.onFailure { _ ->
                navState.update {
                    it.copy(
                        isSyncingMorphe = false,
                        morpheSyncStatus = "Usando compilaciones Morphe verificadas incluidas",
                    )
                }
                if (!silent) {
                    sounds.play(ForkixSoundEvent.INSTALL_BLOCKED)
                    showToast("No se pudo actualizar el espejo · usando compilaciones incluidas")
                }
            }
        }
    }

    fun downloadAllMissingMorphe(apps: List<ForkixAppItem>) {
        if (executePlanJob?.isActive == true) {
            cancelAllPlanDownloads()
            return
        }
        val installed = uiState.value.installedPackageNames
        val missing = apps.filter { it.packageName.isBlank() || it.packageName !in installed }
        if (missing.isEmpty()) {
            showToast("Todas las apps parcheadas listadas ya están instaladas")
            return
        }
        if (!uiState.value.unofficialAck) {
            navState.update { it.copy(pendingUnofficialApp = missing.first()) }
            return
        }
        executePlanJob = viewModelScope.launch {
            showToast("Se pusieron en cola ${missing.size} apps parcheadas…")
            try {
                installSequentially(missing)
            } finally {
                executePlanJob = null
            }
        }
    }

    private fun normalizeMorpheToken(raw: String): String =
        raw.lowercase()
            .removeSuffix(".apk")
            .replace(Regex("[^a-z0-9]"), "")

    private fun normalizeMorpheAssetBase(assetName: String): String =
        assetName.lowercase()
            .removeSuffix(".apk")
            .replace(Regex("[-_]?(arm64[-_]?v8a|armeabi[-_]?v7a|x86_64|x86|universal|all)$"), "")
            .replace(Regex("[-_]?v?\\d+(\\.\\d+)+.*$"), "")
            .replace(Regex("[-_]?(morphe|piko|rvb|hxreborn|lokesh|wchill)$"), "")
            .replace(Regex("[^a-z0-9]"), "")

    private fun assetToMorpheAppItem(asset: CatalogRepository.MorpheRepoAsset, repoSlug: String): ForkixAppItem {
        val cleanName = asset.assetName
            .removeSuffix(".apk")
            .replace(Regex("[-_]arm64-v8a|[-_]armeabi-v7a|[-_]universal|[-_]all", RegexOption.IGNORE_CASE), "")
            .replace('-', ' ')
            .replace('_', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }
        return ForkixAppItem(
            id = "morphe_asset:${asset.assetName}",
            name = "$cleanName*",
            packageName = "",
            author = "Compilaciones Morphe",
            summary = "Versión ${asset.tag} · ${asset.assetName}",
            iconUrl = "https://github.com/${repoSlug.substringBefore('/')}.png?size=256",
            category = StoreCategory.UTILITY,
            upgradeCategory = UpgradeCategory.SUBSCRIPTIONS_MEDIA,
            version = asset.tag,
            sizeLabel = asset.sizeLabel,
            repoSlug = repoSlug.lowercase(),
            downloadUrl = asset.downloadUrl,
            releaseKeyword = asset.assetName,
            screenshots = emptyList(),
            replaces = emptyList(),
            replacesLabel = "",
            effort = EffortLevel.NEEDS_SIDELOAD,
            tradeoffGain = "Versión Morphe precompilada descargada directamente desde $repoSlug.",
            tradeoffLoss = "Versión parcheada no oficial.",
            trustTier = TrustTier.UNOFFICIAL,
            signingFingerprint = "",
            savingsKey = null,
            shortCode = "mrp",
            license = "Morphe",
            permissionsNote = "Revisa los permisos durante la instalación.",
            cartridgeName = "Morphe",
            isCurated = false,
            isRecommended = false,
        )
    }

    private fun checkLaunchPrompts() {
        viewModelScope.launch {
            val hasSelfUpdate = presentSelfUpdateIfAvailable(forceShow = false)
            val launches = prefs.incrementLaunchCount()
            val handledId = prefs.getFeedbackHandledId()
            val feedbackConfig = repo.fetchFeedbackConfig()
            val showFeedback = FeedbackGateHelper.shouldShowFeedback(
                config = feedbackConfig,
                launchCount = launches,
                handledId = handledId,
                hasSelfUpdatePrompt = hasSelfUpdate,
            ) && !uiState.value.showOnboardingSetup
            if (showFeedback) {
                navState.update { it.copy(feedbackPrompt = FeedbackPromptState(config = feedbackConfig)) }
            }
        }
    }

    fun checkSelfUpdateFromSettings() {
        if (navState.value.selfUpdateChecking) return
        sounds.tap()
        navState.update { it.copy(selfUpdateChecking = true) }
        viewModelScope.launch {
            try {
                val releaseInfo = repo.fetchSelfUpdateReleaseInfo()
                if (releaseInfo == null) {
                    showToast("No se pudo comprobar la actualización de FORKIX")
                    return@launch
                }
                val installedVer = currentInstalledSelfVersion()
                if (SelfUpdateSupport.isNewer(releaseInfo.versionTag, installedVer) ||
                    SelfUpdateSupport.isNewer(releaseInfo.versionTag, BuildConfig.VERSION_NAME)
                ) {
                    presentSelfUpdatePrompt(releaseInfo, installedVer)
                    checkUpdates()
                } else {
                    showToast(SelfUpdateSupport.upToDateMessage(BuildConfig.VERSION_NAME))
                }
            } finally {
                navState.update { it.copy(selfUpdateChecking = false) }
            }
        }
    }

    fun openSelfUpdateFromNotification() {
        viewModelScope.launch {
            val shown = presentSelfUpdateIfAvailable(forceShow = true)
            if (!shown) {
                showToast("No se pudo cargar la actualización de FORKIX")
            }
        }
    }

    private suspend fun presentSelfUpdateIfAvailable(forceShow: Boolean): Boolean {
        val installedVer = currentInstalledSelfVersion()
        val releaseInfo = repo.fetchSelfUpdateReleaseInfo() ?: return false
        val hasUpdate = SelfUpdateSupport.isNewer(releaseInfo.versionTag, installedVer) ||
            SelfUpdateSupport.isNewer(releaseInfo.versionTag, BuildConfig.VERSION_NAME)
        if (!hasUpdate) return false
        if (!forceShow && navState.value.selfUpdatePrompt != null) return true
        presentSelfUpdatePrompt(releaseInfo, installedVer)
        checkUpdates()
        return true
    }

    private suspend fun currentInstalledSelfVersion(): String {
        val installedMap = withContext(Dispatchers.IO) {
            DeviceScannerEngine.getInstalledPackagesMap(getApplication())
        }
        return installedMap[CatalogRepository.FORKIX_PACKAGE] ?: BuildConfig.VERSION_NAME
    }

    private fun presentSelfUpdatePrompt(releaseInfo: SelfUpdateReleaseInfo, installedVer: String) {
        val baseSelf = uiState.value.allApps.firstOrNull {
            it.packageName == CatalogRepository.FORKIX_PACKAGE
        } ?: repo.selfStoreFallbackItem()
        val selfApp = baseSelf.copy(
            version = releaseInfo.versionTag,
            downloadUrl = releaseInfo.asset.downloadUrl,
        )
        navState.update {
            it.copy(
                selfUpdatePrompt = SelfUpdatePrompt(
                    installedVersion = installedVer,
                    latestVersion = releaseInfo.version,
                    releaseNotes = releaseInfo.releaseNotes,
                    changelogItems = releaseInfo.changelogItems,
                    app = selfApp,
                ),
            )
        }
    }

    fun dismissSelfUpdatePrompt() {
        sounds.tap()
        val prompt = navState.value.selfUpdatePrompt
        if (prompt != null) {
            val progress = downloader.states.value[prompt.app.id]
            if (progress?.isActiveDownload == true) {
                downloader.cancelDownload(prompt.app.id)
            }
        }
        navState.update { it.copy(selfUpdatePrompt = null) }
    }

    fun installSelfUpdate() {
        val prompt = navState.value.selfUpdatePrompt ?: return
        navState.update { it.copy(selfUpdatePrompt = prompt.copy(errorMessage = null)) }
        requestInstall(prompt.app)
    }

    fun retrySelfUpdate() {
        installSelfUpdate()
    }

    fun openManualFeedback() {
        sounds.tap()
        viewModelScope.launch {
            val cfg = repo.fetchFeedbackConfig()
            if (!cfg.enabled) {
                showToast("El envío de comentarios no está disponible ahora")
                return@launch
            }
            navState.update {
                it.copy(feedbackPrompt = FeedbackPromptState(config = cfg, isManual = true))
            }
        }
    }

    fun dismissFeedbackPrompt() {
        val prompt = navState.value.feedbackPrompt ?: return
        sounds.tap()
        navState.update { it.copy(feedbackPrompt = null) }
        if (!prompt.isManual) {
            viewModelScope.launch {
                prefs.markFeedbackHandled(prompt.config.id)
            }
        }
    }

    fun submitFeedback(rawText: String) {
        val prompt = navState.value.feedbackPrompt ?: return
        val text = rawText.trim()
        if (text.isEmpty()) {
            navState.update { it.copy(feedbackPrompt = prompt.copy(error = "Escribe una nota breve o pulsa Saltar")) }
            return
        }
        sounds.tap()
        val app = getApplication<Application>()
        val body = buildString {
            append(text)
            append("\n\n---\n")
            append("FORKIX ${BuildConfig.VERSION_NAME}\n")
            append("Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL}".trim())
            append('\n')
            append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        }
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:soporte@perezsystems.com")
            putExtra(Intent.EXTRA_SUBJECT, "Comentarios FORKIX v${BuildConfig.VERSION_NAME}")
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            app.startActivity(intent)
            viewModelScope.launch {
                prefs.markFeedbackHandled(prompt.config.id)
            }
            navState.update { it.copy(feedbackPrompt = null) }
            showToast("Se abrió el correo para enviar tus comentarios")
        } catch (_: ActivityNotFoundException) {
            val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(
                ClipData.newPlainText(
                    "Comentarios FORKIX",
                    "Para: soporte@perezsystems.com\nAsunto: Comentarios FORKIX v${BuildConfig.VERSION_NAME}\n\n$body",
                ),
            )
            navState.update {
                it.copy(
                    feedbackPrompt = prompt.copy(
                        submitting = false,
                        error = "No hay una app de correo configurada. Escribe a soporte@perezsystems.com. Copiamos tu texto y el correo al portapapeles.",
                    ),
                )
            }
        }
    }

    override fun onCleared() {
        sounds.release()
        super.onCleared()
    }

    fun openDiscover() { navState.update { it.copy(showDiscover = true) } }
    fun closeDiscover() { navState.update { it.copy(showDiscover = false) } }
    fun openWishlist() { navState.update { it.copy(showWishlist = true) } }
    fun closeWishlist() { navState.update { it.copy(showWishlist = false) } }
    fun openExternalScan() {
        navState.update { it.copy(showExternalScan = true) }
        runExternalScan()
    }
    fun closeExternalScan() { navState.update { it.copy(showExternalScan = false) } }
    fun dismissWhatsNew() {
        navState.update { it.copy(showWhatsNew = false) }
        viewModelScope.launch { prefs.markWhatsNewSeen(BuildConfig.VERSION_NAME) }
    }
    fun dismissShare() { navState.update { it.copy(sharePayload = null) } }
    fun dismissVersionHistory() { navState.update { it.copy(versionHistoryApp = null, versionHistory = emptyList()) } }
    fun dismissPrivacyExplain() { navState.update { it.copy(privacyExplain = null) } }
    fun dismissRestoreOffer() { navState.update { it.copy(restoreInstallOffer = emptyList()) } }
    fun dismissPermissionWarning() { navState.update { it.copy(pendingPermissionWarning = null, pendingInstallAfterPermission = null) } }

    fun confirmPermissionWarning() {
        val app = navState.value.pendingInstallAfterPermission ?: navState.value.pendingPermissionWarning?.app
        navState.update { it.copy(pendingPermissionWarning = null, pendingInstallAfterPermission = null) }
        if (app != null) requestInstall(app, skipPermissionCheck = true)
    }

    fun shareApp(app: ForkixAppItem) {
        navState.update {
            it.copy(
                sharePayload = SharePayload(
                    title = app.name.removeSuffix("*"),
                    deepLink = com.forkix.app.data.share.ShareLinks.appDeepLink(app.id),
                    webLink = com.forkix.app.data.share.ShareLinks.appWebLink(app.id),
                ),
            )
        }
    }

    fun shareWishlist() {
        val ids = uiState.value.bookmarks.toList()
        navState.update {
            it.copy(
                sharePayload = SharePayload(
                    title = "Mis deseos",
                    deepLink = com.forkix.app.data.share.ShareLinks.listDeepLink(ids),
                    webLink = com.forkix.app.data.share.ShareLinks.listWebLink(ids),
                ),
            )
        }
    }

    fun openVersionHistory(app: ForkixAppItem) {
        navState.update { it.copy(versionHistoryApp = app, versionHistoryLoading = true, versionHistory = emptyList()) }
        viewModelScope.launch(Dispatchers.IO) {
            val versions = com.forkix.app.engine.VersionHistory.load(app)
            navState.update { it.copy(versionHistory = versions, versionHistoryLoading = false) }
        }
    }

    fun installOlderVersion(entry: com.forkix.app.engine.AppVersionEntry) {
        val app = navState.value.versionHistoryApp ?: return
        showToast("Si Android no deja bajar de versión, puede pedir desinstalar ${app.name.removeSuffix("*")}.")
        val older = app.copy(version = entry.versionTag, downloadUrl = entry.downloadUrl)
        navState.update { it.copy(versionHistoryApp = null) }
        requestInstall(older, preferSystemUi = true, skipPermissionCheck = true)
    }

    fun toggleBatchSelect(appId: String) {
        navState.update {
            val next = it.batchSelectedIds.toMutableSet()
            if (!next.add(appId)) next.remove(appId)
            it.copy(batchSelectedIds = next, batchQueueVisible = next.isNotEmpty())
        }
    }

    fun clearBatchSelection() { navState.update { it.copy(batchSelectedIds = emptySet(), batchQueueVisible = false) } }

    fun installBatchSelected() {
        val apps = uiState.value.batchSelectedIds.mapNotNull { uiState.value.appsById[it] }
        if (apps.isEmpty()) return
        navState.update { it.copy(batchQueueVisible = true) }
        viewModelScope.launch {
            installSequentially(apps)
            showToast("Cola de instalación terminada")
        }
    }

    fun installRestoredApps() {
        val apps = navState.value.restoreInstallOffer.mapNotNull { uiState.value.appsById[it] }
        navState.update { it.copy(restoreInstallOffer = emptyList()) }
        if (apps.isEmpty()) return
        viewModelScope.launch { installSequentially(apps) }
    }

    fun dismissSwitchToForkix() {
        navState.update { it.copy(pendingSwitchApp = null) }
    }

    fun confirmSwitchToForkix() {
        val app = navState.value.pendingSwitchApp ?: return
        navState.update { it.copy(pendingSwitchApp = null) }
        awaitingSwitchInstall = app
        val devicePkg = uiState.value.installedMatches.firstOrNull { it.app.id == app.id }?.devicePackageName
            ?: app.packageName
        if (devicePkg.isNotBlank()) {
            uninstallApp(devicePkg)
            showToast("Desinstala la app actual. Al terminar, FORKIX instalará su versión.")
        }
    }

    fun ignoreOtherSourceApp(packageName: String) {
        navState.update { it.copy(pendingSwitchApp = null) }
        freezeAppUpdates(packageName)
    }

    fun freezeAppUpdates(packageName: String) {
        viewModelScope.launch {
            prefs.setUpdateRule(com.forkix.app.engine.UpdateIgnorePolicy.Rule(packageName, frozen = true))
            refreshLocalDeviceState()
            showToast("Actualizaciones congeladas para esta app")
        }
    }

    fun skipAppVersion(packageName: String, version: String) {
        viewModelScope.launch {
            prefs.setUpdateRule(com.forkix.app.engine.UpdateIgnorePolicy.Rule(packageName, skippedVersion = version))
            refreshLocalDeviceState()
            showToast("Se saltará la versión $version")
        }
    }

    fun unfreezeAppUpdates(packageName: String) {
        viewModelScope.launch {
            prefs.setUpdateRule(com.forkix.app.engine.UpdateIgnorePolicy.Rule(packageName))
            refreshLocalDeviceState()
            showToast("La app volverá a recibir actualizaciones")
        }
    }

    fun toggleChargingOnly() {
        val next = !uiState.value.autoUpdatesChargingOnly
        viewModelScope.launch {
            prefs.setAutoUpdatesChargingOnly(next)
            UpdateCheckWorker.scheduleFromPreferences(getApplication(), replace = true)
            showToast(if (next) "Las actualizaciones automáticas solo correrán con el teléfono cargando" else "Las actualizaciones automáticas ya no exigen carga")
        }
    }

    fun addFdroidRepo(url: String, fingerprint: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isBlank()) {
            showToast("Escribe la URL del repositorio")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val entity = com.forkix.app.data.local.FdroidRepoEntity(
                url = clean,
                name = clean.substringAfterLast('/').ifBlank { clean },
                fingerprint = fingerprint.trim(),
                enabled = true,
            )
            dao.upsertFdroidRepo(entity)
            val result = com.forkix.app.data.fdroid.FdroidRepoSync.sync(dao, entity)
            result.onSuccess { showToast("Repositorio agregado ($it apps)") }
                .onFailure { showToast(it.message ?: "No se pudo leer el repositorio") }
        }
    }

    fun toggleFdroidRepo(repo: com.forkix.app.data.local.FdroidRepoEntity) {
        viewModelScope.launch { dao.upsertFdroidRepo(repo.copy(enabled = !repo.enabled)) }
    }

    fun removeFdroidRepo(repo: com.forkix.app.data.local.FdroidRepoEntity) {
        viewModelScope.launch {
            dao.clearCartridgeApps(repo.name)
            dao.deleteFdroidRepo(repo.url)
        }
    }

    fun submitReview(stars: Int, comment: String) {
        val app = uiState.value.detailApp ?: return
        viewModelScope.launch {
            val deviceId = prefs.getOrCreateDeviceReviewId()
            val ok = com.forkix.app.data.reviews.ReviewsClient.submit(app.id, stars, comment, deviceId)
            if (ok) {
                showToast("Reseña publicada")
                val reviews = com.forkix.app.data.reviews.ReviewsClient.fetchReviews(app.id)
                navState.update { it.copy(detailReviews = reviews, reviewsAvailable = reviews != null) }
            } else {
                showToast("No se pudo publicar la reseña")
            }
        }
    }

    fun explainPrivacy(app: ForkixAppItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val info = if (app.packageName.isNotBlank()) {
                com.forkix.app.engine.InstalledAppInspector.inspectInstalled(getApplication(), app.packageName)
            } else null
            val result = info?.privacy ?: com.forkix.app.engine.PrivacyScore.evaluate(0, emptyList())
            navState.update { it.copy(privacyExplain = com.forkix.app.engine.PrivacyScore.explanation(result), privacyGrades = it.privacyGrades + (app.id to result.label)) }
        }
    }

    fun runExternalScan() {
        navState.update { it.copy(externalScanRunning = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val catalog = uiState.value.allApps
            val catalogPkgs = catalog.map { it.packageName }.filter { it.isNotBlank() }.toSet()
            val scanned = com.forkix.app.engine.InstalledAppInspector.scanUserApps(getApplication(), catalogPkgs)
                .filter { !it.fromForkix }
            val mapped = scanned.map { info ->
                val alt = catalog.firstOrNull { app ->
                    app.replaces.any { it.equals(info.packageName, true) } ||
                        app.replacesLabel.contains(info.label, true)
                }
                info to alt
            }
            navState.update { it.copy(externalScanItems = mapped, externalScanRunning = false) }
        }
    }

    fun buildBackupPayloadJson(): String {
        val st = uiState.value
        val installed = st.installedMatches.map {
            com.forkix.app.data.backup.ForkixBackup.InstalledApp(
                appId = it.app.id,
                packageName = it.app.packageName,
                name = it.app.name,
                version = it.installedVersion,
            )
        }
        val payload = com.forkix.app.data.backup.ForkixBackup.Payload(
            exportedAt = System.currentTimeMillis(),
            installedApps = installed,
            bookmarks = st.bookmarks.toList(),
            wishlist = st.bookmarks.toList(),
            planAppIds = st.planItems.map { it.appId },
            completedAppIds = st.planItems.filter { it.completed }.map { it.appId },
            settings = com.forkix.app.data.backup.ForkixBackup.Settings(
                currency = st.currency,
                languageTag = st.languageTag,
                themeStyle = st.themeStyle.id,
                colorMode = st.colorMode.id,
                dynamicColor = st.dynamicColor,
                reducedMotion = st.reducedMotion,
                soundEffects = st.soundEffects,
                soundVolume = st.soundVolume,
                useShizuku = st.useShizuku,
                autoUpdatesEnabled = st.autoUpdatesEnabled,
                autoUpdateMorphe = st.autoUpdateMorphe,
                autoUpdatesWifiOnly = st.autoUpdatesWifiOnly,
                autoUpdatesChargingOnly = st.autoUpdatesChargingOnly,
                catalogAlertsEnabled = st.catalogAlertsEnabled,
                includeUnofficial = st.includeUnofficialInTotal,
                abiPreference = st.abiPreference.id,
            ),
        )
        return com.forkix.app.data.backup.ForkixBackup.encode(payload)
    }

    fun restoreBackupJson(raw: String) {
        viewModelScope.launch {
            runCatching {
                val payload = runCatching { com.forkix.app.data.backup.ForkixBackup.decode(raw) }.getOrElse {
                    val legacy = com.forkix.app.data.network.HttpClientProvider.json.decodeFromString<LocalBackupPayload>(raw)
                    com.forkix.app.data.backup.ForkixBackup.Payload(
                        bookmarks = legacy.bookmarks,
                        planAppIds = legacy.planAppIds,
                        completedAppIds = legacy.completedAppIds,
                    )
                }
                payload.bookmarks.forEach { dao.addBookmark(BookmarkEntity(it)) }
                payload.wishlist.forEach { dao.addBookmark(BookmarkEntity(it)) }
                dao.insertPlanItems(payload.planAppIds.map { id ->
                    PlanItemEntity(appId = id, completed = id in payload.completedAppIds)
                })
                val s = payload.settings
                if (s.languageTag.isNotBlank()) prefs.setLanguage(s.languageTag)
                if (s.currency.isNotBlank()) prefs.setCurrency(s.currency)
                prefs.setThemeStyle(s.themeStyle)
                prefs.setColorMode(s.colorMode)
                prefs.setDynamicColor(s.dynamicColor)
                prefs.setReducedMotion(s.reducedMotion)
                prefs.setSoundEffects(s.soundEffects)
                prefs.setSoundVolume(s.soundVolume)
                prefs.setUseShizuku(s.useShizuku)
                prefs.setAutoUpdatesEnabled(s.autoUpdatesEnabled)
                prefs.setAutoUpdateMorphe(s.autoUpdateMorphe)
                prefs.setAutoUpdatesWifiOnly(s.autoUpdatesWifiOnly)
                prefs.setAutoUpdatesChargingOnly(s.autoUpdatesChargingOnly)
                prefs.setCatalogAlertsEnabled(s.catalogAlertsEnabled)
                prefs.setIncludeUnofficial(s.includeUnofficial)
                prefs.setAbiPreference(s.abiPreference)
                val missing = payload.installedApps.map { it.appId }.filter { id ->
                    val app = uiState.value.appsById[id]
                    app != null && app.packageName !in uiState.value.installedPackageNames
                }
                navState.update { it.copy(restoreInstallOffer = missing) }
                showToast("Copia restaurada")
            }.onFailure {
                showToast("JSON de copia no válido")
            }
        }
    }

    private fun requestInstallUnchecked(app: ForkixAppItem, preferSystemUi: Boolean = false) {
        requestInstall(app, preferSystemUi)
    }

    private fun maybeWarnNewPermissions(app: ForkixAppItem): Boolean {
        val cached = downloader.findCachedApk(app.id) ?: return false
        if (app.packageName.isBlank() || app.packageName !in uiState.value.installedPackageNames) return false
        val incoming = com.forkix.app.engine.InstalledAppInspector.catalogPermissions(getApplication(), cached)
        val installed = com.forkix.app.engine.InstalledAppInspector.installedPermissions(getApplication(), app.packageName)
        val diff = com.forkix.app.engine.PermissionDiff.compare(installed, incoming)
        if (!diff.hasNewSensitive) return false
        navState.update {
            it.copy(
                pendingPermissionWarning = PermissionWarningPrompt(app, diff.newSensitive),
                pendingInstallAfterPermission = app,
            )
        }
        return true
    }

    private fun openSharedAppId(id: String) {
        if (id.isBlank()) return
        viewModelScope.launch {
            val app = uiState.value.allApps.firstOrNull { it.id == id }
                ?: repo.observeAllApps().first().firstOrNull { it.id == id }
            if (app != null) {
                selectTab(MainTab.HOME)
                openDetail(app, "deeplink")
            } else {
                showToast("Esa app no está en el catálogo")
            }
        }
    }

    private fun refreshRatingsAndDiscover() {
        viewModelScope.launch(Dispatchers.IO) {
            val ids = uiState.value.allApps.take(80).map { it.id }
            val ratings = com.forkix.app.data.reviews.ReviewsClient.fetchRatings(ids)
            val remote = runCatching {
                val bytes = com.forkix.app.data.network.HttpClientProvider.fetchWithFailover(
                    com.forkix.app.data.network.HttpClientProvider.DATA_MIRRORS,
                    "discover.json",
                )
                com.forkix.app.data.network.HttpClientProvider.json.decodeFromString<com.forkix.app.data.discover.DiscoverFeed>(bytes.decodeToString())
            }.getOrNull()
            val local = runCatching {
                val text = getApplication<Application>().assets.open("discover.json").bufferedReader().use { it.readText() }
                com.forkix.app.data.network.HttpClientProvider.json.decodeFromString<com.forkix.app.data.discover.DiscoverFeed>(text)
            }.getOrDefault(com.forkix.app.data.discover.DiscoverCatalog.FALLBACK)
            navState.update { it.copy(ratings = ratings, discoverFeed = remote ?: local) }
        }
    }

    private fun refreshPrivacyGrade(app: ForkixAppItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val info = if (app.packageName.isNotBlank() && app.packageName in uiState.value.installedPackageNames) {
                com.forkix.app.engine.InstalledAppInspector.inspectInstalled(getApplication(), app.packageName)
            } else null
            val grade = info?.privacy?.label ?: com.forkix.app.engine.PrivacyScore.evaluate(0, emptyList()).label
            navState.update { it.copy(privacyGrades = it.privacyGrades + (app.id to grade)) }
        }
    }

    fun prepareWhatsNewIfNeeded() {
        viewModelScope.launch {
            val seen = prefs.getLastSeenWhatsNewVersion()
            if (com.forkix.app.engine.WhatsNewPolicy.shouldShow(BuildConfig.VERSION_NAME, seen)) {
                val items = loadWhatsNewItems()
                navState.update { it.copy(showWhatsNew = true, whatsNewItems = items) }
            }
            refreshRatingsAndDiscover()
            autoCleanCacheIfNeeded()
        }
    }

    private fun loadWhatsNewItems(): List<String> = listOf(
        "Copia de seguridad y restauración de apps y ajustes.",
        "Reseñas y estrellas por app.",
        "Widget de actualizaciones pendientes.",
        "Historial de versiones y volver atrás.",
        "Repositorios externos F-Droid.",
        "Wi-Fi, carga y catálogo sin conexión.",
        "Puntaje de privacidad A-F.",
        "Alerta de permisos nuevos.",
        "Escaneo de apps instaladas fuera de FORKIX.",
        "Lista de deseos con aviso de versión nueva.",
        "Ignorar o congelar actualizaciones.",
        "Instalación en lote con cola visible.",
        "Compartir por QR o enlace.",
        "Verificación de integridad y sello Verificada.",
        "Limpieza de APK y caché.",
        "Pantalla Descubrir con colecciones temáticas.",
    )

    private suspend fun autoCleanCacheIfNeeded() {
        val dir = java.io.File(getApplication<Application>().cacheDir, "apks")
        val files = dir.listFiles()?.toList().orEmpty()
        val stale = com.forkix.app.engine.ApkCacheCleaner.collectDeletable(
            files = files,
            nowMs = System.currentTimeMillis(),
            maxAgeMs = 7L * 24 * 60 * 60 * 1000,
        )
        if (stale.isNotEmpty()) {
            val result = com.forkix.app.engine.ApkCacheCleaner.delete(stale)
            navState.update { it.copy(lastCleanupLabel = result.freedLabel) }
        }
    }
}
