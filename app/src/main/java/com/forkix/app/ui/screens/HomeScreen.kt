package com.forkix.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.R
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.MorpheCatalog
import com.forkix.app.data.model.SearchMatcher
import com.forkix.app.data.model.StoreCategory
import com.forkix.app.data.model.TrustTier
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.ui.ForkixUiState
import com.forkix.app.ui.components.ActionPillVariant
import com.forkix.app.ui.components.AppIconWell
import com.forkix.app.ui.components.ForkixMotion
import com.forkix.app.ui.components.IosAppActionPill
import com.forkix.app.ui.components.IosCategoryPillRow
import com.forkix.app.ui.components.IosCategoryPillSpec
import com.forkix.app.ui.components.IosGroupedCard
import com.forkix.app.ui.components.IosLiquidGlassCircleButton
import com.forkix.app.ui.components.IosProgressiveStatusBarBlur
import com.forkix.app.ui.components.LargeScreenHeader
import com.forkix.app.ui.components.LiquidGlassSearchPill
import com.forkix.app.ui.components.LocalDockVisible
import com.forkix.app.ui.components.LocalHazeState
import com.forkix.app.ui.components.LocalLaunchApp
import com.forkix.app.ui.components.LocalScreenBackdrop
import com.forkix.app.ui.components.MorpheTabIcon
import com.forkix.app.ui.components.StorePtrIndicator
import com.forkix.app.ui.components.StoreSkeleton
import com.forkix.app.ui.components.optimizedImageUrl
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalAppThemeStyle
import com.forkix.app.ui.theme.LocalForkixSounds
import com.forkix.app.ui.theme.LocalStrings
import com.forkix.app.ui.theme.ScrollTickEffect
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: ForkixUiState,
    onOpenDetail: (ForkixAppItem, String) -> Unit,
    onInstall: (ForkixAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onCleanApks: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenPlan: () -> Unit,
    onRefreshCatalog: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenReceipt: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    onOpenDiscover: () -> Unit = {},
    onOpenWishlist: () -> Unit = {},
    onToggleWish: (String) -> Unit = {},
    onToggleBatch: (String) -> Unit = {},
) {
    val str = LocalStrings.current
    val sounds = LocalForkixSounds.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilterId by rememberSaveable { mutableStateOf<String?>(null) }
    var sortMode by rememberSaveable { mutableIntStateOf(0) }
    var isSearchFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val mainListState = rememberLazyListState()
    val density = LocalDensity.current
    ScrollTickEffect(mainListState)

    val activeFilter = remember(activeFilterId) {
        when (activeFilterId) {
            "FOSS" -> "FOSS"
            "MORPHE" -> "MORPHE"
            else -> activeFilterId?.let { id -> StoreCategory.entries.firstOrNull { it.name == id } }
        }
    }

    val categoryPills = remember(str.allFilter, str.openSourceFilter, str.morpheFilter) {
        buildList {
            add(IosCategoryPillSpec<Any?>(null, str.allFilter, Icons.Rounded.Apps))
            add(IosCategoryPillSpec<Any?>("FOSS", str.openSourceFilter, Icons.Rounded.VerifiedUser))
            add(IosCategoryPillSpec<Any?>("MORPHE", str.morpheFilter, MorpheTabIcon))
            StoreCategory.entries.forEach { cat ->
                add(IosCategoryPillSpec<Any?>(cat, cat.label, categoryIconFor(cat)))
            }
        }
    }

    val ownAppIds = remember { com.forkix.app.data.model.PerezSystemsApps.IDS }
    val ownApps = remember(state.allApps) {
        ownAppIds.mapNotNull { id -> state.allApps.firstOrNull { it.id == id } }
    }

    val featuredApps = remember(state.allApps, ownApps) {
        val ownIds = ownApps.mapTo(HashSet()) { it.id }
        val rec = state.allApps.filter { it.isRecommended && it.trustTier != TrustTier.UNOFFICIAL && it.id !in ownIds }
        val diverse = rec.distinctBy { it.category }.take(8)
        (diverse + rec).distinctBy { it.id }.take(8)
            .ifEmpty { state.allApps.filter { it.isCurated && it.id !in ownIds }.take(8) }
    }

    val popularUpgrades = remember(state.allApps, featuredApps) {
        val featIds = featuredApps.mapTo(HashSet()) { it.id }
        state.allApps.filter { it.isCurated && it.id !in featIds }.take(6)
            .ifEmpty { state.allApps.take(6) }
    }

    val devicePicks = remember(state.allApps, state.installedPackageNames, featuredApps, popularUpgrades) {
        val usedIds = (featuredApps + popularUpgrades).mapTo(HashSet()) { it.id }
        val installedCats = state.allApps
            .filter { it.packageName in state.installedPackageNames }
            .mapTo(HashSet()) { it.category }
        val notInstalledRecs = state.allApps.filter {
            it.isRecommended && it.packageName !in state.installedPackageNames && it.id !in usedIds
        }
        val catMatched = if (installedCats.isNotEmpty()) {
            notInstalledRecs.filter { it.category in installedCats }
        } else {
            emptyList()
        }
        (catMatched + notInstalledRecs).distinctBy { it.id }.take(9)
    }

    val fossShelfApps = remember(state.allApps) {
        state.allApps.filter {
            it.trustTier != TrustTier.UNOFFICIAL && !MorpheCatalog.isRunnableReleaseBuild(it)
        }.take(12)
    }

    val morpheShelfApps = remember(state.allApps) {
        state.allApps.filter { MorpheCatalog.isRunnableReleaseBuild(it) }.take(12)
    }

    val filtered = remember(state.allApps, state.installedPackageNames, activeFilter, searchQuery, sortMode) {
        val q = searchQuery.trim()
        val matching = state.allApps.filter { app ->
            val filterOk = q.isNotEmpty() || when (activeFilter) {
                null -> true
                "FOSS" -> app.trustTier != TrustTier.UNOFFICIAL && !MorpheCatalog.isRunnableReleaseBuild(app)
                "MORPHE" -> MorpheCatalog.isStoreMorpheFilterMatch(app)
                is StoreCategory -> app.category == activeFilter
                else -> true
            }
            val queryOk = SearchMatcher.matches(app, q)
            filterOk && queryOk
        }
        SearchMatcher.sortApps(matching, sortMode, q, state.installedPackageNames)
    }

    var pageLimit by remember(activeFilterId, searchQuery, sortMode) { mutableIntStateOf(60) }
    val visibleDirectory = remember(filtered, pageLimit) { filtered.take(pageLimit) }

    val ptrState = rememberPullToRefreshState()
    var isManualRefreshing by remember { mutableStateOf(false) }

    val pinThresholdPx = with(density) { 108.dp.toPx() }
    val showStatusBlur by remember(mainListState) {
        derivedStateOf {
            mainListState.firstVisibleItemIndex > 0 || mainListState.firstVisibleItemScrollOffset > 12
        }
    }
    val showPinnedSearch by remember(mainListState, pinThresholdPx, searchQuery, isSearchFocused) {
        derivedStateOf {
            searchQuery.isEmpty() && !isSearchFocused &&
                (mainListState.firstVisibleItemIndex > 0 || mainListState.firstVisibleItemScrollOffset > pinThresholdPx)
        }
    }
    val showScrollTop by remember {
        derivedStateOf { mainListState.firstVisibleItemIndex > 4 }
    }

    val homeListBackdrop = rememberLayerBackdrop()
    val screenHaze = LocalHazeState.current ?: rememberHazeState()

    PullToRefreshBox(
        isRefreshing = isManualRefreshing,
        onRefresh = {
            isManualRefreshing = true
            onRefreshCatalog()
            scope.launch {
                kotlinx.coroutines.delay(900)
                isManualRefreshing = false
            }
        },
        state = ptrState,
        modifier = Modifier
            .fillMaxSize()
            .background(ForkixColors.BgChassis),
        indicator = {
            StorePtrIndicator(
                state = ptrState,
                refreshing = isManualRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val useGlassBlur = LocalAppThemeStyle.current.usesGlassBlur
            LazyColumn(
                state = mainListState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (useGlassBlur) {
                            Modifier.hazeSource(screenHaze).layerBackdrop(homeListBackdrop)
                        } else {
                            Modifier
                        },
                    ),
                contentPadding = PaddingValues(bottom = 128.dp),
            ) {
                if (state.catalogOffline) {
                    item("offline_banner") {
                        Text(
                            "Sin conexión · mostrando el catálogo guardado",
                            color = Color(0xFFFF9F0A),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                item("discover_wish_row") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Descubrir", color = ForkixColors.AccentBlue, modifier = Modifier.clickable(onClick = onOpenDiscover))
                        Text("Mis deseos", color = ForkixColors.AccentBlue, modifier = Modifier.clickable(onClick = onOpenWishlist))
                    }
                }
                // 1. Single Apple-Store Style Header
                item("header") {
                    LargeScreenHeader(
                        title = "FORKIX",
                        leading = {
                            Image(
                                painter = painterResource(R.drawable.forkix_logo),
                                contentDescription = "FORKIX",
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop,
                            )
                        },
                        actions = {
                            if (state.leftoverApkCount > 0) {
                                IosLiquidGlassCircleButton(
                                    onClick = onCleanApks,
                                    size = 38.dp,
                                    badgeCount = state.leftoverApkCount,
                                    contentDescription = "Limpiar APK",
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CleaningServices,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (state.planTotalCount > 0) {
                                IosLiquidGlassCircleButton(
                                    onClick = onOpenReceipt,
                                    size = 38.dp,
                                    contentDescription = str.printReceipt,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ReceiptLong,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            IosLiquidGlassCircleButton(
                                onClick = onOpenUpdates,
                                size = 38.dp,
                                badgeCount = state.actionableUpdateCount,
                                contentDescription = str.updatesTab,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IosLiquidGlassCircleButton(
                                onClick = onOpenSettings,
                                size = 38.dp,
                                contentDescription = "Ajustes",
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = ForkixColors.AccentBlue,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        },
                    )
                }

                // 2. Translucent Category Pills Strip (38.dp CircleShape)
                item("category_pills") {
                    IosCategoryPillRow(
                        items = categoryPills,
                        selected = activeFilter,
                        onSelect = { sel ->
                            activeFilterId = when (sel) {
                                null -> null
                                is String -> sel
                                is StoreCategory -> sel.name
                                else -> null
                            }
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                }

                // 3. Inline Search Pill
                item("inline_search") {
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
                                tint = if (isSearchFocused || searchQuery.isNotEmpty()) ForkixColors.AccentBlue else ForkixColors.InkSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(9.dp))
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = ForkixType.Body.copy(fontSize = 15.sp, color = Color.White),
                                cursorBrush = SolidColor(ForkixColors.AccentBlue),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(searchFocusRequester)
                                    .onFocusChanged { isSearchFocused = it.isFocused },
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "${str.searchPlaceholder} (${state.allApps.size})",
                                                fontSize = 15.sp,
                                                color = ForkixColors.InkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        inner()
                                    }
                                },
                            )
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Limpiar",
                                    tint = ForkixColors.InkSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
                                            sounds?.tap()
                                            searchQuery = ""
                                            focusManager.clearFocus()
                                        },
                                )
                            }
                        }
                        if (searchQuery.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            val sortName = when (sortMode) {
                                1 -> str.sortAZ
                                2 -> str.sortZA
                                3 -> str.sortVerifiedFirst
                                4 -> str.sortInstalledFirst
                                else -> str.sortRecommended
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${filtered.size} ${str.resultsLabel}",
                                    fontSize = 13.sp,
                                    color = ForkixColors.InkSecondary,
                                )
                                Text(
                                    text = "${str.sortLabel}: $sortName",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ForkixColors.AccentBlue,
                                    modifier = Modifier.clickable {
                                        sounds?.tap()
                                        sortMode = (sortMode + 1) % 5
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                // 4. Spotlight Hero Pager + Grouped Popular + 3-Row Shelves (when not actively filtering)
                if (searchQuery.isEmpty() && activeFilter == null) {
                    if (state.allApps.isEmpty()) {
                        item("loading_skel") {
                            StoreSkeleton()
                        }
                    } else {
                        if (ownApps.isNotEmpty()) {
                            item("bsolutionrd_apps") {
                                StoreGroupedSpotlightList(
                                    eyebrow = "FORKIX",
                                    title = "Apps de Perez Systems",
                                    apps = ownApps,
                                    installedPackages = state.installedPackageNames,
                                    downloadStates = state.downloadStates,
                                    onOpenDetail = { onOpenDetail(it, "bsolutionrd") },
                                    onInstall = onInstall,
                                    onCancel = onCancelDownload,
                                )
                                Spacer(Modifier.height(22.dp))
                            }
                        }

                        if (featuredApps.isNotEmpty()) {
                            item("hero_carousel") {
                                StoreSpotlightCarousel(
                                    apps = featuredApps,
                                    installedPackages = state.installedPackageNames,
                                    downloadStates = state.downloadStates,
                                    onOpenDetail = { onOpenDetail(it, "featured") },
                                    onInstall = onInstall,
                                    onCancel = onCancelDownload,
                                )
                                Spacer(Modifier.height(22.dp))
                            }
                        }

                        if (popularUpgrades.isNotEmpty()) {
                            item("popular_card") {
                                StoreGroupedSpotlightList(
                                    eyebrow = str.curatedBundlesTitle.uppercase(),
                                    title = str.popularUpgradesTitle,
                                    apps = popularUpgrades,
                                    installedPackages = state.installedPackageNames,
                                    downloadStates = state.downloadStates,
                                    onOpenDetail = { onOpenDetail(it, "popular") },
                                    onInstall = onInstall,
                                    onCancel = onCancelDownload,
                                )
                                Spacer(Modifier.height(22.dp))
                            }
                        }

                        if (devicePicks.size >= 3) {
                            item("device_picks_shelf") {
                                StoreThreeRowShelfSection(
                                    title = str.pickedForYouTitle,
                                    apps = devicePicks,
                                    installedPackages = state.installedPackageNames,
                                    downloadStates = state.downloadStates,
                                    onOpenDetail = { onOpenDetail(it, "device_picks") },
                                    onInstall = onInstall,
                                    onCancel = onCancelDownload,
                                )
                                Spacer(Modifier.height(22.dp))
                            }
                        }

                        item("plan_banner") {
                            val hasPlan = state.planTotalCount > 0
                            IosGroupedCard(
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .clickable { if (hasPlan) onOpenPlan() else onOpenScan() },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 15.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (hasPlan) str.yourPlanTitle.uppercase() else "ESCÁNER DE PRIVACIDAD",
                                            color = ForkixColors.AccentBlue,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.5.sp,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = if (hasPlan) {
                                                "${state.planCompletedCount} of ${state.planTotalCount} Swapped"
                                            } else {
                                                "Revisa qué apps instaladas tienen alternativas abiertas"
                                            },
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    IosAppActionPill(
                                        label = if (hasPlan) str.tabPlan else str.scanTitle,
                                        variant = ActionPillVariant.PRIMARY_BLUE,
                                        onClick = { if (hasPlan) onOpenPlan() else onOpenScan() },
                                    )
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                        }

                        if (fossShelfApps.size >= 3) {
                            item("foss_shelf") {
                                StoreThreeRowShelfSection(
                                    title = str.openSourceEssentialsTitle,
                                    apps = fossShelfApps,
                                    installedPackages = state.installedPackageNames,
                                    downloadStates = state.downloadStates,
                                    onOpenDetail = { onOpenDetail(it, "foss_shelf") },
                                    onInstall = onInstall,
                                    onCancel = onCancelDownload,
                                )
                                Spacer(Modifier.height(22.dp))
                            }
                        }

                        if (morpheShelfApps.size >= 3) {
                            item("morphe_shelf") {
                                StoreThreeRowShelfSection(
                                    title = str.patchedBuildsTitle,
                                    apps = morpheShelfApps,
                                    installedPackages = state.installedPackageNames,
                                    downloadStates = state.downloadStates,
                                    onOpenDetail = { onOpenDetail(it, "morphe_shelf") },
                                    onInstall = onInstall,
                                    onCancel = onCancelDownload,
                                )
                                Spacer(Modifier.height(22.dp))
                            }
                        }
                    }
                }

                // 5. Full Catalog Directory
                item("directory_header") {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when (activeFilter) {
                                    "FOSS" -> str.openSourceFilter
                                    "MORPHE" -> str.morpheFilter
                                    is StoreCategory -> activeFilter.label
                                    else -> str.directoryTitle
                                },
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                color = Color.White,
                            )
                            Text(
                                text = "${filtered.size}",
                                fontSize = 14.sp,
                                color = ForkixColors.InkSecondary,
                            )
                        }
                        AppSortChipStrip(
                            sortMode = sortMode,
                            onSelectSort = { sortMode = it },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }

                if (visibleDirectory.isEmpty() && state.allApps.isNotEmpty()) {
                    item("empty_search") {
                        IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("No hay apps coincidentes", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Prueba otra búsqueda o restablece los filtros.",
                                    color = ForkixColors.InkSecondary,
                                    fontSize = 14.sp,
                                )
                                Spacer(Modifier.height(14.dp))
                                IosAppActionPill(
                                    label = "Limpiar filtros",
                                    variant = ActionPillVariant.SECONDARY_GRAY,
                                    onClick = {
                                        searchQuery = ""
                                        activeFilterId = null
                                    },
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(visibleDirectory, key = { _, it -> "dir:${it.id}" }, contentType = { _, _ -> "dir_row" }) { idx, app ->
                        val isInstalled = app.packageName.isNotBlank() && app.packageName in state.installedPackageNames
                        val dl = state.downloadStates[app.id] ?: AppInstallProgress.Idle
                        CleanAppStoreRow(
                            app = app,
                            isInstalled = isInstalled,
                            progress = dl,
                            showDivider = idx < visibleDirectory.lastIndex,
                            onClick = { onOpenDetail(app, "directory") },
                            onInstall = { onInstall(app) },
                            onCancel = { onCancelDownload(app.id) },
                        )
                    }

                    if (filtered.size > pageLimit) {
                        item("load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                IosAppActionPill(
                                    label = "Mostrar más (${filtered.size - pageLimit} restantes)",
                                    variant = ActionPillVariant.SECONDARY_GRAY,
                                    onClick = { pageLimit += 60 },
                                )
                            }
                        }
                    }
                }
            }

            // Progressive status-bar blur
            if (showStatusBlur) {
                IosProgressiveStatusBarBlur(
                    hazeState = screenHaze,
                    modifier = Modifier.align(Alignment.TopCenter),
                    extraHeightBelowStatusBar = if (showPinnedSearch) 64.dp else 40.dp,
                )
            }

            // Sticky Floating Liquid Glass Search Pill when scrolled down
            AnimatedVisibility(
                visible = showPinnedSearch,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp),
            ) {
                LiquidGlassSearchPill(
                    placeholder = "${str.searchPlaceholder} (${state.allApps.size})",
                    backdrop = homeListBackdrop,
                    onClick = {
                        scope.launch {
                            mainListState.animateScrollToItem(0)
                            runCatching { searchFocusRequester.requestFocus() }
                        }
                    },
                )
            }

            // Floating Scroll-to-Top pill
            val dockVisible = LocalDockVisible.current
            val fabBottom by animateDpAsState(
                targetValue = if (dockVisible) 98.dp else 22.dp,
                animationSpec = ForkixMotion.defaultSpatial(state.reducedMotion),
                label = "scrollTopFab",
            )
            AnimatedVisibility(
                visible = showScrollTop,
                enter = scaleIn(ForkixMotion.fastSpatial(state.reducedMotion)) + fadeIn(),
                exit = scaleOut(ForkixMotion.fastSpatial(state.reducedMotion)) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = fabBottom),
            ) {
                IosLiquidGlassCircleButton(
                    onClick = {
                        scope.launch {
                            if (mainListState.firstVisibleItemIndex > 15) mainListState.scrollToItem(5)
                            mainListState.animateScrollToItem(0)
                        }
                    },
                    size = 40.dp,
                    contentDescription = "Volver arriba",
                ) {
                    Text("↑", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StoreSpotlightCarousel(
    apps: List<ForkixAppItem>,
    installedPackages: Set<String>,
    downloadStates: Map<String, AppInstallProgress>,
    onOpenDetail: (ForkixAppItem) -> Unit,
    onInstall: (ForkixAppItem) -> Unit,
    onCancel: (String) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val pageW = (maxWidth - 40.dp) * 0.92f
        val pagerState = rememberPagerState(pageCount = { apps.size })
        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(pageW),
            contentPadding = PaddingValues(horizontal = 20.dp),
            pageSpacing = 12.dp,
            key = { apps[it].id },
            modifier = Modifier.fillMaxWidth(),
        ) { idx ->
            val app = apps[idx]
            val isInstalled = app.packageName.isNotBlank() && app.packageName in installedPackages
            val dl = downloadStates[app.id] ?: AppInstallProgress.Idle
            val cardAccent = remember(app.category, app.trustTier) { categoryWashColor(app) }
            val topTone = remember(cardAccent) { androidx.compose.ui.graphics.lerp(cardAccent, Color(0xFF141824), 0.35f) }
            val bottomTone = remember(cardAccent) { androidx.compose.ui.graphics.lerp(cardAccent, Color(0xFF0A0C12), 0.72f) }
            val shotUrl = app.screenshots.firstOrNull()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(296.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(bottomTone)
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                    .clickable { onOpenDetail(app) },
            ) {
                // Visual backdrop: screenshot blend if available, else radial tinted studio gradient + crisp app icon
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(topTone, bottomTone))),
                ) {
                    if (!shotUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(optimizedImageUrl(shotUrl, 600, 420))
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = 0.50f,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 34.dp),
                        ) {
                            AppIconWell(app = app, sizeDp = 96)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.38f to Color.Transparent,
                                    0.72f to bottomTone.copy(alpha = 0.78f),
                                    1.00f to bottomTone,
                                ),
                            ),
                    )
                }

                // Flush Top-Start ribbon matching TodayScreen cards
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(bottomEnd = 12.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (app.trustTier == TrustTier.UNOFFICIAL) "SELECCIÓN COMUNITARIA" else "DESTACADA · ${app.category.label.uppercase()}",
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                    )
                }

                // Editorial headline + bottom 64.dp frosted footer strip
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.weight(1f))
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = if (app.isCurated && app.replacesLabel.isNotBlank() && app.replacesLabel != "Legacy Android App") {
                                "REEMPLAZA A ${app.replacesLabel.uppercase()}"
                            } else {
                                app.category.label.uppercase()
                            },
                            color = Color.White.copy(alpha = 0.74f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = app.name.removeSuffix("*"),
                            color = Color.White,
                            fontSize = 24.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = humanPayoffSubtitle(app),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .background(Color.Black.copy(alpha = 0.36f))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconWell(app = app, sizeDp = 42, sharedKey = "hero:${app.id}", progress = dl)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.name.removeSuffix("*"),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = app.category.label,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        IosAppActionPill(
                            label = pillLabelFor(isInstalled, dl),
                            variant = ActionPillVariant.HERO_TRANSLUCENT,
                            progress = dl,
                            enabled = !isInstalled && dl !is AppInstallProgress.Installing,
                            onClick = { onInstall(app) },
                            onCancel = { onCancel(app.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreGroupedSpotlightList(
    eyebrow: String,
    title: String,
    apps: List<ForkixAppItem>,
    installedPackages: Set<String>,
    downloadStates: Map<String, AppInstallProgress>,
    onOpenDetail: (ForkixAppItem) -> Unit,
    onInstall: (ForkixAppItem) -> Unit,
    onCancel: (String) -> Unit,
) {
    IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = eyebrow,
                color = ForkixColors.InkSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            apps.forEachIndexed { idx, app ->
                val isInstalled = app.packageName.isNotBlank() && app.packageName in installedPackages
                val dl = downloadStates[app.id] ?: AppInstallProgress.Idle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDetail(app) }
                        .padding(vertical = 8.dp)
                        .drawBehind {
                            if (idx < apps.lastIndex) {
                                val startX = 62.dp.toPx()
                                drawLine(
                                    color = Color.White.copy(alpha = 0.10f),
                                    start = Offset(startX, size.height + 8.dp.toPx()),
                                    end = Offset(size.width, size.height + 8.dp.toPx()),
                                    strokeWidth = 0.5.dp.toPx(),
                                )
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIconWell(app = app, sizeDp = 50, sharedKey = "pop:${app.id}", progress = dl)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.name.removeSuffix("*"),
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = humanPayoffSubtitle(app),
                            color = ForkixColors.InkSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    StoreActionPill(
                        isInstalled = isInstalled,
                        progress = dl,
                        packageName = app.packageName,
                        subtleGetPill = true,
                        onInstall = { onInstall(app) },
                        onCancel = { onCancel(app.id) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StoreThreeRowShelfSection(
    title: String,
    apps: List<ForkixAppItem>,
    installedPackages: Set<String>,
    downloadStates: Map<String, AppInstallProgress>,
    onOpenDetail: (ForkixAppItem) -> Unit,
    onInstall: (ForkixAppItem) -> Unit,
    onCancel: (String) -> Unit,
) {
    val columns = remember(apps) { apps.chunked(3) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.10f)),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            modifier = Modifier.padding(horizontal = 20.dp),
            maxLines = 1,
        )
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val pagerState = rememberPagerState(pageCount = { columns.size })
            val pageW = maxWidth * 0.88f
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(pageW),
                contentPadding = PaddingValues(horizontal = 20.dp),
                pageSpacing = 12.dp,
                key = { columns[it].first().id },
                modifier = Modifier.fillMaxWidth(),
            ) { pageIndex ->
                val colApps = columns[pageIndex]
                Column(modifier = Modifier.fillMaxWidth()) {
                    colApps.forEachIndexed { rowIdx, app ->
                        val isInstalled = app.packageName.isNotBlank() && app.packageName in installedPackages
                        val dl = downloadStates[app.id] ?: AppInstallProgress.Idle
                        CleanAppStoreRow(
                            app = app,
                            isInstalled = isInstalled,
                            progress = dl,
                            showDivider = rowIdx < colApps.lastIndex,
                            horizontalPad = 0.dp,
                            onClick = { onOpenDetail(app) },
                            onInstall = { onInstall(app) },
                            onCancel = { onCancel(app.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanAppStoreRow(
    app: ForkixAppItem,
    isInstalled: Boolean,
    progress: AppInstallProgress,
    showDivider: Boolean,
    horizontalPad: androidx.compose.ui.unit.Dp = 20.dp,
    onClick: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
) {
    val sounds = LocalForkixSounds.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                sounds?.tap()
                onClick()
            }
            .padding(horizontal = horizontalPad, vertical = 9.dp)
            .drawBehind {
                if (showDivider) {
                    val startX = 72.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = 0.10f),
                        start = Offset(startX, size.height + 9.dp.toPx()),
                        end = Offset(size.width, size.height + 9.dp.toPx()),
                        strokeWidth = 0.5.dp.toPx(),
                    )
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconWell(app = app, sizeDp = 58, sharedKey = "dir:${app.id}", progress = progress)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.name.removeSuffix("*"),
                color = Color.White,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(humanPayoffSubtitle(app))
                    if (app.sourceLabel.isNotBlank()) append(" · ${app.sourceLabel}")
                },
                color = ForkixColors.InkSecondary,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        StoreActionPill(
            isInstalled = isInstalled,
            progress = progress,
            packageName = app.packageName,
            subtleGetPill = true,
            onInstall = onInstall,
            onCancel = onCancel,
        )
    }
}

private fun categoryIconFor(cat: StoreCategory): ImageVector = when (cat) {
    StoreCategory.UTILITY -> Icons.Rounded.Build
    StoreCategory.MEDIA -> Icons.Rounded.PlayCircleOutline
    StoreCategory.PRODUCTIVITY -> Icons.Rounded.TaskAlt
    StoreCategory.MUSIC -> Icons.Rounded.MusicNote
    StoreCategory.PRIVACY -> Icons.Rounded.Lock
    StoreCategory.SOCIAL -> Icons.Rounded.AutoAwesome
    StoreCategory.BROWSERS -> Icons.Rounded.Language
    StoreCategory.CUSTOMIZATION -> Icons.Rounded.Palette
    StoreCategory.DEVELOPMENT -> Icons.Rounded.Code
    StoreCategory.EDUCATION -> Icons.Rounded.MenuBook
    StoreCategory.HEALTH -> Icons.Rounded.FavoriteBorder
    StoreCategory.READING -> Icons.Rounded.MenuBook
    StoreCategory.ANIME -> Icons.Rounded.PlayCircleOutline
    StoreCategory.MANGA -> Icons.Rounded.MenuBook
}

private fun categoryWashColor(app: ForkixAppItem): Color = when {
    app.trustTier == TrustTier.UNOFFICIAL -> Color(0xFFFF9F0A)
    app.category == StoreCategory.PRIVACY || app.category == StoreCategory.BROWSERS -> Color(0xFF0A84FF)
    app.category == StoreCategory.MUSIC || app.category == StoreCategory.MEDIA -> Color(0xFFFF375F)
    app.category == StoreCategory.CUSTOMIZATION -> Color(0xFFBF5AF2)
    else -> Color(0xFF30D158)
}

@Composable
private fun pillLabelFor(isInstalled: Boolean, progress: AppInstallProgress): String {
    val str = LocalStrings.current
    return when {
        progress is AppInstallProgress.Installing -> "..."
        progress is AppInstallProgress.Installed || isInstalled -> str.btnOpen
        progress is AppInstallProgress.Failed -> "REINTENTAR"
        else -> str.btnGet
    }
}

/**
 * Displays APK file size, falling back to version tag or "ARM64".
 */
fun displayAssetTelemetry(app: ForkixAppItem): String {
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
fun humanPayoffSubtitle(app: ForkixAppItem): String {
    val raw = app.summary.replace(Regex("\\s+"), " ").trim()
    if (raw.isNotEmpty() && !raw.equals("Versión comunitaria de Android.", ignoreCase = true)) {
        return raw
    }
    return "${app.category.label} · Abrir release de Android"
}

/**
 * Row action button rendering the capsule GET/OPEN pill and circular download ring.
 */
@Composable
fun StoreActionPill(
    isInstalled: Boolean,
    progress: AppInstallProgress,
    packageName: String = "",
    subtleGetPill: Boolean = false,
    @Suppress("UNUSED_PARAMETER") compact: Boolean = false,
    doneStyleWhenInstalled: Boolean = false,
    onOpen: (() -> Unit)? = null,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
) {
    val str = LocalStrings.current
    val launchApp = LocalLaunchApp.current
    val effectivelyInstalled = progress is AppInstallProgress.Installed || isInstalled
    val canOpen = onOpen != null || packageName.isNotBlank()
    val (label, variant, enabled) = when {
        progress is AppInstallProgress.Installing -> Triple("...", ActionPillVariant.MUTED, false)
        progress is AppInstallProgress.ReadyToInstall -> Triple(str.btnInstallCached, ActionPillVariant.PRIMARY_BLUE, true)
        effectivelyInstalled -> Triple(
            if (doneStyleWhenInstalled) str.btnDone else str.btnOpen,
            if (doneStyleWhenInstalled) ActionPillVariant.DONE_GREEN else ActionPillVariant.SECONDARY_GRAY,
            canOpen,
        )
        progress is AppInstallProgress.Failed -> Triple(str.btnRetry, ActionPillVariant.PRIMARY_BLUE, true)
        subtleGetPill -> Triple(str.btnGet, ActionPillVariant.SECONDARY_GRAY, true)
        else -> Triple(str.btnGet, ActionPillVariant.PRIMARY_BLUE, true)
    }

    IosAppActionPill(
        label = label,
        variant = variant,
        progress = progress,
        enabled = enabled,
        onClick = {
            if (effectivelyInstalled && progress !is AppInstallProgress.ReadyToInstall) {
                if (onOpen != null) onOpen() else if (packageName.isNotBlank()) launchApp(packageName)
            } else {
                onInstall()
            }
        },
        onCancel = onCancel,
    )
}

@Composable
fun AppSortChipStrip(
    sortMode: Int,
    onSelectSort: (Int) -> Unit,
    extraTrailingChips: (@Composable () -> Unit)? = null,
) {
    val str = LocalStrings.current
    val sounds = LocalForkixSounds.current
    val sortOptions = remember(str) {
        listOf(
            0 to str.sortRecommended,
            1 to str.sortAZ,
            2 to str.sortZA,
            3 to str.sortVerifiedFirst,
            4 to str.sortInstalledFirst,
        )
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(sortOptions, key = { it.first }) { (modeId, label) ->
            val selected = sortMode == modeId
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(if (selected) ForkixColors.AccentBlue else Color.White.copy(alpha = 0.08f))
                    .border(
                        0.5.dp,
                        if (selected) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                        CircleShape,
                    )
                    .clickable {
                        sounds?.tap()
                        onSelectSort(modeId)
                    }
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Color.White else ForkixColors.InkSecondary,
                )
            }
        }
        if (extraTrailingChips != null) {
            item("extra_sort_chip") {
                extraTrailingChips()
            }
        }
    }
}
