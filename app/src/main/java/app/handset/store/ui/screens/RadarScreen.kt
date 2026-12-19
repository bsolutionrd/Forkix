package app.handset.store.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.local.OrbitRepoEntity
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.radar.RadarDiscoveryPreset
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.HandsetUiState
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.DotMatrixSurface
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HardwareSectionHeader
import app.handset.store.ui.components.StorePtrIndicator
import app.handset.store.ui.components.bottomHairline
import app.handset.store.ui.components.hardwarePress
import app.handset.store.ui.components.reveal
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetSoundEvent
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.ScrollTickEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarScreen(
    state: HandsetUiState,
    discoveryPresets: List<RadarDiscoveryPreset>,
    toAppItem: (OrbitRepoEntity) -> HandsetAppItem,
    onAddRepo: (url: String, customName: String, customPkg: String, includePre: Boolean) -> Unit,
    onRefreshRadar: () -> Unit,
    onTogglePreRelease: (OrbitRepoEntity) -> Unit,
    onRemoveRepo: (String) -> Unit,
    onOpenDetail: (HandsetAppItem, String) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
) {
    val sounds = LocalHandsetSounds.current
    val listState = rememberLazyListState()
    ScrollTickEffect(listState)
    var showAddDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(state.radarEntries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) state.radarEntries
        else state.radarEntries.filter {
            it.name.contains(q, true) || it.author.contains(q, true) || it.repoUrl.contains(q, true)
        }
    }

    val ptrState = rememberPullToRefreshState()

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshingRadar,
            onRefresh = onRefreshRadar,
            state = ptrState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                StorePtrIndicator(
                    state = ptrState,
                    refreshing = state.isRefreshingRadar,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            ) {
                item("radar_cockpit") {
                    DotMatrixSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                            .background(HandsetColors.BgSurface)
                            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                            .padding(14.dp),
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("REPO RADAR · TRACKER", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                                    Text(
                                        "${state.radarEntries.size} Custom Sources Tracked",
                                        style = HandsetType.CardTitle,
                                        color = HandsetColors.InkPrimary,
                                    )
                                }
                                HardwareKeyButton(
                                    label = "+ ADD REPO",
                                    tone = HardwareKeyTone.PRIMARY_ORANGE,
                                    onClick = { showAddDialog = true },
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Follow any GitHub, GitLab, Codeberg, or F-Droid repository straight from upstream releases.",
                                style = HandsetType.BodySmall,
                                color = HandsetColors.InkSecondary,
                            )
                            if (state.radarEntries.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                            .background(HandsetColors.BgWell)
                                            .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.KeyRadius))
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text("Filter tracked repos…", style = HandsetType.MonoData, color = HandsetColors.InkTelemetry)
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = HandsetType.MonoData.copy(color = HandsetColors.InkPrimary),
                                            cursorBrush = SolidColor(HandsetColors.SignalOrange),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    HardwareKeyButton(
                                        label = if (state.isRefreshingRadar) "SYNCING…" else "REFRESH",
                                        tone = HardwareKeyTone.DARK_ACTIVE,
                                        minHeight = 36.dp,
                                        onClick = onRefreshRadar,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                // Quick-add discovery strip
                item("radar_discover") {
                    HardwareSectionHeader(
                        title = "DISCOVER UPSTREAM REPOS",
                        count = discoveryPresets.size,
                        active = false,
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(discoveryPresets, key = { it.repoUrl }) { preset ->
                            val alreadyAdded = state.radarEntries.any { it.repoUrl.equals(preset.repoUrl, ignoreCase = true) }
                            Column(
                                modifier = Modifier
                                    .width(224.dp)
                                    .hardwarePress(
                                        shape = RoundedCornerShape(HandsetDimens.CardRadius),
                                        onClick = {
                                            if (!alreadyAdded) {
                                                onAddRepo(preset.repoUrl, preset.name, preset.packageName, false)
                                            }
                                        },
                                    )
                                    .background(HandsetColors.BgSurface)
                                    .border(
                                        1.dp,
                                        if (alreadyAdded) HandsetColors.TrustVerified.copy(alpha = 0.4f) else HandsetColors.BorderHairline,
                                        RoundedCornerShape(HandsetDimens.CardRadius),
                                    )
                                    .padding(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        preset.name,
                                        style = HandsetType.CardTitle.copy(fontSize = 14.5.sp),
                                        color = HandsetColors.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    HardwareKeyButton(
                                        label = if (alreadyAdded) "ADDED" else "+ TRACK",
                                        tone = if (alreadyAdded) HardwareKeyTone.DONE_GREEN else HardwareKeyTone.DARK_ACTIVE,
                                        minHeight = 26.dp,
                                        horizontalPad = 8.dp,
                                        verticalPad = 4.dp,
                                        enabled = !alreadyAdded,
                                        onClick = { onAddRepo(preset.repoUrl, preset.name, preset.packageName, false) },
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    preset.description,
                                    style = HandsetType.BodySmall.copy(fontSize = 11.5.sp),
                                    color = HandsetColors.InkSecondary,
                                    minLines = 2,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                item("radar_list_hdr") {
                    HardwareSectionHeader(
                        title = "TRACKED FEEDS",
                        count = filtered.size,
                        active = filtered.isNotEmpty(),
                    )
                }

                if (filtered.isEmpty()) {
                    item("radar_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                                .background(HandsetColors.BgSurface)
                                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                .padding(16.dp),
                        ) {
                            Text(
                                text = if (state.radarEntries.isEmpty()) "Radar is empty" else "No matching repos",
                                style = HandsetType.CardTitle,
                                color = HandsetColors.InkPrimary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Tap + ADD REPO or pick a repository above to track upstream APK releases.",
                                style = HandsetType.BodySmall,
                                color = HandsetColors.InkSecondary,
                            )
                        }
                    }
                } else {
                    itemsIndexed(filtered, key = { _, it -> it.id }, contentType = { _, _ -> "radar_row" }) { idx, entry ->
                        val app = remember(entry) { toAppItem(entry) }
                        val dl = state.downloadStates[app.id] ?: AppInstallProgress.Idle
                        val isInstalled = app.packageName.isNotBlank() && app.packageName in state.installedPackageNames

                        val currentOnRemove by rememberUpdatedState(onRemoveRepo)
                        val dismissState = rememberSwipeToDismissBoxState()
                        LaunchedEffect(dismissState.currentValue, entry.id) {
                            if (dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd ||
                                dismissState.currentValue == SwipeToDismissBoxValue.EndToStart
                            ) {
                                currentOnRemove(entry.id)
                                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                            }
                        }

                        SwipeToDismissBox(
                            state = dismissState,
                            modifier = Modifier.animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = HandsetMotion.defaultSpatial(),
                            ),
                            backgroundContent = {
                                if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(HandsetColors.DangerLockedDim)
                                            .padding(horizontal = 18.dp),
                                        contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                                            Alignment.CenterStart
                                        } else {
                                            Alignment.CenterEnd
                                        },
                                    ) {
                                        Text("UNTRACK REPO", style = HandsetType.Telemetry, color = HandsetColors.DangerLocked)
                                    }
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .reveal(idx)
                                    .background(HandsetColors.BgChassis)
                                    .bottomHairline()
                                    .clickable {
                                        sounds?.play(HandsetSoundEvent.CLICK)
                                        onOpenDetail(app, "radar")
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppIconWell(app = app, sizeDp = 44, sharedKey = "radar:${app.id}")
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        entry.name,
                                        style = HandsetType.CardTitle.copy(fontSize = 15.5.sp),
                                        color = HandsetColors.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${entry.sourceKind} · ${app.repoSlug}",
                                        style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                        color = HandsetColors.InkTelemetry,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = listOfNotNull(
                                                entry.latestVersion.takeIf { it.isNotBlank() },
                                                entry.sizeLabel.takeIf { it.isNotBlank() },
                                            ).joinToString(" · "),
                                            style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                            color = HandsetColors.SignalOrange,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = if (entry.includePreReleases) "[PRE-RELEASE]" else "[STABLE]",
                                            style = HandsetType.Telemetry.copy(fontSize = 9.sp),
                                            color = if (entry.includePreReleases) HandsetColors.TrustUnofficial else HandsetColors.InkTelemetry,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .clickable { onTogglePreRelease(entry) }
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                StoreActionPill(
                                    isInstalled = isInstalled,
                                    progress = dl,
                                    subtleGetPill = true,
                                    compact = true,
                                    onInstall = { onInstall(app) },
                                    onCancel = { onCancelDownload(app.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var repoUrl by remember { mutableStateOf("") }
        var customName by remember { mutableStateOf("") }
        var customPkg by remember { mutableStateOf("") }
        var includePre by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(HandsetDimens.CardRadius),
            title = { Text("Add Radar Repository", style = HandsetType.CardTitle, color = HandsetColors.InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter a GitHub (owner/repo or URL), GitLab, Codeberg, or F-Droid package URL.",
                        style = HandsetType.BodySmall,
                        color = HandsetColors.InkSecondary,
                    )
                    RadarField(value = repoUrl, onValueChange = { repoUrl = it }, placeholder = "owner/repo or https://github.com/...")
                    RadarField(value = customName, onValueChange = { customName = it }, placeholder = "Optional custom display name")
                    RadarField(value = customPkg, onValueChange = { customPkg = it }, placeholder = "Optional Android package ID")
                    SettingToggleRow(
                        title = "TRACK PRE-RELEASES",
                        valueLabel = if (includePre) "ON" else "OFF",
                        active = includePre,
                        onClick = { includePre = !includePre },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = repoUrl.trim().isNotEmpty(),
                    onClick = {
                        onAddRepo(repoUrl, customName, customPkg, includePre)
                        showAddDialog = false
                    },
                ) {
                    Text("ADD TO RADAR", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("CANCEL", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
                }
            },
        )
    }
}

@Composable
private fun RadarField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
            .background(HandsetColors.BgWell)
            .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.KeyRadius))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(placeholder, style = HandsetType.MonoData, color = HandsetColors.InkTelemetry, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = HandsetType.MonoData.copy(color = HandsetColors.InkPrimary),
            cursorBrush = SolidColor(HandsetColors.SignalOrange),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
