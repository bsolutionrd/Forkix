package app.handset.store.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.handset.store.data.model.AppThemeStyle
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetSoundEvent
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalAppThemeStyle
import app.handset.store.ui.theme.LocalHandsetSounds
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh

val LocalScreenBackdrop = compositionLocalOf<LayerBackdrop?> { null }
val LocalHazeState = compositionLocalOf<HazeState?> { null }

/**
 * Progressive status-bar blur using Haze vertical gradient mask.
 */
@Composable
fun IosProgressiveStatusBarBlur(
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    extraHeightBelowStatusBar: Dp = 44.dp,
    blurRadius: Dp = 20.dp,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bandHeight = statusTop + extraHeightBelowStatusBar
    val themeStyle = LocalAppThemeStyle.current
    if (hazeState == null || !themeStyle.usesGlassBlur) {
        val barColor = if (themeStyle == AppThemeStyle.MATERIAL) Color(0xFF111318) else Color.Black
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(bandHeight)
                .background(
                    Brush.verticalGradient(
                        0.0f to barColor.copy(alpha = 0.90f),
                        0.55f to barColor.copy(alpha = 0.56f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )
        return
    }
    val subtleTint = Color.Black.copy(alpha = 0.25f)
    val style = remember(subtleTint, blurRadius) {
        HazeBlurStyle {
            blurRadius(blurRadius)
            noiseFactor(0f)
            colorEffects(listOf(HazeColorEffect.tint(subtleTint)))
            progressive(
                HazeProgressive.verticalGradient(
                    easing = LinearEasing,
                    startY = 0f,
                    startIntensity = 1f,
                    endY = Float.POSITIVE_INFINITY,
                    endIntensity = 0f,
                ),
            )
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(bandHeight)
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = style,
                performanceMode = HazePerformanceMode.Balanced,
            ),
    )
}

/**
 * Interactive Liquid Glass circular button with Kyant0 Backdrop refraction,
 * spring scale expansion, rubber-band drag displacement, and sound/haptic feedback.
 */
@Composable
fun IosLiquidGlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    size: Dp = 40.dp,
    badgeCount: Int = 0,
    contentDescription: String = "",
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val sounds = LocalHandsetSounds.current
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)
    val calm = LocalReducedMotion.current
    val themeStyle = LocalAppThemeStyle.current

    val pressScaleAnim = remember { Animatable(1f) }
    val glowAnim = remember { Animatable(0f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }

    val maxDisplacementPx = with(density) { 8.dp.toPx() }
    val dragScalePx = with(density) { 26.dp.toPx() }
    val hitSlopPx = with(density) { 14.dp.toPx() }
    val maxClickDragPx = with(density) { 44.dp.toPx() }
    val sizePx = with(density) { size.toPx() }

    val surfaceTint = Color(0xFF1C1C1E).copy(alpha = 0.42f)
    val rimBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.44f),
                Color.White.copy(alpha = 0.12f),
            ),
        )
    }

    Box(modifier = modifier.size(size)) {
        val glassModifier = if (backdrop != null && !calm && themeStyle.usesGlassBlur) {
            Modifier
                .fillMaxSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        vibrancy()
                        blur(14.dp.toPx())
                        val safeH = 11.dp.toPx().coerceAtMost(this.size.minDimension * 0.34f)
                        val safeA = 20.dp.toPx()
                        if (safeH >= 0.75f && safeA >= 0.75f) {
                            lens(
                                refractionHeight = safeH,
                                refractionAmount = safeA,
                                depthEffect = true,
                                chromaticAberration = true,
                            )
                        }
                    },
                    highlight = {
                        Highlight(
                            width = 0.75.dp,
                            alpha = 0.65f,
                            style = HighlightStyle.Default,
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 10.dp,
                            offset = DpOffset(0.dp, 3.dp),
                            color = Color.Black.copy(alpha = 0.32f),
                        )
                    },
                    onDrawSurface = {
                        drawRect(surfaceTint)
                    },
                )
        } else {
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Color(0xD8222225))
                .border(0.75.dp, rimBrush, CircleShape)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = pressScaleAnim.value
                    scaleY = pressScaleAnim.value
                    translationX = offsetXAnim.value
                    translationY = offsetYAnim.value
                }
                .pointerInput(sizePx, maxDisplacementPx, calm) {
                    var activeAnimJob: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        activeAnimJob?.cancel()
                        activeAnimJob = scope.launch {
                            launch {
                                pressScaleAnim.animateTo(
                                    targetValue = if (calm) 0.94f else 1.14f,
                                    animationSpec = spring(dampingRatio = 0.60f, stiffness = 540f),
                                )
                            }
                            launch {
                                glowAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 620f),
                                )
                            }
                        }

                        var lastPos = down.position
                        var releasedCleanly = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) {
                                    if (change != null) {
                                        lastPos = change.position
                                        change.consume()
                                        releasedCleanly = true
                                    }
                                    break
                                }
                                change.consume()
                                lastPos = change.position
                                if (!calm) {
                                    val rawDx = lastPos.x - down.position.x
                                    val rawDy = lastPos.y - down.position.y
                                    val rawDist = hypot(rawDx, rawDy)
                                    if (rawDist > 0.5f) {
                                        val displaced = maxDisplacementPx * tanh(rawDist / dragScalePx)
                                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            offsetXAnim.snapTo((rawDx / rawDist) * displaced)
                                            offsetYAnim.snapTo((rawDy / rawDist) * displaced)
                                        }
                                    }
                                }
                            }
                        } finally {
                            activeAnimJob?.cancel()
                            activeAnimJob = scope.launch {
                                val rel = spring<Float>(dampingRatio = 0.56f, stiffness = 380f)
                                launch { pressScaleAnim.animateTo(1f, rel) }
                                launch { offsetXAnim.animateTo(0f, rel) }
                                launch { offsetYAnim.animateTo(0f, rel) }
                                launch { glowAnim.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = 420f)) }
                            }
                            if (releasedCleanly) {
                                val inside = lastPos.x >= -hitSlopPx &&
                                    lastPos.x <= sizePx + hitSlopPx &&
                                    lastPos.y >= -hitSlopPx &&
                                    lastPos.y <= sizePx + hitSlopPx
                                val moved = hypot(lastPos.x - down.position.x, lastPos.y - down.position.y)
                                if (inside && moved <= maxClickDragPx) {
                                    sounds?.tap()
                                    currentOnClick()
                                }
                            }
                        }
                    }
                }
                .then(
                    if (contentDescription.isNotBlank()) {
                        Modifier.semantics {
                            role = Role.Button
                            this.contentDescription = contentDescription
                        }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = glassModifier)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        drawContent()
                        val g = glowAnim.value
                        if (g > 0.01f) {
                            drawCircle(color = Color.White.copy(alpha = 0.14f * g))
                        }
                    },
                contentAlignment = Alignment.Center,
                content = content,
            )
        }

        if (badgeCount > 0) {
            val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-3).dp)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .clip(CircleShape)
                    .background(HandsetColors.DangerLocked)
                    .border(1.5.dp, HandsetColors.BgChassis, CircleShape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeText,
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

/* ========================================================================== *
 * True 6-Tab Optical Liquid Glass Floating Navigation Bar
 * ========================================================================== */

@Immutable
data class GlassNavTabSpec<T>(
    val value: T,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
)

private val NAV_CONTAINER_HEIGHT = 86.dp
private val NAV_BAR_HEIGHT = 58.dp
private val NAV_HORIZONTAL_INSET = 12.dp
private val NAV_INNER_HORIZONTAL_PADDING = 4.dp
private val NAV_IDLE_CAPSULE_HEIGHT = NAV_BAR_HEIGHT - 8.dp
private val NAV_DROPLET_HEIGHT = 68.dp

private fun navLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun softLimitNav(value: Float, limit: Float, scale: Float): Float {
    if (limit <= 0f || scale <= 0f) return 0f
    val n = value / scale
    return limit * (n / (1f + abs(n)))
}

private fun nearestNavIndex(x: Float, centers: FloatArray): Int {
    var best = 0
    var bestD = Float.MAX_VALUE
    for (i in centers.indices) {
        val d = abs(x - centers[i])
        if (d < bestD) {
            bestD = d
            best = i
        }
    }
    return best
}

private fun continuousNavIndex(centerX: Float, centers: FloatArray, allMeasured: Boolean, fallback: Int): Float {
    val count = centers.size
    if (!allMeasured || count == 0) return fallback.toFloat()
    val first = centers[0]
    val last = centers[count - 1]
    val asc = last >= first
    if (asc) {
        if (centerX <= first) return 0f
        if (centerX >= last) return (count - 1).toFloat()
    } else {
        if (centerX >= first) return 0f
        if (centerX <= last) return (count - 1).toFloat()
    }
    for (i in 0 until count - 1) {
        val c0 = centers[i]
        val c1 = centers[i + 1]
        if (c0 == c1) continue
        val segMin = minOf(c0, c1)
        val segMax = maxOf(c0, c1)
        if (centerX in segMin..segMax) {
            return (i + (centerX - c0) / (c1 - c0)).coerceIn(0f, (count - 1).toFloat())
        }
    }
    return fallback.toFloat()
}

private class SixTabGlassPhysics(
    tabCount: Int,
    private val scope: CoroutineScope,
) {
    val centerXState = mutableFloatStateOf(0f)
    val expandState = mutableFloatStateOf(0f)
    val velNormState = mutableFloatStateOf(0f)
    val jellyXState = mutableFloatStateOf(0f)
    val jellyYState = mutableFloatStateOf(0f)
    val tabCenters = FloatArray(tabCount)
    val tabWidths = FloatArray(tabCount)

    var allMeasured = false
    var hasSnappedInitial = false
    var barWidthPx = 0f
    var activeIndex = 0
    var isPointerDown = false
    var isGlidingToInitialTouch = false
    var hasMovedDuringGesture = false
    var isFlightActive = false
    var targetCenterX = 0f
    var targetJellyX = 0f
    var targetJellyY = 0f

    private var velX = 0f
    private var expandVel = 0f
    private var jellyVelX = 0f
    private var jellyVelY = 0f
    private var filteredVelNorm = 0f
    private var tickerJob: Job? = null

    fun snapInitialIfReady() {
        if (!allMeasured || hasSnappedInitial) return
        val c = tabCenters[activeIndex]
        centerXState.floatValue = c
        targetCenterX = c
        expandState.floatValue = 0f
        velX = 0f
        expandVel = 0f
        jellyXState.floatValue = 0f
        jellyYState.floatValue = 0f
        velNormState.floatValue = 0f
        hasSnappedInitial = true
    }

    fun onExternalActiveChanged(newIndex: Int) {
        activeIndex = newIndex
        if (!allMeasured) return
        if (!hasSnappedInitial) {
            snapInitialIfReady()
            return
        }
        val dest = tabCenters[newIndex]
        if (!isPointerDown && abs(centerXState.floatValue - dest) > 3f) {
            targetCenterX = dest
            isFlightActive = abs(dest - centerXState.floatValue) > 10f
            wake()
        }
    }

    fun onDown(rawX: Float, startedSlot: Int) {
        if (!allMeasured) return
        val minC = minOf(tabCenters.first(), tabCenters.last())
        val maxC = maxOf(tabCenters.first(), tabCenters.last())
        val clamped = rawX.coerceIn(minC, maxC)
        val touched = nearestNavIndex(clamped, tabCenters)
        isPointerDown = true
        hasMovedDuringGesture = false
        isGlidingToInitialTouch = touched != startedSlot
        isFlightActive = false
        targetCenterX = clamped
        targetJellyX = 0f
        targetJellyY = 0f
        wake()
    }

    fun onPointerMove(rawX: Float, dragDyTotal: Float, maxJx: Float, maxJy: Float, vScale: Float) {
        if (!allMeasured) return
        val minC = minOf(tabCenters.first(), tabCenters.last())
        val maxC = maxOf(tabCenters.first(), tabCenters.last())
        val clamped = rawX.coerceIn(minC, maxC)
        hasMovedDuringGesture = true
        targetCenterX = clamped
        if (abs(centerXState.floatValue - clamped) <= 14f) {
            isGlidingToInitialTouch = false
        }
        val w = barWidthPx.coerceAtLeast(1f)
        targetJellyX = softLimitNav(rawX - w * 0.5f, maxJx, w * 0.45f)
        targetJellyY = softLimitNav(dragDyTotal, maxJy, vScale)
        wake()
    }

    fun onUpOrCancel(commitSlot: Int) {
        isPointerDown = false
        isGlidingToInitialTouch = false
        targetJellyX = 0f
        targetJellyY = 0f
        if (!allMeasured) return
        val dest = tabCenters[commitSlot]
        targetCenterX = dest
        isFlightActive = abs(dest - centerXState.floatValue) > 10f
        wake()
    }

    private fun wake() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            var lastNanos = -1L
            while (isActive) {
                var cont = false
                withFrameNanos { frameNanos ->
                    val rawDt = if (lastNanos < 0L) 1f / 120f else (frameNanos - lastNanos) / 1_000_000_000f
                    lastNanos = frameNanos
                    cont = stepPhysics(rawDt.coerceIn(0.001f, 0.032f))
                }
                if (!cont) break
            }
        }
    }

    private fun stepPhysics(dt: Float): Boolean {
        val omega = if (isPointerDown) 27f else 22f
        val xErr = centerXState.floatValue - targetCenterX
        val nextX = centerXState.floatValue + velX * dt
        val nextVx = (velX - omega * omega * xErr * dt) * kotlin.math.exp(-2f * omega * dt)
        val dampedX = nextX + (targetCenterX - nextX) * (1f - kotlin.math.exp(-omega * dt * 0.25f))
        centerXState.floatValue = dampedX
        velX = nextVx

        val rawNorm = (velX / 2200f).coerceIn(-1f, 1f)
        filteredVelNorm += (rawNorm - filteredVelNorm) * (1f - kotlin.math.exp(-24f * dt))
        velNormState.floatValue = filteredVelNorm

        val expTarget = if (isPointerDown || isFlightActive) 1f else 0f
        val expOmega = if (expTarget > expandState.floatValue) 30f else 17f
        val expErr = expandState.floatValue - expTarget
        expandState.floatValue = (expandState.floatValue + expandVel * dt).coerceIn(0f, 1.04f)
        expandVel = (expandVel - expOmega * expOmega * expErr * dt) * kotlin.math.exp(-2f * expOmega * dt)
        if (isFlightActive && abs(centerXState.floatValue - targetCenterX) < 16f && abs(velX) < 140f) {
            isFlightActive = false
        }

        val jOmega = if (isPointerDown) 28f else 20f
        val jErrX = jellyXState.floatValue - targetJellyX
        jellyXState.floatValue += jellyVelX * dt
        jellyVelX = (jellyVelX - jOmega * jOmega * jErrX * dt) * kotlin.math.exp(-2f * jOmega * dt)
        val jErrY = jellyYState.floatValue - targetJellyY
        jellyYState.floatValue += jellyVelY * dt
        jellyVelY = (jellyVelY - jOmega * jOmega * jErrY * dt) * kotlin.math.exp(-2f * jOmega * dt)

        val moving = abs(centerXState.floatValue - targetCenterX) > 0.35f ||
            abs(velX) > 2f ||
            abs(expandState.floatValue - expTarget) > 0.002f ||
            abs(expandVel) > 0.01f ||
            abs(jellyXState.floatValue - targetJellyX) > 0.25f ||
            abs(jellyYState.floatValue - targetJellyY) > 0.25f
        if (!moving) {
            centerXState.floatValue = targetCenterX
            expandState.floatValue = expTarget
            velX = 0f
            expandVel = 0f
            velNormState.floatValue = 0f
            jellyXState.floatValue = targetJellyX
            jellyYState.floatValue = targetJellyY
        }
        return moving || isPointerDown || isFlightActive
    }
}

