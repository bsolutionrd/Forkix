package app.handset.store.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCardOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.PriceEntry
import app.handset.store.data.model.StarterCollection
import app.handset.store.data.model.TrustTier
import app.handset.store.data.model.UpgradeCategory
import app.handset.store.data.repo.ReceiptEngine
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.HandsetUiState
import app.handset.store.ui.components.ActionPillVariant
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.FastRemoteIcon
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.IosAppActionPill
import app.handset.store.ui.components.IosCategoryPillRow
import app.handset.store.ui.components.IosCategoryPillSpec
import app.handset.store.ui.components.IosGroupedCard
import app.handset.store.ui.components.IosLiquidGlassCircleButton
import app.handset.store.ui.components.IosProgressiveStatusBarBlur
import app.handset.store.ui.components.LargeScreenHeader
import app.handset.store.ui.components.LedProgressMeter
import app.handset.store.ui.components.LocalHazeState
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetHaptics
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.LocalStrings
import app.handset.store.ui.theme.ScrollTickEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

fun sortAppsForUpgradeCategory(category: UpgradeCategory, apps: List<HandsetAppItem>): List<HandsetAppItem> {
    return when (category) {
        UpgradeCategory.SUBSCRIPTIONS_MEDIA -> apps.sortedWith(
            compareByDescending<HandsetAppItem> { it.isRecommended }
                .thenByDescending { it.trustTier == TrustTier.UNOFFICIAL }
                .thenByDescending { it.isCurated }
                .thenBy { it.name.lowercase() },
        )
        UpgradeCategory.DEGOOGLE, UpgradeCategory.PRIVACY -> apps.sortedWith(
            compareBy<HandsetAppItem> { it.trustTier == TrustTier.UNOFFICIAL }
                .thenByDescending { it.isRecommended }
                .thenByDescending { it.isCurated }
                .thenBy { it.name.lowercase() },
        )
        else -> apps.sortedWith(
            compareByDescending<HandsetAppItem> { it.isRecommended }
                .thenByDescending { it.isCurated }
                .thenBy { it.trustTier == TrustTier.UNOFFICIAL }
                .thenBy { it.name.lowercase() },
        )
    }
}

