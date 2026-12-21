package app.handset.store

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.rememberHazeState
import app.handset.store.ui.components.GlassNavTabSpec
import app.handset.store.ui.components.IosLiquidGlassNavBar
import app.handset.store.ui.components.LocalHazeState
import app.handset.store.ui.components.LocalLaunchApp
import app.handset.store.ui.components.LocalScreenBackdrop
import app.handset.store.ui.components.MorpheTabIcon
import app.handset.store.ui.screens.SettingsModalSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.handset.store.data.model.AppThemeStyle
import app.handset.store.data.model.CurrencyCatalog
import app.handset.store.data.model.LanguageCatalog
import app.handset.store.engine.AppInstallProgress
import app.handset.store.engine.ShizukuInstaller
import app.handset.store.ui.HandsetViewModel
import app.handset.store.ui.MainTab
import app.handset.store.ui.components.AnimatedOverlay
import app.handset.store.ui.components.GlassCircleButton
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HorizontalHairline
import app.handset.store.ui.components.LocalDockVisible
import app.handset.store.ui.components.LocalNavAnimatedScope
import app.handset.store.ui.components.LocalOpenDetailKey
import app.handset.store.ui.components.WavyDownloadBar
import app.handset.store.ui.components.LocalReducedMotion
import app.handset.store.ui.components.LocalSharedTransition
import app.handset.store.ui.screens.AppDetailScreen
import app.handset.store.ui.screens.HomeScreen
import app.handset.store.ui.screens.MorpheScreen
import app.handset.store.ui.screens.PlanScreen
import app.handset.store.ui.screens.RadarScreen
import app.handset.store.ui.screens.UpdatesScreen
import app.handset.store.ui.screens.UpgradeScreen
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetIcon
import app.handset.store.ui.theme.HandsetTheme
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.LocalStrings
import app.handset.store.ui.theme.NavIconKind
import app.handset.store.ui.scanner.DiagnosticSweepOverlay
import app.handset.store.ui.scanner.InspectOverlay
import app.handset.store.ui.scanner.ScanAndQuizOverlay
import app.handset.store.ui.scanner.ScanConfiguratorOverlay
import app.handset.store.ui.scanner.ThermalReceiptOverlay
import app.handset.store.ui.scanner.VirusTotalOverlay
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: HandsetViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = clear, navigationBarStyle = clear)
        vm.handleDeepLink(intent)

        setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            HandsetTheme(
                reducedMotion = state.reducedMotion,
                languageTag = state.languageTag,
                themeStyle = state.themeStyle,
            ) {
                CompositionLocalProvider(LocalHandsetSounds provides vm.sounds) {
                    HandsetRoot(vm) { highRefresh -> setHighRefreshRate(highRefresh) }
                }
            }
        }
        // Drop OS window background after first frame to eliminate full-screen overdraw
        window.decorView.post { window.setBackgroundDrawable(null) }
    }

    private fun setHighRefreshRate(enable: Boolean) {
        runCatching {
            val attrs = window.attributes
            @Suppress("DEPRECATION")
            val display = (if (Build.VERSION.SDK_INT >= 30) display else null) ?: windowManager.defaultDisplay
            val current = display?.mode
            val best = if (enable && display != null && current != null) {
                display.supportedModes
                    .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                    .maxByOrNull { it.refreshRate }
            } else null
            if (attrs.preferredDisplayModeId != (best?.modeId ?: 0)) {
                attrs.preferredDisplayModeId = best?.modeId ?: 0
                attrs.preferredRefreshRate = best?.refreshRate ?: 0f
                window.attributes = attrs
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        vm.handleDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshLocalDeviceState()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun HandsetRoot(
    vm: HandsetViewModel,
    onHighRefreshRate: (Boolean) -> Unit,
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val tabStateHolder = rememberSaveableStateHolder()
    val view = LocalView.current
    var showLocaleSetupModal by remember { mutableStateOf(false) }

    // Prevent Android system click SFX from doubling up when Handset hardware SFX are active
    SideEffect {
        view.isSoundEffectsEnabled = !state.soundEffects
    }

    LaunchedEffect(state.reducedMotion) {
        onHighRefreshRate(!state.reducedMotion)
    }

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2600L)
            vm.clearToast()
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.showOnboardingSetup, askedNotifications) {
        if (!state.showOnboardingSetup && !askedNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedNotifications = true
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                vm.refreshLocalDeviceState()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val hasAnyModal = state.showSettings ||
        state.showBeginnerTutorial ||
        state.inspectApp != null ||
        state.vtApp != null ||
        state.activeReceipt != null ||
        state.draftScanConfig != null ||
        state.activeScanSweep != null ||
        state.showScanSheet ||
        state.detailApp != null

    BackHandler(enabled = hasAnyModal) {
        when {
            state.showSettings -> vm.closeSettings()
            state.showBeginnerTutorial -> vm.dismissBeginnerTutorial()
            state.inspectApp != null -> vm.closeInspect()
            state.vtApp != null -> vm.closeVirusTotal()
            state.activeReceipt != null -> vm.closeReceiptAndCommitPlan()
            state.draftScanConfig != null -> vm.dismissDraftConfig()
            state.activeScanSweep != null -> vm.cancelScanSweep()
            state.showScanSheet -> vm.closeScanSheet()
            state.detailApp != null -> vm.closeDetail()
        }
    }

    var navShown by remember { mutableStateOf(true) }
    LaunchedEffect(state.activeTab, state.showBeginnerTutorial) { navShown = true }
    val hideOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -8f) navShown = false else if (available.y > 8f) navShown = true
                return Offset.Zero
            }
        }
    }

    val activeDetailKey = remember(state.detailApp?.id, state.detailOrigin) {
        state.detailApp?.let { "${state.detailOrigin ?: "app_icon"}:${it.id}" }
    }

    val screenBackdrop = rememberLayerBackdrop()
    val screenHaze = rememberHazeState()
    val useGlassBlur = state.themeStyle.usesGlassBlur
    val rootBg = if (state.themeStyle == AppThemeStyle.MATERIAL) Color(0xFF111318) else HandsetColors.BgChassis

    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransition provides this,
            LocalReducedMotion provides state.reducedMotion,
            LocalOpenDetailKey provides activeDetailKey,
            LocalDockVisible provides navShown,
            LocalLaunchApp provides vm::launchApp,
            LocalScreenBackdrop provides if (useGlassBlur) screenBackdrop else null,
            LocalHazeState provides if (useGlassBlur) screenHaze else null,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(rootBg),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(hideOnScroll),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (useGlassBlur) Modifier.layerBackdrop(screenBackdrop) else Modifier),
                    ) {
                        AnimatedContent(
                            targetState = state.activeTab,
                            transitionSpec = {
                                (fadeIn(HandsetMotion.fastEffects(state.reducedMotion)) +
                                    scaleIn(HandsetMotion.defaultSpatial(state.reducedMotion), initialScale = 0.985f)) togetherWith
                                    fadeOut(HandsetMotion.fastEffects(state.reducedMotion))
                            },
                            label = "tabSwap",
                        ) { tab ->
                            tabStateHolder.SaveableStateProvider(tab) {
                                when (tab) {
                                    MainTab.HOME -> HomeScreen(
                                        state = state,
                                        onOpenDetail = vm::openDetail,
                                        onInstall = vm::requestInstall,
                                        onCancelDownload = vm::cancelDownload,
                                        onCleanApks = vm::cleanDownloadedApks,
                                        onOpenScan = vm::startTotalAutoScan,
                                        onOpenPlan = { vm.selectTab(MainTab.PLAN) },
                                        onRefreshCatalog = vm::syncCatalog,
                                        onOpenSettings = vm::openSettings,
                                        onOpenReceipt = vm::reopenLastReceipt,
                                    )
                                    MainTab.MORPHE -> MorpheScreen(
                                        state = state,
                                        onOpenDetail = { app -> vm.openDetail(app, "morphe") },
                                        onInstall = vm::requestInstall,
                                        onCancelDownload = vm::cancelDownload,
                                        onSyncRepo = { vm.syncMorpheRepo(silent = false) },
                                        onChangeRepoSlug = vm::setMorpheRepoSlug,
                                        onDownloadAllMissing = vm::downloadAllMissingMorphe,
                                        onOpenSettings = vm::openSettings,
                                    )
                                    MainTab.UPGRADE -> UpgradeScreen(
                                        state = state,
                                        prices = vm.prices,
                                        collections = vm.collections,
                                        haptics = vm.haptics,
                                        hasTopOverlay = hasAnyModal,
                                        onOpenScan = vm::startTotalAutoScan,
                                        onOpenPlan = { vm.selectTab(MainTab.PLAN) },
                                        onReopenReceipt = vm::reopenLastReceipt,
                                        onOpenDetail = { app -> vm.openDetail(app, "upgrade") },
                                        onInstall = vm::requestInstall,
                                        onCancelDownload = vm::cancelDownload,
                                        onTogglePlan = vm::togglePlan,
                                        onLoadCollection = vm::loadStarterCollection,
                                        onOpenSettings = vm::openSettings,
                                    )
                                    MainTab.PLAN -> PlanScreen(
                                        state = state,
                                        prices = vm.prices,
                                        onOpenDetail = { app -> vm.openDetail(app, "plan_icon") },
                                        onToggleCompleted = vm::togglePlanCompleted,
                                        onRemoveFromPlan = vm::removeFromPlanWithUndo,
                                        onUndoRemove = vm::undoRemoveFromPlan,
                                        onInstall = vm::requestInstall,
                                        onCancelDownload = vm::cancelDownload,
                                        onExecutePlan = vm::executePlanBatch,
                                        onCancelAllDownloads = vm::cancelAllPlanDownloads,
                                        onReprintReceipt = vm::reopenLastReceipt,
                                        onOpenScan = vm::startTotalAutoScan,
                                        onExportObtainium = vm::exportObtainiumJson,
                                        onToast = vm::showToast,
                                        onOpenSettings = vm::openSettings,
                                    )
                                    MainTab.RADAR -> RadarScreen(
                                        state = state,
                                        discoveryPresets = vm.radarRepo.discoveryPresets,
                                        toAppItem = vm.radarRepo::toAppItem,
                                        onAddRepo = vm::addRadarRepo,
                                        onRefreshRadar = vm::refreshRadar,
                                        onTogglePreRelease = vm::toggleRadarPreRelease,
                                        onRemoveRepo = vm::removeRadarRepo,
                                        onOpenDetail = vm::openDetail,
                                        onInstall = vm::requestInstall,
                                        onCancelDownload = vm::cancelDownload,
                                        onOpenSettings = vm::openSettings,
                                    )
                                    MainTab.UPDATES -> UpdatesScreen(
                                        state = state,
                                        onCheckUpdates = vm::checkUpdates,
                                        onSyncCatalog = vm::syncCatalog,
                                        onInstall = vm::requestInstall,
                                        onUpdateAll = vm::updateAllBatch,
                                        onCancelUpdateAll = vm::cancelAllPlanDownloads,
                                        onCancelDownload = vm::cancelDownload,
                                        onOpenDetail = { app -> vm.openDetail(app, "upd_icon") },
                                        onToggleBookmark = vm::toggleBookmark,
                                        onAddCartridge = vm::addCartridge,
                                        onToggleCartridge = vm::toggleCartridge,
                                        onRemoveCartridge = vm::removeCartridge,
                                        onOpenManualQuiz = vm::openManualQuiz,
                                        onExportBackupJson = vm::exportLocalBackupJson,
                                        onToggleSoundEffects = vm::toggleSoundEffects,
                                        onSetSoundVolume = vm::setSoundVolume,
                                        onToggleSoundRespectSilent = vm::toggleSoundRespectSilent,
                                        onToggleSoundScrollTicks = vm::toggleSoundScrollTicks,
                                        onSetReducedMotion = vm::setReducedMotion,
                                        onToggleUseShizuku = vm::toggleUseShizuku,
                                        onCleanApks = vm::cleanDownloadedApks,
                                        onSaveVirusTotalApiKey = vm::saveVirusTotalApiKey,
                                        onOpenLanguageCurrency = { showLocaleSetupModal = true },
                                        onOpenSettings = vm::openSettings,
                                    )
                                }
                            }
                        }
                    }

                    // True optical Liquid Glass floating 6-tab navigation bar (auto-switches to Normal/Material)
                    FloatingPillDock(
                        activeTab = state.activeTab,
                        remainingCount = state.remainingUnswappedCount,
                        updateCount = state.actionableUpdateCount,
                        shown = navShown,
                        reducedMotion = state.reducedMotion,
                        screenBackdrop = if (useGlassBlur) screenBackdrop else null,
                        onSelect = vm::selectTab,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                // App detail sheet
                AnimatedOverlay(value = state.detailApp) { app ->
                    val origin = state.detailOrigin ?: "app_icon"
                    val trackAction: (() -> Unit)? = if (app.repoSlug.isNotBlank() && !app.id.startsWith("radar:") && !app.id.startsWith("orbit:")) {
                        {
                            vm.addRadarRepo(
                                rawUrl = app.repoSlug,
                                customName = app.name.removeSuffix("*"),
                                customPackage = app.packageName,
                                includePre = false,
                            )
                        }
                    } else null

                    AppDetailScreen(
                        app = app,
                        sharedOrigin = origin,
                        remoteDetail = state.detailRemote,
                        priceEntry = app.savingsKey?.let { vm.prices[it] },
                        currency = state.currency,
                        inPlan = state.planItems.any { it.appId == app.id },
                        bookmarked = app.id in state.bookmarks,
                        isInstalled = app.packageName in state.installedPackageNames,
                        installedVersion = state.installedVersionsByPackage[app.packageName],
                        progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle,
                        onBack = vm::closeDetail,
                        onToggleBookmark = { vm.toggleBookmark(app.id) },
                        onTogglePlan = { vm.togglePlan(app.id) },
                        onInstall = { vm.requestInstall(app) },
                        onOpenApp = { vm.launchApp(app.packageName) },
                        onUninstall = { vm.uninstallApp(app.packageName) },
                        onOpenAppInfo = { vm.openAppSettings(app.packageName) },
                        onCancelDownload = { vm.cancelDownload(app.id) },
                        onOpenVirusTotal = { vm.openVirusTotal(app) },
                        onOpenInspect = { vm.openInspect(app) },
                        onTrackRadar = trackAction,
                        onToast = vm::showToast,
                    )
                }

                // Offline APK inspector
                AnimatedOverlay(value = state.inspectApp) { target ->
                    InspectOverlay(
                        app = target,
                        repo = vm.repo,
                        downloader = vm.downloader,
                        onClose = vm::closeInspect,
                    )
                }

                // VirusTotal check sheet
                AnimatedOverlay(value = state.vtApp) { vtApp ->
                    VirusTotalOverlay(
                        app = vtApp,
                        savedApiKey = state.virusTotalApiKey,
                        repo = vm.repo,
                        downloader = vm.downloader,
                        haptics = vm.haptics,
                        reducedMotion = state.reducedMotion,
                        onSaveApiKey = vm::saveVirusTotalApiKey,
                        onClose = vm::closeVirusTotal,
                        onToast = vm::showToast,
                    )
                }

                // Installed-app scan progress
                AnimatedOverlay(value = state.activeScanSweep) { report ->
                    DiagnosticSweepOverlay(
                        report = report,
                        haptics = vm.haptics,
                        reducedMotionPref = state.reducedMotion,
                        onSweepComplete = vm::onDiagnosticSweepComplete,
                    )
                }

                // Manual replacement quiz
                AnimatedVisibility(
                    visible = state.showScanSheet,
                    enter = fadeIn(HandsetMotion.fastEffects(state.reducedMotion)) +
                        slideInVertically(HandsetMotion.defaultSpatial(state.reducedMotion)) { it / 12 },
                    exit = fadeOut(HandsetMotion.fastEffects(state.reducedMotion)) +
                        slideOutVertically(HandsetMotion.defaultSpatial(state.reducedMotion)) { it / 14 },
                ) {
                    ScanAndQuizOverlay(
                        initialQuiz = state.lastQuiz,
                        haptics = vm.haptics,
                        reducedMotion = state.reducedMotion,
                        onSubmitQuiz = vm::submitQuiz,
                        onClose = vm::closeScanSheet,
                    )
                }

                // Scan review configurator
                AnimatedOverlay(value = state.draftScanConfig) { draft ->
                    ScanConfiguratorOverlay(
                        draft = draft,
                        haptics = vm.haptics,
                        reducedMotion = state.reducedMotion,
                        onToggleKeep = vm::toggleDraftKeep,
                        onSelectOption = vm::selectDraftOption,
                        onToggleCurrency = vm::toggleDraftPreviewCurrency,
                        onFinalizePrintReceipt = vm::finalizeDraftReceipt,
                        onDismiss = vm::dismissDraftConfig,
                    )
                }

                // Summary receipt modal
                AnimatedOverlay(value = state.activeReceipt) { receipt ->
                    ThermalReceiptOverlay(
                        receipt = receipt,
                        prices = vm.prices,
                        animateOnOpen = state.animateReceipt,
                        haptics = vm.haptics,
                        reducedMotionPref = state.reducedMotion,
                        onToggleLine = vm::toggleReceiptLine,
                        onSelectAlternative = vm::selectReceiptAlternative,
                        onToggleUnofficialInTotal = vm::toggleIncludeUnofficial,
                        onShareList = {
                            vm.closeReceiptAndCommitPlan()
                            vm.selectTab(MainTab.PLAN)
                        },
                        onClose = vm::closeReceiptAndCommitPlan,
                        onToast = vm::showToast,
                    )
                }

                // Interactive 6-tab page-by-page Beginner Tour floating over the live pages
                AnimatedVisibility(
                    visible = state.showBeginnerTutorial && !state.showOnboardingSetup,
                    enter = fadeIn(HandsetMotion.fastEffects(state.reducedMotion)) +
                        slideInVertically(HandsetMotion.defaultSpatial(state.reducedMotion)) { it / 4 },
                    exit = fadeOut(HandsetMotion.fastEffects(state.reducedMotion)) +
                        slideOutVertically(HandsetMotion.fastEffects(state.reducedMotion)) { it / 4 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 104.dp, start = 16.dp, end = 16.dp),
                ) {
                    val str = LocalStrings.current
                    var tourStep by rememberSaveable(state.showBeginnerTutorial) { mutableIntStateOf(0) }
                    val tourSteps = remember(str) {
                        listOf(
                            Triple(MainTab.HOME, Icons.Rounded.Search, str.tutorialStep1Title to str.tutorialStep1Body),
                            Triple(MainTab.MORPHE, MorpheTabIcon, str.tutorialStepMorpheTitle to str.tutorialStepMorpheBody),
                            Triple(MainTab.UPGRADE, Icons.Rounded.Shield, str.tutorialStep2Title to str.tutorialStep2Body),
                            Triple(MainTab.PLAN, Icons.Rounded.Checklist, str.tutorialStepPlanTitle to str.tutorialStepPlanBody),
                            Triple(MainTab.RADAR, Icons.Rounded.Radar, str.tutorialStep4Title to str.tutorialStep4Body),
                            Triple(MainTab.UPDATES, Icons.Rounded.SystemUpdate, str.tutorialStep3Title to str.tutorialStep3Body),
                        )
                    }
                    val safeIdx = tourStep.coerceIn(0, tourSteps.lastIndex)
                    val (targetTab, stepIcon, titleAndBody) = tourSteps[safeIdx]
                    LaunchedEffect(state.showBeginnerTutorial, safeIdx) {
                        if (state.showBeginnerTutorial && state.activeTab != targetTab) {
                            vm.selectTab(targetTab)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xF01C1C20))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(HandsetColors.SignalOrange.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(stepIcon, contentDescription = null, tint = HandsetColors.SignalOrange, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = "${str.tutorialBadge} · ${safeIdx + 1}/${tourSteps.size}",
                                    style = HandsetType.Telemetry,
                                    color = HandsetColors.SignalOrange,
                                )
                            }
                            Text(
                                text = str.tutorialSkip,
                                style = HandsetType.BodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = HandsetColors.InkSecondary,
                                modifier = Modifier.clickable { vm.dismissBeginnerTutorial() },
                            )
                        }

                        Text(
                            text = titleAndBody.first,
                            style = HandsetType.CardTitle.copy(fontSize = 18.sp),
                            color = HandsetColors.InkPrimary,
                        )
                        Text(
                            text = titleAndBody.second,
                            style = HandsetType.BodySmall.copy(fontSize = 13.5.sp),
                            color = HandsetColors.InkSecondary,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                repeat(tourSteps.size) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .height(6.dp)
                                            .width(if (idx == safeIdx) 18.dp else 6.dp)
                                            .clip(CircleShape)
                                            .background(if (idx == safeIdx) HandsetColors.SignalOrange else HandsetColors.BorderActive)
                                            .clickable { tourStep = idx },
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (safeIdx > 0) {
                                    HardwareKeyButton(
                                        label = str.backLabel,
                                        tone = HardwareKeyTone.MUTED,
                                        minHeight = 38.dp,
                                        onClick = { tourStep = safeIdx - 1 },
                                    )
                                }
                                HardwareKeyButton(
                                    label = if (safeIdx < tourSteps.lastIndex) str.tutorialNext else str.tutorialDone,
                                    tone = HardwareKeyTone.PRIMARY_ORANGE,
                                    minHeight = 38.dp,
                                    onClick = {
                                        if (safeIdx < tourSteps.lastIndex) tourStep = safeIdx + 1
                                        else vm.dismissBeginnerTutorial()
                                    },
                                )
                            }
                        }
                    }
                }

                // Hardware Toast Banner
                AnimatedVisibility(
                    visible = state.toastMessage != null,
                    enter = fadeIn(HandsetMotion.fastEffects(state.reducedMotion)) +
                        slideInVertically(HandsetMotion.defaultSpatial(state.reducedMotion)) { it } +
                        scaleIn(HandsetMotion.fastSpatial(state.reducedMotion), initialScale = 0.92f),
                    exit = fadeOut(HandsetMotion.fastEffects(state.reducedMotion)) +
                        slideOutVertically(HandsetMotion.defaultSpatial(state.reducedMotion)) { it } +
                        scaleOut(HandsetMotion.fastSpatial(state.reducedMotion), targetScale = 0.92f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 102.dp, start = 20.dp, end = 20.dp),
                ) {
                    state.toastMessage?.let { msg ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xEB222226))
                                .border(0.5.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text(msg, color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }

    // Grouped iOS Expandable Settings Modal Sheet
    SettingsModalSheet(
        visible = state.showSettings,
        state = state,
        onDismiss = vm::closeSettings,
        onSelectLanguage = vm::setLanguage,
        onSelectCurrency = vm::setCurrency,
        onSelectThemeStyle = vm::setThemeStyle,
        onSelectAbiPreference = vm::setAbiPreference,
        onToggleSound = vm::toggleSoundEffects,
        onToggleReducedMotion = { vm.setReducedMotion(!state.reducedMotion) },
        onToggleShizuku = vm::toggleUseShizuku,
        onToggleIncludeUnofficial = vm::toggleIncludeUnofficial,
        onCleanApks = {
            vm.cleanDownloadedApks()
            vm.closeSettings()
        },
        onSetVtKey = vm::saveVirusTotalApiKey,
        onOpenGuide = vm::openBeginnerTutorial,
        onOpenFeedback = vm::openManualFeedback,
    )

    // One-time Unofficial Warning Bottom Sheet
    state.pendingUnofficialApp?.let { pending ->
        ModalBottomSheet(
            onDismissRequest = vm::dismissUnofficialInstall,
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(topStart = HandsetDimens.CardRadius, topEnd = HandsetDimens.CardRadius),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("▲ UNOFFICIAL CLIENT WARNING", style = HandsetType.Telemetry, color = HandsetColors.TrustUnofficial)
                Spacer(Modifier.height(8.dp))
                Text(pending.name, style = HandsetType.ScreenTitle, color = HandsetColors.InkPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "This app is patched or community-maintained and is NOT distributed by the original developer. Handset never hosts installers and does not guarantee safety for Unofficial apps.",
                    style = HandsetType.BodySmall,
                    color = HandsetColors.InkSecondary,
                )
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HardwareKeyButton(
                        label = "CANCEL",
                        tone = HardwareKeyTone.MUTED,
                        modifier = Modifier.weight(1f),
                        minHeight = 44.dp,
                        onClick = vm::dismissUnofficialInstall,
                    )
                    HardwareKeyButton(
                        label = "CONTINUE INSTALL",
                        tone = HardwareKeyTone.PRIMARY_ORANGE,
                        modifier = Modifier.weight(1.4f),
                        minHeight = 44.dp,
                        onClick = vm::confirmUnofficialInstall,
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Post-Install APK Cleanup Dialog
    state.pendingApkCleanup?.let { prompt ->
        val mbText = String.format(java.util.Locale.US, "%.1f", prompt.sizeBytes / (1024f * 1024f))
        AlertDialog(
            onDismissRequest = vm::dismissDeleteDownloadedApk,
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(HandsetDimens.CardRadius),
            title = {
                Text(
                    "Remove installer APK?",
                    style = HandsetType.CardTitle,
                    color = HandsetColors.InkPrimary,
                )
            },
            text = {
                Text(
                    "The APK file for ${prompt.appName} ($mbText MB) is no longer needed after installation. Remove it from storage?",
                    style = HandsetType.BodySmall,
                    color = HandsetColors.InkSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = vm::confirmDeleteDownloadedApk) {
                    Text("DELETE APK", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissDeleteDownloadedApk) {
                    Text("KEEP FOR NOW", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
                }
            },
        )
    }

    // Orion-style Per-Download Architecture Picker (shown on fresh install when multiple ABIs exist)
    state.pendingAbiPick?.let { pick ->
        val str = LocalStrings.current
        ModalBottomSheet(
            onDismissRequest = vm::dismissAbiPick,
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${pick.app.name.removeSuffix("*")} · ${str.abiPreferenceLabel}",
                    style = HandsetType.CardTitle.copy(fontSize = 19.sp),
                    color = HandsetColors.InkPrimary,
                )
                val firstTag = pick.variants.firstOrNull()?.versionTag.orEmpty()
                if (firstTag.isNotBlank()) {
                    Text(
                        text = "$firstTag · ${pick.variants.firstOrNull()?.hostLabel.orEmpty()}",
                        style = HandsetType.BodySmall,
                        color = HandsetColors.InkSecondary,
                    )
                }
                Spacer(Modifier.height(2.dp))
                pick.variants.forEachIndexed { idx, variant ->
                    val isRecommended = idx == 0
                    val sizeText = if (variant.sizeBytes > 0L) {
                        String.format(java.util.Locale.US, "%.1f MB", variant.sizeBytes / (1024f * 1024f))
                    } else {
                        "APK"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isRecommended) HandsetColors.SignalOrange.copy(alpha = 0.16f) else HandsetColors.BgElevated,
                            )
                            .border(
                                width = if (isRecommended) 1.dp else 0.5.dp,
                                color = if (isRecommended) HandsetColors.SignalOrange else HandsetColors.BorderHairline,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable { vm.confirmAbiPick(variant) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = variant.abiMatch.ifBlank { "universal" },
                                    style = HandsetType.CardTitle.copy(fontSize = 15.5.sp),
                                    color = Color.White,
                                )
                                if (isRecommended) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFF30D158).copy(alpha = 0.22f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = str.abiRecommendedBadge,
                                            style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                                            color = Color(0xFF30D158),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = variant.assetName,
                                style = HandsetType.MonoData.copy(fontSize = 11.5.sp),
                                color = HandsetColors.InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = sizeText,
                            style = HandsetType.Telemetry,
                            color = if (isRecommended) HandsetColors.SignalOrange else HandsetColors.InkSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    // Actionable Install / Update Error & Signature Conflict Dialog
    state.installIssuePrompt?.let { issue ->
        val str = LocalStrings.current
        AlertDialog(
            onDismissRequest = vm::dismissInstallIssue,
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(HandsetDimens.CardRadius),
            title = {
                Text(
                    issue.appName,
                    style = HandsetType.CardTitle,
                    color = HandsetColors.InkPrimary,
                )
            },
            text = {
                Text(
                    issue.message,
                    style = HandsetType.BodySmall,
                    color = HandsetColors.InkSecondary,
                )
            },
            confirmButton = {
                if (issue.isSignatureConflict && issue.packageName.isNotBlank()) {
                    TextButton(onClick = vm::uninstallAndPrepareReinstall) {
                        Text(str.reinstallCleanAction, style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                    }
                } else if (issue.app != null && issue.hasCachedApk) {
                    TextButton(onClick = vm::retryIssueWithSystemInstaller) {
                        Text(str.openInstallerAction, style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                    }
                } else {
                    TextButton(onClick = vm::dismissInstallIssue) {
                        Text("OK", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (issue.isSignatureConflict && issue.app != null && issue.hasCachedApk) {
                        TextButton(onClick = vm::retryIssueWithSystemInstaller) {
                            Text(str.openInstallerAction, style = HandsetType.Telemetry, color = HandsetColors.AccentBlue)
                        }
                    }
                    TextButton(onClick = vm::dismissInstallIssue) {
                        Text(str.cancelLabel, style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
                    }
                }
            },
        )
    }

    // First-run Language, Currency & Theme setup sheet (or opened from Settings/Tools)
    if (state.showOnboardingSetup || showLocaleSetupModal) {
        val str = LocalStrings.current
        var selectedLang by remember(state.languageTag) { mutableStateOf(state.languageTag) }
        var selectedCurrency by remember(state.currency) { mutableStateOf(state.currency) }
        var selectedTheme by remember(state.themeStyle) { mutableStateOf(state.themeStyle) }
        var currencyQuery by remember { mutableStateOf("") }
        val orderedCurrencies = remember(state.currency) {
            CurrencyCatalog.orderedForSelection(state.currency)
        }
        val filteredCurrencies = remember(currencyQuery, orderedCurrencies) {
            val q = currencyQuery.trim().lowercase()
            if (q.isEmpty()) orderedCurrencies
            else orderedCurrencies.filter {
                it.code.lowercase().contains(q) ||
                    it.name.lowercase().contains(q) ||
                    it.country.lowercase().contains(q)
            }
        }
        ModalBottomSheet(
            onDismissRequest = {
                if (showLocaleSetupModal) showLocaleSetupModal = false
                else vm.completeOnboardingSetup(selectedLang, selectedCurrency, selectedTheme)
            },
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(str.welcomeTitle, style = HandsetType.ScreenTitle.copy(fontSize = 24.sp), color = HandsetColors.InkPrimary)
                Text(str.welcomeSubtitle, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)

                Text(str.languageLabel, style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LanguageCatalog.SUPPORTED, key = { it.tag }) { lang ->
                        val active = lang.tag == selectedLang
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(if (active) HandsetColors.SignalOrange else HandsetColors.BgElevated)
                                .border(0.5.dp, if (active) Color.White.copy(alpha = 0.25f) else HandsetColors.BorderHairline, CircleShape)
                                .clickable { selectedLang = lang.tag }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = lang.nativeName,
                                style = HandsetType.BodySmall.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                                color = Color.White,
                            )
                        }
                    }
                }

                Text("${str.currencyLabel} · $selectedCurrency", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(HandsetColors.BgWell)
                        .border(0.5.dp, HandsetColors.BorderActive, CircleShape)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (currencyQuery.isEmpty()) {
                        Text("Search currency or country (USD, INR, EUR…)", style = HandsetType.BodySmall, color = HandsetColors.InkTelemetry)
                    }
                    BasicTextField(
                        value = currencyQuery,
                        onValueChange = { currencyQuery = it },
                        singleLine = true,
                        textStyle = HandsetType.BodySmall.copy(color = HandsetColors.InkPrimary),
                        cursorBrush = SolidColor(HandsetColors.SignalOrange),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filteredCurrencies, key = { it.code }) { cur ->
                        val active = cur.code == selectedCurrency
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(if (active) HandsetColors.SignalOrange else HandsetColors.BgElevated)
                                .border(0.5.dp, if (active) Color.White.copy(alpha = 0.25f) else HandsetColors.BorderHairline, CircleShape)
                                .clickable { selectedCurrency = cur.code }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${cur.code} · ${cur.symbol.trim()}",
                                style = HandsetType.BodySmall.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                                color = Color.White,
                            )
                        }
                    }
                }

                Text(str.themeLabel, style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                val themeChoices = remember(str) {
                    listOf(
                        Triple(AppThemeStyle.LIQUID_GLASS, str.themeLiquidGlass, "Glass"),
                        Triple(AppThemeStyle.NORMAL, str.themeNormal, "Fast"),
                        Triple(AppThemeStyle.MATERIAL, str.themeMaterial, "M3"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    themeChoices.forEach { (style, title, tag) ->
                        val active = selectedTheme == style
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) HandsetColors.SignalOrange.copy(alpha = 0.22f) else HandsetColors.BgElevated)
                                .border(
                                    1.dp,
                                    if (active) HandsetColors.SignalOrange else HandsetColors.BorderHairline,
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable {
                                    selectedTheme = style
                                    vm.setThemeStyle(style)
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = title,
                                style = HandsetType.BodySmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tag,
                                style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                                color = if (active) HandsetColors.SignalOrange else HandsetColors.InkSecondary,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                HardwareKeyButton(
                    label = str.continueLabel,
                    tone = HardwareKeyTone.PRIMARY_ORANGE,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 46.dp,
                    onClick = {
                        vm.completeOnboardingSetup(selectedLang, selectedCurrency, selectedTheme)
                        showLocaleSetupModal = false
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (state.showOnboardingScanPrompt && !state.showOnboardingSetup && !state.showBeginnerTutorial) {
        val str = LocalStrings.current
        AlertDialog(
            onDismissRequest = vm::dismissOnboardingScanPrompt,
            containerColor = HandsetColors.BgSurface,
            title = {
                Text(str.scanPromptTitle, style = HandsetType.CardTitle, color = HandsetColors.InkPrimary)
            },
            text = {
                Text(
                    str.scanPromptBody,
                    style = HandsetType.BodySmall,
                    color = HandsetColors.InkSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = vm::acceptOnboardingScanPrompt) {
                    Text(str.scanNowLabel, style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissOnboardingScanPrompt) {
                    Text(str.laterLabel, style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
                }
            },
        )
    }

    // Immediate Self-Update Prompt on launch
    state.selfUpdatePrompt?.let { upd ->
        val dl = state.downloadStates[upd.app.id] ?: AppInstallProgress.Idle
        ModalBottomSheet(
            onDismissRequest = vm::dismissSelfUpdatePrompt,
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("UPDATE AVAILABLE", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                Text(
                    "Handset Store ${upd.latestVersion}",
                    style = HandsetType.ScreenTitle.copy(fontSize = 24.sp),
                    color = HandsetColors.InkPrimary,
                )
                Text(
                    "Installed: v${upd.installedVersion} → New: ${upd.latestVersion}",
                    style = HandsetType.MonoData,
                    color = HandsetColors.InkSecondary,
                )
                if (upd.releaseNotes.isNotBlank()) {
                    Text(
                        text = upd.releaseNotes.lines().take(6).joinToString("\n"),
                        style = HandsetType.BodySmall,
                        color = HandsetColors.InkSecondary,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (dl.isActiveDownload) {
                    val frac = if (dl is AppInstallProgress.Downloading && dl.totalBytes > 0L) dl.fraction else null
                    WavyDownloadBar(
                        label = "Downloading ${upd.latestVersion}…",
                        fraction = frac,
                        onCancel = { vm.cancelDownload(upd.app.id) },
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HardwareKeyButton(
                            label = "Later",
                            tone = HardwareKeyTone.MUTED,
                            modifier = Modifier.weight(1f),
                            minHeight = 44.dp,
                            onClick = vm::dismissSelfUpdatePrompt,
                        )
                        HardwareKeyButton(
                            label = "Update Now",
                            tone = HardwareKeyTone.PRIMARY_ORANGE,
                            modifier = Modifier.weight(1.4f),
                            minHeight = 44.dp,
                            onClick = vm::installSelfUpdate,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Optional Feedback Prompt after 3+ launches or via Settings -> Send Feedback
    state.feedbackPrompt?.let { fp ->
        val fbStr = LocalStrings.current
        var draftFeedback by remember(fp.config.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = vm::dismissFeedbackPrompt,
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = if (fp.isManual) fbStr.sendFeedback else fp.config.title,
                    style = HandsetType.CardTitle,
                    color = HandsetColors.InkPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(fp.config.question, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                    OutlinedTextField(
                        value = draftFeedback,
                        onValueChange = { draftFeedback = it },
                        placeholder = { Text(fbStr.feedbackHint, color = HandsetColors.InkTelemetry) },
                        singleLine = false,
                        maxLines = 4,
                        enabled = !fp.submitting,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HandsetColors.SignalOrange,
                            unfocusedBorderColor = HandsetColors.BorderActive,
                            focusedTextColor = HandsetColors.InkPrimary,
                            unfocusedTextColor = HandsetColors.InkPrimary,
                            focusedContainerColor = HandsetColors.BgWell,
                            unfocusedContainerColor = HandsetColors.BgWell,
                        ),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp),
                    )
                    if (!fp.error.isNullOrBlank()) {
                        Text(fp.error, style = HandsetType.MonoData, color = HandsetColors.DangerLocked)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !fp.submitting,
                    onClick = { vm.submitFeedback(draftFeedback) },
                ) {
                    Text(
                        text = if (fp.submitting) fbStr.feedbackSending else fbStr.feedbackSend,
                        style = HandsetType.Telemetry,
                        color = HandsetColors.SignalOrange,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !fp.submitting,
                    onClick = vm::dismissFeedbackPrompt,
                ) {
                    Text(
                        text = if (fp.isManual) fbStr.cancelLabel else fbStr.feedbackSkip,
                        style = HandsetType.Telemetry,
                        color = HandsetColors.InkSecondary,
                    )
                }
            },
        )
    }

    // Shared Plan Deep-Link Preview
    state.sharedPlanPreview?.let { sharedApps ->
        AlertDialog(
            onDismissRequest = vm::dismissSharedPlan,
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(HandsetDimens.CardRadius),
            title = { Text("Shared Upgrade Plan · ${sharedApps.size} Swaps", style = HandsetType.CardTitle, color = HandsetColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sharedApps.forEach { a ->
                        Text("${a.replacesLabel} → ${a.name}", style = HandsetType.MonoData, color = HandsetColors.InkPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.importSharedPlan(sharedApps) }) {
                    Text("LOAD INTO MY PHONE", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissSharedPlan) {
                    Text("DISMISS", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingPillDock(
    activeTab: MainTab,
    remainingCount: Int,
    updateCount: Int,
    shown: Boolean,
    reducedMotion: Boolean,
    screenBackdrop: Backdrop?,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val drop by animateFloatAsState(
        targetValue = if (shown) 0f else 1f,
        animationSpec = HandsetMotion.defaultSpatial(reducedMotion),
        label = "dockDrop",
    )
    val density = LocalDensity.current
    val navInsetPx = WindowInsets.navigationBars.getBottom(density)
    val str = LocalStrings.current
    val tabSpecs = remember(str, remainingCount, updateCount) {
        listOf(
            GlassNavTabSpec(MainTab.HOME, str.tabStore, Icons.Rounded.Apps),
            GlassNavTabSpec(MainTab.MORPHE, str.tabMorphe, MorpheTabIcon),
            GlassNavTabSpec(MainTab.UPGRADE, str.tabUpgrade, Icons.Rounded.Shield),
            GlassNavTabSpec(MainTab.PLAN, str.tabPlan, Icons.Rounded.Checklist, badgeCount = remainingCount),
            GlassNavTabSpec(MainTab.RADAR, str.tabRadar, Icons.Rounded.Radar),
            GlassNavTabSpec(MainTab.UPDATES, str.tabUpdates, Icons.Rounded.SystemUpdate, badgeCount = updateCount),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .graphicsLayer {
                translationY = drop * (size.height + navInsetPx + 28.dp.toPx())
            },
        contentAlignment = Alignment.Center,
    ) {
        IosLiquidGlassNavBar(
            tabs = tabSpecs,
            selected = activeTab,
            onSelect = onSelect,
            screenBackdrop = screenBackdrop,
        )
    }
}
