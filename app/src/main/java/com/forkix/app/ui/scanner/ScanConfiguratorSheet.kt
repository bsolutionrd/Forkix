package com.forkix.app.ui.scanner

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
import com.forkix.app.data.repo.ReceiptEngine
import com.forkix.app.data.repo.ReceiptLine
import com.forkix.app.data.repo.ReceiptLineType
import com.forkix.app.data.repo.ReceiptResult
import com.forkix.app.ui.components.FastRemoteIcon
import com.forkix.app.ui.screens.legacyIconUrlFor
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixDimens
import com.forkix.app.ui.theme.ForkixHaptics
import com.forkix.app.ui.theme.ForkixIcon
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalForkixSounds
import com.forkix.app.ui.theme.NavIconKind
import com.forkix.app.ui.theme.ScrollTickEffect

/**
 * Step 1 right after Slide-to-Scan completes:
 * Users inspect what browser, trackers, and paid apps were detected on their phone,
 * choose Morphe or Código abierto per app (or tap KEEP APP to exclude it from the receipt),
 * and finalize before the animated receipt prints.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanConfiguratorOverlay(
    draft: ReceiptResult,
    haptics: ForkixHaptics,
    reducedMotion: Boolean,
    onToggleKeep: (String) -> Unit,
    onSelectOption: (String, String) -> Unit,
    onToggleCurrency: () -> Unit,
    onFinalizePrintReceipt: () -> Unit,
    onDismiss: () -> Unit,
) {
    val activeCount = draft.activeLines.size
    val listState = rememberLazyListState()
    val sounds = LocalForkixSounds.current
    ScrollTickEffect(listState)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ForkixColors.BgChassis)
            .statusBarsPadding(),
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .border(1.dp, ForkixColors.BorderHairline)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(ForkixDimens.BadgeRadius))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ForkixIcon(NavIconKind.BACK, ForkixColors.InkPrimary, size = 15.dp)
                Text("REVISIÓN DEL ESCANEO", style = ForkixType.Telemetry, color = ForkixColors.InkPrimary)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ForkixDimens.BadgeRadius))
                    .background(ForkixColors.BgSurface)
                    .border(1.dp, ForkixColors.BorderActive, RoundedCornerShape(ForkixDimens.BadgeRadius))
                    .clickable(onClick = onToggleCurrency)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                val curInfo = remember(draft.currency) { com.forkix.app.data.model.CurrencyCatalog.find(draft.currency) }
                Text(
                    "${curInfo.symbol.trim()} ${curInfo.code} ⇄",
                    style = ForkixType.Telemetry.copy(fontSize = 10.sp),
                    color = ForkixColors.InkPrimary,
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
                        .clip(RoundedCornerShape(ForkixDimens.CardRadius))
                        .background(ForkixColors.BgSurface)
                        .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(ForkixDimens.CardRadius))
                        .padding(14.dp),
                ) {
                    Text("ELIGE QUÉ REEMPLAZAR", style = ForkixType.ScreenTitle.copy(fontSize = 20.sp), color = ForkixColors.InkPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Elige una versión parcheada o de código abierto, o pulsa Conservar para dejar la app.",
                        style = ForkixType.BodySmall,
                        color = ForkixColors.InkSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(
                            label = "A REEMPLAZAR",
                            value = "$activeCount / ${draft.lines.size} apps",
                            accent = ForkixColors.InkPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "RASTREADORES EVITADOS",
                            value = "${draft.totalTrackersAvoided}+ SDKs",
                            accent = ForkixColors.TrustVerified,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = "AHORRO ESTIMADO",
                            value = "${ReceiptEngine.formatMoney(draft.totalSavedYearly, draft.currency)}/año",
                            accent = ForkixColors.SignalOrange,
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
                            .clip(RoundedCornerShape(ForkixDimens.CardRadius))
                            .background(ForkixColors.BgSurface)
                            .border(1.dp, ForkixColors.TrustVerified.copy(alpha = 0.4f), RoundedCornerShape(ForkixDimens.CardRadius))
                            .padding(16.dp),
                    ) {
                        Text("No se encontraron apps de pago ni preinstaladas", style = ForkixType.CardTitle, color = ForkixColors.TrustVerified)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Ya actualizaste o evitaste las apps de pago y con muchos rastreadores.",
                            style = ForkixType.BodySmall,
                            color = ForkixColors.InkSecondary,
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
                .background(ForkixColors.DockBg)
                .border(1.dp, ForkixColors.BorderHairline)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(0.75f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ForkixColors.BgSurface)
                    .border(1.dp, ForkixColors.BorderActive, RoundedCornerShape(8.dp))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("CANCELAR", style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
            }
            Box(
                modifier = Modifier
                    .weight(1.75f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (activeCount > 0) ForkixColors.SignalOrange else ForkixColors.BgElevated)
                    .clickable {
                        haptics.heavyClick(reducedMotion)
                        if (activeCount > 0) onFinalizePrintReceipt() else onDismiss()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (activeCount > 0) "FINALIZAR E IMPRIMIR RECIBO ($activeCount)" else "LISTO · CONSERVAR TODAS LAS APPS",
                    style = ForkixType.Telemetry.copy(fontSize = 11.sp),
                    color = if (activeCount > 0) ForkixColors.BgChassis else ForkixColors.InkPrimary,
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
            .background(ForkixColors.BgWell)
            .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Text(label, style = ForkixType.Telemetry.copy(fontSize = 8.5.sp), color = ForkixColors.InkTelemetry, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, style = ForkixType.MonoData.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            .background(if (kept) ForkixColors.BgWell else ForkixColors.BgSurface)
            .border(
                1.dp,
                if (kept) ForkixColors.BorderHairline else ForkixColors.BorderActive,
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
                    .background(if (iconUrl != null) Color.White.copy(alpha = 0.94f) else ForkixColors.BgElevated),
                contentAlignment = Alignment.Center,
            ) {
                if (iconUrl != null) {
                    FastRemoteIcon(url = iconUrl, name = line.fromLabel, iconSize = 26.dp, cornerRadius = 6.dp)
                } else {
                    Text(line.fromLabel.take(1), style = ForkixType.CardTitle, color = ForkixColors.SignalOrange)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(line.fromLabel, style = ForkixType.CardTitle.copy(fontSize = 15.sp), color = ForkixColors.InkPrimary)
                val info = buildString {
                    append("${line.trackersAvoided} trackers")
                    if (line.type == ReceiptLineType.MONEY && line.payoffText.isNotBlank()) {
                        append(" · ${line.payoffText}")
                    }
                }
                Text(
                    info,
                    style = ForkixType.MonoData.copy(fontSize = 10.5.sp),
                    color = if (line.type == ReceiptLineType.MONEY) ForkixColors.SignalOrange else ForkixColors.TrustVerified,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ForkixDimens.BadgeRadius))
                    .background(if (kept) ForkixColors.SignalOrange else ForkixColors.BgElevated)
                    .border(
                        1.5.dp,
                        if (kept) ForkixColors.SignalOrange else ForkixColors.BorderActive,
                        RoundedCornerShape(ForkixDimens.BadgeRadius),
                    )
                    .clickable(onClick = onToggleKeep)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                Text(
                    text = if (kept) "CONSERVADA EN EL TELÉFONO ✓" else "CONSERVAR APP",
                    style = ForkixType.Telemetry.copy(fontSize = 9.5.sp),
                    color = if (kept) ForkixColors.BgChassis else ForkixColors.InkPrimary,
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
                            .background(if (selected) ForkixColors.TrustVerifiedDim else ForkixColors.BgWell)
                            .border(
                                1.dp,
                                if (selected) ForkixColors.TrustVerified else ForkixColors.BorderHairline,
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
                                .background(ForkixColors.BgElevated),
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
                            style = ForkixType.BodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) ForkixColors.InkPrimary else ForkixColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = opt.badge,
                            style = ForkixType.Telemetry.copy(fontSize = 9.sp),
                            color = if (selected) ForkixColors.TrustVerified else ForkixColors.InkTelemetry,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (selected) ForkixColors.TrustVerified else Color.Transparent)
                                .border(
                                    1.5.dp,
                                    if (selected) ForkixColors.TrustVerified else ForkixColors.InkTelemetry,
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text("✓", style = ForkixType.Telemetry.copy(fontSize = 9.sp), color = ForkixColors.BgChassis)
                            }
                        }
                    }
                }
            }
        }
    }
}