@Composable
fun <T> IosLiquidGlassNavBar(
    tabs: List<GlassNavTabSpec<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    screenBackdrop: Backdrop?,
    modifier: Modifier = Modifier,
) {
    val count = tabs.size
    if (count == 0) return
    val activeIndex = tabs.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val sounds = LocalHandsetSounds.current
    val haptic = LocalHapticFeedback.current
    val physics = remember(count) { SixTabGlassPhysics(count, scope) }
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentTabs by rememberUpdatedState(tabs)

    val tabsBackdrop = rememberLayerBackdrop()
    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var slotWidthPx by remember { mutableFloatStateOf(0f) }
    var allMeasured by remember { mutableStateOf(false) }

    LaunchedEffect(activeIndex) {
        physics.onExternalActiveChanged(activeIndex)
    }

    val idleWidthPx = slotWidthPx.coerceAtLeast(1f)
    val activeWidthPx = (slotWidthPx * 1.18f).coerceAtLeast(1f)
    val idleWidth = with(density) { idleWidthPx.toDp() }
    val idleHeightPx = with(density) { NAV_IDLE_CAPSULE_HEIGHT.toPx() }
    val activeHeightPx = with(density) { NAV_DROPLET_HEIGHT.toPx() }
    val innerPadPx = with(density) { NAV_INNER_HORIZONTAL_PADDING.toPx() }
    val maxJellyXPx = with(density) { 8.dp.toPx() }
    val maxJellyYPx = with(density) { 3.dp.toPx() }
    val verticalJellyScalePx = with(density) { 96.dp.toPx() }

    val themeStyle = LocalAppThemeStyle.current
    val useGlass = themeStyle.usesGlassBlur
    val glassSurfaceColor = when (themeStyle) {
        AppThemeStyle.LIQUID_GLASS -> Color(0xFF141416).copy(alpha = 0.64f)
        AppThemeStyle.NORMAL -> Color(0xF2151518)
        AppThemeStyle.MATERIAL -> Color(0xF51E2027)
    }
    val idlePillTint = if (themeStyle == AppThemeStyle.MATERIAL) Color(0xFF33353C) else Color.White.copy(alpha = 0.14f)
    val activeTint = if (themeStyle == AppThemeStyle.MATERIAL) MaterialTheme.colorScheme.primary else HandsetColors.AccentBlue
    val inactiveTint = Color.White.copy(alpha = 0.86f)

    val expandActive = physics.expandState.floatValue > 0.002f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NAV_CONTAINER_HEIGHT),
        contentAlignment = Alignment.Center,
    ) {
        // Layer 1: Backdrop-blurred glass capsule + resting pill + crisp tab labels
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (useGlass && allMeasured && expandActive) {
                        Modifier.layerBackdrop(tabsBackdrop)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NAV_HORIZONTAL_INSET)
                    .height(NAV_BAR_HEIGHT)
                    .onSizeChanged { barWidthPx = it.width.toFloat(); physics.barWidthPx = it.width.toFloat() }
                    .graphicsLayer {
                        val expand = physics.expandState.floatValue.coerceIn(0f, 1f)
                        translationX = physics.jellyXState.floatValue * expand
                        translationY = physics.jellyYState.floatValue * expand
                    },
            ) {
                if (useGlass && screenBackdrop != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBackdrop(
                                backdrop = screenBackdrop,
                                shape = { CircleShape },
                                effects = {
                                    vibrancy()
                                    blur(20.dp.toPx())
                                    val safeH = 14.dp.toPx().coerceAtMost(size.minDimension * 0.34f)
                                    val safeA = 24.dp.toPx()
                                    if (safeH >= 0.75f && safeA >= 0.75f) {
                                        lens(
                                            refractionHeight = safeH,
                                            refractionAmount = safeA,
                                            depthEffect = true,
                                            chromaticAberration = true,
                                        )
                                    }
                                },
                                highlight = { null },
                                shadow = {
                                    Shadow(
                                        radius = 16.dp,
                                        offset = DpOffset(0.dp, 6.dp),
                                        color = Color.Black.copy(alpha = 0.42f),
                                    )
                                },
                                onDrawSurface = {
                                    drawRect(glassSurfaceColor)
                                    drawRect(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.08f),
                                                Color.Transparent,
                                            ),
                                        ),
                                    )
                                },
                            ),
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(glassSurfaceColor)
                            .border(
                                width = 0.6.dp,
                                color = if (themeStyle == AppThemeStyle.MATERIAL) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.16f),
                                shape = CircleShape,
                            ),
                    )
                }
            }

            if (allMeasured) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = NAV_HORIZONTAL_INSET)
                        .height(NAV_BAR_HEIGHT)
                        .graphicsLayer {
                            val expand = physics.expandState.floatValue.coerceIn(0f, 1f)
                            translationX = physics.jellyXState.floatValue * expand
                            translationY = physics.jellyYState.floatValue * expand
                        },
                    contentAlignment = AbsoluteAlignment.CenterLeft,
                ) {
                    Box(
                        modifier = Modifier
                            .width(idleWidth)
                            .height(NAV_IDLE_CAPSULE_HEIGHT)
                            .graphicsLayer {
                                val cx = physics.centerXState.floatValue
                                val expand = physics.expandState.floatValue.coerceIn(0f, 1f)
                                val vNorm = abs(physics.velNormState.floatValue)
                                translationX = cx - idleWidthPx * 0.5f
                                scaleX = 1f + vNorm * 0.06f
                                alpha = (1f - expand * 3f).coerceIn(0f, 1f)
                            }
                            .drawBehind {
                                val r = (size.minDimension * 0.5f - 1.5f).coerceAtLeast(0f)
                                drawRoundRect(color = idlePillTint, cornerRadius = CornerRadius(r, r))
                            },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NAV_HORIZONTAL_INSET)
                    .height(NAV_BAR_HEIGHT)
                    .graphicsLayer {
                        val expand = physics.expandState.floatValue.coerceIn(0f, 1f)
                        translationX = physics.jellyXState.floatValue * expand
                        translationY = physics.jellyYState.floatValue * expand
                    }
                    .pointerInput(count) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val minC = if (physics.allMeasured) minOf(physics.tabCenters.first(), physics.tabCenters.last()) else 0f
                            val maxC = if (physics.allMeasured) maxOf(physics.tabCenters.first(), physics.tabCenters.last()) else size.width.toFloat()
                            physics.onDown(down.position.x, physics.activeIndex)

                            var prevX = down.position.x
                            var prevY = down.position.y
                            var cumDy = 0f
                            var lastX = down.position.x.coerceIn(minC, maxC)
                            var ok = true
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val ch = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (ch.changedToUpIgnoreConsumed() || !ch.pressed) {
                                        lastX = ch.position.x.coerceIn(minC, maxC)
                                        break
                                    }
                                    val dx = ch.position.x - prevX
                                    val dy = ch.position.y - prevY
                                    prevX = ch.position.x
                                    prevY = ch.position.y
                                    cumDy += dy
                                    lastX = ch.position.x.coerceIn(minC, maxC)
                                    if (physics.hasMovedDuringGesture || abs(dx) > 0.25f || abs(dy) > 0.25f) {
                                        ch.consume()
                                        physics.onPointerMove(ch.position.x, cumDy, maxJellyXPx, maxJellyYPx, verticalJellyScalePx)
                                    }
                                }
                            } catch (ce: CancellationException) {
                                ok = false
                                throw ce
                            } finally {
                                val finalSlot = if (physics.allMeasured) {
                                    nearestNavIndex(if (ok) lastX else physics.centerXState.floatValue, physics.tabCenters)
                                } else physics.activeIndex
                                physics.onUpOrCancel(finalSlot)
                                if (ok) {
                                    val nextTab = currentTabs[finalSlot]
                                    if (nextTab.value != currentTabs[physics.activeIndex].value) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    sounds?.play(HandsetSoundEvent.DOCK_SWITCH)
                                    currentOnSelect(nextTab.value)
                                }
                            }
                        }
                    }
                    .padding(horizontal = NAV_INNER_HORIZONTAL_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { slotIndex, tab ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .onGloballyPositioned { coords ->
                                val w = coords.size.width.toFloat()
                                val center = coords.positionInParent().x + innerPadPx + w * 0.5f
                                physics.tabCenters[slotIndex] = center
                                physics.tabWidths[slotIndex] = w
                                val ready = (0 until count).all { physics.tabWidths[it] > 0f } && barWidthPx > 0f
                                if (ready) {
                                    physics.allMeasured = true
                                    slotWidthPx = physics.tabWidths[0]
                                    if (!allMeasured) allMeasured = true
                                    physics.snapInitialIfReady()
                                    if (!physics.isPointerDown && !physics.isFlightActive) {
                                        physics.targetCenterX = physics.tabCenters[physics.activeIndex]
                                        physics.centerXState.floatValue = physics.targetCenterX
                                    }
                                }
                            }
                            .graphicsLayer {
                                val cur = continuousNavIndex(
                                    physics.centerXState.floatValue,
                                    physics.tabCenters,
                                    physics.allMeasured,
                                    activeIndex,
                                )
                                val w = (1f - abs(slotIndex - cur)).coerceIn(0f, 1f)
                                val s = navLerp(1f, 1.07f, w * physics.expandState.floatValue.coerceIn(0f, 1f))
                                scaleX = s
                                scaleY = s
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val isAct = slotIndex == activeIndex
                        Box(contentAlignment = Alignment.TopEnd) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 2.dp),
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (isAct) activeTint else inactiveTint,
                                    modifier = Modifier.size(19.dp),
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tab.label,
                                    color = if (isAct) activeTint else inactiveTint,
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = if (isAct) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            if (tab.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = 5.dp, y = (-2).dp)
                                        .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF3B30))
                                        .border(1.dp, Color(0xFF141416), CircleShape)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (tab.badgeCount > 99) "99" else tab.badgeCount.toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Specular outer glass rim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NAV_HORIZONTAL_INSET)
                .height(NAV_BAR_HEIGHT)
                .graphicsLayer {
                    val expand = physics.expandState.floatValue.coerceIn(0f, 1f)
                    translationX = physics.jellyXState.floatValue * expand
                    translationY = physics.jellyYState.floatValue * expand
                }
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.56f),
                            Color.White.copy(alpha = 0.16f),
                        ),
                    ),
                    shape = CircleShape,
                ),
        )

        // Layer 2: Continuous refractive optical droplet sliding along the finger
        if (useGlass && allMeasured && expandActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = NAV_HORIZONTAL_INSET)
                    .graphicsLayer {
                        val expand = physics.expandState.floatValue.coerceIn(0f, 1f)
                        translationX = physics.jellyXState.floatValue * expand
                        translationY = physics.jellyYState.floatValue * expand
                    },
                contentAlignment = AbsoluteAlignment.CenterLeft,
            ) {
                Box(
                    modifier = Modifier
                        .layout { measurable, _ ->
                            val e = physics.expandState.floatValue.coerceIn(0f, 1f)
                            val v = abs(physics.velNormState.floatValue)
                            val w = (navLerp(idleWidthPx, activeWidthPx, e) * (1f + v * 0.14f * e)).roundToInt().coerceAtLeast(1)
                            val h = (navLerp(idleHeightPx, activeHeightPx, e) * (1f - v * 0.06f * e)).roundToInt().coerceAtLeast(1)
                            val placeable = measurable.measure(Constraints.fixed(w, h))
                            layout(w, h) { placeable.place(0, 0) }
                        }
                        .graphicsLayer {
                            clip = false
                            val cx = physics.centerXState.floatValue
                            val e = physics.expandState.floatValue.coerceIn(0f, 1f)
                            val v = abs(physics.velNormState.floatValue)
                            val w = navLerp(idleWidthPx, activeWidthPx, e) * (1f + v * 0.14f * e)
                            translationX = cx - w * 0.5f
                        }
                        .drawBackdrop(
                            backdrop = tabsBackdrop,
                            shape = { CircleShape },
                            effects = {
                                val e = physics.expandState.floatValue.coerceIn(0f, 1f)
                                if (e > 0.02f) vibrancy()
                                val safeH = (18.dp.toPx() * e).coerceAtMost(size.minDimension * 0.34f)
                                val safeA = (28.dp.toPx() * e).coerceAtMost(size.minDimension * 0.48f)
                                if (safeH >= 0.75f && safeA >= 0.75f) {
                                    lens(
                                        refractionHeight = safeH,
                                        refractionAmount = safeA,
                                        depthEffect = true,
                                        chromaticAberration = true,
                                    )
                                }
                            },
                            highlight = {
                                val e = physics.expandState.floatValue.coerceIn(0f, 1f)
                                if (e > 0.02f) {
                                    Highlight(width = 0.75.dp, alpha = (0.9f * e).coerceIn(0f, 1f), style = HighlightStyle.Default)
                                } else null
                            },
                            shadow = {
                                val e = physics.expandState.floatValue.coerceIn(0f, 1f)
                                if (e > 0.02f) {
                                    Shadow(radius = 10.dp, offset = DpOffset(0.dp, 3.dp), color = Color.Black.copy(alpha = 0.2f * e))
                                } else null
                            },
                            onDrawSurface = {
                                val e = physics.expandState.floatValue.coerceIn(0f, 1f)
                                drawRect(Color.White.copy(alpha = 0.06f * e))
                            },
                        ),
                )
            }
        }
    }
}

