package app.handset.store.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.StoreCategory
import app.handset.store.data.model.TrustTier
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.HandsetUiState
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.DotMatrixSurface
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HardwareSectionHeader
import app.handset.store.ui.components.LocalDockVisible
import app.handset.store.ui.components.CircularDownloadKey
import app.handset.store.ui.components.StorePtrIndicator
import app.handset.store.ui.components.StoreSkeleton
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HandsetUiState,
    onOpenDetail: (HandsetAppItem, String) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onCleanApks: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenPlan: () -> Unit,
    onRefreshCatalog: () -> Unit,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilterId by rememberSaveable { mutableStateOf<String?>(null) }
    var sortMode by rememberSaveable { mutableIntStateOf(0) } // 0 = Recommended, 1 = A-Z
    var isSearchFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val sounds = LocalHandsetSounds.current
    val scope = rememberCoroutineScope()
    val mainListState = rememberLazyListState()
    val featuredListState = rememberLazyListState()
    ScrollTickEffect(mainListState)
    ScrollTickEffect(featuredListState)

    val activeFilter = remember(activeFilterId) {
        activeFilterId?.let { id -> StoreCategory.entries.firstOrNull { it.id == id } }
    }

    val categoryOptions = remember {
        listOf<StoreCategory?>(null) + StoreCategory.entries
    }

    val featuredApps = remember(state.allApps) {
        state.allApps.filter { it.isCurated }.take(8)
    }

    val displayedApps = remember(state.allApps, searchQuery, activeFilter, sortMode) {
        val q = searchQuery.trim().lowercase()
        val filtered = state.allApps.filter { app ->
            (q.isNotEmpty() || activeFilter == null || app.category == activeFilter) &&
                (q.isEmpty() || app.searchBlob.contains(q))
        }
        if (sortMode == 1) filtered.sortedBy { it.name.removeSuffix("*").lowercase() } else filtered
    }

    val showScrollTop by remember(mainListState) {
        derivedStateOf { mainListState.firstVisibleItemIndex > 5 }
    }

    val ptrState = rememberPullToRefreshState()

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Pinned Hardware Search Bar + Sort / Cleaner actions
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
                    .height(44.dp)
                    .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                    .background(HandsetColors.BgSurface)
                    .border(
                        width = if (isSearchFocused) 1.5.dp else 1.dp,
                        color = if (isSearchFocused) HandsetColors.SignalOrange else HandsetColors.BorderActive,
                        shape = RoundedCornerShape(HandsetDimens.KeyRadius),
                    )
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HandsetIcon(
                    kind = NavIconKind.FIND,
                    tint = if (isSearchFocused || searchQuery.isNotEmpty()) HandsetColors.SignalOrange else HandsetColors.InkSecondary,
                    size = 17.dp,
                )
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = HandsetType.Body.copy(fontSize = 14.5.sp, color = HandsetColors.InkPrimary),
                    cursorBrush = SolidColor(HandsetColors.SignalOrange),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged {
                            if (it.isFocused && !isSearchFocused) {
                                sounds?.play(HandsetSoundEvent.SEARCH_ACTIVATE)
                            }
                            isSearchFocused = it.isFocused
                        },
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search ${state.allApps.size} apps…",
                                    style = HandsetType.Body.copy(fontSize = 14.5.sp),
                                    color = HandsetColors.InkTelemetry,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                if (searchQuery.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                sounds?.tap()
                                searchQuery = ""
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "✕",
                            style = HandsetType.MonoData.copy(fontSize = 13.sp),
                            color = HandsetColors.InkSecondary,
                        )
                    }
                }
            }

            HardwareKeyButton(
                label = if (sortMode == 0) "REC" else "A–Z",
                tone = if (sortMode == 1) HardwareKeyTone.DARK_ACTIVE else HardwareKeyTone.MUTED,
                minHeight = 44.dp,
                horizontalPad = 10.dp,
                onClick = { sortMode = if (sortMode == 0) 1 else 0 },
            )

            if (state.leftoverApkCount > 0) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .hardwarePress(
                            shape = RoundedCornerShape(HandsetDimens.KeyRadius),
                            onClick = onCleanApks,
                        )
                        .background(HandsetColors.BgSurface)
                        .border(1.dp, HandsetColors.SignalOrange.copy(alpha = 0.7f), RoundedCornerShape(HandsetDimens.KeyRadius)),
                    contentAlignment = Alignment.Center,
                ) {
                    HandsetIcon(
                        kind = NavIconKind.CLEANER,
                        tint = HandsetColors.SignalOrange,
                        size = 18.dp,
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            PullToRefreshBox(
                isRefreshing = state.isSyncing,
                onRefresh = onRefreshCatalog,
                state = ptrState,
                modifier = Modifier.fillMaxSize(),
                indicator = {
                    StorePtrIndicator(
                        state = ptrState,
                        refreshing = state.isSyncing,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                },
            ) {
                LazyColumn(
                    state = mainListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    // Dot-Matrix Plan / Scanner Cockpit Strip
                    item("plan_strip") {
                        val hasPlan = state.planTotalCount > 0
                        DotMatrixSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .hardwarePress(
                                    shape = RoundedCornerShape(HandsetDimens.CardRadius),
                                    onClick = { if (hasPlan) onOpenPlan() else onOpenScan() },
                                )
                                .background(HandsetColors.BgSurface)
                                .border(
                                    1.dp,
                                    if (hasPlan) HandsetColors.BorderActive else HandsetColors.SignalOrange.copy(alpha = 0.45f),
                                    RoundedCornerShape(HandsetDimens.CardRadius),
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasPlan) {
                                            "YOUR PLAN · ${state.planCompletedCount}/${state.planTotalCount} SWAPPED"
                                        } else {
                                            "PHONE SCANNER · FREE CHECK"
                                        },
                                        style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                                        color = if (hasPlan) HandsetColors.TrustVerified else HandsetColors.InkSecondary,
                                    )
                                    Text(
                                        text = if (hasPlan) "Open drawer or run another scan" else "Detect paid apps & tracker bloat",
                                        style = HandsetType.BodySmall.copy(fontSize = 12.sp),
                                        color = HandsetColors.InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                HardwareKeyButton(
                                    label = if (hasPlan) "OPEN PLAN →" else "SLIDE TO SCAN >>>",
                                    tone = if (hasPlan) HardwareKeyTone.DARK_ACTIVE else HardwareKeyTone.PRIMARY_ORANGE,
                                    onClick = { if (hasPlan) onOpenPlan() else onOpenScan() },
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    // Category tabs
                    item("category_rail") {
                        UnderlineTabRail(
                            items = categoryOptions,
                            selected = activeFilter,
                            labelOf = { it?.label ?: "All" },
                            onSelect = { chosen ->
                                activeFilterId = chosen?.id
                            },
                        )
                        if (state.isSyncing && state.allApps.size <= 50) {
                            StoreSkeleton(rowCount = 5)
                        }
                    }

                    // Featured apps carousel
                    if (searchQuery.isBlank() && activeFilter == null && featuredApps.isNotEmpty()) {
                        item("featured") {
                            Spacer(Modifier.height(6.dp))
                            HardwareSectionHeader(
                                title = "FEATURED",
                                count = featuredApps.size,
                                active = true,
                            )
                            LazyRow(
                                state = featuredListState,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(
                                    featuredApps,
                                    key = { _, it -> "feat:${it.id}" },
                                    contentType = { _, _ -> "featured" },
                                ) { idx, app ->
                                    FeaturedHardwareCard(
                                        index = idx + 1,
                                        app = app,
                                        isInstalled = app.packageName in state.installedPackageNames,
                                        progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle,
                                        onOpenDetail = { onOpenDetail(app, "feat_icon") },
                                        onInstall = { onInstall(app) },
                                        onCancel = { onCancelDownload(app.id) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }

                    // Directory list header
                    item("directory_header") {
                        Spacer(Modifier.height(4.dp))
                        HardwareSectionHeader(
                            title = activeFilter?.label ?: if (searchQuery.isNotBlank()) "RESULTS" else "DIRECTORY",
                            count = displayedApps.size,
                            active = false,
                        )
                    }

                    if (displayedApps.isEmpty()) {
                        item("empty_state") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                                    .background(HandsetColors.BgSurface)
                                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = if (state.isSyncing) "Loading ${activeFilter?.label ?: "catalog"} apps…" else "No matching apps",
                                    style = HandsetType.CardTitle,
                                    color = HandsetColors.InkPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (state.isSyncing) {
                                        "Syncing remaining catalog partitions in background."
                                    } else {
                                        "Try clearing your search or category filter."
                                    },
                                    style = HandsetType.BodySmall,
                                    color = HandsetColors.InkSecondary,
                                )
                                if (searchQuery.isNotBlank() || activeFilter != null) {
                                    Spacer(Modifier.height(12.dp))
                                    HardwareKeyButton(
                                        label = "SHOW ALL APPS",
                                        tone = HardwareKeyTone.PRIMARY_ORANGE,
                                        onClick = {
                                            searchQuery = ""
                                            activeFilterId = null
                                        },
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(
                        items = displayedApps,
                        key = { _, it -> it.id },
                        contentType = { _, _ -> "ledger_row" },
                    ) { idx, app ->
                        val isInstalled = app.packageName in state.installedPackageNames
                        val progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle
                        val subtitle = remember(app.id, app.summary, app.category) { humanPayoffSubtitle(app) }
                        val metaLine = remember(app.id, app.sizeLabel, app.version, app.trustTier, app.isCurated, app.replacesLabel) {
                            buildAnnotatedString {
                                append(displayAssetTelemetry(app))
                                append(" · ")
                                if (app.trustTier == TrustTier.UNOFFICIAL) {
                                    withStyle(SpanStyle(color = HandsetColors.TrustUnofficial)) {
                                        append("UNOFFICIAL")
                                    }
                                } else {
                                    withStyle(SpanStyle(color = HandsetColors.TrustVerified.copy(alpha = 0.85f))) {
                                        append("FOSS")
                                    }
                                }
                                if (app.isCurated && app.replacesLabel.isNotBlank() && app.replacesLabel != "Legacy Android App") {
                                    append(" · REPLACES ${app.replacesLabel.uppercase()}")
                                }
                            }
                        }

                        val rowShape = segmentedCardShape(idx, displayedApps.size)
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
                                    onOpenDetail(app, "app_icon")
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIconWell(
                                app = app,
                                sizeDp = 48,
                                sharedKey = "app_icon:${app.id}",
                                progress = progress,
                            )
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
                                    text = metaLine,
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

            // Scroll-to-top button; lifts above the floating dock when visible.
            val dockVisible = LocalDockVisible.current
            val fabBottom by animateDpAsState(
                targetValue = if (dockVisible) 84.dp else 18.dp,
                animationSpec = HandsetMotion.defaultSpatial(state.reducedMotion),
                label = "scrollTopLift",
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollTop,
                enter = scaleIn(HandsetMotion.fastSpatial(state.reducedMotion)) +
                    fadeIn(HandsetMotion.fastEffects(state.reducedMotion)),
                exit = scaleOut(HandsetMotion.fastSpatial(state.reducedMotion)) +
                    fadeOut(HandsetMotion.fastEffects(state.reducedMotion)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = fabBottom),
            ) {
                HardwareKeyButton(
                    label = "↑ TOP",
                    tone = HardwareKeyTone.DARK_ACTIVE,
                    minHeight = 36.dp,
                    onClick = {
                        scope.launch {
                            if (mainListState.firstVisibleItemIndex > 15) mainListState.scrollToItem(5)
                            mainListState.animateScrollToItem(0)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FeaturedHardwareCard(
    index: Int,
    app: HandsetAppItem,
    isInstalled: Boolean,
    progress: AppInstallProgress,
    onOpenDetail: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
) {
    val accent = remember(app.category, app.trustTier) { categoryWashColor(app) }
    val indexStamp = if (index < 10) "0$index" else "$index"

    Box(
        modifier = Modifier
            .width(276.dp)
            .height(172.dp)
            .hardwarePress(
                shape = RoundedCornerShape(HandsetDimens.CardRadius),
                onClick = onOpenDetail,
            )
            .background(HandsetColors.BgSurface)
            .drawBehind {
                // 6% radial ambient wash in the top-left corner tinted by category accent
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.06f), Color.Transparent),
                        center = Offset(24.dp.toPx(), 24.dp.toPx()),
                        radius = 165.dp.toPx(),
                    ),
                )
            }
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
            .padding(14.dp),
    ) {
        Column(modifier = Modifier.fillMaxHeight().fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                AppIconWell(app = app, sizeDp = 44, sharedKey = "feat_icon:${app.id}", progress = progress)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.name.removeSuffix("*"),
                        style = HandsetType.CardTitle.copy(fontSize = 15.5.sp),
                        color = HandsetColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.category.label,
                        style = HandsetType.BodySmall.copy(fontSize = 11.5.sp),
                        color = HandsetColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = indexStamp,
                    style = HandsetType.MonoData.copy(fontSize = 10.sp),
                    color = HandsetColors.InkTelemetry,
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = humanPayoffSubtitle(app),
                style = HandsetType.BodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.5.sp),
                color = HandsetColors.InkSecondary,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = buildAnnotatedString {
                        append(displayAssetTelemetry(app))
                        append(" · ")
                        if (app.trustTier == TrustTier.UNOFFICIAL) {
                            withStyle(SpanStyle(color = HandsetColors.TrustUnofficial)) {
                                append("UNOFFICIAL")
                            }
                        } else {
                            withStyle(SpanStyle(color = HandsetColors.TrustVerified.copy(alpha = 0.85f))) {
                                append("FOSS")
                            }
                        }
                    },
                    style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                    color = HandsetColors.InkTelemetry,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                StoreActionPill(
                    isInstalled = isInstalled,
                    progress = progress,
                    onInstall = onInstall,
                    onCancel = onCancel,
                )
            }
        }
    }
}

private fun categoryWashColor(app: HandsetAppItem): Color = when {
    app.trustTier == TrustTier.UNOFFICIAL -> HandsetColors.TrustUnofficial
    app.category == StoreCategory.PRIVACY || app.category == StoreCategory.BROWSERS -> HandsetColors.CatDeGoogle
    app.category == StoreCategory.MUSIC || app.category == StoreCategory.MEDIA -> HandsetColors.SignalOrange
    else -> HandsetColors.TrustVerified
}

/**
 * Displays APK file size, falling back to version tag or "ARM64".
 */
fun displayAssetTelemetry(app: HandsetAppItem): String {
    val sz = app.sizeLabel.trim()
    if (sz.isNotEmpty() && !sz.equals("Varies", ignoreCase = true) && !sz.equals("Unknown", ignoreCase = true)) {
        return sz
    }
    val ver = app.version.trim()
    if (ver.isNotEmpty() &&
        !ver.equals("Latest", ignoreCase = true) &&
        !ver.equals("Unknown", ignoreCase = true) &&
        !ver.equals("Queued", ignoreCase = true) &&
        !ver.contains("View on", ignoreCase = true)
    ) {
        return if (ver.startsWith("v", ignoreCase = true)) ver else "v$ver"
    }
    return "ARM64"
}

/**
 * Single-line summary shown in list rows.
 */
fun humanPayoffSubtitle(app: HandsetAppItem): String {
    val raw = app.summary.replace(Regex("\\s+"), " ").trim()
    if (raw.isNotEmpty() && !raw.equals("Community Android release.", ignoreCase = true)) {
        return raw
    }
    return "${app.category.label} · Open Android release"
}

/**
 * Row action button with inline progress ring during downloads.
 */
@Composable
fun StoreActionPill(
    isInstalled: Boolean,
    progress: AppInstallProgress,
    subtleGetPill: Boolean = false,
    compact: Boolean = false,
    doneStyleWhenInstalled: Boolean = false,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
) {
    if (progress.isActiveDownload) {
        val frac = when (progress) {
            is AppInstallProgress.Downloading -> if (progress.totalBytes > 0L) progress.fraction else null
            is AppInstallProgress.VerifyingSignature -> 0.92f
            else -> null
        }
        CircularDownloadKey(
            fraction = frac,
            enabled = progress !is AppInstallProgress.VerifyingSignature,
            onCancel = onCancel,
        )
        return
    }

    val (label, tone, enabled) = when {
        progress is AppInstallProgress.Installing -> Triple("INSTALLING", HardwareKeyTone.DARK_ACTIVE, false)
        progress is AppInstallProgress.Installed || isInstalled -> Triple(
            if (doneStyleWhenInstalled) "DONE" else "INSTALLED",
            HardwareKeyTone.DONE_GREEN,
            false,
        )
        progress is AppInstallProgress.Failed -> Triple("RETRY", HardwareKeyTone.DANGER, true)
        subtleGetPill -> Triple("GET", HardwareKeyTone.DARK_ACTIVE, true)
        else -> Triple("GET", HardwareKeyTone.PRIMARY_ORANGE, true)
    }

    HardwareKeyButton(
        label = label,
        tone = tone,
        minHeight = 32.dp,
        horizontalPad = if (compact) 10.dp else 14.dp,
        enabled = enabled,
        onClick = onInstall,
    )
}
