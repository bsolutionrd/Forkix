package com.forkix.app.ui.scanner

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
import com.forkix.app.engine.DeviceScanReport
import com.forkix.app.ui.components.LedProgressMeter
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixDimens
import com.forkix.app.ui.theme.ForkixHaptics
import com.forkix.app.ui.theme.ForkixType
import kotlinx.coroutines.delay

@Composable
fun DiagnosticSweepOverlay(
    report: DeviceScanReport,
    haptics: ForkixHaptics,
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
        if (pkgs.isEmpty()) listOf("revisando paquetes instalados…")
        else {
            val start = (stepIndex * 4) % pkgs.size
            (0 until 5).map { offset -> pkgs[(start + offset) % pkgs.size] }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ForkixColors.BgChassis)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            // Top Offline Trust Optics Badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ForkixDimens.BadgeRadius))
                    .background(ForkixColors.BgSurface)
                    .border(1.dp, ForkixColors.BorderActive, RoundedCornerShape(ForkixDimens.BadgeRadius))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ForkixColors.SignalOrange.copy(alpha = if (skipAnim) 1f else ledAlpha)),
                )
                Text(
                    text = "ESCANEO EN EL DISPOSITIVO · SOLO SIN CONEXIÓN",
                    style = ForkixType.Telemetry.copy(fontSize = 10.sp),
                    color = ForkixColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(22.dp))
            Text("ESCANEO DEL DISPOSITIVO", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Revisando ${report.scannedPackages.size} apps instaladas",
                style = ForkixType.ScreenTitle,
                color = ForkixColors.InkPrimary,
            )

            Spacer(Modifier.height(14.dp))
            LedProgressMeter(fraction = progress)
            Spacer(Modifier.height(18.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TelemetryCounterRow("DISPOSITIVO", report.deviceDisplay, ForkixColors.InkPrimary)
                TelemetryCounterRow("APPS DE SUSCRIPCIÓN", "$subDisplay ENCONTRADAS", if (subDisplay > 0) ForkixColors.SignalOrange else ForkixColors.TrustVerified)
                TelemetryCounterRow("RASTREADORES Y NAVEGADOR", "$trackerDisplay ENCONTRADOS", if (trackerDisplay > 0) ForkixColors.CatDeGoogle else ForkixColors.TrustVerified)
                TelemetryCounterRow("YA MEJORADAS", "$cleanDisplay LIMPIAS", ForkixColors.TrustVerified)
            }

            Spacer(Modifier.height(18.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ForkixDimens.WellRadius))
                    .background(ForkixColors.BgWell)
                    .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(ForkixDimens.WellRadius))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("PAQUETES REVISADOS", style = ForkixType.Telemetry.copy(fontSize = 9.5.sp), color = ForkixColors.InkTelemetry)
                streamLines.forEach { pkg ->
                    Text(
                        text = "> revisar $pkg",
                        style = ForkixType.MonoData.copy(fontSize = 11.sp),
                        color = ForkixColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Text(
            text = "ESCANEO LOCAL · PREPARANDO RESUMEN...",
            style = ForkixType.Telemetry.copy(fontSize = 10.sp),
            color = ForkixColors.InkTelemetry,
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
            .clip(RoundedCornerShape(ForkixDimens.WellRadius))
            .background(ForkixColors.BgSurface)
            .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(ForkixDimens.WellRadius))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = ForkixType.Telemetry, color = ForkixColors.InkSecondary)
        Text(value, style = ForkixType.MonoData.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), color = valueColor)
    }
}
