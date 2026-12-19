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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.DotMatrixSurface
import app.handset.store.ui.components.FastRemoteIcon
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HardwareSectionHeader
import app.handset.store.ui.components.HorizontalHairline
import app.handset.store.ui.components.LedProgressMeter
import app.handset.store.ui.components.MechanicalSlider
import app.handset.store.ui.components.hardwarePress
import app.handset.store.ui.components.reveal
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetHaptics
import app.handset.store.ui.theme.HandsetIcon
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.NavIconKind
import app.handset.store.ui.theme.ScrollTickEffect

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

@OptIn(ExperimentalLayoutApi::class)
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
                onLoadAll = {
                    onLoadCollection(page)
                },
                onOpenPlan = onOpenPlan,
                onOpenDetail = onOpenDetail,
                onInstall = onInstall,
                onCancelDownload = onCancelDownload,
                onTogglePlan = onTogglePlan,
            )
            is UpgradeCategory -> CategorySwapView(
                category = page,
                state = state,
                prices = prices,
                onBack = { openCategory = null },
                onSwitchCategory = { openCategory = it },
                onOpenDetail = onOpenDetail,
                onInstall = onInstall,
                onCancelDownload = onCancelDownload,
                onTogglePlan = onTogglePlan,
            )
            else -> {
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
                                }.thenByDescending { (_, alts) ->
                                    alts.firstOrNull()?.isRecommended == true
                                },
                            )
                        } else {
                            byTarget.sortedByDescending { (_, alts) -> alts.any { it.isRecommended } }
                        }
                        val previews = orderedTargets.take(3)
                        Triple(namedSwaps.size, byTarget.size, previews)
                    }
                }
                val planIdSet = remember(state.planItems) { state.planItems.mapTo(HashSet()) { it.appId } }
                val listState = rememberLazyListState()
                val kitsRowState = rememberLazyListState()
                val sounds = LocalHandsetSounds.current
                ScrollTickEffect(listState)
                ScrollTickEffect(kitsRowState)

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    // Upper Swipe Bar
                    item {
                        UpgradeHeroCockpit(
                            state = state,
                            haptics = haptics,
                            onOpenScan = onOpenScan,
                            onOpenPlan = onOpenPlan,
                            onReopenReceipt = onReopenReceipt,
                        )
                    }

                    item {
                        HardwareSectionHeader(
                            title = "BROWSE CATEGORIES",
                            count = UpgradeCategory.entries.size,
                            active = true,
                        )
                    }

        // Outcome Cards (DeGoogle, Cancel Subscriptions, Privacy, Open Source, Customization, Utilities)
        items(UpgradeCategory.entries, key = { it.id }, contentType = { "outcome_card" }) { cat ->
            val (swapCount, targetCount, previews) = categorySummaries[cat] ?: Triple(0, 0, emptyList())
            val accent = upgradeAccent(cat)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 5.dp)
                    .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                    .clickable {
                        haptics.tick(state.reducedMotion)
                        openCategory = cat
                    }
                    .padding(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = cat.label,
                        style = HandsetType.CardTitle,
                        color = HandsetColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("→", style = HandsetType.CardTitle, color = accent)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$targetCount TARGETS · $swapCount APPS",
                    style = HandsetType.Telemetry.copy(fontSize = 10.5.sp),
                    color = HandsetColors.InkTelemetry,
                )
                Spacer(Modifier.height(3.dp))
                Text(cat.subtitle, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)

                if (previews.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        previews.forEach { (target, alts) ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                                    .background(HandsetColors.BgWell)
                                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.BadgeRadius))
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = target,
                                    style = HandsetType.MonoData.copy(fontSize = 10.5.sp, textDecoration = TextDecoration.LineThrough),
                                    color = HandsetColors.InkTelemetry,
                                )
                                Text(" → ", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = accent)
                                val label = if (alts.size > 1) {
                                    "${alts.first().name.removeSuffix("*")} +${alts.size - 1}"
                                } else {
                                    alts.first().name.removeSuffix("*")
                                }
                                Text(
                                    text = label,
                                    style = HandsetType.MonoData.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                    color = HandsetColors.InkPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Starter Kit Cartridges
        item {
            Column(modifier = Modifier.padding(top = 18.dp)) {
                HardwareSectionHeader(
                    title = "STARTER KITS",
                    count = collections.size,
                    active = false,
                )

                LazyRow(
                    state = kitsRowState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(collections, key = { it.id }, contentType = { "starter_kit" }) { col ->
                        val kitApps = remember(col.appIds, state.appsById) {
                            col.appIds.mapNotNull { state.appsById[it] }
                        }
                        val allInPlan = kitApps.isNotEmpty() && kitApps.all { a -> a.id in planIdSet }

                        Column(
                            modifier = Modifier
                                .width(284.dp)
                                .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                                .background(HandsetColors.BgSurface)
                                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                .clickable {
                                    haptics.tick(state.reducedMotion)
                                    inspectedCollection = col
                                }
                                .padding(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${col.appIds.size} swaps · ${col.duration}", style = HandsetType.MonoData.copy(fontSize = 10.5.sp), color = HandsetColors.InkTelemetry)
                                Text("INSPECT →", style = HandsetType.Telemetry.copy(fontSize = 9.5.sp), color = HandsetColors.SignalOrange)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(col.title, style = HandsetType.CardTitle, color = HandsetColors.InkPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(col.subtitle, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (kitApps.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    kitApps.take(5).forEach { app ->
                                        AppIconWell(app = app, sizeDp = 30)
                                    }
                                    if (kitApps.size > 5) {
                                        Text("+${kitApps.size - 5}", style = HandsetType.MonoData.copy(fontSize = 10.sp), color = HandsetColors.InkTelemetry)
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HardwareKeyButton(
                                    label = "VIEW APPS",
                                    tone = HardwareKeyTone.DARK_ACTIVE,
                                    modifier = Modifier.weight(1f),
                                    minHeight = 36.dp,
                                    onClick = {
                                        haptics.tick(state.reducedMotion)
                                        inspectedCollection = col
                                    },
                                )
                                HardwareKeyButton(
                                    label = if (allInPlan) "OPEN PLAN" else "+ LOAD PACK",
                                    tone = if (allInPlan) HardwareKeyTone.DONE_GREEN else HardwareKeyTone.PRIMARY_ORANGE,
                                    modifier = Modifier.weight(1.1f),
                                    minHeight = 36.dp,
                                    onClick = {
                                        if (allInPlan) onOpenPlan() else onLoadCollection(col)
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
}
}

@Composable
private fun CategorySwapView(
    category: UpgradeCategory,
    state: HandsetUiState,
    prices: Map<String, PriceEntry>,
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
    val extraApps = remember(allInCat) {
        allInCat.filter { it.replacesLabel == "Legacy Android App" }
    }
    var showExtras by remember(category) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                        .background(HandsetColors.BgSurface)
                        .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.BadgeRadius))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HandsetIcon(NavIconKind.BACK, HandsetColors.InkPrimary, size = 14.dp)
                    Text("UPGRADE", style = HandsetType.Telemetry, color = HandsetColors.InkPrimary)
                }
                Text(
                    "${groupedSwaps.size} targets · ${allInCat.size} apps",
                    style = HandsetType.MonoData,
                    color = HandsetColors.InkTelemetry,
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(UpgradeCategory.entries) { cat ->
                    val active = cat == category
                    val catAccent = upgradeAccent(cat)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                            .background(if (active) catAccent else HandsetColors.BgSurface)
                            .border(1.dp, if (active) catAccent else HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.BadgeRadius))
                            .clickable { onSwitchCategory(cat) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            cat.label,
                            style = HandsetType.BodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = if (active) HandsetColors.BgChassis else HandsetColors.InkPrimary,
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(category.label, style = HandsetType.ScreenTitle.copy(fontSize = 22.sp), color = HandsetColors.InkPrimary)
                Text(category.subtitle, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
            }
        }

        // Grouped replacement cards
        items(groupedSwaps, key = { it.first }) { (legacyName, groupApps) ->
            LegacyGroupCard(
                legacyName = legacyName,
                apps = groupApps,
                state = state,
                prices = prices,
                onOpenDetail = onOpenDetail,
                onInstall = onInstall,
                onCancelDownload = onCancelDownload,
                onTogglePlan = onTogglePlan,
            )
        }

        if (extraApps.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                            .background(HandsetColors.BgSurface)
                            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.BadgeRadius))
                            .clickable { showExtras = !showExtras }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "MORE ${category.label.uppercase()} APPS (${extraApps.size})",
                            style = HandsetType.Telemetry.copy(fontSize = 10.5.sp),
                            color = HandsetColors.InkSecondary,
                        )
                        Text(
                            text = if (showExtras) "HIDE ▲" else "VIEW ▼",
                            style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                            color = HandsetColors.SignalOrange,
                        )
                    }
                }
            }

            if (showExtras) {
                items(extraApps.take(40), key = { "extra:${it.id}" }) { app ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(HandsetColors.BgSurface)
                            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(12.dp)),
                    ) {
                        GroupAlternativeRow(
                            app = app,
                            state = state,
                            onOpenDetail = onOpenDetail,
                            onInstall = onInstall,
                            onCancelDownload = onCancelDownload,
                            onTogglePlan = onTogglePlan,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacyGroupCard(
    legacyName: String,
    apps: List<HandsetAppItem>,
    state: HandsetUiState,
    prices: Map<String, PriceEntry>,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onTogglePlan: (String) -> Unit,
) {
    val savings = apps.firstNotNullOfOrNull { a ->
        ReceiptEngine.computeSavingsDetail(a.savingsKey?.let { prices[it] }, state.currency)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 7.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF281619))
            .border(1.dp, Color(0xFF4A252B), RoundedCornerShape(16.dp)),
    ) {
        // Top Zone: Legacy app to drop (muted crimson header + red X badge)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegacyAppBadgeWithClose(legacyName = legacyName)

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "REPLACE",
                    style = HandsetType.Telemetry.copy(fontSize = 9.sp),
                    color = Color(0xFFFCA5A5).copy(alpha = 0.85f),
                )
                Text(
                    text = legacyName,
                    style = HandsetType.CardTitle.copy(fontSize = 16.5.sp),
                    color = HandsetColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (savings != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                        .background(HandsetColors.SignalOrangeDim)
                        .border(1.dp, HandsetColors.SignalOrange.copy(alpha = 0.45f), RoundedCornerShape(HandsetDimens.BadgeRadius))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = ReceiptEngine.formatSavingsBadge(savings.amount, state.currency, savings.isOneTime),
                        style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
                        color = Color(0xFFFF8A57),
                    )
                }
            } else {
                Text(
                    text = "${apps.size} ${if (apps.size == 1) "alt" else "alts"}",
                    style = HandsetType.MonoData.copy(fontSize = 11.sp),
                    color = Color(0xFFFCA5A5).copy(alpha = 0.75f),
                )
            }
        }

        // Bottom Zone: Green-tinted Alternatives Tray
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF132219))
                .border(1.dp, HandsetColors.TrustVerified.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
        ) {
            apps.forEachIndexed { idx, app ->
                GroupAlternativeRow(
                    app = app,
                    state = state,
                    onOpenDetail = onOpenDetail,
                    onInstall = onInstall,
                    onCancelDownload = onCancelDownload,
                    onTogglePlan = onTogglePlan,
                )
                if (idx < apps.lastIndex) {
                    HorizontalHairline(HandsetColors.TrustVerified.copy(alpha = 0.14f))
                }
            }
        }
    }
}

