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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.local.CartridgeEntity
import app.handset.store.engine.AppInstallProgress
import app.handset.store.engine.InstalledAppMatch
import app.handset.store.engine.ShizukuInstaller
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.ui.HandsetUiState
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HardwareSectionHeader
import app.handset.store.ui.components.LedgerHairline
import app.handset.store.ui.components.StorePtrIndicator
import app.handset.store.ui.components.bottomHairline
import app.handset.store.ui.components.reveal
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetSoundEvent
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.ScrollTickEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    state: HandsetUiState,
    onCheckUpdates: () -> Unit,
    onSyncCatalog: () -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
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
) {
    val context = LocalContext.current
    val sounds = LocalHandsetSounds.current
    val listState = rememberLazyListState()
    ScrollTickEffect(listState)
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Updates, 1 = Saved, 2 = Tools & Settings
    var cartridgeUrl by remember { mutableStateOf("") }
    var editingVtKey by remember { mutableStateOf(false) }
    var vtDraftKey by remember(state.virusTotalApiKey) { mutableStateOf(state.virusTotalApiKey) }

    val readyUpdates = remember(state.installedMatches) {
        state.installedMatches.filter { it.hasUpdate && !it.isPendingBuild }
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

    val ptrState = rememberPullToRefreshState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HandsetColors.BgChassis),
    ) {
        // Segmented 6.dp Hardware Sub-Tab Keys
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "UPDATES (${readyUpdates.size})",
                "SAVED (${bookmarkedApps.size})",
                "TOOLS",
            ).forEachIndexed { idx, title ->
                val active = subTab == idx
                HardwareKeyButton(
                    label = title,
                    tone = if (active) HardwareKeyTone.DARK_ACTIVE else HardwareKeyTone.MUTED,
                    modifier = Modifier.weight(1f),
                    minHeight = 36.dp,
                    horizontalPad = 6.dp,
                    onClick = { subTab = idx },
                )
            }
        }
        LedgerHairline()

        PullToRefreshBox(
            isRefreshing = state.isSyncing,
            onRefresh = {
                if (subTab == 0) onCheckUpdates() else onSyncCatalog()
            },
            state = ptrState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            indicator = {
                StorePtrIndicator(
                    state = ptrState,
                    refreshing = state.isSyncing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            ) {
                if (subTab == 0) {
                    item("update_controls") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HardwareKeyButton(
                                label = "CHECK NOW",
                                tone = HardwareKeyTone.DARK_ACTIVE,
                                modifier = Modifier.weight(1f),
                                minHeight = 40.dp,
                                onClick = onCheckUpdates,
                            )
                            if (readyUpdates.isNotEmpty()) {
                                HardwareKeyButton(
                                    label = "UPDATE ALL (${readyUpdates.size})",
                                    tone = HardwareKeyTone.PRIMARY_ORANGE,
                                    modifier = Modifier.weight(1f),
                                    minHeight = 40.dp,
                                    onClick = { readyUpdates.forEach { onInstall(it.app) } },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    if (state.installedMatches.isEmpty()) {
                        item("empty_updates") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                                    .background(HandsetColors.BgSurface)
                                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                    .padding(16.dp),
                            ) {
                                Text("No catalog apps detected locally yet", style = HandsetType.CardTitle, color = HandsetColors.InkPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Install apps from Store or Plan and Handset will track versions automatically.",
                                    style = HandsetType.BodySmall,
                                    color = HandsetColors.InkSecondary,
                                )
                            }
                        }
                    } else {
                        if (readyUpdates.isNotEmpty()) {
                            item("hdr_ready") {
                                HardwareSectionHeader(
                                    title = "READY TO UPDATE",
                                    count = readyUpdates.size,
                                    active = true,
                                )
                            }
                            updateLedgerRows(
                                matches = readyUpdates,
                                state = state,
                                onOpenDetail = onOpenDetail,
                                onInstall = onInstall,
                                onCancelDownload = onCancelDownload,
                            )
                        }

                        if (pendingBuilds.isNotEmpty()) {
                            item("hdr_pending") {
                                Spacer(Modifier.height(6.dp))
                                HardwareSectionHeader(
                                    title = "PENDING UPSTREAM BUILDS",
                                    count = pendingBuilds.size,
                                    active = false,
                                )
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
                            item("hdr_uptodate") {
                                Spacer(Modifier.height(6.dp))
                                HardwareSectionHeader(
                                    title = "UP TO DATE",
                                    count = upToDateInstalled.size,
                                    active = false,
                                )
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
                } else if (subTab == 1) {
                    if (bookmarkedApps.isEmpty()) {
                        item("empty_saved") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                                    .background(HandsetColors.BgSurface)
                                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                    .padding(16.dp),
                            ) {
                                Text("No saved apps yet", style = HandsetType.CardTitle, color = HandsetColors.InkPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Tap the bookmark icon on any app detail sheet to keep favorites handy here.",
                                    style = HandsetType.BodySmall,
                                    color = HandsetColors.InkSecondary,
                                )
                            }
                        }
                    } else {
                        item("hdr_saved") {
                            HardwareSectionHeader(
                                title = "SAVED APPS",
                                count = bookmarkedApps.size,
                                active = true,
                            )
                        }
                        itemsIndexed(bookmarkedApps, key = { _, it -> "saved:${it.id}" }) { idx, app ->
                            val progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle
                            val isInstalled = app.packageName in state.installedPackageNames
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = null,
                                        fadeOutSpec = null,
                                        placementSpec = HandsetMotion.defaultSpatial(state.reducedMotion),
                                    )
                                    .reveal(idx)
                                    .bottomHairline()
                                    .clickable {
                                        sounds?.play(HandsetSoundEvent.CLICK)
                                        onOpenDetail(app)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppIconWell(app = app, sizeDp = 44, sharedKey = "upd_icon:${app.id}")
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        app.name.removeSuffix("*"),
                                        style = HandsetType.CardTitle.copy(fontSize = 15.5.sp),
                                        color = HandsetColors.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        humanPayoffSubtitle(app),
                                        style = HandsetType.BodySmall.copy(fontSize = 12.sp),
                                        color = HandsetColors.InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                StoreActionPill(
                                    isInstalled = isInstalled,
                                    progress = progress,
                                    subtleGetPill = true,
                                    compact = true,
                                    onInstall = { onInstall(app) },
                                    onCancel = { onCancelDownload(app.id) },
                                )
                                Spacer(Modifier.width(8.dp))
                                HardwareKeyButton(
                                    label = "×",
                                    tone = HardwareKeyTone.MUTED,
                                    minHeight = 32.dp,
                                    horizontalPad = 10.dp,
                                    onClick = { onToggleBookmark(app.id) },
                                )
                            }
                        }
                    }
                } else {
                    item("tools_audio_motion_shizuku") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                                .background(HandsetColors.BgSurface)
                                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                .padding(14.dp),
                        ) {
                            Text("AUDIO, INSTALLER & DIAGNOSTICS", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                state.syncStatusText,
                                style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                color = HandsetColors.InkTelemetry,
                            )
                            Spacer(Modifier.height(10.dp))

                            SettingToggleRow(
                                title = "TACTILE HARDWARE SOUNDS",
                                valueLabel = if (state.soundEffects) "ON" else "OFF",
                                active = state.soundEffects,
                                onClick = onToggleSoundEffects,
                            )
                            if (state.soundEffects) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        "VOLUME ${(state.soundVolume * 100).toInt()}%",
                                        style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                        color = HandsetColors.InkSecondary,
                                    )
                                    Slider(
                                        value = state.soundVolume,
                                        onValueChange = onSetSoundVolume,
                                        valueRange = 0f..1f,
                                        modifier = Modifier.weight(1f),
                                        colors = SliderDefaults.colors(
                                            thumbColor = HandsetColors.SignalOrange,
                                            activeTrackColor = HandsetColors.SignalOrange,
                                            inactiveTrackColor = HandsetColors.BorderActive,
                                        ),
                                    )
                                }
                                SettingToggleRow(
                                    title = "LIST SCROLL DETENTS",
                                    valueLabel = if (state.soundScrollTicks) "ON" else "OFF",
                                    active = state.soundScrollTicks,
                                    onClick = onToggleSoundScrollTicks,
                                )
                                Spacer(Modifier.height(6.dp))
                                SettingToggleRow(
                                    title = "RESPECT SILENT / DND MODE",
                                    valueLabel = if (state.soundRespectSilent) "ON" else "OFF",
                                    active = state.soundRespectSilent,
                                    onClick = onToggleSoundRespectSilent,
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            val shizukuStatus = remember(state.useShizuku) {
                                when {
                                    state.useShizuku && ShizukuInstaller.hasPermission() -> "ACTIVE"
                                    ShizukuInstaller.isAvailable() -> "READY"
                                    else -> "OFF"
                                }
                            }
                            SettingToggleRow(
                                title = "SHIZUKU SILENT INSTALLER",
                                valueLabel = shizukuStatus,
                                active = state.useShizuku,
                                onClick = onToggleUseShizuku,
                            )

                            Spacer(Modifier.height(8.dp))
                            SettingToggleRow(
                                title = "REDUCED MOTION",
                                valueLabel = if (state.reducedMotion) "ON" else "OFF",
                                active = state.reducedMotion,
                                onClick = { onSetReducedMotion(!state.reducedMotion) },
                            )

                            Spacer(Modifier.height(8.dp))
                            SettingToggleRow(
                                title = "VIRUSTOTAL API KEY",
                                valueLabel = if (state.virusTotalApiKey.isNotBlank()) "SAVED (${state.virusTotalApiKey.take(4)}••••)" else "NOT SET",
                                active = state.virusTotalApiKey.isNotBlank(),
                                onClick = { editingVtKey = !editingVtKey },
                            )
                            if (editingVtKey) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                            .background(HandsetColors.BgWell)
                                            .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.KeyRadius))
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (vtDraftKey.isEmpty()) {
                                            Text("Paste VirusTotal API key", style = HandsetType.MonoData, color = HandsetColors.InkTelemetry)
                                        }
                                        BasicTextField(
                                            value = vtDraftKey,
                                            onValueChange = { vtDraftKey = it },
                                            singleLine = true,
                                            textStyle = HandsetType.MonoData.copy(color = HandsetColors.InkPrimary),
                                            cursorBrush = SolidColor(HandsetColors.SignalOrange),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    HardwareKeyButton(
                                        label = "SAVE",
                                        tone = HardwareKeyTone.PRIMARY_ORANGE,
                                        minHeight = 38.dp,
                                        onClick = {
                                            onSaveVirusTotalApiKey(vtDraftKey.trim())
                                            editingVtKey = false
                                        },
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            HardwareKeyButton(
                                label = if (state.isSyncing) "SYNCING CATALOG…" else "REFRESH CATALOG INDEX",
                                tone = HardwareKeyTone.PRIMARY_ORANGE,
                                modifier = Modifier.fillMaxWidth(),
                                minHeight = 40.dp,
                                onClick = onSyncCatalog,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HardwareKeyButton(
                                    label = "SIMULATE PHONE",
                                    tone = HardwareKeyTone.DARK_ACTIVE,
                                    modifier = Modifier.weight(1f),
                                    minHeight = 38.dp,
                                    onClick = onOpenManualQuiz,
                                )
                                HardwareKeyButton(
                                    label = "EXPORT BACKUP",
                                    tone = HardwareKeyTone.DARK_ACTIVE,
                                    modifier = Modifier.weight(1f),
                                    minHeight = 38.dp,
                                    onClick = {
                                        val json = onExportBackupJson()
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/json"
                                            putExtra(Intent.EXTRA_TEXT, json)
                                        }
                                        context.startActivity(Intent.createChooser(send, "Export Handset Backup JSON"))
                                    },
                                )
                            }
                            if (state.leftoverApkCount > 0) {
                                Spacer(Modifier.height(8.dp))
                                HardwareKeyButton(
                                    label = "PURGE ${state.leftoverApkCount} CACHED APKS",
                                    tone = HardwareKeyTone.DANGER,
                                    modifier = Modifier.fillMaxWidth(),
                                    minHeight = 38.dp,
                                    onClick = onCleanApks,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    item("cartridge_mount") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                                .background(HandsetColors.BgSurface)
                                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                .padding(14.dp),
                        ) {
                            Text("EXTERNAL CARTRIDGE FEEDS", style = HandsetType.Telemetry, color = HandsetColors.CatCustom)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Mount custom JSON repository indexes alongside the primary catalog.",
                                style = HandsetType.BodySmall,
                                color = HandsetColors.InkSecondary,
                            )
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                    .background(HandsetColors.BgWell)
                                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.KeyRadius))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                if (cartridgeUrl.isEmpty()) {
                                    Text("https://example.org/apps.json", style = HandsetType.MonoData, color = HandsetColors.InkTelemetry)
                                }
                                BasicTextField(
                                    value = cartridgeUrl,
                                    onValueChange = { cartridgeUrl = it },
                                    singleLine = true,
                                    textStyle = HandsetType.MonoData.copy(color = HandsetColors.InkPrimary),
                                    cursorBrush = SolidColor(HandsetColors.SignalOrange),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            HardwareKeyButton(
                                label = "+ MOUNT CARTRIDGE",
                                tone = HardwareKeyTone.DARK_ACTIVE,
                                modifier = Modifier.fillMaxWidth(),
                                minHeight = 38.dp,
                                onClick = {
                                    if (cartridgeUrl.startsWith("https://")) {
                                        onAddCartridge(cartridgeUrl)
                                        cartridgeUrl = ""
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    itemsIndexed(state.cartridges, key = { _, it -> "cart:${it.url}" }) { _, c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(HandsetColors.BgChassis)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.title, style = HandsetType.CardTitle.copy(fontSize = 15.sp), color = HandsetColors.InkPrimary)
                                Text("${c.appCount} apps · ${c.url}", style = HandsetType.MonoData.copy(fontSize = 10.sp), color = HandsetColors.InkTelemetry, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HardwareKeyButton(
                                    label = if (c.enabled) "ON" else "OFF",
                                    tone = if (c.enabled) HardwareKeyTone.DONE_GREEN else HardwareKeyTone.MUTED,
                                    onClick = { onToggleCartridge(c) },
                                )
                                HardwareKeyButton(
                                    label = "✕",
                                    tone = HardwareKeyTone.DANGER,
                                    horizontalPad = 10.dp,
                                    onClick = { onRemoveCartridge(c) },
                                )
                            }
                        }
                        LedgerHairline()
                    }
                }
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
        val progress = state.downloadStates[match.app.id] ?: AppInstallProgress.Idle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .animateItem(
                    fadeInSpec = null,
                    fadeOutSpec = null,
                    placementSpec = HandsetMotion.defaultSpatial(state.reducedMotion),
                )
                .reveal(idx)
                .bottomHairline()
                .clickable {
                    sounds?.play(HandsetSoundEvent.CLICK)
                    onOpenDetail(match.app)
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconWell(app = match.app, sizeDp = 44, sharedKey = "upd_icon:${match.app.id}")
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = match.app.name.removeSuffix("*"),
                    style = HandsetType.CardTitle.copy(fontSize = 15.5.sp),
                    color = HandsetColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        match.isPendingBuild -> "${match.installedVersion} → Pending build"
                        else -> "${match.installedVersion} → ${match.latestVersion}"
                    },
                    style = HandsetType.MonoData,
                    color = if (match.hasUpdate && !match.isPendingBuild) HandsetColors.SignalOrange else HandsetColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            when {
                progress.isActiveDownload -> {
                    StoreActionPill(
                        isInstalled = true,
                        progress = progress,
                        compact = true,
                        onInstall = { onInstall(match.app) },
                        onCancel = { onCancelDownload(match.app.id) },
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
                    HardwareKeyButton(
                        label = "BUILDING",
                        tone = HardwareKeyTone.MUTED,
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoTarget)))
                            }
                        },
                    )
                }
                else -> {
                    HardwareKeyButton(
                        label = if (match.hasUpdate) "UPDATE" else "REINSTALL",
                        tone = if (match.hasUpdate) HardwareKeyTone.PRIMARY_ORANGE else HardwareKeyTone.MUTED,
                        onClick = { onInstall(match.app) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingToggleRow(
    title: String,
    valueLabel: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val sounds = LocalHandsetSounds.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
            .background(HandsetColors.BgElevated)
            .border(
                1.dp,
                if (active) HandsetColors.SignalOrange else HandsetColors.BorderActive,
                RoundedCornerShape(HandsetDimens.KeyRadius),
            )
            .clickable {
                sounds?.tap()
                onClick()
            }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkPrimary)
        Text(
            text = valueLabel,
            style = HandsetType.Telemetry.copy(fontSize = 10.sp),
            color = if (active) HandsetColors.SignalOrange else HandsetColors.InkTelemetry,
        )
    }
}