/* ========================================================================== *
 * Sticky Liquid Glass Search Pill
 * ========================================================================== */

@Composable
fun LiquidGlassSearchPill(
    placeholder: String,
    backdrop: Backdrop?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val themeStyle = LocalAppThemeStyle.current
    val useGlass = themeStyle.usesGlassBlur
    val bgTint = when (themeStyle) {
        AppThemeStyle.LIQUID_GLASS -> Color(0xFF1C1C1E).copy(alpha = 0.62f)
        AppThemeStyle.NORMAL -> Color(0xEB1C1C1E)
        AppThemeStyle.MATERIAL -> Color(0xFF23252D)
    }
    val rim = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f)),
    )
    val pillMod = if (useGlass && backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                blur(16.dp.toPx())
                val safeH = 10.dp.toPx().coerceAtMost(size.minDimension * 0.34f)
                val safeA = 18.dp.toPx()
                if (safeH >= 0.75f && safeA >= 0.75f) {
                    lens(safeH, safeA, depthEffect = true, chromaticAberration = false)
                }
            },
            highlight = { Highlight(width = 0.6.dp, alpha = 0.45f, style = HighlightStyle.Default) },
            shadow = { Shadow(radius = 12.dp, offset = DpOffset(0.dp, 4.dp), color = Color.Black.copy(alpha = 0.35f)) },
            onDrawSurface = { drawRect(bgTint) },
        )
    } else {
        Modifier
            .clip(CircleShape)
            .background(Color(0xEB1C1C1E))
            .border(0.6.dp, rim, CircleShape)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .then(pillMod)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = HandsetColors.InkSecondary,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = placeholder,
            color = HandsetColors.InkSecondary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/* ========================================================================== *
 * True iOS Green Optical Switch
 * ========================================================================== */

@Composable
fun IosLiquidSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sounds = LocalHandsetSounds.current
    val haptic = LocalHapticFeedback.current
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
        label = "iosSwitch",
    )
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
        label = "iosSwitchScale",
    )

    Box(
        modifier = modifier
            .size(width = 58.dp, height = 30.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(
                androidx.compose.ui.graphics.lerp(
                    Color(0xFF39393D),
                    Color(0xFF30D158),
                    progress,
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                sounds?.tap()
                onCheckedChange(!checked)
            }
            .padding(2.5.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val thumbW = 33.dp.toPx()
            val thumbH = size.height
            val maxX = (size.width - thumbW).coerceAtLeast(0f)
            val x = maxX * progress
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(x, 0f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
            )
        }
    }
}

/* ========================================================================== *
 * Category Pill Strip & Segmented Control
 * ========================================================================== */

@Immutable
data class IosCategoryPillSpec<T>(
    val value: T,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun <T> IosCategoryPillRow(
    items: List<IosCategoryPillSpec<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sounds = LocalHandsetSounds.current
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.label }) { item ->
            val isSelected = item.value == selected
            val bg = if (isSelected) HandsetColors.AccentBlue else Color.White.copy(alpha = 0.10f)
            val border = if (isSelected) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f)
            val fg = Color.White
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(0.5.dp, border, CircleShape)
                    .clickable {
                        sounds?.tap()
                        onSelect(item.value)
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = item.label,
                    color = fg,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun IosSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sounds = LocalHandsetSounds.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(Color(0xFF1C1C1E))
            .border(0.5.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .padding(3.dp),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { idx, label ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(if (active) Color(0xFF2C2C2E) else Color.Transparent)
                        .clickable {
                            sounds?.tap()
                            onSelect(idx)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.White else HandsetColors.InkSecondary,
                        fontSize = 13.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/* ========================================================================== *
 * Appndroid Grouped Cards, Rows & Section Headers
 * ========================================================================== */

@Composable
fun IosGroupedCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val themeStyle = LocalAppThemeStyle.current
    val bgColor = if (themeStyle == AppThemeStyle.MATERIAL) Color(0xFF1E2027) else Color(0xFF1C1C1E)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), shape),
        content = content,
    )
}

@Composable
fun IosSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        color = HandsetColors.InkSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.5.sp,
        modifier = modifier.padding(horizontal = 24.dp, vertical = 6.dp),
    )
}

