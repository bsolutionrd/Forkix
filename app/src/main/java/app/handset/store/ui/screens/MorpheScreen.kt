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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.StoreCategory
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.HandsetUiState
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.DotMatrixSurface
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HardwareSectionHeader
import app.handset.store.ui.components.StorePtrIndicator
import app.handset.store.ui.components.UnderlineTabRail
import app.handset.store.ui.components.hardwarePress
import app.handset.store.ui.components.reveal
import app.handset.store.ui.components.segmentedCardShape
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetIcon
import app.handset.store.ui.theme.HandsetSoundEvent
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.NavIconKind
import app.handset.store.ui.theme.ScrollTickEffect

private enum class MorpheFilterGroup(val label: String) {
    ALL("All"),
    MEDIA("Media & Music"),
    SOCIAL("Social"),
    PRODUCTIVITY("Productivity"),
    CUSTOMIZATION("Customization"),
    UTILITY("Utility & Health"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorpheScreen(
    state: HandsetUiState,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onSyncRepo: () -> Unit,
    onChangeRepoSlug: (String) -> Unit,
    onDownloadAllMissing: (List<HandsetAppItem>) -> Unit,
) {
    val sounds = LocalHandsetSounds.current
    val listState = rememberLazyListState()
    ScrollTickEffect(listState)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(MorpheFilterGroup.ALL) }

    val coreCompanionIds = remember { setOf("microG-re", "morphe") }
    val coreApps = remember(state.allApps) {
        state.allApps.filter { it.id in coreCompanionIds }
    }

    val allMorpheBuilds = remember(state.allApps) {
        state.allApps.filter { app ->
            app.id !in coreCompanionIds &&
                app.id != "upm" &&
                !app.id.startsWith("morphe_asset:") &&
                app.downloadUrl.startsWith("http", ignoreCase = true) &&
                !app.id.contains("disney", ignoreCase = true) &&
                !app.name.contains("disney", ignoreCase = true) && (
                app.id.endsWith("-rvb") ||
                    app.id.contains("-morphe", ignoreCase = true) ||
                    app.id.contains("-piko", ignoreCase = true) ||
                    app.id.contains("-revanced", ignoreCase = true) ||
                    app.name.contains("Morphe", ignoreCase = true) ||
                    app.name.contains("Piko", ignoreCase = true) ||
                    app.name.contains("Patch", ignoreCase = true)
                )
        }.sortedWith(
            compareByDescending<HandsetAppItem> { it.isRecommended }
                .thenBy { it.name.removeSuffix("*").lowercase() },
        )
    }

    val displayedBuilds = remember(allMorpheBuilds, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        allMorpheBuilds.filter { app ->
            val catOk = when (activeFilter) {
                MorpheFilterGroup.ALL -> true
                MorpheFilterGroup.MEDIA -> app.category == StoreCategory.MEDIA || app.category == StoreCategory.MUSIC
                MorpheFilterGroup.SOCIAL -> app.category == StoreCategory.SOCIAL
                MorpheFilterGroup.PRODUCTIVITY -> app.category == StoreCategory.PRODUCTIVITY || app.category == StoreCategory.EDUCATION || app.category == StoreCategory.READING
                MorpheFilterGroup.CUSTOMIZATION -> app.category == StoreCategory.CUSTOMIZATION
                MorpheFilterGroup.UTILITY -> app.category == StoreCategory.UTILITY || app.category == StoreCategory.PRIVACY || app.category == StoreCategory.HEALTH || app.category == StoreCategory.DEVELOPMENT
            }
            (q.isNotEmpty() || catOk) && (q.isEmpty() || app.searchBlob.contains(q))
        }
    }

    val missingDisplayedCount = remember(displayedBuilds, state.installedPackageNames) {
        displayedBuilds.count { it.packageName.isBlank() || it.packageName !in state.installedPackageNames }
    }

    val ptrState = rememberPullToRefreshState()

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Search + Batch Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.KeyRadius))
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HandsetIcon(
                    kind = NavIconKind.FIND,
                    tint = if (searchQuery.isNotEmpty()) HandsetColors.SignalOrange else HandsetColors.InkSecondary,
                    size = 16.dp,
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = HandsetType.Body.copy(fontSize = 14.sp, color = HandsetColors.InkPrimary),
                    cursorBrush = SolidColor(HandsetColors.SignalOrange),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search ${allMorpheBuilds.size} Morphe builds…",
                                    style = HandsetType.Body.copy(fontSize = 14.sp),
                                    color = HandsetColors.InkTelemetry,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        }
                    },
                )
                if (searchQuery.isNotEmpty()) {
                    Text(
                        text = "✕",
                        style = HandsetType.MonoData.copy(fontSize = 13.sp),
                        color = HandsetColors.InkSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                sounds?.tap()
                                searchQuery = ""
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            HardwareKeyButton(
                label = if (missingDisplayedCount > 0) "GET ALL ($missingDisplayedCount)" else "ALL DONE",
                tone = if (missingDisplayedCount > 0) HardwareKeyTone.PRIMARY_ORANGE else HardwareKeyTone.DONE_GREEN,
                minHeight = 42.dp,
                enabled = missingDisplayedCount > 0,
                onClick = { onDownloadAllMissing(displayedBuilds) },
            )
        }

        PullToRefreshBox(
            isRefreshing = state.isSyncingMorphe,
            onRefresh = onSyncRepo,
            state = ptrState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            indicator = {
                StorePtrIndicator(
                    state = ptrState,
                    refreshing = state.isSyncingMorphe,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                item("morphe_cockpit") {
                    DotMatrixSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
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
                                    Text("MORPHE BUILDS · CURATED CHANNEL", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                                    Text(
                                        text = "${allMorpheBuilds.size} Verified Builds",
                                        style = HandsetType.CardTitle.copy(fontSize = 18.sp),
                                        color = HandsetColors.InkPrimary,
                                    )
                                }
                                HardwareKeyButton(
                                    label = if (state.isSyncingMorphe) "CHECKING…" else "REFRESH",
                                    tone = HardwareKeyTone.DARK_ACTIVE,
                                    minHeight = 32.dp,
                                    onClick = onSyncRepo,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Curated Morphe, Piko & patch APKs · Handset Verified",
                                style = HandsetType.MonoData.copy(fontSize = 11.sp),
                                color = HandsetColors.InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (state.morpheSyncStatus.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = state.morpheSyncStatus,
                                    style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                    color = if (state.morpheLiveAssetCount > 0) HandsetColors.TrustVerified else HandsetColors.InkTelemetry,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                // Core Companion Runtime (MicroG-RE + Morphe Manager)
                if (coreApps.isNotEmpty() && searchQuery.isBlank() && activeFilter == MorpheFilterGroup.ALL) {
                    item("morphe_core") {
                        HardwareSectionHeader(
                            title = "CORE RUNTIME",
                            count = coreApps.size,
                            active = true,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            coreApps.take(2).forEach { coreApp ->
                                val installed = coreApp.packageName.isNotBlank() && coreApp.packageName in state.installedPackageNames
                                val dl = state.downloadStates[coreApp.id] ?: AppInstallProgress.Idle
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .hardwarePress(
                                            shape = RoundedCornerShape(HandsetDimens.CardRadius),
                                            onClick = { onOpenDetail(coreApp) },
                                        )
                                        .background(HandsetColors.BgSurface)
                                        .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AppIconWell(app = coreApp, sizeDp = 34, sharedKey = "morphe:${coreApp.id}", progress = dl)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = coreApp.name.removeSuffix("*"),
                                            style = HandsetType.CardTitle.copy(fontSize = 13.sp),
                                            color = HandsetColors.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = displayAssetTelemetry(coreApp),
                                            style = HandsetType.MonoData.copy(fontSize = 10.sp),
                                            color = HandsetColors.InkTelemetry,
                                            maxLines = 1,
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    StoreActionPill(
                                        isInstalled = installed,
                                        progress = dl,
                                        compact = true,
                                        subtleGetPill = true,
                                        onInstall = { onInstall(coreApp) },
                                        onCancel = { onCancelDownload(coreApp.id) },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }

                item("morphe_tabs") {
                    UnderlineTabRail(
                        items = MorpheFilterGroup.entries,
                        selected = activeFilter,
                        labelOf = { it.label },
                        onSelect = { activeFilter = it },
                    )
                    Spacer(Modifier.height(6.dp))
                    HardwareSectionHeader(
                        title = if (searchQuery.isNotBlank()) "MATCHING BUILDS" else "MORPHE RELEASES",
                        count = displayedBuilds.size,
                        active = false,
                    )
                }

                itemsIndexed(
                    items = displayedBuilds,
                    key = { _, it -> "mrp:${it.id}" },
                    contentType = { _, _ -> "morphe_row" },
                ) { idx, app ->
                    val isInstalled = app.packageName.isNotBlank() && app.packageName in state.installedPackageNames
                    val progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle
                    val subtitle = remember(app.id, app.summary) { humanPayoffSubtitle(app) }
                    val meta = remember(app.id, app.version, app.sizeLabel, app.replacesLabel) {
                        buildAnnotatedString {
                            append(displayAssetTelemetry(app))
                            append(" · ")
                            withStyle(SpanStyle(color = HandsetColors.TrustUnofficial)) {
                                append("MORPHE")
                            }
                            if (app.replacesLabel.isNotBlank() && app.replacesLabel != "Legacy Android App") {
                                append(" · ${app.replacesLabel.uppercase()}")
                            }
                        }
                    }

                    val rowShape = segmentedCardShape(idx, displayedBuilds.size)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = HandsetMotion.defaultSpatial(state.reducedMotion),
                            )
                            .reveal(idx)
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 2.dp)
                            .clip(rowShape)
                            .background(HandsetColors.BgSurface)
                            .clickable {
                                sounds?.play(HandsetSoundEvent.CLICK)
                                onOpenDetail(app)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconWell(app = app, sizeDp = 46, sharedKey = "morphe:${app.id}", progress = progress)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.name.removeSuffix("*"),
                                style = HandsetType.CardTitle.copy(fontSize = 15.5.sp),
                                color = HandsetColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = subtitle,
                                style = HandsetType.BodySmall.copy(fontSize = 12.sp),
                                color = HandsetColors.InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = meta,
                                style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                color = HandsetColors.InkTelemetry,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        StoreActionPill(
                            isInstalled = isInstalled,
                            progress = progress,
                            subtleGetPill = true,
                            onInstall = { onInstall(app) },
                            onCancel = { onCancelDownload(app.id) },
                        )
                    }
                }
            }
        }
    }
}
