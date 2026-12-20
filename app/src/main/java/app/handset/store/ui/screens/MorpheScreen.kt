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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.MorpheCatalog
import app.handset.store.data.model.SearchMatcher
import app.handset.store.data.model.StoreCategory
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.HandsetUiState
import app.handset.store.ui.components.ActionPillVariant
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.IosAppActionPill
import app.handset.store.ui.components.IosCategoryPillRow
import app.handset.store.ui.components.IosCategoryPillSpec
import app.handset.store.ui.components.IosGroupedCard
import app.handset.store.ui.components.IosLiquidGlassCircleButton
import app.handset.store.ui.components.IosProgressiveStatusBarBlur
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

private enum class MorpheFilterGroup(val label: String) {
    ALL("All"),
    MEDIA("Media & Music"),
    SOCIAL("Social"),
    PRODUCTIVITY("Productivity"),
    CUSTOMIZATION("Customization"),
    UTILITY("Utility"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorpheScreen(
    state: HandsetUiState,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onSyncRepo: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onChangeRepoSlug: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onDownloadAllMissing: (List<HandsetAppItem>) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val sounds = LocalHandsetSounds.current
    val str = LocalStrings.current
    val listState = rememberLazyListState()
    ScrollTickEffect(listState)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(MorpheFilterGroup.ALL) }
    var sortMode by rememberSaveable { mutableIntStateOf(0) }
    var installedOnly by rememberSaveable { mutableStateOf(false) }

    val coreApps = remember(state.allApps) {
        state.allApps.filter { it.id in MorpheCatalog.CORE_COMPANION_IDS }
    }

    val allMorpheBuilds = remember(state.allApps) {
        state.allApps.filter { MorpheCatalog.isRunnableReleaseBuild(it) }
            .sortedWith(
                compareByDescending<HandsetAppItem> { it.isRecommended }
                    .thenBy { it.name.removeSuffix("*").lowercase() },
            )
    }

    val totalMorpheCount = coreApps.size + allMorpheBuilds.size
    val showCoreCard = coreApps.isNotEmpty() && searchQuery.isBlank() && activeFilter == MorpheFilterGroup.ALL && !installedOnly

    val displayedBuilds = remember(
        allMorpheBuilds,
        coreApps,
        state.installedPackageNames,
        searchQuery,
        activeFilter,
        sortMode,
        installedOnly,
        showCoreCard,
    ) {
        val q = searchQuery.trim()
        val pool = if (showCoreCard) allMorpheBuilds else coreApps + allMorpheBuilds
        val matched = pool.filter { app ->
            val catOk = when (activeFilter) {
                MorpheFilterGroup.ALL -> true
                MorpheFilterGroup.MEDIA -> app.category == StoreCategory.MEDIA || app.category == StoreCategory.MUSIC
                MorpheFilterGroup.SOCIAL -> app.category == StoreCategory.SOCIAL
                MorpheFilterGroup.PRODUCTIVITY -> app.category == StoreCategory.PRODUCTIVITY || app.category == StoreCategory.EDUCATION || app.category == StoreCategory.READING
                MorpheFilterGroup.CUSTOMIZATION -> app.category == StoreCategory.CUSTOMIZATION
                MorpheFilterGroup.UTILITY -> app.category == StoreCategory.UTILITY || app.category == StoreCategory.PRIVACY || app.category == StoreCategory.HEALTH || app.category == StoreCategory.DEVELOPMENT
            }
            val installedOk = !installedOnly || (app.packageName.isNotBlank() && app.packageName in state.installedPackageNames)
            (q.isNotEmpty() || catOk) && installedOk && SearchMatcher.matches(app, q)
        }
        SearchMatcher.sortApps(matched, sortMode, q, state.installedPackageNames)
    }

    val pills = remember(str) {
        listOf(
            IosCategoryPillSpec(MorpheFilterGroup.ALL, str.allFilter, Icons.Rounded.Apps),
            IosCategoryPillSpec(MorpheFilterGroup.MEDIA, "Media", Icons.Rounded.PlayCircleOutline),
            IosCategoryPillSpec(MorpheFilterGroup.SOCIAL, "Social", Icons.Rounded.AutoAwesome),
            IosCategoryPillSpec(MorpheFilterGroup.PRODUCTIVITY, "Productivity", Icons.Rounded.TaskAlt),
            IosCategoryPillSpec(MorpheFilterGroup.CUSTOMIZATION, "Custom", Icons.Rounded.Palette),
            IosCategoryPillSpec(MorpheFilterGroup.UTILITY, "Utility", Icons.Rounded.Build),
        )
    }

    val showStatusBlur by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }
    val screenHaze = LocalHazeState.current ?: rememberHazeState()
    val ptrState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = state.isSyncingMorphe,
        onRefresh = onSyncRepo,
        state = ptrState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        indicator = {
            StorePtrIndicator(
                state = ptrState,
                refreshing = state.isSyncingMorphe,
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
                item("morphe_header") {
                    LargeScreenHeader(
                        title = str.tabMorphe,
                        subtitle = "$totalMorpheCount",
                        actions = {
                            IosLiquidGlassCircleButton(
                                onClick = onSyncRepo,
                                size = 38.dp,
                                contentDescription = "Refresh",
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
                }

                item("morphe_search") {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                                .padding(horizontal = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = if (searchQuery.isNotEmpty()) HandsetColors.AccentBlue else HandsetColors.InkSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(9.dp))
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = HandsetType.Body.copy(fontSize = 15.sp, color = Color.White),
                                cursorBrush = SolidColor(HandsetColors.AccentBlue),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "${str.morpheSearchHint} ($totalMorpheCount)",
                                                fontSize = 15.sp,
                                                color = HandsetColors.InkSecondary,
                                                maxLines = 1,
                                            )
                                        }
                                        inner()
                                    }
                                },
                            )
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = HandsetColors.InkSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
                                            sounds?.tap()
                                            searchQuery = ""
                                        },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                item("morphe_pills") {
                    IosCategoryPillRow(
                        items = pills,
                        selected = activeFilter,
                        onSelect = { activeFilter = it },
                    )
                    Spacer(Modifier.height(16.dp))
                }

