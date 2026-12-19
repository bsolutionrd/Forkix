package app.handset.store.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetHaptics
import app.handset.store.ui.theme.HandsetType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun MechanicalSlider(
    label: String,
    haptics: HandsetHaptics,
    reducedMotion: Boolean,
    onTrigger: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var dragPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var triggered by remember { mutableStateOf(false) }
    var lastMilestone by remember { mutableIntStateOf(0) }

    val animatedOffset by animateFloatAsState(
        targetValue = dragPx,
        animationSpec = if (isDragging) tween(0) else tween(280),
        label = "sliderThumb",
    )

    val inf = rememberInfiniteTransition(label = "chevrons")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "chevronPhase",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(HandsetColors.BgWell)
            .border(1.dp, HandsetColors.BorderHairline, CircleShape)
            .clickable(role = Role.Button, onClickLabel = label) {
                if (!triggered) {
                    triggered = true
                    scope.launch {
                        dragPx = 9999f
                        haptics.heavyClick(reducedMotion)
                        delay(280)
                        onTrigger()
                        delay(120)
                        triggered = false
                        dragPx = 0f
                    }
                }
            },
    ) {
        val thumbWidthPx = with(density) { 56.dp.toPx() }
        val padPx = with(density) { 4.dp.toPx() }
        val maxTravel = (constraints.maxWidth.toFloat() - thumbWidthPx - padPx * 2).coerceAtLeast(1f)
        val clampedPx = animatedOffset.coerceIn(0f, maxTravel)

        // Recessed top inner shadow + diagonal fill hatching behind thumb
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xB8000000), Color.Transparent),
                    startY = 0f,
                    endY = 8.dp.toPx(),
                ),
            )
            val fillWidth = clampedPx + thumbWidthPx * 0.6f
            if (fillWidth > 12f) {
                val step = 10.dp.toPx()
                var x = -size.height
                while (x < fillWidth) {
                    drawLine(
                        color = HandsetColors.SignalOrange.copy(alpha = 0.20f),
                        start = Offset(x, size.height),
                        end = Offset((x + size.height).coerceAtMost(fillWidth), 0f),
                        strokeWidth = 3.dp.toPx(),
                    )
                    x += step
                }
            }
        }

        // Centered mono label + pulsing chevrons
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 52.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = HandsetType.Telemetry.copy(fontSize = 11.5.sp, letterSpacing = 1.1.sp),
                color = HandsetColors.InkPrimary,
            )
            Row(modifier = Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(3) { idx ->
                    val alpha = if (reducedMotion) 0.9f else {
                        val dist = kotlin.math.abs(phase - idx)
                        (1f - (dist * 0.55f)).coerceIn(0.25f, 1f)
                    }
                    Text(
                        text = "›",
                        style = HandsetType.CardTitle.copy(fontSize = 15.sp),
                        color = HandsetColors.SignalOrange.copy(alpha = alpha),
                    )
                }
            }
        }

        // Knurled SignalOrange 56x44dp thumb handle
        Box(
            modifier = Modifier
                .offset { IntOffset((padPx + clampedPx).roundToInt(), padPx.roundToInt()) }
                .width(56.dp)
                .height(44.dp)
                .clip(CircleShape)
                .background(HandsetColors.SignalOrange)
                .pointerInput(maxTravel) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            if (!triggered) {
                                isDragging = true
                                lastMilestone = 0
                            }
                        },
                        onHorizontalDrag = { _, delta ->
                            if (triggered) return@detectHorizontalDragGestures
                            dragPx = (dragPx + delta).coerceIn(0f, maxTravel)
                            val pct = dragPx / maxTravel
                            val m = when {
                                pct >= 0.75f -> 3
                                pct >= 0.50f -> 2
                                pct >= 0.25f -> 1
                                else -> 0
                            }
                            if (m > lastMilestone) {
                                lastMilestone = m
                                haptics.tick(reducedMotion)
                            }
                            if (pct >= 0.82f) {
                                triggered = true
                                isDragging = false
                                dragPx = maxTravel
                                haptics.heavyClick(reducedMotion)
                                scope.launch {
                                    delay(160)
                                    onTrigger()
                                    delay(120)
                                    triggered = false
                                    dragPx = 0f
                                }
                            }
                        },
                        onDragEnd = {
                            if (!triggered) {
                                isDragging = false
                                dragPx = 0f
                            }
                        },
                        onDragCancel = {
                            if (!triggered) {
                                isDragging = false
                                dragPx = 0f
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(16.dp)
                            .background(Color(0x900B0C0E), CircleShape),
                    )
                }
            }
        }
    }
}
