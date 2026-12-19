package app.handset.store.ui.scanner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.PriceEntry
import app.handset.store.data.repo.ReceiptEngine
import app.handset.store.data.repo.ReceiptLineType
import app.handset.store.data.repo.ReceiptResult
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HorizontalHairline
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetHaptics
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.ScrollTickEffect
import app.handset.store.ui.theme.noiseTexture
import app.handset.store.ui.theme.rememberNoiseShader
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThermalReceiptOverlay(
    receipt: ReceiptResult,
    prices: Map<String, PriceEntry> = emptyMap(),
    animateOnOpen: Boolean,
    haptics: HandsetHaptics,
    reducedMotionPref: Boolean,
    onToggleLine: (String) -> Unit,
    onSelectAlternative: (String, String) -> Unit,
    onToggleUnofficialInTotal: () -> Unit,
    onShareList: () -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val sounds = LocalHandsetSounds.current
    val paperNoise = rememberNoiseShader(alphaByte = 9)
    val skipAnim = !animateOnOpen || reducedMotionPref || haptics.isReducedMotion()

    var visibleCount by remember(animateOnOpen, skipAnim) {
        mutableIntStateOf(if (skipAnim) receipt.lines.size + 2 else 0)
    }
    var stamped by remember(animateOnOpen, skipAnim) { mutableStateOf(skipAnim) }

    LaunchedEffect(animateOnOpen, skipAnim) {
        if (!skipAnim) {
            for (i in 1..receipt.lines.size) {
                delay(185L)
                visibleCount = i
                haptics.pulse(10L, 120, reducedMotionPref)
            }
            delay(200L)
            visibleCount = receipt.lines.size + 1
            delay(180L)
            stamped = true
            haptics.pulse(28L, 230, reducedMotionPref)
        }
    }

    val stampScale by animateFloatAsState(
        targetValue = if (stamped) 1f else 1.24f,
        animationSpec = spring(stiffness = 520f, dampingRatio = 0.55f),
        label = "stampSpring",
    )
    val receiptScroll = rememberScrollState()
    ScrollTickEffect(receiptScroll)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HandsetColors.BgChassis.copy(alpha = 0.98f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(receiptScroll)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Off-paper control: Unofficial Total toggle
            if (receipt.hasUnofficial) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                            .background(HandsetColors.BgSurface)
                            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.BadgeRadius))
                            .clickable(onClick = onToggleUnofficialInTotal)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (receipt.includeUnofficialInTotal) "* UNOFFICIAL IN TOTAL: ON" else "* UNOFFICIAL IN TOTAL: OFF",
                            style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
                            color = HandsetColors.TrustUnofficial,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 18dp Matte Metallic Printer Slot Bezel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF2B303A), Color(0xFF101216), Color(0xFF050608)),
                        ),
                    )
                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF020304)),
                )
            }

            // Thermal Paper Ticket with subtle horizontal fold creases
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.93f)
                    .background(HandsetColors.PaperStock)
                    .drawBehind {
                        val foldColor = HandsetColors.PaperCrease.copy(alpha = 0.35f)
                        val lightColor = Color.White.copy(alpha = 0.35f)
                        listOf(size.height * 0.34f, size.height * 0.68f).forEach { foldY ->
                            drawLine(foldColor, Offset(6.dp.toPx(), foldY), Offset(size.width - 6.dp.toPx(), foldY), 1.5.dp.toPx())
                            drawLine(lightColor, Offset(6.dp.toPx(), foldY + 1.5.dp.toPx()), Offset(size.width - 6.dp.toPx(), foldY + 1.5.dp.toPx()), 1.dp.toPx())
                        }
                    }
                    .noiseTexture(paperNoise)
                    .padding(horizontal = 18.dp, vertical = 18.dp),
            ) {
                Text(
                    text = "handset.",
                    style = HandsetType.ScreenTitle.copy(fontSize = 22.sp),
                    color = HandsetColors.PaperInk,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "YOUR UPGRADE RECEIPT",
                    style = HandsetType.Telemetry.copy(letterSpacing = 1.4.sp),
                    color = HandsetColors.PaperInkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (receipt.lines.isNotEmpty()) {
                    Text(
                        text = "${receipt.lines.size} FINALIZED UPGRADES",
                        style = HandsetType.MonoData.copy(fontSize = 9.5.sp),
                        color = HandsetColors.PaperInkMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 3.dp),
                    )
                    if (receipt.totalSavedYearly > 0.0 || receipt.totalTrackersAvoided > 0) {
                        val headlineLabel = if (receipt.hasOneTimeSavings) "EST. YEAR-1 SAVINGS" else "EST. SAVINGS"
                        val suffix = if (receipt.hasOneTimeSavings) "" else "/YR"
                        val usdEquiv = if (!receipt.currency.equals("USD", true) && receipt.totalSavedYearly > 0.0) {
                            ReceiptEngine.computeUsdTotal(receipt, prices)
                        } else 0.0
                        val headlineValue = if (receipt.totalSavedYearly > 0.0) {
                            val primary = "${ReceiptEngine.formatMoney(receipt.totalSavedYearly, receipt.currency)}$suffix"
                            if (usdEquiv > 0.0) "$primary (${ReceiptEngine.formatMoney(usdEquiv, "USD")}$suffix)" else primary
                        } else {
                            "${receipt.totalTrackersAvoided}+ TRACKERS BLOCKED"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(HandsetColors.PaperCrease)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = headlineLabel,
                                style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
                                color = HandsetColors.PaperInk,
                            )
                            Text(
                                text = headlineValue,
                                style = HandsetType.ReceiptBody.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                color = HandsetColors.PaperStamp,
                            )
                        }
                    }
                }

                DashedPaperRule()

                if (receipt.lines.isEmpty()) {
                    Text(
                        text = "CLEAN BASELINE · NO PAID BLOAT",
                        style = HandsetType.ReceiptBody.copy(fontWeight = FontWeight.Bold),
                        color = HandsetColors.PaperInk,
                    )
                    Spacer(Modifier.height(8.dp))
                } else {
                    receipt.lines.forEachIndexed { idx, line ->
                        AnimatedVisibility(
                            visible = idx < visibleCount,
                            enter = fadeIn() + slideInVertically { -14 },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 11.dp),
                            ) {
                                Text(
                                    text = "${line.fromLabel} ──▶ ${line.displayToLabel}",
                                    style = HandsetType.ReceiptBody.copy(fontWeight = FontWeight.Bold),
                                    color = HandsetColors.PaperInk,
                                )
                                Text(
                                    text = line.payoffText,
                                    style = HandsetType.ReceiptBody.copy(fontWeight = FontWeight.Bold),
                                    color = if (line.type == ReceiptLineType.MONEY) Color(0xFFC23300) else HandsetColors.PaperInk,
                                )
                                val subParts = buildList {
                                    line.basisText?.let { add(it) }
                                    if (line.trackersAvoided > 0) add("avoids ${line.trackersAvoided}+ trackers")
                                }
                                if (subParts.isNotEmpty()) {
                                    Text(
                                        text = "(${subParts.joinToString(" · ")})",
                                        style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                        color = HandsetColors.PaperInkMuted,
                                    )
                                }
                            }
                        }
                    }
                }

                SolidPaperRule()

                if (receipt.totalTrackersAvoided > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "TRACKERS AVOIDED",
                            style = HandsetType.ReceiptBody.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = HandsetColors.PaperInk,
                        )
                        Text(
                            text = "${receipt.totalTrackersAvoided}+ AD & TELEMETRY SDKs",
                            style = HandsetType.ReceiptBody.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                            color = Color(0xFF15803D),
                        )
                    }
                }

                val footerSuffix = if (receipt.hasOneTimeSavings) "" else "/YR"
                val footerUsd = if (!receipt.currency.equals("USD", true) && receipt.totalSavedYearly > 0.0) {
                    ReceiptEngine.computeUsdTotal(receipt, prices)
                } else 0.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = if (receipt.hasOneTimeSavings) "EST. YEAR-1 SAVINGS" else "EST. SAVINGS",
                        style = HandsetType.ReceiptBody.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = HandsetColors.PaperInk,
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${ReceiptEngine.formatMoney(receipt.totalSavedYearly, receipt.currency)}$footerSuffix",
                            style = HandsetType.ReceiptBody.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                            color = HandsetColors.PaperStamp,
                        )
                        if (footerUsd > 0.0) {
                            Text(
                                text = "${ReceiptEngine.formatMoney(footerUsd, "USD")}$footerSuffix USD",
                                style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                color = HandsetColors.PaperInkMuted,
                            )
                        }
                    }
                }

                if (receipt.hasUnofficial) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (receipt.includeUnofficialInTotal) "* Unofficial app (not distributed by original developer)" else "* Unofficial app (excluded from total)",
                        style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                        color = HandsetColors.PaperInkMuted,
                    )
                }

                DashedPaperRule()

                Text("DIAGNOSIS:", style = HandsetType.Telemetry, color = HandsetColors.PaperInkMuted)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = receipt.diagnosis,
                    style = HandsetType.ReceiptBody.copy(fontSize = 12.5.sp),
                    color = HandsetColors.PaperInk,
                )

                Spacer(Modifier.height(16.dp))

                // Deterministic Barcode + Tilted -6deg Crimson Stamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    val bars = remember(receipt.activeLines) {
                        ReceiptCanvasExporter.deterministicBarcodeBars(receipt)
                    }
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .padding(end = 14.dp),
                    ) {
                        var x = 0f
                        bars.forEachIndexed { idx, w ->
                            val bw = w * 1.6.dp.toPx()
                            if (idx % 2 == 0 && x + bw < size.width) {
                                drawRect(HandsetColors.PaperInk, Offset(x, 0f), androidx.compose.ui.geometry.Size(bw, size.height))
                            }
                            x += bw + 2.dp.toPx()
                        }
                    }

                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                rotationZ = -6f
                                scaleX = stampScale
                                scaleY = stampScale
                                alpha = if (stamped) 0.94f else 0f
                            }
                            .border(2.5.dp, HandsetColors.PaperStamp)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "handset.",
                            style = HandsetType.CardTitle.copy(fontSize = 15.sp),
                            color = HandsetColors.PaperStamp,
                        )
                    }
                }
            }

            // 6dp Serrated Zig-Zag Paper Tear Edge
            Canvas(
                modifier = Modifier
                    .fillMaxWidth(0.93f)
                    .height(8.dp),
            ) {
                val toothW = 12.dp.toPx()
                val path = Path().apply {
                    moveTo(0f, 0f)
                    var x = 0f
                    while (x < size.width) {
                        lineTo((x + toothW / 2f).coerceAtMost(size.width), size.height)
                        lineTo((x + toothW).coerceAtMost(size.width), 0f)
                        x += toothW
                    }
                    close()
                }
                drawPath(path, HandsetColors.PaperStock)
            }
        }

        // Bottom action bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(HandsetColors.BgChassis),
        ) {
            HorizontalHairline(HandsetColors.BorderHairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HardwareKeyButton(
                    label = "↓ SAVE PNG",
                    tone = HardwareKeyTone.PRIMARY_ORANGE,
                    modifier = Modifier.weight(1.2f),
                    minHeight = 46.dp,
                    onClick = {
                        val out = ReceiptCanvasExporter.exportAndSave(context, receipt)
                        onToast(if (out.savedToGallery) "Saved to Pictures/Handset" else "Saved receipt image")
                    },
                )

                HardwareKeyButton(
                    label = "SHARE",
                    tone = HardwareKeyTone.DARK_ACTIVE,
                    modifier = Modifier.weight(1.2f),
                    minHeight = 46.dp,
                    onClick = {
                        val out = ReceiptCanvasExporter.exportAndSave(context, receipt)
                        ReceiptCanvasExporter.launchShareSheet(context, out.shareUri)
                    },
                )

                HardwareKeyButton(
                    label = "✕",
                    tone = HardwareKeyTone.MUTED,
                    modifier = Modifier.width(46.dp),
                    minHeight = 46.dp,
                    horizontalPad = 0.dp,
                    onClick = onClose,
                )
            }
        }
    }
}

@Composable
private fun DashedPaperRule() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .height(2.dp)
            .drawBehind {
                drawLine(
                    color = Color(0xFFB5AEA0),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                )
            },
    )
}

@Composable
private fun SolidPaperRule() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .height(2.dp)
            .background(HandsetColors.PaperInk),
    )
}
