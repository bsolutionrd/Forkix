package com.forkix.app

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
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.rememberHazeState
import com.forkix.app.ui.components.GlassNavTabSpec
import com.forkix.app.ui.components.IosLiquidGlassNavBar
import com.forkix.app.ui.components.LocalHazeState
import com.forkix.app.ui.components.LocalLaunchApp
import com.forkix.app.ui.components.LocalScreenBackdrop
import com.forkix.app.ui.components.MorpheTabIcon
import com.forkix.app.ui.screens.SettingsModalSheet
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
import com.forkix.app.data.model.AppColorMode
import com.forkix.app.data.model.AppThemeStyle
import com.forkix.app.data.model.CurrencyCatalog
import com.forkix.app.data.model.LanguageCatalog
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.engine.ShizukuInstaller
import com.forkix.app.ui.ForkixViewModel
import com.forkix.app.ui.MainTab
import com.forkix.app.ui.components.AnimatedOverlay
import com.forkix.app.ui.components.GlassCircleButton
import com.forkix.app.ui.components.ForkixMotion
import com.forkix.app.ui.components.HardwareKeyButton
import com.forkix.app.ui.components.HardwareKeyTone
import com.forkix.app.ui.components.HorizontalHairline
import com.forkix.app.ui.components.LocalDockVisible
import com.forkix.app.ui.components.LocalNavAnimatedScope
import com.forkix.app.ui.components.LocalOpenDetailKey
import com.forkix.app.ui.components.LocalReducedMotion
import com.forkix.app.ui.components.LocalSharedTransition
import com.forkix.app.ui.screens.AppDetailScreen
import com.forkix.app.ui.screens.HomeScreen
import com.forkix.app.ui.screens.MorpheScreen
import com.forkix.app.ui.screens.PlanScreen
import com.forkix.app.ui.screens.RadarScreen
import com.forkix.app.ui.screens.SelfUpdateSheet
import com.forkix.app.ui.screens.DiscoverScreen
import com.forkix.app.ui.screens.WishlistScreen
import com.forkix.app.ui.screens.ExternalScanScreen
import com.forkix.app.ui.screens.WhatsNewSheet
import com.forkix.app.ui.screens.ShareQrSheet
import com.forkix.app.ui.screens.VersionHistorySheet
import com.forkix.app.ui.screens.PermissionWarningDialog
import com.forkix.app.ui.screens.RestoreBatchDialog
import com.forkix.app.ui.screens.BatchQueueBar
import com.forkix.app.ui.screens.UpdatesScreen
import com.forkix.app.ui.screens.UpgradeScreen
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixDimens
import com.forkix.app.ui.theme.ForkixIcon
import com.forkix.app.ui.theme.ForkixTheme
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalForkixSounds
import com.forkix.app.ui.theme.LocalStrings
import com.forkix.app.ui.theme.NavIconKind
import com.forkix.app.ui.scanner.DiagnosticSweepOverlay
import com.forkix.app.ui.scanner.InspectOverlay
import com.forkix.app.ui.scanner.ScanAndQuizOverlay
import com.forkix.app.ui.scanner.ScanConfiguratorOverlay
import com.forkix.app.ui.scanner.ThermalReceiptOverlay
import com.forkix.app.ui.scanner.VirusTotalOverlay
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: ForkixViewModel by viewModels()

    companion object {
        const val EXTRA_OPEN_SELF_UPDATE = "EXTRA_OPEN_SELF_UPDATE"
        const val EXTRA_OPEN_UPDATES = "EXTRA_OPEN_UPDATES"
        const val EXTRA_OPEN_HOME = "EXTRA_OPEN_HOME"
        const val EXTRA_OPEN_APP_ID = "EXTRA_OPEN_APP_ID"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = clear, navigationBarStyle = clear)
        com.forkix.app.engine.InstallSessionRegistry.attachActivity(this)
        vm.handleDeepLink(intent)

        setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            ForkixTheme(
                reducedMotion = state.reducedMotion,
                languageTag = state.languageTag,
                themeStyle = state.themeStyle,
                colorMode = state.colorMode,
                dynamicColor = state.dynamicColor,
            ) {
                CompositionLocalProvider(LocalForkixSounds provides vm.sounds) {
                    ForkixRoot(vm) { highRefresh -> setHighRefreshRate(highRefresh) }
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

    private val packageInventoryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            vm.onPackageInventoryChanged()
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageInventoryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(packageInventoryReceiver, filter)
        }
    }

    override fun onStop() {
        runCatching { unregisterReceiver(packageInventoryReceiver) }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        com.forkix.app.engine.AppVisibility.inForeground = true
        com.forkix.app.engine.InstallSessionRegistry.attachActivity(this)
        vm.refreshLocalDeviceState()
    }

    override fun onPause() {
        com.forkix.app.engine.AppVisibility.inForeground = false
        super.onPause()
    }

    override fun onDestroy() {
        com.forkix.app.engine.InstallSessionRegistry.attachActivity(null)
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun ForkixRoot(
    vm: ForkixViewModel,
    onHighRefreshRate: (Boolean) -> Unit,
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val tabStateHolder = rememberSaveableStateHolder()
    val view = LocalView.current
    var showLocaleSetupModal by remember { mutableStateOf(false) }

    // Prevent Android system click SFX from doubling up when FORKIX hardware SFX are active
    SideEffect {
        view.isSoundEffectsEnabled = !state.soundEffects
    }

    LaunchedEffect(state.reducedMotion) {
        onHighRefreshRate(!state.reducedMotion)
    }

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(if (state.toastCopyText.isNullOrBlank()) 2600L else 7000L)
            vm.clearToast()
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) vm.setCatalogAlertsEnabled(true)
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(vm.buildBackupPayloadJson().toByteArray())
                }
                vm.showToast("Copia exportada")
            }.onFailure { vm.showToast("No se pudo exportar la copia") }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!raw.isNullOrBlank()) vm.restoreBackupJson(raw) else vm.showToast("No se pudo leer el archivo")
        }
    }
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    var showNotificationRationale by rememberSaveable { mutableStateOf(false) }
    fun requestNotificationAccess() {
        val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!permissionGranted) {
            showNotificationRationale = true
            return
        }
        if (!com.forkix.app.engine.ForkixNotificationAccess.areSystemNotificationsEnabled(context)) {
            com.forkix.app.engine.ForkixNotificationAccess.openAppNotificationSettings(context)
        }
    }
    LaunchedEffect(state.showOnboardingSetup, askedNotifications) {
        if (!state.showOnboardingSetup && !askedNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedNotifications = true
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                showNotificationRationale = true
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
        state.detailApp != null ||
        state.selfUpdatePrompt != null

    BackHandler(enabled = hasAnyModal) {
        when {
            state.selfUpdatePrompt != null -> vm.dismissSelfUpdatePrompt()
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
    val rootBg = MaterialTheme.colorScheme.background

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
                                (fadeIn(ForkixMotion.fastEffects(state.reducedMotion)) +
                                    scaleIn(ForkixMotion.defaultSpatial(state.reducedMotion), initialScale = 0.985f)) togetherWith
                                    fadeOut(ForkixMotion.fastEffects(state.reducedMotion))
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
                                        onOpenUpdates = { vm.selectTab(MainTab.UPDATES) },
                                        onOpenDiscover = vm::openDiscover,
                                        onOpenWishlist = vm::openWishlist,
                                        onToggleWish = vm::toggleBookmark,
                                        onToggleBatch = vm::toggleBatchSelect,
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
                                    MainTab.SETTINGS -> SettingsModalSheet(
                                        visible = true,
                                        state = state,
                                        onDismiss = { vm.selectTab(MainTab.HOME) },
                                        onSelectLanguage = vm::setLanguage,
                                        onSelectCurrency = vm::setCurrency,
                                        onSelectThemeStyle = vm::setThemeStyle,
                                        onSelectAbiPreference = vm::setAbiPreference,
                                        onCycleConcurrentDownloads = vm::cycleMaxConcurrentDownloads,
                                        onToggleSound = vm::toggleSoundEffects,
                                        onToggleReducedMotion = { vm.setReducedMotion(!state.reducedMotion) },
                                        onToggleShizuku = vm::toggleUseShizuku,
                                        onToggleAutoUpdates = vm::toggleAutoUpdates,
                                        onToggleAutoUpdateMorphe = vm::toggleAutoUpdateMorphe,
                                        onToggleAutoUpdatesWifiOnly = vm::toggleAutoUpdatesWifiOnly,
                                        onToggleAutoUpdatesChargingOnly = vm::toggleChargingOnly,
                                        onToggleCatalogAlerts = vm::toggleCatalogAlerts,
                                        onExportBackup = { exportBackupLauncher.launch("forkix-copia.json") },
                                        onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain")) },
                                        onOpenExternalScan = vm::openExternalScan,
                                        onOpenWishlist = vm::openWishlist,
                                        onOpenDiscover = vm::openDiscover,
                                        onAddFdroidRepo = vm::addFdroidRepo,
                                        onToggleFdroidRepo = vm::toggleFdroidRepo,
                                        onRemoveFdroidRepo = vm::removeFdroidRepo,
                                        onOpenNotificationSettings = { requestNotificationAccess() },
                                        onOpenBatterySettings = {
                                            com.forkix.app.engine.ForkixNotificationAccess.openBatteryOptimizationSettings(context)
                                        },
                                        onToggleIncludeUnofficial = vm::toggleIncludeUnofficial,
                                        onCleanApks = vm::cleanDownloadedApks,
                                        onSetVtKey = vm::saveVirusTotalApiKey,
                                        onOpenGuide = vm::openBeginnerTutorial,
                                        onOpenFeedback = vm::openManualFeedback,
                                        onSelectColorMode = vm::setColorMode,
                                        onToggleDynamicColor = { vm.setDynamicColor(!state.dynamicColor) },
                                        onOpenUpdates = { vm.selectTab(MainTab.UPDATES) },
                                        onOpenMorphe = { vm.selectTab(MainTab.MORPHE) },
                                        onCheckSelfUpdate = vm::checkSelfUpdateFromSettings,
                                    )
                                    MainTab.UPDATES -> UpdatesScreen(
                                        state = state,
                                        onCheckUpdates = vm::checkUpdates,
                                        onSyncCatalog = vm::syncCatalog,
                                        onInstall = vm::requestInstall,
                                        onOpenApp = vm::launchApp,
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
                                        onCycleConcurrentDownloads = vm::cycleMaxConcurrentDownloads,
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
                    val trackAction: (() -> Unit)? = if (app.repoSlug.isNotBlank() && !app.id.startsWith("radar:")) {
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
                        isInstalled = state.installedMatches.any { it.app.id == app.id } ||
                            app.packageName in state.installedPackageNames,
                        installedVersion = state.installedMatches.firstOrNull { it.app.id == app.id }?.installedVersion
                            ?: state.installedVersionsByPackage[app.packageName],
                        hasUpdate = state.installedMatches.any { it.app.id == app.id && it.hasUpdate && !it.isPendingBuild },
                        signatureMismatch = state.installedMatches.any { it.app.id == app.id && it.signatureMismatch },
                        presentForOtherUser = com.forkix.app.engine.InstalledCatalogLookup.candidatePackages(app)
                            .filter { pkg ->
                                pkg == app.packageName || pkg.startsWith("app.morphe.") || pkg.startsWith("app.revanced.")
                            }
                            .any { it in state.otherUserPackageNames },
                        morpheLocalPatch = com.forkix.app.data.model.MorpheCatalog.isStoreMorpheFilterMatch(app) ||
                            app.trustTier == com.forkix.app.data.model.TrustTier.UNOFFICIAL,
                        progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle,
                        onBack = vm::closeDetail,
                        onToggleBookmark = { vm.toggleBookmark(app.id) },
                        onTogglePlan = { vm.togglePlan(app.id) },
                        onInstall = { vm.requestInstall(app) },
                        onOpenApp = {
                            val devicePkg = state.installedMatches.firstOrNull { it.app.id == app.id }?.devicePackageName
                                ?: app.packageName
                            vm.launchApp(devicePkg)
                        },
                        onSwitchToForkix = { vm.requestInstall(app) },
                        onIgnoreApp = {
                            val devicePkg = state.installedMatches.firstOrNull { it.app.id == app.id }?.devicePackageName
                                ?: app.packageName
                            vm.ignoreOtherSourceApp(devicePkg)
                        },
                        onUninstall = { vm.uninstallApp(app.packageName) },
                        onOpenAppInfo = { vm.openAppSettings(app.packageName) },
                        onCancelDownload = { vm.cancelDownload(app.id) },
                        onOpenVirusTotal = { vm.openVirusTotal(app) },
                        onOpenInspect = { vm.openInspect(app) },
                        onTrackRadar = trackAction,
                        onToast = vm::showToast,
                        privacyGrade = state.privacyGrades[app.id],
                        verified = app.signingFingerprint.isNotBlank() || app.sha256.isNotBlank(),
                        reviewsAvailable = state.reviewsAvailable,
                        reviews = state.detailReviews,
                        ratingAverage = state.ratings[app.id]?.average,
                        onToggleWish = { vm.toggleBookmark(app.id) },
                        onShareQr = { vm.shareApp(app) },
                        onOpenHistory = { vm.openVersionHistory(app) },
                        onExplainPrivacy = { vm.explainPrivacy(app) },
                        onFreezeUpdates = { vm.freezeAppUpdates(app.packageName) },
                        onSkipVersion = { vm.skipAppVersion(app.packageName, app.version) },
                        onSubmitReview = vm::submitReview,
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
                    enter = fadeIn(ForkixMotion.fastEffects(state.reducedMotion)) +
                        slideInVertically(ForkixMotion.defaultSpatial(state.reducedMotion)) { it / 12 },
                    exit = fadeOut(ForkixMotion.fastEffects(state.reducedMotion)) +
                        slideOutVertically(ForkixMotion.defaultSpatial(state.reducedMotion)) { it / 14 },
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
                    enter = fadeIn(ForkixMotion.fastEffects(state.reducedMotion)) +
                        slideInVertically(ForkixMotion.defaultSpatial(state.reducedMotion)) { it / 4 },
                    exit = fadeOut(ForkixMotion.fastEffects(state.reducedMotion)) +
                        slideOutVertically(ForkixMotion.fastEffects(state.reducedMotion)) { it / 4 },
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
                            Triple(MainTab.UPGRADE, Icons.Rounded.Shield, str.tutorialStep2Title to str.tutorialStep2Body),
                            Triple(MainTab.PLAN, Icons.Rounded.Checklist, str.tutorialStepPlanTitle to str.tutorialStepPlanBody),
                            Triple(MainTab.RADAR, Icons.Rounded.Radar, str.tutorialStep4Title to str.tutorialStep4Body),
                            Triple(MainTab.SETTINGS, Icons.Rounded.Tune, str.tutorialStep3Title to str.tutorialStep3Body),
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
                                        .background(ForkixColors.SignalOrange.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(stepIcon, contentDescription = null, tint = ForkixColors.SignalOrange, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = "${str.tutorialBadge} · ${safeIdx + 1}/${tourSteps.size}",
                                    style = ForkixType.Telemetry,
                                    color = ForkixColors.SignalOrange,
                                )
                            }
                            Text(
                                text = str.tutorialSkip,
                                style = ForkixType.BodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ForkixColors.InkSecondary,
                                modifier = Modifier.clickable { vm.dismissBeginnerTutorial() },
                            )
                        }

                        Text(
                            text = titleAndBody.first,
                            style = ForkixType.CardTitle.copy(fontSize = 18.sp),
                            color = ForkixColors.InkPrimary,
                        )
                        Text(
                            text = titleAndBody.second,
                            style = ForkixType.BodySmall.copy(fontSize = 13.5.sp),
                            color = ForkixColors.InkSecondary,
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
                                            .background(if (idx == safeIdx) ForkixColors.SignalOrange else ForkixColors.BorderActive)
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
                    enter = fadeIn(ForkixMotion.fastEffects(state.reducedMotion)) +
                        slideInVertically(ForkixMotion.defaultSpatial(state.reducedMotion)) { it } +
                        scaleIn(ForkixMotion.fastSpatial(state.reducedMotion), initialScale = 0.92f),
                    exit = fadeOut(ForkixMotion.fastEffects(state.reducedMotion)) +
                        slideOutVertically(ForkixMotion.defaultSpatial(state.reducedMotion)) { it } +
                        scaleOut(ForkixMotion.fastSpatial(state.reducedMotion), targetScale = 0.92f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 102.dp, start = 20.dp, end = 20.dp),
                ) {
                    state.toastMessage?.let { msg ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color(0xEB222226))
                                .border(0.5.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(22.dp))
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(msg, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f, fill = false))
                            val copyText = state.toastCopyText
                            if (!copyText.isNullOrBlank()) {
                                Text(
                                    text = "Copiar",
                                    color = Color(0xFF64D2FF),
                                    fontSize = 14.sp,
                                    modifier = Modifier.clickable {
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("FORKIX", copyText))
                                        vm.showToast("Detalle técnico copiado")
                                    },
                                )
                            }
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
        onCycleConcurrentDownloads = vm::cycleMaxConcurrentDownloads,
        onToggleSound = vm::toggleSoundEffects,
        onToggleReducedMotion = { vm.setReducedMotion(!state.reducedMotion) },
        onToggleShizuku = vm::toggleUseShizuku,
        onToggleAutoUpdates = vm::toggleAutoUpdates,
        onToggleAutoUpdateMorphe = vm::toggleAutoUpdateMorphe,
        onToggleAutoUpdatesWifiOnly = vm::toggleAutoUpdatesWifiOnly,
        onToggleCatalogAlerts = vm::toggleCatalogAlerts,
        onOpenNotificationSettings = { requestNotificationAccess() },
        onOpenBatterySettings = {
            com.forkix.app.engine.ForkixNotificationAccess.openBatteryOptimizationSettings(context)
        },
        onToggleIncludeUnofficial = vm::toggleIncludeUnofficial,
        onCleanApks = {
            vm.cleanDownloadedApks()
            vm.closeSettings()
        },
        onSetVtKey = vm::saveVirusTotalApiKey,
        onOpenGuide = vm::openBeginnerTutorial,
        onOpenFeedback = vm::openManualFeedback,
        onCheckSelfUpdate = vm::checkSelfUpdateFromSettings,
    )

    // One-time Unofficial Warning Bottom Sheet
    state.pendingUnofficialApp?.let { pending ->
        ModalBottomSheet(
            onDismissRequest = vm::dismissUnofficialInstall,
            containerColor = ForkixColors.BgSurface,
            shape = RoundedCornerShape(topStart = ForkixDimens.CardRadius, topEnd = ForkixDimens.CardRadius),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("▲ AVISO DE CLIENTE NO OFICIAL", style = ForkixType.Telemetry, color = ForkixColors.TrustUnofficial)
                Spacer(Modifier.height(8.dp))
                Text(pending.name, style = ForkixType.ScreenTitle, color = ForkixColors.InkPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Esta app está parcheada o la mantiene la comunidad y NO la distribuye el desarrollador original. FORKIX nunca aloja instaladores y no garantiza la seguridad de las apps no oficiales.",
                    style = ForkixType.BodySmall,
                    color = ForkixColors.InkSecondary,
                )
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HardwareKeyButton(
                        label = "CANCELAR",
                        tone = HardwareKeyTone.MUTED,
                        modifier = Modifier.weight(1f),
                        minHeight = 44.dp,
                        onClick = vm::dismissUnofficialInstall,
                    )
                    HardwareKeyButton(
                        label = "CONTINUAR INSTALACIÓN",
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
            containerColor = ForkixColors.BgSurface,
            shape = RoundedCornerShape(ForkixDimens.CardRadius),
            title = {
                Text(
                    "¿Eliminar el APK instalador?",
                    style = ForkixType.CardTitle,
                    color = ForkixColors.InkPrimary,
                )
            },
            text = {
                Text(
                    "El APK de ${prompt.appName} ($mbText MB) ya no hace falta después de instalar. ¿Quieres borrarlo del almacenamiento?",
                    style = ForkixType.BodySmall,
                    color = ForkixColors.InkSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = vm::confirmDeleteDownloadedApk) {
                    Text("ELIMINAR APK", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissDeleteDownloadedApk) {
                    Text("CONSERVAR POR AHORA", style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
                }
            },
        )
    }

    // Per-Download Architecture Picker (shown on fresh install when multiple ABIs exist)
    state.pendingAbiPick?.let { pick ->
        val str = LocalStrings.current
        ModalBottomSheet(
            onDismissRequest = vm::dismissAbiPick,
            containerColor = ForkixColors.BgSurface,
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
                    style = ForkixType.CardTitle.copy(fontSize = 19.sp),
                    color = ForkixColors.InkPrimary,
                )
                val firstTag = pick.variants.firstOrNull()?.versionTag.orEmpty()
                if (firstTag.isNotBlank()) {
                    Text(
                        text = "$firstTag · ${pick.variants.firstOrNull()?.hostLabel.orEmpty()}",
                        style = ForkixType.BodySmall,
                        color = ForkixColors.InkSecondary,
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
                                if (isRecommended) ForkixColors.SignalOrange.copy(alpha = 0.16f) else ForkixColors.BgElevated,
                            )
                            .border(
                                width = if (isRecommended) 1.dp else 0.5.dp,
                                color = if (isRecommended) ForkixColors.SignalOrange else ForkixColors.BorderHairline,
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
                                    style = ForkixType.CardTitle.copy(fontSize = 15.5.sp),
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
                                            style = ForkixType.Telemetry.copy(fontSize = 10.sp),
                                            color = Color(0xFF30D158),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = variant.assetName,
                                style = ForkixType.MonoData.copy(fontSize = 11.5.sp),
                                color = ForkixColors.InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = sizeText,
                            style = ForkixType.Telemetry,
                            color = if (isRecommended) ForkixColors.SignalOrange else ForkixColors.InkSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    state.pendingSwitchApp?.let { app ->
        AlertDialog(
            onDismissRequest = vm::dismissSwitchToForkix,
            containerColor = ForkixColors.BgSurface,
            shape = RoundedCornerShape(ForkixDimens.CardRadius),
            title = {
                Text(
                    "Cambiar a la versión de FORKIX",
                    style = ForkixType.CardTitle,
                    color = ForkixColors.InkPrimary,
                )
            },
            text = {
                val morphe = com.forkix.app.data.model.MorpheCatalog.isStoreMorpheFilterMatch(app) ||
                    app.trustTier == com.forkix.app.data.model.TrustTier.UNOFFICIAL
                Text(
                    if (morphe) {
                        "«${app.name.removeSuffix("*")}» está instalada desde otra fuente (por ejemplo Morphe Manager) y su firma o su paquete no coinciden con el catálogo. Puedes volver a parchearla desde Morphe Manager, o cambiar a la versión de FORKIX. Para cambiar hay que desinstalar la app actual y puedes perder sus datos."
                    } else {
                        "«${app.name.removeSuffix("*")}» está instalada desde otra fuente y su firma no coincide. Android no puede actualizarla encima. Hay que desinstalar la app actual y puedes perder sus datos. Después FORKIX instalará su versión."
                    },
                    style = ForkixType.BodySmall,
                    color = ForkixColors.InkSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = vm::confirmSwitchToForkix) {
                    Text("Desinstalar e instalar", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { vm.ignoreOtherSourceApp(app.packageName) }) {
                        Text("Ignorar", style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
                    }
                    TextButton(onClick = vm::dismissSwitchToForkix) {
                        Text("Cancelar", style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
                    }
                }
            },
        )
    }

    // Actionable Install / Update Error & Signature Conflict Dialog
    state.installIssuePrompt?.let { issue ->
        val str = LocalStrings.current
        AlertDialog(
            onDismissRequest = vm::dismissInstallIssue,
            containerColor = ForkixColors.BgSurface,
            shape = RoundedCornerShape(ForkixDimens.CardRadius),
            title = {
                Text(
                    issue.appName,
                    style = ForkixType.CardTitle,
                    color = ForkixColors.InkPrimary,
                )
            },
            text = {
                Text(
                    issue.message,
                    style = ForkixType.BodySmall,
                    color = ForkixColors.InkSecondary,
                )
            },
            confirmButton = {
                if (issue.isSignatureConflict && issue.packageName.isNotBlank()) {
                    TextButton(onClick = vm::uninstallAndPrepareReinstall) {
                        Text(str.reinstallCleanAction, style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                    }
                } else if (issue.app != null && issue.hasCachedApk) {
                    TextButton(onClick = vm::retryIssueWithSystemInstaller) {
                        Text(str.openInstallerAction, style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                    }
                } else {
                    TextButton(onClick = vm::dismissInstallIssue) {
                        Text("OK", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (issue.isSignatureConflict && issue.app != null && issue.hasCachedApk) {
                        TextButton(onClick = vm::retryIssueWithSystemInstaller) {
                            Text(str.openInstallerAction, style = ForkixType.Telemetry, color = ForkixColors.AccentBlue)
                        }
                    }
                    TextButton(onClick = vm::dismissInstallIssue) {
                        Text(str.cancelLabel, style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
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
            containerColor = ForkixColors.BgSurface,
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
                Text(str.welcomeTitle, style = ForkixType.ScreenTitle.copy(fontSize = 24.sp), color = ForkixColors.InkPrimary)
                Text(str.welcomeSubtitle, style = ForkixType.BodySmall, color = ForkixColors.InkSecondary)

                Text(str.languageLabel, style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LanguageCatalog.SUPPORTED, key = { it.tag }) { lang ->
                        val active = lang.tag == selectedLang
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(if (active) ForkixColors.SignalOrange else ForkixColors.BgElevated)
                                .border(0.5.dp, if (active) Color.White.copy(alpha = 0.25f) else ForkixColors.BorderHairline, CircleShape)
                                .clickable { selectedLang = lang.tag }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = lang.nativeName,
                                style = ForkixType.BodySmall.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                                color = Color.White,
                            )
                        }
                    }
                }

                Text("${str.currencyLabel} · $selectedCurrency", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(ForkixColors.BgWell)
                        .border(0.5.dp, ForkixColors.BorderActive, CircleShape)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (currencyQuery.isEmpty()) {
                        Text("Buscar moneda o país (USD, DOP, EUR…)", style = ForkixType.BodySmall, color = ForkixColors.InkTelemetry)
                    }
                    BasicTextField(
                        value = currencyQuery,
                        onValueChange = { currencyQuery = it },
                        singleLine = true,
                        textStyle = ForkixType.BodySmall.copy(color = ForkixColors.InkPrimary),
                        cursorBrush = SolidColor(ForkixColors.SignalOrange),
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
                                .background(if (active) ForkixColors.SignalOrange else ForkixColors.BgElevated)
                                .border(0.5.dp, if (active) Color.White.copy(alpha = 0.25f) else ForkixColors.BorderHairline, CircleShape)
                                .clickable { selectedCurrency = cur.code }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${cur.code} · ${cur.symbol.trim()}",
                                style = ForkixType.BodySmall.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                                color = Color.White,
                            )
                        }
                    }
                }

                Text(str.themeLabel, style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                val themeChoices = remember(str) {
                    listOf(
                        Triple(AppThemeStyle.LIQUID_GLASS, str.themeLiquidGlass, "Cristal"),
                        Triple(AppThemeStyle.NORMAL, str.themeNormal, "Rápido"),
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
                                .background(if (active) ForkixColors.SignalOrange.copy(alpha = 0.22f) else ForkixColors.BgElevated)
                                .border(
                                    1.dp,
                                    if (active) ForkixColors.SignalOrange else ForkixColors.BorderHairline,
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
                                style = ForkixType.BodySmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tag,
                                style = ForkixType.Telemetry.copy(fontSize = 10.sp),
                                color = if (active) ForkixColors.SignalOrange else ForkixColors.InkSecondary,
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

    if (showNotificationRationale && !state.showOnboardingSetup) {
        val str = LocalStrings.current
        AlertDialog(
            onDismissRequest = { showNotificationRationale = false },
            containerColor = ForkixColors.BgSurface,
            title = {
                Text(str.notificationsPermissionTitle, style = ForkixType.CardTitle, color = ForkixColors.InkPrimary)
            },
            text = {
                Text(
                    str.notificationsPermissionBody,
                    style = ForkixType.BodySmall,
                    color = ForkixColors.InkSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotificationRationale = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                ) {
                    Text(str.notificationsPermissionAllow, style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationRationale = false }) {
                    Text(str.notificationsPermissionLater, style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
                }
            },
        )
    }

    if (state.showOnboardingScanPrompt && !state.showOnboardingSetup && !state.showBeginnerTutorial) {
        val str = LocalStrings.current
        AlertDialog(
            onDismissRequest = vm::dismissOnboardingScanPrompt,
            containerColor = ForkixColors.BgSurface,
            title = {
                Text(str.scanPromptTitle, style = ForkixType.CardTitle, color = ForkixColors.InkPrimary)
            },
            text = {
                Text(
                    str.scanPromptBody,
                    style = ForkixType.BodySmall,
                    color = ForkixColors.InkSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = vm::acceptOnboardingScanPrompt) {
                    Text(str.scanNowLabel, style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissOnboardingScanPrompt) {
                    Text(str.laterLabel, style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
                }
            },
        )
    }

    if (state.showDiscover) {
        DiscoverScreen(
            state = state,
            feed = state.discoverFeed,
            onBack = vm::closeDiscover,
            onOpenDetail = { vm.openDetail(it, "discover") },
        )
    }
    if (state.showWishlist) {
        WishlistScreen(
            state = state,
            onBack = vm::closeWishlist,
            onOpenDetail = { vm.openDetail(it, "wishlist") },
            onToggleWish = vm::toggleBookmark,
        )
    }
    if (state.showExternalScan) {
        ExternalScanScreen(
            items = state.externalScanItems,
            scanning = state.externalScanRunning,
            onBack = vm::closeExternalScan,
            onScan = vm::runExternalScan,
            onOpenDetail = { vm.openDetail(it, "external_scan") },
            onAddPlan = { vm.togglePlan(it.id) },
        )
    }
    if (state.showWhatsNew && state.selfUpdatePrompt == null) {
        WhatsNewSheet(
            version = com.forkix.app.BuildConfig.VERSION_NAME,
            items = state.whatsNewItems,
            onDismiss = vm::dismissWhatsNew,
        )
    }
    state.sharePayload?.let { share ->
        ShareQrSheet(share.title, share.deepLink, share.webLink, vm::dismissShare)
    }
    state.versionHistoryApp?.let { app ->
        VersionHistorySheet(
            appName = app.name.removeSuffix("*"),
            versions = state.versionHistory,
            loading = state.versionHistoryLoading,
            onInstall = vm::installOlderVersion,
            onDismiss = vm::dismissVersionHistory,
        )
    }
    state.pendingPermissionWarning?.let { warn ->
        PermissionWarningDialog(
            appName = warn.app.name.removeSuffix("*"),
            permissions = warn.permissions,
            onConfirm = vm::confirmPermissionWarning,
            onDismiss = vm::dismissPermissionWarning,
        )
    }
    if (state.restoreInstallOffer.isNotEmpty()) {
        RestoreBatchDialog(
            count = state.restoreInstallOffer.size,
            onInstall = vm::installRestoredApps,
            onDismiss = vm::dismissRestoreOffer,
        )
    }
    state.privacyExplain?.let { text ->
        AlertDialog(
            onDismissRequest = vm::dismissPrivacyExplain,
            title = { Text("Puntaje de privacidad") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = vm::dismissPrivacyExplain) { Text("Entendido") } },
        )
    }
    BatchQueueBar(
        selectedCount = state.batchSelectedIds.size,
        queue = state.batchSelectedIds.map { id ->
            (state.appsById[id]?.name ?: id) to (state.downloadStates[id] ?: AppInstallProgress.Idle)
        },
        onInstallSelected = vm::installBatchSelected,
        onClear = vm::clearBatchSelection,
    )

    // Immediate Self-Update Prompt on launch or from the system notification
    state.selfUpdatePrompt?.let { upd ->
        val dl = state.downloadStates[upd.app.id] ?: AppInstallProgress.Idle
        SelfUpdateSheet(
            prompt = upd,
            progress = dl,
            onUpdateNow = vm::installSelfUpdate,
            onRetry = vm::retrySelfUpdate,
            onLater = vm::dismissSelfUpdatePrompt,
        )
    }

    // Optional Feedback Prompt after 3+ launches or via Settings -> Send Feedback
    state.feedbackPrompt?.let { fp ->
        val fbStr = LocalStrings.current
        var draftFeedback by remember(fp.config.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = vm::dismissFeedbackPrompt,
            containerColor = ForkixColors.BgSurface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = if (fp.isManual) fbStr.sendFeedback else fp.config.title,
                    style = ForkixType.CardTitle,
                    color = ForkixColors.InkPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(fp.config.question, style = ForkixType.BodySmall, color = ForkixColors.InkSecondary)
                    OutlinedTextField(
                        value = draftFeedback,
                        onValueChange = { draftFeedback = it },
                        placeholder = { Text(fbStr.feedbackHint, color = ForkixColors.InkTelemetry) },
                        singleLine = false,
                        maxLines = 4,
                        enabled = !fp.submitting,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ForkixColors.SignalOrange,
                            unfocusedBorderColor = ForkixColors.BorderActive,
                            focusedTextColor = ForkixColors.InkPrimary,
                            unfocusedTextColor = ForkixColors.InkPrimary,
                            focusedContainerColor = ForkixColors.BgWell,
                            unfocusedContainerColor = ForkixColors.BgWell,
                        ),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp),
                    )
                    if (!fp.error.isNullOrBlank()) {
                        Text(fp.error, style = ForkixType.MonoData, color = ForkixColors.DangerLocked)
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
                        style = ForkixType.Telemetry,
                        color = ForkixColors.SignalOrange,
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
                        style = ForkixType.Telemetry,
                        color = ForkixColors.InkSecondary,
                    )
                }
            },
        )
    }

    // Shared Plan Deep-Link Preview
    state.sharedPlanPreview?.let { sharedApps ->
        AlertDialog(
            onDismissRequest = vm::dismissSharedPlan,
            containerColor = ForkixColors.BgSurface,
            shape = RoundedCornerShape(ForkixDimens.CardRadius),
            title = { Text("Plan compartido · ${sharedApps.size} reemplazos", style = ForkixType.CardTitle, color = ForkixColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sharedApps.forEach { a ->
                        Text("${a.replacesLabel} → ${a.name}", style = ForkixType.MonoData, color = ForkixColors.InkPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.importSharedPlan(sharedApps) }) {
                    Text("CARGAR EN MI TELÉFONO", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissSharedPlan) {
                    Text("CERRAR", style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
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
        animationSpec = ForkixMotion.defaultSpatial(reducedMotion),
        label = "dockDrop",
    )
    val density = LocalDensity.current
    val navInsetPx = WindowInsets.navigationBars.getBottom(density)
    val str = LocalStrings.current
    val tabSpecs = remember(str, remainingCount, updateCount) {
        listOf(
            GlassNavTabSpec(MainTab.HOME, str.tabStore, Icons.Rounded.Apps),
            GlassNavTabSpec(MainTab.UPGRADE, str.tabUpgrade, Icons.Rounded.Shield),
            GlassNavTabSpec(MainTab.PLAN, str.tabPlan, Icons.Rounded.Checklist, badgeCount = remainingCount),
            GlassNavTabSpec(MainTab.RADAR, str.tabRadar, Icons.Rounded.Radar),
            GlassNavTabSpec(MainTab.SETTINGS, str.tabSettings, Icons.Rounded.Tune, badgeCount = updateCount),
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
            selected = when (activeTab) {
                MainTab.MORPHE, MainTab.UPDATES -> MainTab.HOME
                else -> activeTab
            },
            onSelect = onSelect,
            screenBackdrop = screenBackdrop,
        )
    }
}
