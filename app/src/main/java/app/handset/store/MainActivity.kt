package app.handset.store

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.handset.store.engine.AppInstallProgress
import app.handset.store.engine.ShizukuInstaller
import app.handset.store.ui.HandsetViewModel
import app.handset.store.ui.MainTab
import app.handset.store.ui.components.AnimatedOverlay
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HorizontalHairline
import app.handset.store.ui.components.LocalDockVisible
import app.handset.store.ui.components.LocalNavAnimatedScope
import app.handset.store.ui.components.LocalOpenDetailKey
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
            HandsetTheme(reducedMotion = state.reducedMotion) {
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

    val hasAnyModal = state.showSettings ||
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
    LaunchedEffect(state.activeTab) { navShown = true }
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

    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransition provides this,
            LocalReducedMotion provides state.reducedMotion,
            LocalOpenDetailKey provides activeDetailKey,
            LocalDockVisible provides navShown,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(HandsetColors.BgChassis),
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    topBar = {
                        Column(modifier = Modifier.statusBarsPadding()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(HandsetDimens.TopBarHeight)
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = buildAnnotatedString {
                                        append("handset")
                                        withStyle(SpanStyle(color = HandsetColors.SignalOrange)) {
                                            append(".")
                                        }
                                    },
                                    style = HandsetType.ScreenTitle.copy(fontSize = 22.sp),
                                    color = HandsetColors.InkPrimary,
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (state.leftoverApkCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                                .background(HandsetColors.BgSurface)
                                                .border(
                                                    1.dp,
                                                    HandsetColors.SignalOrange.copy(alpha = 0.65f),
                                                    RoundedCornerShape(HandsetDimens.KeyRadius),
                                                )
                                                .clickable { vm.cleanDownloadedApks() },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            HandsetIcon(
                                                kind = NavIconKind.CLEANER,
                                                tint = HandsetColors.SignalOrange,
                                                size = 16.dp,
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                            .background(HandsetColors.BgSurface)
                                            .border(
                                                1.dp,
                                                HandsetColors.BorderHairline,
                                                RoundedCornerShape(HandsetDimens.KeyRadius),
                                            )
                                            .clickable { vm.openSettings() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        HandsetIcon(
                                            kind = NavIconKind.SETTINGS,
                                            tint = HandsetColors.InkSecondary,
                                            size = 16.dp,
                                        )
                                    }
                                }
                            }
                            HorizontalHairline()
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = innerPadding.calculateTopPadding())
                            .nestedScroll(hideOnScroll),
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
                                    )
                                    MainTab.MORPHE -> MorpheScreen(
                                        state = state,
                                        onOpenDetail = { app -> vm.openDetail(app, "morphe") },
                                        onInstall = vm::requestInstall,
                                        onCancelDownload = vm::cancelDownload,
                                        onSyncRepo = { vm.syncMorpheRepo(silent = false) },
                                        onChangeRepoSlug = vm::setMorpheRepoSlug,
                                        onDownloadAllMissing = vm::downloadAllMissingMorphe,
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
                                        onReprintReceipt = vm::reopenLastReceipt,
                                        onOpenScan = vm::startTotalAutoScan,
                                        onExportObtainium = vm::exportObtainiumJson,
                                        onToast = vm::showToast,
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
                                    )
                                    MainTab.UPDATES -> UpdatesScreen(
                                        state = state,
                                        onCheckUpdates = vm::checkUpdates,
                                        onSyncCatalog = vm::syncCatalog,
                                        onInstall = vm::requestInstall,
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
                                    )
                                }
                            }
                        }

                        // Floating pill dock (slides down on scroll)
                        FloatingPillDock(
                            activeTab = state.activeTab,
                            remainingCount = state.remainingUnswappedCount,
                            updateCount = state.actionableUpdateCount,
                            shown = navShown,
                            reducedMotion = state.reducedMotion,
                            onSelect = vm::selectTab,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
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
                        progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle,
                        onBack = vm::closeDetail,
                        onToggleBookmark = { vm.toggleBookmark(app.id) },
                        onTogglePlan = { vm.togglePlan(app.id) },
                        onInstall = { vm.requestInstall(app) },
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
                        onToggleCurrency = vm::toggleCurrency,
                        onFinalizePrintReceipt = vm::finalizeDraftReceipt,
                        onDismiss = vm::dismissDraftConfig,
                    )
                }

                // Summary receipt modal
                AnimatedOverlay(value = state.activeReceipt) { receipt ->
                    ThermalReceiptOverlay(
                        receipt = receipt,
                        animateOnOpen = state.animateReceipt,
                        haptics = vm.haptics,
                        reducedMotionPref = state.reducedMotion,
                        onToggleLine = vm::toggleReceiptLine,
                        onSelectAlternative = vm::selectReceiptAlternative,
                        onToggleCurrency = vm::toggleCurrency,
                        onToggleUnofficialInTotal = vm::toggleIncludeUnofficial,
                        onShareList = {
                            vm.closeReceiptAndCommitPlan()
                            vm.selectTab(MainTab.PLAN)
                        },
                        onClose = vm::closeReceiptAndCommitPlan,
                        onToast = vm::showToast,
                    )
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
                        .padding(bottom = 86.dp, start = 20.dp, end = 20.dp),
                ) {
                    state.toastMessage?.let { msg ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                .background(HandsetColors.BgElevated)
                                .border(1.dp, HandsetColors.SignalOrange, RoundedCornerShape(HandsetDimens.KeyRadius))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(msg, style = HandsetType.MonoData, color = HandsetColors.InkPrimary)
                        }
                    }
                }
            }
        }
    }

    // Hardware Settings & Audio Modal Sheet
    if (state.showSettings) {
        ModalBottomSheet(
            onDismissRequest = vm::closeSettings,
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(topStart = HandsetDimens.CardRadius, topEnd = HandsetDimens.CardRadius),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("HANDSET SYSTEM SETTINGS", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                    HardwareKeyButton(label = "DONE", tone = HardwareKeyTone.DARK_ACTIVE, onClick = vm::closeSettings)
                }
                HorizontalHairline()

                SettingSheetToggle("TACTILE SOUNDS", if (state.soundEffects) "ON" else "OFF", state.soundEffects) {
                    vm.toggleSoundEffects()
                }
                if (state.soundEffects) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "SFX VOLUME · ${(state.soundVolume * 100).toInt()}%",
                            style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                            color = HandsetColors.InkSecondary,
                        )
                        Slider(
                            value = state.soundVolume,
                            onValueChange = vm::setSoundVolume,
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = HandsetColors.SignalOrange,
                                activeTrackColor = HandsetColors.SignalOrange,
                                inactiveTrackColor = HandsetColors.BorderActive,
                            ),
                        )
                    }
                    SettingSheetToggle("SCROLL DETENT TICKS", if (state.soundScrollTicks) "ON" else "OFF", state.soundScrollTicks) {
                        vm.toggleSoundScrollTicks()
                    }
                    SettingSheetToggle("RESPECT SILENT / DND", if (state.soundRespectSilent) "ON" else "OFF", state.soundRespectSilent) {
                        vm.toggleSoundRespectSilent()
                    }
                }

                SettingSheetToggle(
                    "SHIZUKU SILENT INSTALLER",
                    when {
                        state.useShizuku && ShizukuInstaller.hasPermission() -> "ACTIVE"
                        ShizukuInstaller.isAvailable() -> "AVAILABLE"
                        else -> "OFF"
                    },
                    state.useShizuku,
                ) {
                    vm.toggleUseShizuku()
                }

                SettingSheetToggle("CURRENCY", state.currency, true) {
                    vm.toggleCurrency()
                }

                SettingSheetToggle("REDUCED MOTION", if (state.reducedMotion) "ON" else "OFF", state.reducedMotion) {
                    vm.setReducedMotion(!state.reducedMotion)
                }

                if (state.leftoverApkCount > 0) {
                    HardwareKeyButton(
                        label = "PURGE ${state.leftoverApkCount} CACHED APKS",
                        tone = HardwareKeyTone.DANGER,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 40.dp,
                        onClick = {
                            vm.cleanDownloadedApks()
                            vm.closeSettings()
                        },
                    )
                }

                Text(
                    text = "Handset Store · GPL-3.0",
                    style = HandsetType.MonoData.copy(fontSize = 10.sp),
                    color = HandsetColors.InkTelemetry,
                    modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                )
            }
        }
    }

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