                if (showCoreCard) {
                    item("morphe_core") {
                        IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = "COMPANION RUNTIME",
                                    color = HandsetColors.InkSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.4.sp,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = str.morpheCompanionHeading,
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp,
                                )
                                if (state.morpheSyncStatus.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = state.morpheSyncStatus,
                                        color = if (state.morpheLiveAssetCount > 0) HandsetColors.TrustVerified else HandsetColors.InkSecondary,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                coreApps.take(2).forEachIndexed { idx, coreApp ->
                                    val installed = coreApp.packageName.isNotBlank() && coreApp.packageName in state.installedPackageNames
                                    val dl = state.downloadStates[coreApp.id] ?: AppInstallProgress.Idle
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenDetail(coreApp) }
                                            .padding(vertical = 8.dp)
                                            .drawBehind {
                                                if (idx < coreApps.take(2).lastIndex) {
                                                    drawLine(
                                                        color = Color.White.copy(alpha = 0.10f),
                                                        start = Offset(62.dp.toPx(), size.height + 8.dp.toPx()),
                                                        end = Offset(size.width, size.height + 8.dp.toPx()),
                                                        strokeWidth = 0.5.dp.toPx(),
                                                    )
                                                }
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AppIconWell(app = coreApp, sizeDp = 50, sharedKey = "morphe:${coreApp.id}", progress = dl)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = coreApp.name.removeSuffix("*"),
                                                color = Color.White,
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = humanPayoffSubtitle(coreApp),
                                                color = HandsetColors.InkSecondary,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        StoreActionPill(
                                            isInstalled = installed,
                                            progress = dl,
                                            packageName = coreApp.packageName,
                                            subtleGetPill = true,
                                            onInstall = { onInstall(coreApp) },
                                            onCancel = { onCancelDownload(coreApp.id) },
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                    }
                }

                item("morphe_section_hdr") {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (searchQuery.isNotBlank()) str.morpheMatchingTitle else str.morpheReleasesTitle,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            )
                            Text(
                                text = "${displayedBuilds.size}",
                                color = HandsetColors.InkSecondary,
                                fontSize = 14.sp,
                            )
                        }
                        AppSortChipStrip(
                            sortMode = sortMode,
                            onSelectSort = { sortMode = it },
                            extraTrailingChips = {
                                Box(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .clip(CircleShape)
                                        .background(if (installedOnly) HandsetColors.TrustVerified else Color.White.copy(alpha = 0.08f))
                                        .border(
                                            0.5.dp,
                                            if (installedOnly) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                                            CircleShape,
                                        )
                                        .clickable {
                                            sounds?.tap()
                                            installedOnly = !installedOnly
                                        }
                                        .padding(horizontal = 13.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = str.morpheInstalledOnly,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (installedOnly) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (installedOnly) Color.White else HandsetColors.InkSecondary,
                                    )
                                }
                            },
                        )
                    }
                }

                itemsIndexed(
                    items = displayedBuilds,
                    key = { _, it -> "mrp:${it.id}" },
                    contentType = { _, _ -> "morphe_row" },
                ) { idx, app ->
                    val isInstalled = app.packageName.isNotBlank() && app.packageName in state.installedPackageNames
                    val dl = state.downloadStates[app.id] ?: AppInstallProgress.Idle
                    val subtitle = remember(app.id, app.summary, app.replacesLabel) {
                        if (app.replacesLabel.isNotBlank() && app.replacesLabel != "Legacy Android App") {
                            "Replaces ${app.replacesLabel}"
                        } else {
                            humanPayoffSubtitle(app)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                sounds?.tap()
                                onOpenDetail(app)
                            }
                            .padding(horizontal = 20.dp, vertical = 9.dp)
                            .drawBehind {
                                if (idx < displayedBuilds.lastIndex) {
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
                        AppIconWell(app = app, sizeDp = 58, sharedKey = "morphe:${app.id}", progress = dl)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.name.removeSuffix("*"),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                color = HandsetColors.InkSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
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

            if (showStatusBlur) {
                IosProgressiveStatusBarBlur(
                    hazeState = screenHaze,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}
