package com.forkix.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.BuildConfig
import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.model.AppThemeStyle
import com.forkix.app.data.model.CurrencyCatalog
import com.forkix.app.data.model.ForkixLinks
import com.forkix.app.data.model.ForkixStrings
import com.forkix.app.data.model.LanguageCatalog
import com.forkix.app.engine.ForkixNotificationAccess
import com.forkix.app.ui.ForkixUiState
import com.forkix.app.ui.components.IosExpandableSheetOverlay
import com.forkix.app.ui.components.IosGroupedCard
import com.forkix.app.ui.components.IosGroupedNavigationRow
import com.forkix.app.ui.components.IosLiquidGlassCircleButton
import com.forkix.app.ui.components.IosLiquidSwitch
import com.forkix.app.ui.components.IosSectionTitle
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalForkixSounds
import com.forkix.app.ui.theme.LocalStrings

private enum class SettingsSubRoute {
    MAIN,
    LANGUAGE,
    CURRENCY,
    THEME,
    ABI,
    INSTALL_LOG,
}

private fun themeLabelFor(style: AppThemeStyle, str: ForkixStrings): String = when (style) {
    AppThemeStyle.LIQUID_GLASS -> str.themeLiquidGlass
    AppThemeStyle.NORMAL -> str.themeNormal
    AppThemeStyle.MATERIAL -> str.themeMaterial
}