@Composable
private fun SettingSheetToggle(
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
            .background(HandsetColors.BgWell)
            .border(1.dp, if (active) HandsetColors.BorderActive else HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.KeyRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkPrimary)
        Text(
            value,
            style = HandsetType.Telemetry.copy(fontSize = 10.sp),
            color = if (active) HandsetColors.SignalOrange else HandsetColors.InkTelemetry,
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
    val items = remember {
        listOf(
            Triple(MainTab.HOME, "Store", NavIconKind.HOME),
            Triple(MainTab.MORPHE, "Morphe", NavIconKind.MORPHE),
            Triple(MainTab.UPGRADE, "Upgrade", NavIconKind.UPGRADE),
            Triple(MainTab.PLAN, "Plan", NavIconKind.PLAN),
            Triple(MainTab.RADAR, "Radar", NavIconKind.RADAR),
            Triple(MainTab.UPDATES, "Updates", NavIconKind.UPDATES),
        )
    }

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .graphicsLayer {
                translationY = drop * (size.height + navInsetPx + 28.dp.toPx())
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = HandsetColors.DockBg.copy(alpha = 0.96f),
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, HandsetColors.BorderActive),
        ) {
            Row(
                modifier = Modifier.padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { (tab, label, icon) ->
                    val active = tab == activeTab
                    val pillBg by animateColorAsState(
                        targetValue = if (active) HandsetColors.SignalOrangeDim else Color.Transparent,
                        animationSpec = HandsetMotion.fastEffects(reducedMotion),
                        label = "dockPillBg",
                    )
                    val tint by animateColorAsState(
                        targetValue = if (active) HandsetColors.SignalOrange else HandsetColors.InkTelemetry,
                        animationSpec = HandsetMotion.fastEffects(reducedMotion),
                        label = "dockTint",
                    )
                    val iconScale = remember { Animatable(1f) }
                    LaunchedEffect(active, reducedMotion) {
                        if (active && !reducedMotion) {
                            iconScale.snapTo(0.78f)
                            iconScale.animateTo(1f, HandsetMotion.fastSpatial(false))
                        } else {
                            iconScale.snapTo(1f)
                        }
                    }
                    val badgeCount = when (tab) {
                        MainTab.PLAN -> remainingCount
                        MainTab.UPDATES -> updateCount
                        else -> 0
                    }
                    val interaction = remember(tab) { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .then(
                                if (active) {
                                    Modifier.border(1.dp, HandsetColors.SignalOrange.copy(alpha = 0.45f), CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .selectable(
                                selected = active,
                                interactionSource = interaction,
                                indication = ripple(color = HandsetColors.SignalOrange),
                                role = Role.Tab,
                                onClick = { onSelect(tab) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (active) 13.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box {
                                HandsetIcon(
                                    kind = icon,
                                    tint = tint,
                                    size = 18.dp,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = iconScale.value
                                        scaleY = iconScale.value
                                    },
                                )
                                if (badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 6.dp, y = (-5).dp)
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .background(HandsetColors.SignalOrange)
                                            .border(1.5.dp, HandsetColors.DockBg, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                                            style = HandsetType.Telemetry.copy(fontSize = 7.5.sp),
                                            color = HandsetColors.BgChassis,
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = active,
                                enter = expandHorizontally(HandsetMotion.defaultSpatial(reducedMotion)) +
                                    fadeIn(HandsetMotion.fastEffects(reducedMotion)),
                                exit = shrinkHorizontally(HandsetMotion.defaultSpatial(reducedMotion)) +
                                    fadeOut(HandsetMotion.fastEffects(reducedMotion)),
                            ) {
                                Text(
                                    text = label,
                                    style = HandsetType.Telemetry.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = HandsetColors.InkPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