@Composable
private fun GroupAlternativeRow(
    app: HandsetAppItem,
    state: HandsetUiState,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onTogglePlan: (String) -> Unit,
) {
    val inPlan = state.planItems.any { it.appId == app.id }
    val isInstalled = app.packageName in state.installedPackageNames
    val progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenDetail(app) }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconWell(app = app, sizeDp = 42, sharedKey = "upgrade:${app.id}")
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = app.name.removeSuffix("*"),
                    style = HandsetType.CardTitle.copy(fontSize = 15.sp),
                    color = HandsetColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (app.isRecommended) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(HandsetColors.SignalOrangeDim)
                            .border(1.dp, HandsetColors.SignalOrange.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "RECOMMENDED",
                            style = HandsetType.Telemetry.copy(fontSize = 8.sp),
                            color = Color(0xFFFF8A57),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Text(
                text = if (app.isCurated) app.tradeoffGain else app.summary,
                style = HandsetType.BodySmall.copy(fontSize = 11.5.sp),
                color = HandsetColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                .background(if (inPlan) HandsetColors.SignalOrangeDim else HandsetColors.BgSurface)
                .border(
                    1.dp,
                    if (inPlan) HandsetColors.SignalOrange else HandsetColors.BorderActive,
                    RoundedCornerShape(HandsetDimens.BadgeRadius),
                )
                .clickable { onTogglePlan(app.id) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (inPlan) "✓" else "+",
                style = HandsetType.Telemetry.copy(fontSize = 13.sp),
                color = if (inPlan) HandsetColors.SignalOrange else HandsetColors.InkPrimary,
            )
        }
        Spacer(Modifier.width(6.dp))
        StoreActionPill(
            isInstalled = isInstalled,
            progress = progress,
            onInstall = { onInstall(app) },
            onCancel = { onCancelDownload(app.id) },
        )
    }
}