@Composable
fun UpgradeScreen(
    state: HandsetUiState,
    prices: Map<String, PriceEntry>,
    collections: List<StarterCollection>,
    haptics: HandsetHaptics,
    hasTopOverlay: Boolean,
    onOpenScan: () -> Unit,
    onOpenPlan: () -> Unit,
    onReopenReceipt: () -> Unit,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onTogglePlan: (String) -> Unit,
    onLoadCollection: (StarterCollection) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    var openCategory by remember { mutableStateOf<UpgradeCategory?>(null) }
    var inspectedCollection by remember { mutableStateOf<StarterCollection?>(null) }

    BackHandler(enabled = !hasTopOverlay && (openCategory != null || inspectedCollection != null)) {
        if (inspectedCollection != null) {
            inspectedCollection = null
        } else {
            openCategory = null
        }
    }

    val navTarget: Any = inspectedCollection ?: openCategory ?: Unit
    AnimatedContent(
        targetState = navTarget,
        transitionSpec = {
            val forward = targetState != Unit && initialState == Unit
            val calm = state.reducedMotion
            if (forward) {
                (slideInHorizontally(HandsetMotion.defaultSpatial(calm)) { it / 3 } +
                    fadeIn(HandsetMotion.fastEffects(calm))) togetherWith
                    (slideOutHorizontally(HandsetMotion.defaultSpatial(calm)) { -it / 5 } +
                        fadeOut(HandsetMotion.fastEffects(calm)))
            } else {
                (slideInHorizontally(HandsetMotion.defaultSpatial(calm)) { -it / 5 } +
                    fadeIn(HandsetMotion.fastEffects(calm))) togetherWith
                    (slideOutHorizontally(HandsetMotion.defaultSpatial(calm)) { it / 3 } +
                        fadeOut(HandsetMotion.fastEffects(calm)))
            }
        },
        label = "upgradeSubNav",
    ) { page ->
        when (page) {
            is StarterCollection -> StarterKitDetailView(
                collection = page,
                state = state,
                prices = prices,
                onBack = { inspectedCollection = null },
                onLoadAll = { onLoadCollection(page) },
                onOpenPlan = onOpenPlan,
                onOpenDetail = onOpenDetail,
                onInstall = onInstall,
                onCancelDownload = onCancelDownload,
                onTogglePlan = onTogglePlan,
            )
            is UpgradeCategory -> CategorySwapView(
                category = page,
                state = state,
                onBack = { openCategory = null },
                onSwitchCategory = { openCategory = it },
                onOpenDetail = onOpenDetail,
                onInstall = onInstall,
                onCancelDownload = onCancelDownload,
                onTogglePlan = onTogglePlan,
            )
            else -> UpgradeMainDashboard(
                state = state,
                collections = collections,
                haptics = haptics,
                onOpenScan = onOpenScan,
                onOpenPlan = onOpenPlan,
                onReopenReceipt = onReopenReceipt,
                onOpenCategory = { openCategory = it },
                onInspectCollection = { inspectedCollection = it },
                onLoadCollection = onLoadCollection,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

@Composable
private fun UpgradeMainDashboard(
    state: HandsetUiState,
    collections: List<StarterCollection>,
    haptics: HandsetHaptics,
    onOpenScan: () -> Unit,
    onOpenPlan: () -> Unit,
    onReopenReceipt: () -> Unit,
    onOpenCategory: (UpgradeCategory) -> Unit,
    onInspectCollection: (StarterCollection) -> Unit,
    onLoadCollection: (StarterCollection) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val str = LocalStrings.current
    val appsByUpgradeCat = remember(state.allApps) {
        state.allApps.filter { it.replacesLabel != "Legacy Android App" }.groupBy { it.upgradeCategory }
    }
    val categorySummaries = remember(appsByUpgradeCat) {
        UpgradeCategory.entries.associateWith { cat ->
            val namedSwaps = appsByUpgradeCat[cat].orEmpty()
            val byTarget = namedSwaps.groupBy { it.replacesLabel }
                .entries
                .map { (target, alts) -> target to sortAppsForUpgradeCategory(cat, alts) }
            val orderedTargets = if (cat == UpgradeCategory.DEGOOGLE || cat == UpgradeCategory.PRIVACY) {
                byTarget.sortedWith(
                    compareByDescending<Pair<String, List<HandsetAppItem>>> { (_, alts) ->
                        alts.any { it.trustTier != TrustTier.UNOFFICIAL }
                    }.thenByDescending { (_, alts) -> alts.firstOrNull()?.isRecommended == true },
                )
            } else {
                byTarget.sortedByDescending { (_, alts) -> alts.any { it.isRecommended } }
            }
            Triple(namedSwaps.size, byTarget.size, orderedTargets.take(3))
        }
    }
    val planIdSet = remember(state.planItems) { state.planItems.mapTo(HashSet()) { it.appId } }
    val listState = rememberLazyListState()
    val kitsRowState = rememberLazyListState()
    ScrollTickEffect(listState)
    ScrollTickEffect(kitsRowState)

    val showStatusBlur by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }
    val screenHaze = LocalHazeState.current ?: rememberHazeState()

    val total = state.planTotalCount
    val done = state.planCompletedCount
    val hasPlan = total > 0

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(screenHaze),
            contentPadding = PaddingValues(bottom = 128.dp),
        ) {
            item("upgrade_header") {
                LargeScreenHeader(
                    title = str.tabUpgrade,
                    actions = {
                        if (hasPlan) {
                            IosLiquidGlassCircleButton(
                                onClick = onReopenReceipt,
                                size = 38.dp,
                                contentDescription = str.printReceipt,
                            ) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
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

            // Hero Scanner / Plan Spotlight Card
            item("upgrade_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0E294D), Color(0xFF151922)),
                            ),
                        )
                        .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                        .padding(20.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (hasPlan) str.yourPlanTitle.uppercase() else "DEVICE AUDIT",
                            color = HandsetColors.AccentBlue,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (hasPlan) "$done of $total Swapped" else "Replace paid & tracking apps",
                            color = Color.White,
                            fontSize = 23.sp,
                            lineHeight = 27.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Scans your installed packages locally on-device with zero uploads.",
                            color = Color.White.copy(alpha = 0.76f),
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                        )
                        if (hasPlan) {
                            Spacer(Modifier.height(12.dp))
                            LedProgressMeter(fraction = state.planProgressFraction, complete = done == total)
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IosAppActionPill(
                                label = if (hasPlan) "Rescan Phone" else str.scanTitle,
                                variant = ActionPillVariant.PRIMARY_BLUE,
                                onClick = {
                                    haptics.tick(state.reducedMotion)
                                    onOpenScan()
                                },
                            )
                            if (hasPlan) {
                                IosAppActionPill(
                                    label = "Open ${str.tabPlan}",
                                    variant = ActionPillVariant.HERO_TRANSLUCENT,
                                    onClick = onOpenPlan,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }

            // Categories Grouped Card
            item("cats_hdr") {
                Text(
                    text = "Categories",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }

            item("cats_group") {
                IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                    UpgradeCategory.entries.forEachIndexed { idx, cat ->
                        val (swapCount, targetCount, _) = categorySummaries[cat] ?: Triple(0, 0, emptyList())
                        val (catIcon, catTint) = upgradeCategoryIcon(cat)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tick(state.reducedMotion)
                                    onOpenCategory(cat)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .drawBehind {
                                    if (idx < UpgradeCategory.entries.lastIndex) {
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.09f),
                                            start = Offset(58.dp.toPx(), size.height + 14.dp.toPx()),
                                            end = Offset(size.width, size.height + 14.dp.toPx()),
                                            strokeWidth = 0.5.dp.toPx(),
                                        )
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(catTint),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(catIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cat.label,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                Text(
                                    text = "$targetCount targets · $swapCount options",
                                    color = HandsetColors.InkSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = HandsetColors.InkTelemetry,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }

            // Starter Kits Carousel
            item("starter_kits") {
                Text(
                    text = "Starter Kits",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
                LazyRow(
                    state = kitsRowState,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(collections, key = { it.id }) { col ->
                        val kitApps = remember(col.appIds, state.appsById) {
                            col.appIds.mapNotNull { state.appsById[it] }
                        }
                        val allInPlan = kitApps.isNotEmpty() && kitApps.all { a -> a.id in planIdSet }
                        IosGroupedCard(
                            modifier = Modifier
                                .width(276.dp)
                                .clickable {
                                    haptics.tick(state.reducedMotion)
                                    onInspectCollection(col)
                                },
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = "${col.appIds.size} SWAPS · ${col.duration.uppercase()}",
                                    color = HandsetColors.AccentBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.4.sp,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = col.title,
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = col.subtitle,
                                    color = HandsetColors.InkSecondary,
                                    fontSize = 13.5.sp,
                                    minLines = 2,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (kitApps.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        kitApps.take(5).forEach { app ->
                                            AppIconWell(app = app, sizeDp = 32)
                                        }
                                        if (kitApps.size > 5) {
                                            Text("+${kitApps.size - 5}", color = HandsetColors.InkSecondary, fontSize = 12.sp)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IosAppActionPill(
                                        label = "View",
                                        variant = ActionPillVariant.SECONDARY_GRAY,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onInspectCollection(col) },
                                    )
                                    IosAppActionPill(
                                        label = if (allInPlan) "In Plan" else "Load Pack",
                                        variant = if (allInPlan) ActionPillVariant.DONE_GREEN else ActionPillVariant.PRIMARY_BLUE,
                                        modifier = Modifier.weight(1f),
                                        onClick = { if (allInPlan) onOpenPlan() else onLoadCollection(col) },
                                    )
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

@Composable
private fun CategorySwapView(
    category: UpgradeCategory,
    state: HandsetUiState,
    onBack: () -> Unit,
    onSwitchCategory: (UpgradeCategory) -> Unit,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onTogglePlan: (String) -> Unit,
) {
    val allInCat = remember(state.allApps, category) {
        state.allApps.filter { it.upgradeCategory == category }
    }
    val groupedSwaps = remember(allInCat) {
        val sortedEntries = allInCat
            .filter { it.replacesLabel != "Legacy Android App" }
            .groupBy { it.replacesLabel }
            .entries
            .map { (legacyName, apps) -> legacyName to sortAppsForUpgradeCategory(category, apps) }
        if (category == UpgradeCategory.DEGOOGLE || category == UpgradeCategory.PRIVACY) {
            sortedEntries.sortedWith(
                compareByDescending<Pair<String, List<HandsetAppItem>>> { (_, list) ->
                    list.any { it.trustTier != TrustTier.UNOFFICIAL }
                }.thenByDescending { (_, list) -> list.any { it.isRecommended } },
            )
        } else {
            sortedEntries.sortedByDescending { (_, list) -> list.any { it.isRecommended } }
        }
    }
    val categoryPills = remember {
        UpgradeCategory.entries.map { cat ->
            IosCategoryPillSpec(cat, cat.label, upgradeCategoryIcon(cat).first)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentPadding = PaddingValues(bottom = 128.dp),
    ) {
        item("cat_top") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IosLiquidGlassCircleButton(
                    onClick = onBack,
                    size = 38.dp,
                    contentDescription = "Back",
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = category.label,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IosCategoryPillRow(
                items = categoryPills,
                selected = category,
                onSelect = onSwitchCategory,
            )
            Spacer(Modifier.height(14.dp))
        }

        items(groupedSwaps, key = { it.first }) { (legacyName, alts) ->
            IosGroupedCard(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LegacyAppBadgeWithClose(legacyName)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "REPLACING",
                                color = HandsetColors.InkSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = legacyName,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textDecoration = TextDecoration.LineThrough,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    alts.forEachIndexed { idx, alt ->
                        val inPlan = state.planItems.any { it.appId == alt.id }
                        val isInstalled = alt.packageName in state.installedPackageNames
                        val dl = state.downloadStates[alt.id] ?: AppInstallProgress.Idle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDetail(alt) }
                                .padding(vertical = 8.dp)
                                .drawBehind {
                                    if (idx < alts.lastIndex) {
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.09f),
                                            start = Offset(60.dp.toPx(), size.height + 8.dp.toPx()),
                                            end = Offset(size.width, size.height + 8.dp.toPx()),
                                            strokeWidth = 0.5.dp.toPx(),
                                        )
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIconWell(app = alt, sizeDp = 48, sharedKey = "upgrade:${alt.id}", progress = dl)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = alt.name.removeSuffix("*"),
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (alt.isCurated) alt.tradeoffGain else humanPayoffSubtitle(alt),
                                    color = HandsetColors.InkSecondary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (inPlan) HandsetColors.AccentBlue else Color(0xFF2C2C2E))
                                    .clickable { onTogglePlan(alt.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (inPlan) "✓" else "+",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            StoreActionPill(
                                isInstalled = isInstalled,
                                progress = dl,
                                packageName = alt.packageName,
                                subtleGetPill = true,
                                onInstall = { onInstall(alt) },
                                onCancel = { onCancelDownload(alt.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StarterKitDetailView(
    collection: StarterCollection,
    state: HandsetUiState,
    @Suppress("UNUSED_PARAMETER") prices: Map<String, PriceEntry>,
    onBack: () -> Unit,
    onLoadAll: () -> Unit,
    onOpenPlan: () -> Unit,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onTogglePlan: (String) -> Unit,
) {
    val kitApps = remember(collection.appIds, state.appsById) {
        collection.appIds.mapNotNull { state.appsById[it] }
    }
    val allInPlan = kitApps.isNotEmpty() && kitApps.all { a -> state.planItems.any { it.appId == a.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentPadding = PaddingValues(bottom = 128.dp),
    ) {
        item("kit_hdr") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IosLiquidGlassCircleButton(onClick = onBack, size = 38.dp, contentDescription = "Back") {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = collection.title,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "${kitApps.size} SWAPS · ${collection.duration.uppercase()}",
                        color = HandsetColors.AccentBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(collection.subtitle, color = HandsetColors.InkSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(14.dp))
                    IosAppActionPill(
                        label = if (allInPlan) "Open Plan" else "Load Pack (${kitApps.size})",
                        variant = if (allInPlan) ActionPillVariant.DONE_GREEN else ActionPillVariant.PRIMARY_BLUE,
                        onClick = { if (allInPlan) onOpenPlan() else onLoadAll() },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        items(kitApps, key = { it.id }) { app ->
            val inPlan = state.planItems.any { it.appId == app.id }
            val isInstalled = app.packageName in state.installedPackageNames
            val dl = state.downloadStates[app.id] ?: AppInstallProgress.Idle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenDetail(app) }
                    .padding(horizontal = 20.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconWell(app = app, sizeDp = 54, sharedKey = "kit:${app.id}", progress = dl)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.name.removeSuffix("*"),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = humanPayoffSubtitle(app),
                        color = HandsetColors.InkSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (inPlan) HandsetColors.AccentBlue else Color(0xFF2C2C2E))
                        .clickable { onTogglePlan(app.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (inPlan) "✓" else "+", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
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

private fun upgradeCategoryIcon(cat: UpgradeCategory): Pair<ImageVector, Color> = when (cat) {
    UpgradeCategory.DEGOOGLE -> Icons.Rounded.Shield to Color(0xFF0A84FF)
    UpgradeCategory.SUBSCRIPTIONS_MEDIA -> Icons.Rounded.CreditCardOff to Color(0xFFFF375F)
    UpgradeCategory.PRIVACY -> Icons.Rounded.Security to Color(0xFF30D158)
    UpgradeCategory.OPEN_SOURCE -> Icons.Rounded.AutoAwesome to Color(0xFF64D2FF)
    UpgradeCategory.CUSTOMIZATION -> Icons.Rounded.Palette to Color(0xFFBF5AF2)
    UpgradeCategory.UTILITIES -> Icons.Rounded.Build to Color(0xFFFF9F0A)
}

@Composable
private fun LegacyAppBadgeWithClose(legacyName: String) {
    val iconUrl = remember(legacyName) { legacyIconUrlFor(legacyName) }
    Box(modifier = Modifier.size(40.dp)) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .align(Alignment.BottomStart)
                .clip(RoundedCornerShape(9.dp))
                .background(if (iconUrl != null) Color.White else Color(0xFF2C161A)),
            contentAlignment = Alignment.Center,
        ) {
            if (iconUrl != null) {
                FastRemoteIcon(
                    url = iconUrl,
                    name = legacyName,
                    iconSize = 26.dp,
                    cornerRadius = 6.dp,
                    fallbackTextColor = Color(0xFFFF453A),
                )
            } else {
                Text(legacyName.take(1).uppercase(), color = Color(0xFFFF453A), fontWeight = FontWeight.Bold)
            }
        }
        Box(
            modifier = Modifier
                .size(16.dp)
                .align(Alignment.TopEnd)
                .clip(CircleShape)
                .background(Color(0xFFFF453A)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
        }
    }
}

internal fun legacyIconUrlFor(legacyName: String): String? {
    val domainUrl = when (legacyName.trim().lowercase()) {
        "youtube" -> "https://youtube.com"
        "youtube music" -> "https://music.youtube.com"
        "spotify" -> "https://open.spotify.com"
        "netflix & streaming" -> "https://netflix.com"
        "crunchyroll" -> "https://crunchyroll.com"
        "twitch" -> "https://twitch.tv"
        "lightroom" -> "https://lightroom.adobe.com"
        "strava & fitness" -> "https://strava.com"
        "duolingo" -> "https://duolingo.com"
        "chrome" -> "https://www.google.com/chrome/"
        "gmail" -> "https://mail.google.com"
        "google photos" -> "https://photos.google.com"
        "google maps" -> "https://maps.google.com"
        "google drive" -> "https://drive.google.com"
        "google translate" -> "https://translate.google.com"
        "gboard" -> "https://www.google.com"
        "instagram" -> "https://instagram.com"
        "facebook" -> "https://facebook.com"
        "messenger" -> "https://messenger.com"
        "x / twitter" -> "https://x.com"
        "reddit" -> "https://reddit.com"
        "tiktok" -> "https://tiktok.com"
        "discord" -> "https://discord.com"
        "snapchat" -> "https://snapchat.com"
        "telegram" -> "https://telegram.org"
        "pinterest" -> "https://pinterest.com"
        "wps office" -> "https://wps.com"
        "whatsapp / chat" -> "https://whatsapp.com"
        "truecaller" -> "https://truecaller.com"
        "google authenticator" -> "https://authenticator.2stable.com"
        "password manager" -> "https://bitwarden.com"
        "smart launcher" -> "https://smartlauncher.net"
        "niagara launcher" -> "https://niagaralauncher.app"
        "nova launcher" -> "https://novalauncher.com"
        "google play store" -> "https://play.google.com"
        "camscanner / adobe scan" -> "https://camscanner.com"
        "winrar / archives" -> "https://rarlab.com"
        "ticktick" -> "https://ticktick.com"
        "google keep" -> "https://keep.google.com"
        "xodo / pdf" -> "https://xodo.com"
        "tasker" -> "https://tasker.joaoapps.com"
        "paid cloud sync" -> "https://drive.google.com"
        "ad-filled free vpns" -> "https://protonvpn.com"
        "ad-filled weather" -> "https://weather.com"
        else -> return null
    }
    val encoded = android.net.Uri.encode(domainUrl)
    return "https://t3.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=$encoded&size=128"
}
