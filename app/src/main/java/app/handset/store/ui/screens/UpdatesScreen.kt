package app.handset.store.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.local.CartridgeEntity
import app.handset.store.data.model.AbiChoice
import app.handset.store.data.model.AppThemeStyle
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.LanguageCatalog
import app.handset.store.engine.AppInstallProgress
import app.handset.store.engine.InstalledAppMatch
import app.handset.store.engine.ShizukuInstaller
import app.handset.store.ui.HandsetUiState
import app.handset.store.ui.UpdatesLayoutHelper
import app.handset.store.ui.components.ActionPillVariant
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.IosAppActionPill
import app.handset.store.ui.components.IosGroupedCard
import app.handset.store.ui.components.IosGroupedNavigationRow
import app.handset.store.ui.components.IosLiquidGlassCircleButton
import app.handset.store.ui.components.IosLiquidSwitch
import app.handset.store.ui.components.IosProgressiveStatusBarBlur
import app.handset.store.ui.components.IosSectionTitle
import app.handset.store.ui.components.IosSegmentedControl
import app.handset.store.ui.components.LargeScreenHeader
import app.handset.store.ui.components.LocalHazeState
import app.handset.store.ui.components.StorePtrIndicator
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.LocalStrings
import app.handset.store.ui.theme.ScrollTickEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    state: HandsetUiState,
    onCheckUpdates: () -> Unit,
    onSyncCatalog: () -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onUpdateAll: (List<InstalledAppMatch>) -> Unit,
    onCancelUpdateAll: () -> Unit,
    onCancelDownload: (String) -> Unit,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onAddCartridge: (String) -> Unit,
    onToggleCartridge: (CartridgeEntity) -> Unit,
    onRemoveCartridge: (CartridgeEntity) -> Unit,
    onOpenManualQuiz: () -> Unit,
    onExportBackupJson: () -> String,
    onToggleSoundEffects: () -> Unit,
    onSetSoundVolume: (Float) -> Unit,
    onToggleSoundRespectSilent: () -> Unit,
    onToggleSoundScrollTicks: () -> Unit,
    onSetReducedMotion: (Boolean) -> Unit,
    onToggleUseShizuku: () -> Unit,
    onCleanApks: () -> Unit,
    onSaveVirusTotalApiKey: (String) -> Unit,
    onOpenLanguageCurrency: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val sounds = LocalHandsetSounds.current
    val str = LocalStrings.current
    val listState = rememberLazyListState()
    ScrollTickEffect(listState)
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    var cartridgeUrl by remember { mutableStateOf("") }
    var editingVtKey by remember { mutableStateOf(false) }
    var vtDraftKey by remember(state.virusTotalApiKey) { mutableStateOf(state.virusTotalApiKey) }

    val (selfUpdateMatch, otherReadyUpdates) = remember(state.installedMatches) {
        UpdatesLayoutHelper.partitionReadyUpdates(state.installedMatches)
    }
    val totalReadyCount = (if (selfUpdateMatch != null) 1 else 0) + otherReadyUpdates.size
    val readyUpdates = remember(selfUpdateMatch, otherReadyUpdates) {
        if (selfUpdateMatch != null) listOf(selfUpdateMatch) + otherReadyUpdates else otherReadyUpdates
    }
    val pendingBuilds = remember(state.installedMatches) {
        state.installedMatches.filter { it.isPendingBuild }
    }
    val upToDateInstalled = remember(state.installedMatches) {
        state.installedMatches.filter { !it.hasUpdate && !it.isPendingBuild }
    }
    val bookmarkedApps = remember(state.bookmarks, state.appsById) {
        state.bookmarks.mapNotNull { state.appsById[it] }
    }

    val showStatusBlur by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }
    val screenHaze = LocalHazeState.current ?: rememberHazeState()
    val ptrState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = state.isSyncing,
        onRefresh = { if (subTab == 0) onCheckUpdates() else onSyncCatalog() },
        state = ptrState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        indicator = {
            StorePtrIndicator(
                state = ptrState,
                refreshing = state.isSyncing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(screenHaze),
                contentPadding = PaddingValues(bottom = 128.dp),
            ) {
                item("updates_header") {
                    LargeScreenHeader(
                        title = str.tabUpdates,
                        actions = {
                            if (state.leftoverApkCount > 0) {
                                IosLiquidGlassCircleButton(
                                    onClick = onCleanApks,
                                    size = 38.dp,
                                    badgeCount = state.leftoverApkCount,
                                    contentDescription = "Clean APKs",
                                ) {
                                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                            IosLiquidGlassCircleButton(
                                onClick = { if (subTab == 0) onCheckUpdates() else onSyncCatalog() },
                                size = 38.dp,
                                contentDescription = str.checkNow,
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            IosLiquidGlassCircleButton(
                                onClick = onOpenSettings,
                                size = 38.dp,
                                contentDescription = "Settings",
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, tint = HandsetColors.AccentBlue, modifier = Modifier.size(19.dp))
                            }
                        },
                    )
                    IosSegmentedControl(
                        options = listOf(
                            "${str.updatesTab} ($totalReadyCount)",
                            "${str.savedTab} (${bookmarkedApps.size})",
                            str.toolsTab,
                        ),
                        selectedIndex = subTab,
                        onSelect = { subTab = it },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                when (subTab) {
                    0 -> {
                        if (selfUpdateMatch != null) {
                            item("pinned_self_update") {
                                val progress = state.downloadStates[selfUpdateMatch.app.id] ?: AppInstallProgress.Idle
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF0E294D), Color(0xFF171D29)),
                                            ),
                                        )
                                        .border(0.75.dp, HandsetColors.AccentBlue.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                                        .clickable { onOpenDetail(selfUpdateMatch.app) }
                                        .padding(16.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AppIconWell(app = selfUpdateMatch.app, sizeDp = 52, progress = progress)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = str.storeUpdateBadge,
                                                color = HandsetColors.AccentBlue,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.5.sp,
                                            )
                                            Text(
                                                text = selfUpdateMatch.app.name.removeSuffix("*"),
                                                color = Color.White,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = "${selfUpdateMatch.installedVersion} → ${selfUpdateMatch.latestVersion}",
                                                color = Color.White.copy(alpha = 0.80f),
                                                fontSize = 13.sp,
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        IosAppActionPill(
                                            label = str.btnUpdate,
                                            variant = ActionPillVariant.PRIMARY_BLUE,
                                            progress = progress,
                                            onClick = { onInstall(selfUpdateMatch.app) },
                                            onCancel = { onCancelDownload(selfUpdateMatch.app.id) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }

                        if (readyUpdates.isNotEmpty()) {
                            item("ready_hdr") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = str.availableUpdatesTitle,
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.4).sp,
                                    )
                                    Text(
                                        text = if (state.isUpdatingAll) str.stopUpdates else "${str.updateAll} ($totalReadyCount)",
                                        color = if (state.isUpdatingAll) HandsetColors.DangerLocked else HandsetColors.AccentBlue,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            if (state.isUpdatingAll) onCancelUpdateAll()
                                            else onUpdateAll(readyUpdates)
                                        },
                                    )
                                }
                            }
                            updateLedgerRows(
                                matches = otherReadyUpdates,
                                state = state,
                                onOpenDetail = onOpenDetail,
                                onInstall = onInstall,
                                onCancelDownload = onCancelDownload,
                            )
                        } else if (state.installedMatches.isEmpty()) {
                            item("empty_updates") {
                                IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF30D158), modifier = Modifier.size(40.dp))
                                        Spacer(Modifier.height(10.dp))
                                        Text(str.allUpToDateTitle, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = str.allUpToDateSubtitle,
                                            color = HandsetColors.InkSecondary,
                                            fontSize = 14.sp,
                                        )
                                        Spacer(Modifier.height(16.dp))
                                        IosAppActionPill(
                                            label = if (state.isSyncing) str.syncingLabel else str.checkNow,
                                            variant = ActionPillVariant.PRIMARY_BLUE,
                                            onClick = onCheckUpdates,
                                        )
                                    }
                                }
                            }
                        }

                        if (pendingBuilds.isNotEmpty()) {
                            item("pending_hdr") {
                                Spacer(Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = str.pendingBuildsTitle,
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text("${pendingBuilds.size}", color = HandsetColors.InkSecondary, fontSize = 14.sp)
                                }
                            }
                            updateLedgerRows(
                                matches = pendingBuilds,
                                state = state,
                                onOpenDetail = onOpenDetail,
                                onInstall = onInstall,
                                onCancelDownload = onCancelDownload,
                            )
                        }

                        if (upToDateInstalled.isNotEmpty()) {
                            item("uptodate_hdr") {
                                Spacer(Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = str.upToDateTitle,
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text("${upToDateInstalled.size}", color = HandsetColors.InkSecondary, fontSize = 14.sp)
                                }
                            }
                            updateLedgerRows(
                                matches = upToDateInstalled,
                                state = state,
                                onOpenDetail = onOpenDetail,
                                onInstall = onInstall,
                                onCancelDownload = onCancelDownload,
                            )
                        }
                    }

                    1 -> {
                        if (bookmarkedApps.isEmpty()) {
                            item("saved_empty") {
                                IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                                    Column(modifier = Modifier.padding(22.dp)) {
                                        Text(str.noSavedAppsTitle, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = str.noSavedAppsSubtitle,
                                            color = HandsetColors.InkSecondary,
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(bookmarkedApps, key = { _, it -> "saved:${it.id}" }) { idx, app ->
                                val isInstalled = app.packageName in state.installedPackageNames
                                val dl = state.downloadStates[app.id] ?: AppInstallProgress.Idle
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            sounds?.tap()
                                            onOpenDetail(app)
                                        }
                                        .padding(horizontal = 20.dp, vertical = 9.dp)
                                        .drawBehind {
                                            if (idx < bookmarkedApps.lastIndex) {
                                                drawLine(
                                                    color = Color.White.copy(alpha = 0.10f),
                                                    start = Offset(72.dp.toPx(), size.height + 9.dp.toPx()),
                                                    end = Offset(size.width, size.height + 9.dp.toPx()),
                                                    strokeWidth = 0.5.dp.toPx(),
                                                )
                                            }
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AppIconWell(app = app, sizeDp = 54, sharedKey = "saved:${app.id}", progress = dl)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.name.removeSuffix("*"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(humanPayoffSubtitle(app), color = HandsetColors.InkSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    IosAppActionPill(
                                        label = str.removeLabel,
                                        variant = ActionPillVariant.MUTED,
                                        onClick = { onToggleBookmark(app.id) },
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    StoreActionPill(
                                        isInstalled = isInstalled,
                                        progress = dl,
                                        packageName = app.packageName,
                                        subtleGetPill = true,
                                        onInstall = { onInstall(app) },
                                        onCancel = { onCancelDownload(app.id) },
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        item("tools_settings") {
                            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                IosSectionTitle(str.appearanceLocaleSection)
                                IosGroupedCard {
                                    IosGroupedNavigationRow(
                                        title = str.themeLabel,
                                        valueText = when (state.themeStyle) {
                                            AppThemeStyle.LIQUID_GLASS -> str.themeLiquidGlass
                                            AppThemeStyle.NORMAL -> str.themeNormal
                                            AppThemeStyle.MATERIAL -> str.themeMaterial
                                        },
                                        icon = Icons.Rounded.Palette,
                                        iconBg = Color(0xFFBF5AF2),
                                        onClick = onOpenSettings,
                                    )
                                    IosGroupedNavigationRow(
                                        title = "${str.languageLabel} & ${str.currencyLabel}",
                                        valueText = "${LanguageCatalog.displayName(state.languageTag, str.systemDefaultLabel)} · ${state.currency}",
                                        icon = Icons.Rounded.Language,
                                        iconBg = Color(0xFF0A84FF),
                                        onClick = onOpenLanguageCurrency,
                                    )
                                    IosGroupedNavigationRow(
                                        title = str.uiSounds,
                                        icon = Icons.Rounded.GraphicEq,
                                        iconBg = Color(0xFFFF375F),
                                        showChevron = false,
                                        trailing = {
                                            IosLiquidSwitch(checked = state.soundEffects, onCheckedChange = { onToggleSoundEffects() })
                                        },
                                    )
                                    if (state.soundEffects) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(str.volumeLabel, color = HandsetColors.InkSecondary, fontSize = 14.sp, modifier = Modifier.width(64.dp))
                                            Slider(
                                                value = state.soundVolume,
                                                onValueChange = onSetSoundVolume,
                                                valueRange = 0f..1f,
                                                modifier = Modifier.weight(1f),
                                                colors = SliderDefaults.colors(
                                                    thumbColor = Color.White,
                                                    activeTrackColor = HandsetColors.AccentBlue,
                                                    inactiveTrackColor = Color(0xFF2C2C2E),
                                                ),
                                            )
                                        }
                                        IosGroupedNavigationRow(
                                            title = str.listScrollTicks,
                                            showChevron = false,
                                            trailing = {
                                                IosLiquidSwitch(checked = state.soundScrollTicks, onCheckedChange = { onToggleSoundScrollTicks() })
                                            },
                                        )
                                        IosGroupedNavigationRow(
                                            title = str.respectSilentDnd,
                                            showChevron = false,
                                            trailing = {
                                                IosLiquidSwitch(checked = state.soundRespectSilent, onCheckedChange = { onToggleSoundRespectSilent() })
                                            },
                                        )
                                    }
                                    IosGroupedNavigationRow(
                                        title = str.reduceMotion,
                                        icon = Icons.Rounded.Speed,
                                        iconBg = Color(0xFF5E5CE6),
                                        showChevron = false,
                                        showDivider = false,
                                        trailing = {
                                            IosLiquidSwitch(checked = state.reducedMotion, onCheckedChange = { onSetReducedMotion(it) })
                                        },
                                    )
                                }

                                Spacer(Modifier.height(20.dp))
                                IosSectionTitle(str.installerSafetySection)
                                val shizukuStatus = remember(state.useShizuku, str) {
                                    when {
                                        state.useShizuku && ShizukuInstaller.hasPermission() -> str.statusActive
                                        ShizukuInstaller.isAvailable() -> str.statusReady
                                        else -> str.statusOff
                                    }
                                }
                                IosGroupedCard {
                                    val recommendedAbi = remember { AbiChoice.recommendedForDevice() }
                                    IosGroupedNavigationRow(
                                        title = str.abiPreferenceLabel,
                                        valueText = if (state.abiPreference == AbiChoice.AUTO) {
                                            "Auto (${recommendedAbi.shortLabel})"
                                        } else {
                                            state.abiPreference.shortLabel
                                        },
                                        icon = Icons.Rounded.Memory,
                                        iconBg = Color(0xFF30D158),
                                        onClick = onOpenSettings,
                                    )
                                    IosGroupedNavigationRow(
                                        title = "${str.shizukuAutoInstall} ($shizukuStatus)",
                                        icon = Icons.Rounded.Bolt,
                                        iconBg = Color(0xFFFF9F0A),
                                        showChevron = false,
                                        trailing = {
                                            IosLiquidSwitch(checked = state.useShizuku, onCheckedChange = { onToggleUseShizuku() })
                                        },
                                    )
                                    IosGroupedNavigationRow(
                                        title = str.virusTotalApiKey,
                                        valueText = if (state.virusTotalApiKey.isNotBlank()) str.savedLabel else str.notSetLabel,
                                        icon = Icons.Rounded.Security,
                                        iconBg = Color(0xFF32ADE6),
                                        onClick = { editingVtKey = !editingVtKey },
                                    )
                                    if (editingVtKey) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF2C2C2E))
                                                    .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                if (vtDraftKey.isEmpty()) {
                                                    Text(str.pasteVtKeyHint, color = HandsetColors.InkTelemetry, fontSize = 14.sp)
                                                }
                                                BasicTextField(
                                                    value = vtDraftKey,
                                                    onValueChange = { vtDraftKey = it },
                                                    singleLine = true,
                                                    textStyle = HandsetType.MonoData.copy(color = Color.White),
                                                    cursorBrush = SolidColor(HandsetColors.AccentBlue),
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                            IosAppActionPill(
                                                label = str.saveLabel,
                                                variant = ActionPillVariant.PRIMARY_BLUE,
                                                onClick = {
                                                    onSaveVirusTotalApiKey(vtDraftKey.trim())
                                                    editingVtKey = false
                                                },
                                            )
                                        }
                                    }
                                    IosGroupedNavigationRow(
                                        title = str.refreshCatalogIndex,
                                        valueText = if (state.isSyncing) str.syncingLabel else null,
                                        icon = Icons.Rounded.CloudDownload,
                                        iconBg = Color(0xFF30D158),
                                        onClick = onSyncCatalog,
                                    )
                                    IosGroupedNavigationRow(
                                        title = str.simulatePhoneAudit,
                                        icon = Icons.Rounded.PhoneAndroid,
                                        iconBg = Color(0xFF0A84FF),
                                        onClick = onOpenManualQuiz,
                                    )
                                    IosGroupedNavigationRow(
                                        title = str.exportBackupJson,
                                        icon = Icons.Rounded.UploadFile,
                                        iconBg = Color(0xFF64D2FF),
                                        showDivider = state.leftoverApkCount > 0,
                                        onClick = {
                                            val json = onExportBackupJson()
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/json"
                                                putExtra(Intent.EXTRA_TEXT, json)
                                            }
                                            context.startActivity(Intent.createChooser(send, str.exportBackupJson))
                                        },
                                    )
                                    if (state.leftoverApkCount > 0) {
                                        IosGroupedNavigationRow(
                                            title = "${str.clearDownloadedApks} (${state.leftoverApkCount})",
                                            titleColor = HandsetColors.DangerLocked,
                                            icon = Icons.Rounded.CleaningServices,
                                            iconBg = HandsetColors.DangerLocked,
                                            showChevron = false,
                                            showDivider = false,
                                            onClick = onCleanApks,
                                        )
                                    }
                                }

                                Spacer(Modifier.height(20.dp))
                                IosSectionTitle(str.externalFeedsSection)
                                IosGroupedCard {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(29.dp)
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(Color(0xFFBF5AF2)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Rounded.Extension, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                            }
                                            Text(str.mountJsonFeed, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF2C2C2E))
                                                    .padding(horizontal = 12.dp),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                if (cartridgeUrl.isEmpty()) {
                                                    Text("https://example.org/apps.json", color = HandsetColors.InkTelemetry, fontSize = 13.5.sp)
                                                }
                                                BasicTextField(
                                                    value = cartridgeUrl,
                                                    onValueChange = { cartridgeUrl = it },
                                                    singleLine = true,
                                                    textStyle = HandsetType.MonoData.copy(color = Color.White),
                                                    cursorBrush = SolidColor(HandsetColors.AccentBlue),
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                            IosAppActionPill(
                                                label = str.addLabel,
                                                variant = ActionPillVariant.PRIMARY_BLUE,
                                                enabled = cartridgeUrl.startsWith("https://"),
                                                onClick = {
                                                    if (cartridgeUrl.startsWith("https://")) {
                                                        onAddCartridge(cartridgeUrl)
                                                        cartridgeUrl = ""
                                                    }
                                                },
                                            )
                                        }
                                        if (state.cartridges.isNotEmpty()) {
                                            Spacer(Modifier.height(12.dp))
                                            state.cartridges.forEachIndexed { cIdx, c ->
                                                IosGroupedNavigationRow(
                                                    title = "${c.title} (${c.appCount})",
                                                    showChevron = false,
                                                    showDivider = cIdx < state.cartridges.lastIndex,
                                                    trailing = {
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                            IosLiquidSwitch(checked = c.enabled, onCheckedChange = { onToggleCartridge(c) })
                                                            IosAppActionPill(
                                                                label = "✕",
                                                                variant = ActionPillVariant.MUTED,
                                                                onClick = { onRemoveCartridge(c) },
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
            }

            if (showStatusBlur) {
                IosProgressiveStatusBarBlur(
                    hazeState = screenHaze,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

private fun LazyListScope.updateLedgerRows(
    matches: List<InstalledAppMatch>,
    state: HandsetUiState,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
) {
    itemsIndexed(matches, key = { _, it -> "upd:${it.app.id}" }) { idx, match ->
        val context = LocalContext.current
        val sounds = LocalHandsetSounds.current
        val str = LocalStrings.current
        val progress = state.downloadStates[match.app.id] ?: AppInstallProgress.Idle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .animateItem(
                    fadeInSpec = null,
                    fadeOutSpec = null,
                    placementSpec = HandsetMotion.defaultSpatial(state.reducedMotion),
                )
                .clickable {
                    sounds?.tap()
                    onOpenDetail(match.app)
                }
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .drawBehind {
                    if (idx < matches.lastIndex) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.10f),
                            start = Offset(72.dp.toPx(), size.height + 10.dp.toPx()),
                            end = Offset(size.width, size.height + 10.dp.toPx()),
                            strokeWidth = 0.5.dp.toPx(),
                        )
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconWell(app = match.app, sizeDp = 52, sharedKey = "upd_icon:${match.app.id}", progress = progress)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = match.app.name.removeSuffix("*"),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        match.isPendingBuild -> "${match.installedVersion} → Pending build"
                        else -> "${match.installedVersion} → ${match.latestVersion}"
                    },
                    color = if (match.hasUpdate && !match.isPendingBuild) HandsetColors.AccentBlue else HandsetColors.InkSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            when {
                progress.isActiveDownload -> {
                    StoreActionPill(
                        isInstalled = true,
                        progress = progress,
                        onInstall = { onInstall(match.app) },
                        onCancel = { onCancelDownload(match.app.id) },
                    )
                }
                progress is AppInstallProgress.Installing -> {
                    IosAppActionPill(
                        label = "...",
                        variant = ActionPillVariant.MUTED,
                        progress = progress,
                        enabled = false,
                        onClick = {},
                    )
                }
                progress is AppInstallProgress.ReadyToInstall -> {
                    IosAppActionPill(
                        label = str.btnInstallCached,
                        variant = ActionPillVariant.PRIMARY_BLUE,
                        onClick = { onInstall(match.app) },
                    )
                }
                progress is AppInstallProgress.Failed -> {
                    IosAppActionPill(
                        label = str.btnRetry,
                        variant = ActionPillVariant.PRIMARY_BLUE,
                        onClick = { onInstall(match.app) },
                    )
                }
                match.isPendingBuild -> {
                    val repoTarget = when {
                        match.app.downloadUrl.contains("codeberg.org", true) && match.app.repoSlug.isNotBlank() ->
                            "https://codeberg.org/${match.app.repoSlug}"
                        match.app.downloadUrl.contains("gitlab.com", true) && match.app.repoSlug.isNotBlank() ->
                            "https://gitlab.com/${match.app.repoSlug}"
                        match.app.repoSlug.isNotBlank() -> "https://github.com/${match.app.repoSlug}"
                        match.app.downloadUrl.startsWith("http") -> match.app.downloadUrl
                        else -> "https://f-droid.org/packages/${match.app.packageName}"
                    }
                    IosAppActionPill(
                        label = str.btnBuilding,
                        variant = ActionPillVariant.MUTED,
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoTarget)))
                            }
                        },
                    )
                }
                else -> {
                    IosAppActionPill(
                        label = if (match.hasUpdate) str.btnUpdate else "REINSTALL",
                        variant = if (match.hasUpdate) ActionPillVariant.PRIMARY_BLUE else ActionPillVariant.SECONDARY_GRAY,
                        onClick = { onInstall(match.app) },
                    )
                }
            }
        }
    }
}
