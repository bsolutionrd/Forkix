package app.handset.store.ui.scanner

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.repo.ReceiptEngine
import app.handset.store.data.repo.ReceiptLine
import app.handset.store.data.repo.ReceiptLineType
import app.handset.store.data.repo.ReceiptResult
import app.handset.store.ui.components.FastRemoteIcon
import app.handset.store.ui.screens.legacyIconUrlFor
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetHaptics
import app.handset.store.ui.theme.HandsetIcon
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.NavIconKind
import app.handset.store.ui.theme.ScrollTickEffect

/**
 * Step 1 right after Slide-to-Scan completes:
 * Users inspect what browser, trackers, and paid apps were detected on their phone,
 * choose Morphe or Open Source per app (or tap KEEP APP to exclude it from the receipt),
 * and finalize before the animated receipt prints.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanConfiguratorOverlay(
    draft: ReceiptResult,
    haptics: HandsetHaptics,
    reducedMotion: Boolean,
    onToggleKeep: (String) -> Unit,
    onSelectOption: (String, String) -> Unit,
    onToggleCurrency: () -> Unit,
    onFinalizePrintReceipt: () -> Unit,
    onDismiss: () -> Unit,
) {
    val activeCount = draft.activeLines.size
    val listState = rememberLazyListState()
    val sounds = LocalHandsetSounds.current
    ScrollTickEffect(listState)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HandsetColors.BgChassis)
            .statusBarsPadding(),
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .border(1.dp, HandsetColors.BorderHairline)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HandsetIcon(NavIconKind.BACK, HandsetColors.InkPrimary, size = 15.dp)
                Text("SCAN REVIEW", style = HandsetType.Telemetry, color = HandsetColors.InkPrimary)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .clickable(onClick = onToggleCurrency)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                val curInfo = remember(draft.currency) { app.handset.store.data.model.CurrencyCatalog.find(draft.currency) }
                Text(
                    "${curInfo.symbol.trim()} ${curInfo.code} ⇄",
                    style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                    color = HandsetColors.InkPrimary,
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Telemetry Summary Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                        .background(HandsetColors.BgSurface)
                        .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                        .padding(14.dp),
                ) {
                    Text("CHOOSE WHAT TO REPLACE", style = HandsetType.ScreenTitle.copy(fontSize = 20.sp), color = HandsetColors.InkPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Pick Morphe or Open Source per app, or tap Keep App to leave it on your phone.",
                        style = HandsetType.BodySmall,
                        color = HandsetColors.InkSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(
                            label = "TO REPLACE",
                            value = "$activeCount / ${draft.lines.size} apps",
                            accent = HandsetColors.InkPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "TRACKERS AVOIDED",
                            value = "${draft.totalTrackersAvoided}+ SDKs",
                            accent = HandsetColors.TrustVerified,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "EST. SAVINGS",
                            value = "${ReceiptEngine.formatMoney(draft.totalSavedYearly, draft.currency)}/yr",
                            accent = HandsetColors.SignalOrange,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (draft.lines.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                            .background(HandsetColors.BgSurface)
                            .border(1.dp, HandsetColors.TrustVerified.copy(alpha = 0.4f), RoundedCornerShape(HandsetDimens.CardRadius))
                            .padding(16.dp),
                    ) {
                        Text("No bloat or paid apps found", style = HandsetType.CardTitle, color = HandsetColors.TrustVerified)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "You already upgraded or avoided the major paid & tracker-heavy apps.",
                            style = HandsetType.BodySmall,
                            color = HandsetColors.InkSecondary,
                        )
                    }
                }
            } else {
                items(draft.lines, key = { it.triggerKey }) { line ->
                    ConfiguratorRowCard(
                        line = line,
                        onToggleKeep = {
                            haptics.tick(reducedMotion)
                            onToggleKeep(line.triggerKey)
                        },
                        onSelectOption = { appId ->
                            haptics.tick(reducedMotion)
                            onSelectOption(line.triggerKey, appId)
                        },
                    )
                }
            }
        }

        // Bottom Finalize Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HandsetColors.DockBg)
                .border(1.dp, HandsetColors.BorderHairline)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(0.75f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(8.dp))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("CANCEL", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
            }
            Box(
                modifier = Modifier
                    .weight(1.75f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (activeCount > 0) HandsetColors.SignalOrange else HandsetColors.BgElevated)
                    .clickable {
                        haptics.heavyClick(reducedMotion)
                        if (activeCount > 0) onFinalizePrintReceipt() else onDismiss()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (activeCount > 0) "FINALIZE & PRINT RECEIPT ($activeCount)" else "DONE · KEEP ALL APPS",
                    style = HandsetType.Telemetry.copy(fontSize = 11.sp),
                    color = if (activeCount > 0) HandsetColors.BgChassis else HandsetColors.InkPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(HandsetColors.BgWell)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Text(label, style = HandsetType.Telemetry.copy(fontSize = 8.5.sp), color = HandsetColors.InkTelemetry, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, style = HandsetType.MonoData.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfiguratorRowCard(
    line: ReceiptLine,
    onToggleKeep: () -> Unit,
    onSelectOption: (String) -> Unit,
) {
    val kept = line.excludedByUser
    val iconUrl = legacyIconUrlFor(line.fromLabel.lowercase())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (kept) HandsetColors.BgWell else HandsetColors.BgSurface)
            .border(
                1.dp,
                if (kept) HandsetColors.BorderHairline else HandsetColors.BorderActive,
                RoundedCornerShape(14.dp),
            )
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (iconUrl != null) Color.White.copy(alpha = 0.94f) else HandsetColors.BgElevated),
                contentAlignment = Alignment.Center,
            ) {
                if (iconUrl != null) {
                    FastRemoteIcon(url = iconUrl, name = line.fromLabel, iconSize = 26.dp, cornerRadius = 6.dp)
                } else {
                    Text(line.fromLabel.take(1), style = HandsetType.CardTitle, color = HandsetColors.SignalOrange)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(line.fromLabel, style = HandsetType.CardTitle.copy(fontSize = 15.sp), color = HandsetColors.InkPrimary)
                val info = buildString {
                    append("${line.trackersAvoided} trackers")
                    if (line.type == ReceiptLineType.MONEY && line.payoffText.isNotBlank()) {
                        append(" · ${line.payoffText}")
                    }
                }
                Text(
                    info,
                    style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                    color = if (line.type == ReceiptLineType.MONEY) HandsetColors.SignalOrange else HandsetColors.TrustVerified,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .background(if (kept) HandsetColors.SignalOrange else HandsetColors.BgElevated)
                    .border(
                        1.5.dp,
                        if (kept) HandsetColors.SignalOrange else HandsetColors.BorderActive,
                        RoundedCornerShape(HandsetDimens.BadgeRadius),
                    )
                    .clickable(onClick = onToggleKeep)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                Text(
                    text = if (kept) "KEPT ON PHONE ✓" else "KEEP APP",
                    style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
                    color = if (kept) HandsetColors.BgChassis else HandsetColors.InkPrimary,
                )
            }
        }

        if (!kept && line.options.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                line.options.forEach { opt ->
                    val selected = opt.appId == line.appId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) HandsetColors.TrustVerifiedDim else HandsetColors.BgWell)
                            .border(
                                1.dp,
                                if (selected) HandsetColors.TrustVerified else HandsetColors.BorderHairline,
                                RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelectOption(opt.appId) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(HandsetColors.BgElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            FastRemoteIcon(
                                url = opt.app.iconUrl,
                                name = opt.label,
                                iconSize = 22.dp,
                                cornerRadius = 5.dp,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = opt.label,
                            style = HandsetType.BodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) HandsetColors.InkPrimary else HandsetColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = opt.badge,
                            style = HandsetType.Telemetry.copy(fontSize = 9.sp),
                            color = if (selected) HandsetColors.TrustVerified else HandsetColors.InkTelemetry,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (selected) HandsetColors.TrustVerified else Color.Transparent)
                                .border(
                                    1.5.dp,
                                    if (selected) HandsetColors.TrustVerified else HandsetColors.InkTelemetry,
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text("✓", style = HandsetType.Telemetry.copy(fontSize = 9.sp), color = HandsetColors.BgChassis)
                            }
                        }
                    }
                }
            }
        }
    }
}