@Composable
private fun StarterKitDetailView(
    collection: StarterCollection,
    state: HandsetUiState,
    prices: Map<String, PriceEntry>,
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
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                        .background(HandsetColors.BgSurface)
                        .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.BadgeRadius))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HandsetIcon(NavIconKind.BACK, HandsetColors.InkPrimary, size = 14.dp)
                    Text("STARTER KITS", style = HandsetType.Telemetry, color = HandsetColors.InkPrimary)
                }
                Text("${kitApps.size} SWAPS · ${collection.duration}", style = HandsetType.MonoData, color = HandsetColors.InkTelemetry)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                    .padding(14.dp),
            ) {
                Text(collection.title, style = HandsetType.ScreenTitle.copy(fontSize = 21.sp), color = HandsetColors.InkPrimary)
                Spacer(Modifier.height(4.dp))
                Text(collection.subtitle, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                            .background(if (allInPlan) HandsetColors.TrustVerified else HandsetColors.SignalOrange)
                            .clickable { if (allInPlan) onOpenPlan() else onLoadAll() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (allInPlan) "✓ ALL IN PLAN · OPEN PLAN" else "+ LOAD ALL (${kitApps.size}) INTO PLAN",
                            style = HandsetType.Telemetry.copy(fontSize = 10.5.sp),
                            color = HandsetColors.BgChassis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        items(kitApps, key = { it.id }) { app ->
            UpgradeSwapCard(
                app = app,
                state = state,
                prices = prices,
                onOpenDetail = onOpenDetail,
                onInstall = onInstall,
                onCancelDownload = onCancelDownload,
                onTogglePlan = onTogglePlan,
            )
        }
    }
}

@Composable
private fun UpgradeSwapCard(
    app: HandsetAppItem,
    state: HandsetUiState,
    prices: Map<String, PriceEntry>,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onTogglePlan: (String) -> Unit,
) {
    val inPlan = state.planItems.any { it.appId == app.id }
    val isInstalled = app.packageName in state.installedPackageNames
    val progress = state.downloadStates[app.id] ?: AppInstallProgress.Idle
    val savings = ReceiptEngine.computeSavingsDetail(app.savingsKey?.let { prices[it] }, state.currency)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
            .clickable { onOpenDetail(app) },
    ) {
        // Clean Replace X -> Y Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HandsetColors.BgWell)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (app.isCurated) {
                Column(modifier = Modifier.weight(0.9f)) {
                    Text("REPLACE", style = HandsetType.Telemetry.copy(fontSize = 9.sp), color = HandsetColors.InkTelemetry)
                    Text(
                        text = app.replacesLabel,
                        style = HandsetType.CardTitle.copy(fontSize = 14.sp, textDecoration = TextDecoration.LineThrough),
                        color = HandsetColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(" → ", style = HandsetType.CardTitle, color = HandsetColors.SignalOrange)
            }
            Row(
                modifier = Modifier.weight(1.3f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconWell(app = app, sizeDp = 40, sharedKey = "upgrade:${app.id}")
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.name.removeSuffix("*"),
                        style = HandsetType.CardTitle.copy(fontSize = 16.sp),
                        color = HandsetColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.author.ifBlank { app.category.label },
                        style = HandsetType.BodySmall.copy(fontSize = 11.5.sp),
                        color = HandsetColors.InkSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        HorizontalHairline()

        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (savings != null) {
                Text(
                    text = "Est. ${ReceiptEngine.formatSavingsInline(savings.amount, state.currency, savings.isOneTime).lowercase()}",
                    style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                    color = Color(0xFFFF7A40),
                )
            }
            Text(app.tradeoffGain, style = HandsetType.BodySmall, color = HandsetColors.InkPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Trade-off: ${app.tradeoffLoss}", style = HandsetType.BodySmall.copy(fontSize = 12.sp), color = HandsetColors.InkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        HorizontalHairline()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .background(if (inPlan) HandsetColors.BgElevated else HandsetColors.BgWell)
                    .border(1.dp, if (inPlan) HandsetColors.SignalOrange else HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .clickable { onTogglePlan(app.id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (inPlan) "✓ IN PLAN" else "+ ADD TO PLAN",
                    style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                    color = if (inPlan) HandsetColors.SignalOrange else HandsetColors.InkPrimary,
                )
            }

            StoreActionPill(
                isInstalled = isInstalled,
                progress = progress,
                onInstall = { onInstall(app) },
                onCancel = { onCancelDownload(app.id) },
            )
        }
    }
}

@Composable
private fun UpgradeHeroCockpit(
    state: HandsetUiState,
    haptics: HandsetHaptics,
    onOpenScan: () -> Unit,
    onOpenPlan: () -> Unit,
    onReopenReceipt: () -> Unit,
) {
    val total = state.planTotalCount
    val done = state.planCompletedCount
    val hasPlan = total > 0
    val fraction = state.planProgressFraction

    DotMatrixSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
            .padding(14.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!hasPlan) {
                Text("APP SCANNER", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
                Spacer(Modifier.height(6.dp))
                Text("Find open alternatives for installed apps.", style = HandsetType.ScreenTitle.copy(fontSize = 22.sp), color = HandsetColors.InkPrimary)
                Spacer(Modifier.height(4.dp))
                Text("Checks installed apps locally on your device", style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                Spacer(Modifier.height(12.dp))
                MechanicalSlider(
                    label = "SLIDE TO SCAN",
                    haptics = haptics,
                    reducedMotion = state.reducedMotion,
                    onTrigger = onOpenScan,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("YOUR UPGRADE PLAN · $done/$total SWAPPED", style = HandsetType.Telemetry, color = HandsetColors.InkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                .background(HandsetColors.BgWell)
                                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.KeyRadius))
                                .clickable(onClick = onReopenReceipt),
                            contentAlignment = Alignment.Center,
                        ) {
                            HandsetIcon(NavIconKind.RECEIPT, HandsetColors.InkPrimary, size = 15.dp)
                        }
                        HardwareKeyButton(
                            label = "PLAN →",
                            tone = HardwareKeyTone.DARK_ACTIVE,
                            minHeight = 30.dp,
                            horizontalPad = 10.dp,
                            onClick = onOpenPlan,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LedProgressMeter(fraction = fraction, complete = done == total && total > 0)
                Spacer(Modifier.height(12.dp))
                MechanicalSlider(
                    label = "SLIDE TO RESCAN",
                    haptics = haptics,
                    reducedMotion = state.reducedMotion,
                    onTrigger = onOpenScan,
                )
            }
        }
    }
}

private fun upgradeAccent(cat: UpgradeCategory): Color = when (cat) {
    UpgradeCategory.DEGOOGLE -> HandsetColors.CatDeGoogle
    UpgradeCategory.SUBSCRIPTIONS_MEDIA -> HandsetColors.SignalOrange
    UpgradeCategory.PRIVACY -> HandsetColors.TrustVerified
    UpgradeCategory.OPEN_SOURCE -> HandsetColors.InkPrimary
    UpgradeCategory.CUSTOMIZATION -> HandsetColors.CatCustom
    UpgradeCategory.UTILITIES -> HandsetColors.InkSecondary
}

@Composable
private fun LegacyAppBadgeWithClose(legacyName: String) {
    val iconUrl = remember(legacyName) { legacyIconUrlFor(legacyName) }
    Box(modifier = Modifier.size(42.dp)) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .align(Alignment.BottomStart)
                .clip(RoundedCornerShape(10.dp))
                .background(if (iconUrl != null) Color.White.copy(alpha = 0.94f) else Color(0xFF3A1D22))
                .border(1.dp, Color(0xFF6B2D35), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (iconUrl != null) {
                FastRemoteIcon(
                    url = iconUrl,
                    name = legacyName,
                    iconSize = 28.dp,
                    cornerRadius = 6.dp,
                    fallbackTextColor = Color(0xFF881337),
                )
            } else {
                LegacyFallbackMonogram(legacyName)
            }
        }
        Box(
            modifier = Modifier
                .size(16.dp)
                .align(Alignment.TopEnd)
                .clip(CircleShape)
                .background(HandsetColors.DangerLocked)
                .border(1.dp, Color(0xFF281619), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("✕", style = HandsetType.Telemetry.copy(fontSize = 8.sp), color = HandsetColors.BgChassis)
        }
    }
}

@Composable
private fun LegacyFallbackMonogram(legacyName: String) {
    Text(
        text = legacyName.take(1).uppercase(),
        style = HandsetType.CardTitle.copy(fontSize = 15.sp),
        color = Color(0xFF881337),
    )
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