@Composable
fun SettingsModalSheet(
    visible: Boolean,
    state: ForkixUiState,
    onDismiss: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onSelectThemeStyle: (AppThemeStyle) -> Unit,
    onSelectColorMode: (com.forkix.app.data.model.AppColorMode) -> Unit = {},
    onToggleDynamicColor: () -> Unit = {},
    onOpenUpdates: (() -> Unit)? = null,
    onOpenMorphe: (() -> Unit)? = null,
    onSelectAbiPreference: (AbiChoice) -> Unit,
    onCycleConcurrentDownloads: () -> Unit = {},
    onToggleSound: () -> Unit,
    onToggleReducedMotion: () -> Unit,
    onToggleShizuku: () -> Unit,
    onToggleAutoUpdates: () -> Unit = {},
    onToggleAutoUpdateMorphe: () -> Unit = {},
    onToggleAutoUpdatesWifiOnly: () -> Unit = {},
    onToggleAutoUpdatesChargingOnly: () -> Unit = {},
    onToggleCatalogAlerts: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onOpenExternalScan: () -> Unit = {},
    onOpenWishlist: () -> Unit = {},
    onOpenDiscover: () -> Unit = {},
    onAddFdroidRepo: (String, String) -> Unit = { _, _ -> },
    onToggleFdroidRepo: (com.forkix.app.data.local.FdroidRepoEntity) -> Unit = {},
    onRemoveFdroidRepo: (com.forkix.app.data.local.FdroidRepoEntity) -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onToggleIncludeUnofficial: () -> Unit,
    onCleanApks: () -> Unit,
    onSetVtKey: (String) -> Unit,
    onOpenFeedback: (() -> Unit)? = null,
    onOpenGuide: (() -> Unit)? = null,
    onCheckSelfUpdate: (() -> Unit)? = null,
) {
    val str = LocalStrings.current
    var subRoute by remember(visible) { mutableStateOf(SettingsSubRoute.MAIN) }
    var showVtDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = visible && subRoute != SettingsSubRoute.MAIN) {
        subRoute = SettingsSubRoute.MAIN
    }

    val title = when (subRoute) {
        SettingsSubRoute.MAIN -> str.settingsTitle
        SettingsSubRoute.LANGUAGE -> str.languageLabel
        SettingsSubRoute.CURRENCY -> str.currencyLabel
        SettingsSubRoute.THEME -> str.themeLabel
        SettingsSubRoute.ABI -> str.abiPreferenceLabel
        SettingsSubRoute.INSTALL_LOG -> "Registro de instalaciones"
    }

    IosExpandableSheetOverlay(
        visible = visible,
        title = title,
        onDismiss = {
            subRoute = SettingsSubRoute.MAIN
            onDismiss()
        },
        leadingAction = if (subRoute != SettingsSubRoute.MAIN) {
            { backdrop ->
                IosLiquidGlassCircleButton(
                    onClick = { subRoute = SettingsSubRoute.MAIN },
                    backdrop = backdrop,
                    size = 38.dp,
                    contentDescription = str.backLabel,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        } else null,
    ) { topPad, bottomPad ->
        AnimatedContent(
            targetState = subRoute,
            transitionSpec = {
                val forward = targetState != SettingsSubRoute.MAIN
                if (forward) {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
                }
            },
            label = "settingsSubRoute",
        ) { route ->
            when (route) {
                SettingsSubRoute.MAIN -> {
                    val currencyObj = remember(state.currency) { CurrencyCatalog.find(state.currency) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 16.dp, end = 16.dp),
                    ) {
                        item("sec_donate") {
                            val donateContext = LocalContext.current
                            DonateProjectCard(
                                title = str.donateProjectTitle,
                                subtitle = str.donateProjectSubtitle,
                                onClick = {
                                    runCatching {
                                        donateContext.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(ForkixLinks.GITHUB_SPONSORS)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            },
                                        )
                                    }
                                },
                            )
                            Spacer(Modifier.height(22.dp))
                        }

                        item("sec_locale") {
                            IosSectionTitle(str.appearanceLocaleSection)
                            IosGroupedCard {
                                IosGroupedNavigationRow(
                                    title = str.themeLabel,
                                    valueText = themeLabelFor(state.themeStyle, str),
                                    icon = Icons.Rounded.Palette,
                                    iconBg = Color(0xFFBF5AF2),
                                    onClick = { subRoute = SettingsSubRoute.THEME },
                                )
                                IosGroupedNavigationRow(
                                    title = str.languageLabel,
                                    valueText = LanguageCatalog.displayName(state.languageTag, str.systemDefaultLabel),
                                    icon = Icons.Rounded.Language,
                                    iconBg = Color(0xFF0A84FF),
                                    onClick = { subRoute = SettingsSubRoute.LANGUAGE },
                                )
                                IosGroupedNavigationRow(
                                    title = str.currencyLabel,
                                    valueText = "${currencyObj.code} (${currencyObj.symbol})",
                                    icon = Icons.Rounded.CurrencyExchange,
                                    iconBg = Color(0xFF30D158),
                                    onClick = { subRoute = SettingsSubRoute.CURRENCY },
                                )
                                IosGroupedNavigationRow(
                                    title = str.uiSounds,
                                    icon = Icons.Rounded.GraphicEq,
                                    iconBg = Color(0xFFFF375F),
                                    showChevron = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.soundEffects,
                                            onCheckedChange = { onToggleSound() },
                                        )
                                    },
                                )
                                IosGroupedNavigationRow(
                                    title = str.reduceMotion,
                                    icon = Icons.Rounded.Speed,
                                    iconBg = Color(0xFF5E5CE6),
                                    showChevron = false,
                                    showDivider = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.reducedMotion,
                                            onCheckedChange = { onToggleReducedMotion() },
                                        )
                                    },
                                )
                            }
                            Spacer(Modifier.height(22.dp))
                        }

                        item("sec_installer") {
                            val recommendedAbi = remember { AbiChoice.recommendedForDevice() }
                            IosSectionTitle(str.installerSafetySection)
                            IosGroupedCard {
                                IosGroupedNavigationRow(
                                    title = str.concurrentDownloadsLabel,
                                    valueText = "${state.maxConcurrentDownloads}",
                                    icon = Icons.Rounded.Download,
                                    iconBg = Color(0xFF30D158),
                                    onClick = onCycleConcurrentDownloads,
                                )
                                IosGroupedNavigationRow(
                                    title = str.abiPreferenceLabel,
                                    valueText = if (state.abiPreference == AbiChoice.AUTO) {
                                        "Auto (${recommendedAbi.shortLabel})"
                                    } else {
                                        state.abiPreference.shortLabel
                                    },
                                    icon = Icons.Rounded.Memory,
                                    iconBg = Color(0xFF30D158),
                                    onClick = { subRoute = SettingsSubRoute.ABI },
                                )
                                IosGroupedNavigationRow(
                                    title = str.shizukuAutoInstall,
                                    icon = Icons.Rounded.Bolt,
                                    iconBg = Color(0xFFFF9F0A),
                                    showChevron = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.useShizuku,
                                            onCheckedChange = { onToggleShizuku() },
                                        )
                                    },
                                )
                                IosGroupedNavigationRow(
                                    title = str.autoUpdatesToggle,
                                    icon = Icons.Rounded.SystemUpdate,
                                    iconBg = Color(0xFF059669),
                                    showChevron = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.autoUpdatesEnabled,
                                            onCheckedChange = { onToggleAutoUpdates() },
                                        )
                                    },
                                )
                                IosGroupedNavigationRow(
                                    title = str.autoUpdatesMorpheToggle,
                                    icon = Icons.Rounded.Security,
                                    iconBg = Color(0xFF0891B2),
                                    showChevron = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.autoUpdateMorphe,
                                            onCheckedChange = { onToggleAutoUpdateMorphe() },
                                        )
                                    },
                                )
                                IosGroupedNavigationRow(
                                    title = str.autoUpdatesWifiOnlyToggle,
                                    icon = Icons.Rounded.Wifi,
                                    iconBg = Color(0xFF0A84FF),
                                    showChevron = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.autoUpdatesWifiOnly,
                                            onCheckedChange = { onToggleAutoUpdatesWifiOnly() },
                                        )
                                    },
                                )
                                IosGroupedNavigationRow(
                                    title = "Solo cargando",
                                    icon = Icons.Rounded.Bolt,
                                    iconBg = Color(0xFFFF9F0A),
                                    showChevron = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.autoUpdatesChargingOnly,
                                            onCheckedChange = { onToggleAutoUpdatesChargingOnly() },
                                        )
                                    },
                                )
                                Text(
                                    text = str.autoUpdatesHelp,
                                    color = ForkixColors.InkSecondary,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                                val context = LocalContext.current
                                val lifecycleOwner = LocalLifecycleOwner.current
                                var resumeTick by remember { mutableIntStateOf(0) }
                                DisposableEffect(lifecycleOwner) {
                                    val observer = LifecycleEventObserver { _, event ->
                                        if (event == Lifecycle.Event.ON_RESUME) resumeTick++
                                    }
                                    lifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                                }
                                val permissionGranted = remember(resumeTick) {
                                    ForkixNotificationAccess.hasPostPermission(context)
                                }
                                val systemNotificationsEnabled = remember(resumeTick) {
                                    ForkixNotificationAccess.areSystemNotificationsEnabled(context)
                                }
                                val ignoringBattery = remember(resumeTick) {
                                    ForkixNotificationAccess.isIgnoringBatteryOptimizations(context)
                                }
                                val notificationsStatus = ForkixNotificationAccess.notificationStatusLabel(
                                    alertsEnabledInApp = state.catalogAlertsEnabled,
                                    systemEnabled = systemNotificationsEnabled,
                                    permissionGranted = permissionGranted,
                                )
                                IosGroupedNavigationRow(
                                    title = str.notificationsToggle,
                                    valueText = notificationsStatus,
                                    icon = Icons.Rounded.Notifications,
                                    iconBg = Color(0xFFFF9F0A),
                                    showChevron = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.catalogAlertsEnabled && systemNotificationsEnabled,
                                            onCheckedChange = {
                                                if (!systemNotificationsEnabled) {
                                                    onOpenNotificationSettings()
                                                } else {
                                                    onToggleCatalogAlerts()
                                                }
                                            },
                                        )
                                    },
                                )
                                Text(
                                    text = str.notificationsHelp,
                                    color = ForkixColors.InkSecondary,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                                IosGroupedNavigationRow(
                                    title = str.batteryOptimizationTitle,
                                    valueText = if (ignoringBattery) {
                                        str.batteryOptimizationActive
                                    } else {
                                        str.batteryOptimizationNeeded
                                    },
                                    icon = Icons.Rounded.BatterySaver,
                                    iconBg = Color(0xFF30D158),
                                    onClick = onOpenBatterySettings,
                                )
                                Text(
                                    text = str.batteryOptimizationHelp,
                                    color = ForkixColors.InkSecondary,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                                IosGroupedNavigationRow(
                                    title = str.includeUnofficialSavings,
                                    icon = Icons.Rounded.Security,
                                    iconBg = Color(0xFF64D2FF),
                                    showChevron = false,
                                    trailing = {
                                        IosLiquidSwitch(
                                            checked = state.includeUnofficialInTotal,
                                            onCheckedChange = { onToggleIncludeUnofficial() },
                                        )
                                    },
                                )
                                IosGroupedNavigationRow(
                                    title = str.virusTotalApiKey,
                                    valueText = if (state.virusTotalApiKey.isNotBlank()) str.configuredLabel else str.builtInLabel,
                                    icon = Icons.Rounded.Security,
                                    iconBg = Color(0xFF32ADE6),
                                    onClick = { showVtDialog = true },
                                )
                                IosGroupedNavigationRow(
                                    title = str.clearDownloadedApks,
                                    valueText = when {
                                        state.lastCleanupLabel.isNotBlank() -> "Liberado ${state.lastCleanupLabel}"
                                        state.leftoverApkCount > 0 -> "${state.leftoverApkCount} APK"
                                        else -> str.cleanLabel
                                    },
                                    valueColor = if (state.leftoverApkCount > 0) ForkixColors.AccentBlue else ForkixColors.InkSecondary,
                                    icon = Icons.Rounded.CleaningServices,
                                    iconBg = Color(0xFF8E8E93),
                                    showDivider = false,
                                    onClick = onCleanApks,
                                )
                            }
                            Spacer(Modifier.height(22.dp))
                        }

                        item("sec_tools") {
                            IosSectionTitle(str.toolsTab)
                            IosGroupedCard {
                                IosGroupedNavigationRow(
                                    title = "Registro de instalaciones",
                                    valueText = "Últimas 50",
                                    icon = Icons.Rounded.Memory,
                                    iconBg = Color(0xFF8E8E93),
                                    showDivider = false,
                                    onClick = { subRoute = SettingsSubRoute.INSTALL_LOG },
                                )
                            }
                            Spacer(Modifier.height(22.dp))
                        }

                        item("sec_110") {
                            IosSectionTitle("Copia, deseos y repositorios")
                            IosGroupedCard {
                                IosGroupedNavigationRow(title = "Exportar copia de seguridad", icon = Icons.Rounded.UploadFile, iconBg = Color(0xFF0A84FF), onClick = onExportBackup)
                                IosGroupedNavigationRow(title = "Restaurar copia de seguridad", icon = Icons.Rounded.Download, iconBg = Color(0xFF30D158), onClick = onImportBackup)
                                IosGroupedNavigationRow(title = "Mis deseos", icon = Icons.Rounded.Favorite, iconBg = Color(0xFFFF375F), onClick = onOpenWishlist)
                                IosGroupedNavigationRow(title = "Descubrir", icon = Icons.Rounded.Search, iconBg = Color(0xFF059669), onClick = onOpenDiscover)
                                IosGroupedNavigationRow(title = "Escanear apps fuera de FORKIX", icon = Icons.Rounded.Security, iconBg = Color(0xFF0891B2), showDivider = false, onClick = onOpenExternalScan)
                            }
                            Spacer(Modifier.height(12.dp))
                            FdroidReposPanel(
                                repos = state.fdroidRepos,
                                onAdd = onAddFdroidRepo,
                                onToggle = onToggleFdroidRepo,
                                onRemove = onRemoveFdroidRepo,
                            )
                            Spacer(Modifier.height(22.dp))
                        }

                        item("sec_about") {
                            IosSectionTitle(str.storeSection)
                            IosGroupedCard {
                                if (onOpenUpdates != null) {
                                    IosGroupedNavigationRow(
                                        title = str.updatesTab,
                                        valueText = if (state.actionableUpdateCount > 0) "${state.actionableUpdateCount}" else str.allUpToDateTitle,
                                        icon = Icons.Rounded.Bolt,
                                        iconBg = Color(0xFF059669),
                                        onClick = onOpenUpdates,
                                    )
                                }
                                if (onOpenMorphe != null) {
                                    IosGroupedNavigationRow(
                                        title = str.tabMorphe,
                                        icon = Icons.Rounded.Security,
                                        iconBg = Color(0xFF0891B2),
                                        onClick = onOpenMorphe,
                                    )
                                }
                                if (onOpenGuide != null) {
                                    IosGroupedNavigationRow(
                                        title = str.quickGuideLabel,
                                        icon = Icons.Rounded.Search,
                                        iconBg = Color(0xFF30D158),
                                        onClick = {
                                            onDismiss()
                                            onOpenGuide()
                                        },
                                    )
                                }
                                if (onOpenFeedback != null) {
                                    IosGroupedNavigationRow(
                                        title = str.sendFeedback,
                                        icon = Icons.Rounded.ChatBubbleOutline,
                                        iconBg = Color(0xFF0A84FF),
                                        onClick = {
                                            onDismiss()
                                            onOpenFeedback()
                                        },
                                    )
                                }
                                IosGroupedNavigationRow(
                                    title = str.storeVersionLabel,
                                    valueText = "v${BuildConfig.VERSION_NAME}",
                                    showChevron = false,
                                )
                                if (onCheckSelfUpdate != null) {
                                    IosGroupedNavigationRow(
                                        title = "Buscar actualización de FORKIX",
                                        valueText = if (state.selfUpdateChecking) {
                                            "Buscando…"
                                        } else {
                                            "v${BuildConfig.VERSION_NAME}"
                                        },
                                        icon = Icons.Rounded.SystemUpdate,
                                        iconBg = Color(0xFF059669),
                                        showDivider = false,
                                        onClick = onCheckSelfUpdate,
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSubRoute.INSTALL_LOG -> {
                    val context = LocalContext.current
                    val entries = remember { com.forkix.app.engine.InstallDiagnostics.entries(context) }
                    val export = remember(entries) { com.forkix.app.engine.InstallDiagnostics.exportText(context) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 16.dp, end = 16.dp),
                    ) {
                        item("log_actions") {
                            IosGroupedCard {
                                IosGroupedNavigationRow(
                                    title = "Copiar registro",
                                    icon = Icons.Rounded.Check,
                                    iconBg = Color(0xFF0A84FF),
                                    onClick = {
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("FORKIX instalaciones", export))
                                    },
                                )
                                IosGroupedNavigationRow(
                                    title = "Compartir registro",
                                    icon = Icons.Rounded.UploadFile,
                                    iconBg = Color(0xFF30D158),
                                    showDivider = false,
                                    onClick = {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, export)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(Intent.createChooser(send, "Compartir registro de instalaciones"))
                                    },
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                        if (entries.isEmpty()) {
                            item("log_empty") {
                                Text(
                                    text = "Todavía no hay instalaciones registradas.",
                                    color = ForkixColors.InkSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                )
                            }
                        } else {
                            itemsIndexed(entries) { _, entry ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                ) {
                                    Text(entry.line(), color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                SettingsSubRoute.LANGUAGE -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 16.dp, end = 16.dp),
                    ) {
                        item("lang_card") {
                            IosGroupedCard {
                                LanguageCatalog.SUPPORTED.forEachIndexed { idx, opt ->
                                    val selected = opt.tag == state.languageTag
                                    IosGroupedNavigationRow(
                                        title = if (opt.tag.isBlank()) str.systemDefaultLabel else "${opt.nativeName} · ${opt.englishName}",
                                        showChevron = false,
                                        showDivider = idx < LanguageCatalog.SUPPORTED.lastIndex,
                                        onClick = {
                                            onSelectLanguage(opt.tag)
                                            subRoute = SettingsSubRoute.MAIN
                                        },
                                        trailing = {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = ForkixColors.AccentBlue,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSubRoute.CURRENCY -> {
                    var currencyFilter by remember { mutableStateOf("") }
                    val orderedBase = remember(state.currency) {
                        CurrencyCatalog.orderedForSelection(state.currency)
                    }
                    val filtered = remember(currencyFilter, orderedBase) {
                        val q = currencyFilter.trim().lowercase()
                        if (q.isEmpty()) orderedBase
                        else orderedBase.filter {
                            it.code.lowercase().contains(q) || it.name.lowercase().contains(q) || it.symbol.lowercase().contains(q)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 16.dp, end = 16.dp),
                    ) {
                        item("curr_search") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1C1C1E))
                                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = ForkixColors.InkSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = currencyFilter,
                                    onValueChange = { currencyFilter = it },
                                    singleLine = true,
                                    textStyle = ForkixType.BodySmall.copy(fontSize = 15.sp, color = Color.White),
                                    cursorBrush = SolidColor(ForkixColors.AccentBlue),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (currencyFilter.isEmpty()) {
                                                Text(str.searchCurrenciesHint, color = ForkixColors.InkSecondary, fontSize = 15.sp)
                                            }
                                            inner()
                                        }
                                    },
                                )
                            }
                        }
                        item("curr_card") {
                            IosGroupedCard {
                                filtered.forEachIndexed { idx, opt ->
                                    val selected = opt.code.equals(state.currency, ignoreCase = true)
                                    IosGroupedNavigationRow(
                                        title = "${opt.code} · ${opt.symbol} — ${opt.name}",
                                        showChevron = false,
                                        showDivider = idx < filtered.lastIndex,
                                        onClick = {
                                            onSelectCurrency(opt.code)
                                            subRoute = SettingsSubRoute.MAIN
                                        },
                                        trailing = {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = ForkixColors.AccentBlue,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSubRoute.THEME -> {
                    val themeOptions = remember(str) {
                        listOf(
                            Triple(AppThemeStyle.LIQUID_GLASS, str.themeLiquidGlass, str.themeLiquidGlassDesc),
                            Triple(AppThemeStyle.NORMAL, str.themeNormal, str.themeNormalDesc),
                            Triple(AppThemeStyle.MATERIAL, str.themeMaterial, str.themeMaterialDesc),
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 16.dp, end = 16.dp),
                    ) {
                        item("theme_card") {
                            IosGroupedCard {
                                IosGroupedNavigationRow(
                                    title = str.colorModeLabel,
                                    valueText = when (state.colorMode) {
                                        com.forkix.app.data.model.AppColorMode.LIGHT -> str.colorModeLight
                                        com.forkix.app.data.model.AppColorMode.DARK -> str.colorModeDark
                                        com.forkix.app.data.model.AppColorMode.SYSTEM -> str.colorModeSystem
                                    },
                                    showChevron = false,
                                    onClick = {
                                        val next = when (state.colorMode) {
                                            com.forkix.app.data.model.AppColorMode.SYSTEM -> com.forkix.app.data.model.AppColorMode.LIGHT
                                            com.forkix.app.data.model.AppColorMode.LIGHT -> com.forkix.app.data.model.AppColorMode.DARK
                                            com.forkix.app.data.model.AppColorMode.DARK -> com.forkix.app.data.model.AppColorMode.SYSTEM
                                        }
                                        onSelectColorMode(next)
                                    },
                                )
                                IosGroupedNavigationRow(
                                    title = str.dynamicColorLabel,
                                    valueText = if (state.dynamicColor) str.statusActive else str.statusOff,
                                    showChevron = false,
                                    onClick = onToggleDynamicColor,
                                )
                                themeOptions.forEachIndexed { idx, (style, name, desc) ->
                                    val selected = state.themeStyle == style
                                    IosGroupedNavigationRow(
                                        title = name,
                                        valueText = desc,
                                        showChevron = false,
                                        showDivider = idx < themeOptions.lastIndex,
                                        onClick = {
                                            onSelectThemeStyle(style)
                                            subRoute = SettingsSubRoute.MAIN
                                        },
                                        trailing = {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = ForkixColors.AccentBlue,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSubRoute.ABI -> {
                    val recommendedAbi = remember { AbiChoice.recommendedForDevice() }
                    val deviceAbisText = remember { android.os.Build.SUPPORTED_ABIS.joinToString(", ") }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 16.dp, end = 16.dp),
                    ) {
                        item("abi_device_info") {
                            Text(
                                text = "${str.abiRecommendedBadge}: ${recommendedAbi.label} ($deviceAbisText)",
                                color = Color(0xFF30D158),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                        item("abi_card") {
                            IosGroupedCard {
                                AbiChoice.entries.forEachIndexed { idx, abi ->
                                    val selected = state.abiPreference == abi
                                    val isBest = abi == AbiChoice.AUTO || abi == recommendedAbi
                                    IosGroupedNavigationRow(
                                        title = abi.label,
                                        valueText = if (isBest) str.abiRecommendedBadge else null,
                                        valueColor = Color(0xFF30D158),
                                        showChevron = false,
                                        showDivider = idx < AbiChoice.entries.lastIndex,
                                        onClick = {
                                            onSelectAbiPreference(abi)
                                            subRoute = SettingsSubRoute.MAIN
                                        },
                                        trailing = {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = ForkixColors.AccentBlue,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showVtDialog) {
        var keyDraft by remember(showVtDialog) { mutableStateOf(state.virusTotalApiKey) }
        AlertDialog(
            onDismissRequest = { showVtDialog = false },
            containerColor = Color(0xFF1C1C1E),
            shape = RoundedCornerShape(22.dp),
            title = { Text(str.virusTotalApiKey, color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        str.virusTotalHint,
                        color = ForkixColors.InkSecondary,
                        fontSize = 13.5.sp,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF2C2C2E))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (keyDraft.isEmpty()) {
                            Text(str.pasteVtKeyHint, color = ForkixColors.InkTelemetry, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            singleLine = true,
                            textStyle = ForkixType.MonoData.copy(color = Color.White),
                            cursorBrush = SolidColor(ForkixColors.AccentBlue),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetVtKey(keyDraft.trim())
                    showVtDialog = false
                }) {
                    Text(str.saveLabel, color = ForkixColors.AccentBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVtDialog = false }) {
                    Text(str.cancelLabel, color = ForkixColors.InkSecondary)
                }
            },
        )
    }
}

@Composable
private fun DonateProjectCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val lime = Color(0xFF00E599)
    val shape = RoundedCornerShape(22.dp)
    val sounds = LocalForkixSounds.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF1E2027))
            .border(1.dp, lime.copy(alpha = 0.55f), shape)
            .clickable {
                sounds?.tap()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(lime),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color(0xFF003824),
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = ForkixColors.InkPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = ForkixColors.InkSecondary,
                fontSize = 12.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = lime,
            modifier = Modifier.size(22.dp),
        )
    }
}
