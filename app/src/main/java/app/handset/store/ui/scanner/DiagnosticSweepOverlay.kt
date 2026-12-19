package app.handset.store.ui.scanner

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.engine.DeviceScanReport
import app.handset.store.ui.components.LedProgressMeter
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetHaptics
import app.handset.store.ui.theme.HandsetType
import kotlinx.coroutines.delay

@Composable
fun DiagnosticSweepOverlay(
    report: DeviceScanReport,
    haptics: HandsetHaptics,
    reducedMotionPref: Boolean,
    onSweepComplete: () -> Unit,
) {
    val skipAnim = reducedMotionPref || haptics.isReducedMotion()
    var stepIndex by remember { mutableIntStateOf(if (skipAnim) 14 else 0) }

    val inf = rememberInfiniteTransition(label = "blinkLed")
    val ledAlpha by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(260, easing = LinearEasing), RepeatMode.Reverse),
        label = "ledAlpha",
    )

    LaunchedEffect(report, skipAnim) {
        if (skipAnim) {
            onSweepComplete()
            return@LaunchedEffect
        }
        for (i in 1..14) {
            delay(100L)
            stepIndex = i
            if (i % 3 == 0) {
                haptics.tick(reducedMotionPref)
            }
        }
        delay(80L)
        onSweepComplete()
    }

    val progress = (stepIndex / 14f).coerceIn(0f, 1f)
    val subDisplay = ((report.subscriptionCount * progress).toInt()).coerceAtMost(report.subscriptionCount)
    val trackerDisplay = ((report.trackerAndBrowserCount * progress).toInt()).coerceAtMost(report.trackerAndBrowserCount)
    val cleanDisplay = ((report.alreadyUpgradedCount * progress).toInt()).coerceAtMost(report.alreadyUpgradedCount)

    // Window of 5 real scanned package names scrolling fast
    val pkgs = report.scannedPackages
    val streamLines = remember(stepIndex, pkgs) {
        if (pkgs.isEmpty()) listOf("inspecting installed packages…")
        else {
            val start = (stepIndex * 4) % pkgs.size
            (0 until 5).map { offset -> pkgs[(start + offset) % pkgs.size] }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HandsetColors.BgChassis)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            // Top Offline Trust Optics Badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(HandsetColors.SignalOrange.copy(alpha = if (skipAnim) 1f else ledAlpha)),
                )
                Text(
                    text = "SCANNING ON DEVICE · OFFLINE ONLY",
                    style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                    color = HandsetColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(22.dp))
            Text("DEVICE SCAN", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Checking ${report.scannedPackages.size} installed apps",
                style = HandsetType.ScreenTitle,
                color = HandsetColors.InkPrimary,
            )

            Spacer(Modifier.height(14.dp))
            LedProgressMeter(fraction = progress)
            Spacer(Modifier.height(18.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TelemetryCounterRow("DEVICE", report.deviceDisplay, HandsetColors.InkPrimary)
                TelemetryCounterRow("SUBSCRIPTION APPS", "$subDisplay FOUND", if (subDisplay > 0) HandsetColors.SignalOrange else HandsetColors.TrustVerified)
                TelemetryCounterRow("TRACKERS & BROWSER", "$trackerDisplay FOUND", if (trackerDisplay > 0) HandsetColors.CatDeGoogle else HandsetColors.TrustVerified)
                TelemetryCounterRow("ALREADY UPGRADED", "$cleanDisplay CLEAN", HandsetColors.TrustVerified)
            }

            Spacer(Modifier.height(18.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(HandsetDimens.WellRadius))
                    .background(HandsetColors.BgWell)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.WellRadius))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("CHECKED PACKAGES", style = HandsetType.Telemetry.copy(fontSize = 9.5.sp), color = HandsetColors.InkTelemetry)
                streamLines.forEach { pkg ->
                    Text(
                        text = "> check $pkg",
                        style = HandsetType.MonoData.copy(fontSize = 11.sp),
                        color = HandsetColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Text(
            text = "LOCAL SCAN · PREPARING SUMMARY...",
            style = HandsetType.Telemetry.copy(fontSize = 10.sp),
            color = HandsetColors.InkTelemetry,
        )
    }
}

@Composable
private fun TelemetryCounterRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HandsetDimens.WellRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.WellRadius))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
        Text(value, style = HandsetType.MonoData.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), color = valueColor)
    }
}