@Composable
fun IosGroupedNavigationRow(
    title: String,
    modifier: Modifier = Modifier,
    valueText: String? = null,
    valueColor: Color = HandsetColors.InkSecondary,
    titleColor: Color = HandsetColors.InkPrimary,
    icon: ImageVector? = null,
    iconBg: Color = HandsetColors.AccentBlue,
    showChevron: Boolean = true,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val sounds = LocalHandsetSounds.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        sounds?.tap()
                        onClick()
                    }
                } else Modifier,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = title,
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) {
                trailing()
            } else {
                if (!valueText.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = valueText,
                        color = valueColor,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showChevron) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = HandsetColors.InkTelemetry,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (icon != null) 57.dp else 16.dp)
                    .height(0.5.dp)
                    .background(Color.White.copy(alpha = 0.09f)),
            )
        }
    }
}

/* ========================================================================== *
 * True Appndroid GET / OPEN / UPDATE / Progress Ring Action Button
 * ========================================================================== */

enum class ActionPillVariant {
    PRIMARY_BLUE,
    SECONDARY_GRAY,
    HERO_TRANSLUCENT,
    DONE_GREEN,
    MUTED,
}

@Composable
fun IosAppActionPill(
    label: String,
    variant: ActionPillVariant,
    modifier: Modifier = Modifier,
    progress: AppInstallProgress = AppInstallProgress.Idle,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val sounds = LocalHandsetSounds.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "actionPillScale",
    )

    val isDownloading = progress is AppInstallProgress.Downloading
    val isConnectingOrVerifying = progress is AppInstallProgress.VerifyingSignature || progress is AppInstallProgress.Installing

    if ((isDownloading || isConnectingOrVerifying) && onCancel != null) {
        val ringBlue = if (variant == ActionPillVariant.HERO_TRANSLUCENT) Color.White else HandsetColors.AccentBlue
        val track = ringBlue.copy(alpha = 0.25f)
        val frac = when (progress) {
            is AppInstallProgress.Downloading -> progress.fraction.coerceIn(0.02f, 1f)
            is AppInstallProgress.VerifyingSignature -> 0.90f
            is AppInstallProgress.Installing -> 0.96f
            else -> 0f
        }
        val animFrac by animateFloatAsState(
            targetValue = frac,
            animationSpec = tween(220),
            label = "dlSweep",
        )
        val inf = rememberInfiniteTransition(label = "connectSpin")
        val spinAngle by inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
            label = "spinAngle",
        )
        Box(
            modifier = modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable(enabled = isDownloading) {
                    sounds?.tap()
                    onCancel()
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                val stroke = 2.5.dp.toPx()
                if (isDownloading) {
                    drawArc(track, 0f, 360f, false, style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(ringBlue, -90f, animFrac * 360f, false, style = Stroke(stroke, cap = StrokeCap.Round))
                } else {
                    drawArc(track, 0f, 360f, false, style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(ringBlue, spinAngle, 260f, false, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            if (isDownloading) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(ringBlue),
                )
            }
        }
        return
    }

    val (bg, textColor) = when (variant) {
        ActionPillVariant.PRIMARY_BLUE -> HandsetColors.AccentBlue to Color.White
        ActionPillVariant.SECONDARY_GRAY -> Color(0xFF2C2C2E) to HandsetColors.AccentBlue
        ActionPillVariant.HERO_TRANSLUCENT -> Color.White.copy(alpha = 0.24f) to Color.White
        ActionPillVariant.DONE_GREEN -> Color(0xFF30D158).copy(alpha = 0.16f) to Color(0xFF30D158)
        ActionPillVariant.MUTED -> Color(0xFF2C2C2E) to HandsetColors.InkSecondary
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 68.dp, minHeight = 30.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(bg)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) {
                        sounds?.tap()
                        onClick()
                    }
                } else Modifier,
            )
            .padding(horizontal = 15.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* ========================================================================== *
 * Expandable In-Window Modal Sheet (84% -> Fullscreen)
 * ========================================================================== */

@Composable
fun IosExpandableSheetOverlay(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    onExitAnimationFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    leadingAction: (@Composable BoxScope.(backdrop: Backdrop) -> Unit)? = null,
    content: @Composable (topContentPadding: Dp, bottomContentPadding: Dp) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    val presentation = remember { Animatable(0f) }
    val expansion = remember { Animatable(0f) }
    val dismissDragPx = remember { Animatable(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(visible) {
        if (visible) {
            settleJob?.cancel()
            dismissDragPx.snapTo(0f)
            presentation.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 360f))
        } else {
            settleJob?.cancel()
            presentation.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
            expansion.snapTo(0f)
            dismissDragPx.snapTo(0f)
            onExitAnimationFinished()
        }
    }

    if (!visible && presentation.value <= 0.001f) return

    BackHandler(enabled = visible) { onDismiss() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val restTopPx = containerH * 0.14f
        val expandRangePx = restTopPx.coerceAtLeast(1f)
        val dismissThresholdPx = with(density) { 112.dp.toPx() }

        fun applyDelta(dy: Float): Float {
            if (dy == 0f) return 0f
            settleJob?.cancel()
            var consumed = 0f
            if (dy < 0f) {
                var up = -dy
                if (dismissDragPx.value > 0f) {
                    val u = minOf(up, dismissDragPx.value)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        dismissDragPx.snapTo((dismissDragPx.value - u).coerceAtLeast(0f))
                    }
                    up -= u
                    consumed -= u
                }
                if (up > 0f && expansion.value < 1f) {
                    val rem = (1f - expansion.value) * expandRangePx
                    val u = minOf(up, rem)
                    val next = (expansion.value + u / expandRangePx).coerceIn(0f, 1f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { expansion.snapTo(next) }
                    consumed -= u
                }
            } else {
                var down = dy
                if (expansion.value > 0f) {
                    val cur = expansion.value * expandRangePx
                    val u = minOf(down, cur)
                    val next = (expansion.value - u / expandRangePx).coerceIn(0f, 1f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { expansion.snapTo(next) }
                    down -= u
                    consumed += u
                }
                if (down > 0f) {
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        dismissDragPx.snapTo(dismissDragPx.value + down * 0.88f)
                    }
                    consumed += down
                }
            }
            return consumed
        }

        fun settle(vy: Float): Boolean {
            if (dismissDragPx.value > dismissThresholdPx || (vy > 1400f && expansion.value <= 0.08f)) {
                onDismiss()
                return true
            }
            if (dismissDragPx.value > 0f) {
                settleJob?.cancel()
                settleJob = scope.launch {
                    launch { dismissDragPx.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 380f)) }
                    launch { expansion.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 380f)) }
                }
                return true
            }
            if (expansion.value in 0.001f..0.999f) {
                val target = if (expansion.value >= 0.40f || vy < -700f) 1f else 0f
                settleJob?.cancel()
                settleJob = scope.launch { expansion.animateTo(target, spring(dampingRatio = 0.86f, stiffness = 360f)) }
                return true
            }
            return false
        }

        val nestedConn = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    val dy = available.y
                    if (dy < 0f && expansion.value < 1f) return Offset(0f, applyDelta(dy))
                    if (dy > 0f && dismissDragPx.value > 0f) return Offset(0f, applyDelta(dy))
                    return Offset.Zero
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 0f) {
                        return Offset(0f, applyDelta(available.y))
                    }
                    return Offset.Zero
                }
                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (settle(available.y)) return available
                    return Velocity.Zero
                }
                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    settle(available.y)
                    return Velocity.Zero
                }
            }
        }

        val sheetTopOffsetPx = (1f - expansion.value) * restTopPx
        val sheetCorner = lerpDp(28.dp, 0.dp, expansion.value)
        val sheetShape = RoundedCornerShape(topStart = sheetCorner, topEnd = sheetCorner)
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val extraStatusPad = lerpDp(0.dp, statusTop, expansion.value)
        val scrimAlpha = (0.58f * presentation.value * (1f - (dismissDragPx.value / (dismissThresholdPx * 2.4f)).coerceIn(0f, 0.65f))).coerceIn(0f, 0.65f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )

        val sheetBackdrop = rememberLayerBackdrop()
        val themeStyle = LocalAppThemeStyle.current
        val useGlass = themeStyle.usesGlassBlur
        val sheetBg = if (themeStyle == AppThemeStyle.MATERIAL) Color(0xFF14161C) else Color(0xFF0A0A0C)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = sheetTopOffsetPx + dismissDragPx.value + (1f - presentation.value) * containerH
                }
                .clip(sheetShape)
                .background(sheetBg)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .nestedScroll(nestedConn),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (useGlass) Modifier.layerBackdrop(sheetBackdrop) else Modifier),
            ) {
                content(14.dp + extraStatusPad + 54.dp, navBottom + 28.dp)
            }

            // Sheet header with drag handle & floating close button
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to sheetBg,
                            0.72f to sheetBg.copy(alpha = 0.88f),
                            1.0f to Color.Transparent,
                        ),
                    )
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { applyDelta(it) },
                        onDragStopped = { settle(it) },
                    )
                    .padding(top = 10.dp + extraStatusPad, bottom = 12.dp, start = 16.dp, end = 16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leadingAction != null) {
                        Box(modifier = Modifier.size(38.dp)) {
                            leadingAction(sheetBackdrop)
                        }
                    } else {
                        Spacer(Modifier.size(38.dp))
                    }
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IosLiquidGlassCircleButton(
                        onClick = onDismiss,
                        backdrop = sheetBackdrop,
                        size = 38.dp,
                        contentDescription = "Close",
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

val MorpheTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MorpheTabIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(7.2f, 3.5f)
            lineTo(16.8f, 3.5f)
            quadTo(20.5f, 3.5f, 20.5f, 7.2f)
            lineTo(20.5f, 16.8f)
            quadTo(20.5f, 20.5f, 16.8f, 20.5f)
            lineTo(7.2f, 20.5f)
            quadTo(3.5f, 20.5f, 3.5f, 16.8f)
            lineTo(3.5f, 7.2f)
            quadTo(3.5f, 3.5f, 7.2f, 3.5f)
            close()
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(7.5f, 16.4f)
            lineTo(7.5f, 7.8f)
            lineTo(12f, 12.6f)
            lineTo(16.5f, 7.8f)
            lineTo(16.5f, 16.4f)
        }
    }.build()
}
