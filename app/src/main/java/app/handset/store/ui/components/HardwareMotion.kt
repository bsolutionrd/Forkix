package app.handset.store.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetSoundEvent
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import kotlinx.coroutines.delay

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransition = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimatedScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
val LocalReducedMotion = compositionLocalOf { false }
val LocalOpenDetailKey = compositionLocalOf<String?> { null }

/**
 * Spring specs tuned for 120Hz screens.
 */
object HandsetMotion {
    fun <T> fastSpatial(calm: Boolean = false): FiniteAnimationSpec<T> =
        if (calm) snap() else spring(dampingRatio = 0.74f, stiffness = 1200f)

    fun <T> defaultSpatial(calm: Boolean = false): FiniteAnimationSpec<T> =
        if (calm) snap() else spring(dampingRatio = 0.84f, stiffness = 420f)

    fun <T> slowSpatial(calm: Boolean = false): FiniteAnimationSpec<T> =
        if (calm) snap() else spring(dampingRatio = 0.86f, stiffness = 310f)

    fun <T> fastEffects(calm: Boolean = false): FiniteAnimationSpec<T> =
        if (calm) snap() else spring(dampingRatio = 1.0f, stiffness = 1100f)

    fun <T> defaultEffects(calm: Boolean = false): FiniteAnimationSpec<T> =
        if (calm) snap() else spring(dampingRatio = 1.0f, stiffness = 420f)

    @OptIn(ExperimentalSharedTransitionApi::class)
    val SharedBoundsTransform = BoundsTransform { _, _ ->
        spring(dampingRatio = 0.84f, stiffness = 460f)
    }
}

/**
 * Shared element modifier for hero app icon transitions between a list/carousel and Detail,
 * hiding the source icon while the detail screen is open.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedAppIcon(
    key: String?,
    isTarget: Boolean = false,
): Modifier {
    val scope = LocalSharedTransition.current ?: return this
    if (key.isNullOrBlank() || LocalReducedMotion.current) return this
    val activeDetailKey = LocalOpenDetailKey.current
    val visible = if (isTarget) activeDetailKey == key else activeDetailKey != key
    return with(scope) {
        this@sharedAppIcon.sharedElementWithCallerManagedVisibility(
            sharedContentState = rememberSharedContentState(key = key),
            visible = visible,
            boundsTransform = HandsetMotion.SharedBoundsTransform,
        )
    }
}

/**
 * Smooth spring overlay host that animates both entry and exit even for nullable state objects.
 */
@Composable
fun <T> AnimatedOverlay(
    value: T?,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val calm = LocalReducedMotion.current
    var retained by remember { mutableStateOf(value) }
    if (value != null) retained = value
    AnimatedVisibility(
        visible = value != null,
        modifier = modifier,
        enter = fadeIn(HandsetMotion.fastEffects(calm)) +
            slideInVertically(HandsetMotion.defaultSpatial(calm)) { it / 12 } +
            scaleIn(HandsetMotion.defaultSpatial(calm), initialScale = 0.96f),
        exit = fadeOut(HandsetMotion.fastEffects(calm)) +
            slideOutVertically(HandsetMotion.defaultSpatial(calm)) { it / 14 } +
            scaleOut(HandsetMotion.defaultSpatial(calm), targetScale = 0.96f),
    ) {
        retained?.let { content(it) }
    }
}

/**
 * Lightweight staggered rise-and-fade entrance for the initial visible items,
 * played once without Bundle serialization overhead.
 */
@Composable
fun Modifier.reveal(index: Int = 0): Modifier {
    if (index > 7 || LocalReducedMotion.current) return this
    var shown by remember { mutableStateOf(false) }
    if (shown) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceIn(0, 7) * 34L)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = HandsetMotion.slowSpatial(false),
        )
        shown = true
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 22.dp.toPx()
    }
}

/**
 * Scale-and-drop press modifier for cards and featured surfaces.
 */
@Composable
fun Modifier.hardwarePress(
    shape: Shape = RoundedCornerShape(HandsetDimens.CardRadius),
    scaleDown: Float = 0.955f,
    pressDrop: Dp = 1.5.dp,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val sounds = LocalHandsetSounds.current
    val calm = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!calm && pressed) scaleDown else 1f,
        animationSpec = HandsetMotion.fastSpatial(calm),
        label = "keyScale",
    )
    val drop by animateDpAsState(
        targetValue = if (!calm && pressed) pressDrop else 0.dp,
        animationSpec = HandsetMotion.fastSpatial(calm),
        label = "keyDrop",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = drop.toPx()
        }
        .clip(shape)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onLongClick = onLongClick,
            onClick = {
                sounds?.play(HandsetSoundEvent.CLICK)
                onClick()
            },
        )
}

/**
 * Draws a 1.dp bottom divider inside the row modifier instead of adding extra divider items.
 */
fun Modifier.bottomHairline(color: Color = HandsetColors.LedgerDivider): Modifier =
    drawBehind {
        val strokePx = 1.dp.toPx()
        drawLine(
            color = color,
            start = Offset(0f, size.height - strokePx * 0.5f),
            end = Offset(size.width, size.height - strokePx * 0.5f),
            strokeWidth = strokePx,
        )
    }

enum class HardwareKeyTone {
    PRIMARY_ORANGE,
    DARK_ACTIVE,
    MUTED,
    DONE_GREEN,
    DANGER,
}

/**
 * Rectangular 6.dp button with a subtle top highlight and press travel.
 */
@Composable
fun HardwareKeyButton(
    label: String,
    tone: HardwareKeyTone,
    modifier: Modifier = Modifier,
    minHeight: Dp = 32.dp,
    horizontalPad: Dp = 12.dp,
    verticalPad: Dp = 6.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val sounds = LocalHandsetSounds.current
    val calm = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val drop by animateDpAsState(
        targetValue = if (!calm && enabled && pressed) 1.5.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh, dampingRatio = 0.75f),
        label = "hwKeyTravel",
    )
    val scale by animateFloatAsState(
        targetValue = if (!calm && enabled && pressed) 0.965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh, dampingRatio = 0.75f),
        label = "hwKeyScale",
    )

    val shape = RoundedCornerShape(HandsetDimens.KeyRadius)
    val (bg, border, textColor) = when (tone) {
        HardwareKeyTone.PRIMARY_ORANGE -> Triple(
            if (enabled) HandsetColors.SignalOrange else HandsetColors.BgElevated,
            if (enabled) HandsetColors.SignalOrange else HandsetColors.BorderHairline,
            if (enabled) HandsetColors.BgChassis else HandsetColors.InkTelemetry,
        )
        HardwareKeyTone.DARK_ACTIVE -> Triple(
            HandsetColors.BgElevated,
            HandsetColors.BorderActive,
            HandsetColors.SignalOrange,
        )
        HardwareKeyTone.MUTED -> Triple(
            HandsetColors.BgElevated,
            HandsetColors.BorderHairline,
            HandsetColors.InkSecondary,
        )
        HardwareKeyTone.DONE_GREEN -> Triple(
            HandsetColors.TrustVerifiedDim,
            HandsetColors.TrustVerified.copy(alpha = 0.34f),
            HandsetColors.TrustVerified,
        )
        HardwareKeyTone.DANGER -> Triple(
            HandsetColors.DangerLockedDim,
            HandsetColors.DangerLocked.copy(alpha = 0.50f),
            HandsetColors.DangerLocked,
        )
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .graphicsLayer {
                translationY = drop.toPx()
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .drawWithCache {
                val highlightColor = HandsetColors.KeyHighlight
                onDrawWithContent {
                    drawContent()
                    if (enabled && tone != HardwareKeyTone.MUTED) {
                        drawLine(
                            color = highlightColor,
                            start = Offset(1.dp.toPx(), 1.dp.toPx()),
                            end = Offset(size.width - 1.dp.toPx(), 1.dp.toPx()),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }
            }
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) {
                        sounds?.play(HandsetSoundEvent.CLICK)
                        onClick()
                    }
                } else Modifier,
            )
            .padding(horizontal = horizontalPad, vertical = verticalPad),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = HandsetType.Telemetry.copy(fontSize = 10.5.sp),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Uppercase section header with a leading square accent and trailing rule.
 */
@Composable
fun HardwareSectionHeader(
    title: String,
    count: Int? = null,
    active: Boolean = true,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val label = if (count != null) {
        val formatted = if (count in 0..9) "0$count" else "$count"
        "${title.uppercase()} · $formatted"
    } else {
        title.uppercase()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(if (active) HandsetColors.SignalOrange else HandsetColors.InkTelemetry),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = HandsetType.Telemetry.copy(
                fontSize = 11.sp,
                letterSpacing = 0.9.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = if (active) HandsetColors.InkPrimary else HandsetColors.InkTelemetry,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(HandsetColors.SectionRule),
        )
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

/**
 * Subtle dot-grid background used behind scanner and plan cards.
 */
@Composable
fun DotMatrixSurface(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.drawWithCache {
            val stepPx = 10.dp.toPx()
            val radiusPx = 0.75.dp.toPx()
            val dotColor = Color.White.copy(alpha = 0.035f)
            onDrawBehind {
                var y = stepPx * 0.5f
                while (y < size.height) {
                    var x = stepPx * 0.5f
                    while (x < size.width) {
                        drawCircle(dotColor, radius = radiusPx, center = Offset(x, y))
                        x += stepPx
                    }
                    y += stepPx
                }
            }
        },
        content = content,
    )
}

/**
 * Horizontal underline tab bar with an animated active indicator.
 */
@Composable
fun <T> UnderlineTabRail(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sounds = LocalHandsetSounds.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            items.forEach { item ->
                val isSelected = item == selected
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .clickable {
                            sounds?.play(HandsetSoundEvent.DIAL_TICK)
                            onSelect(item)
                        }
                        .padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = labelOf(item).uppercase(),
                        style = HandsetType.Telemetry.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isSelected) HandsetColors.InkPrimary else HandsetColors.InkTelemetry,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (isSelected) HandsetColors.SignalOrange else Color.Transparent),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HandsetColors.BorderHairline),
        )
    }
}

/**
 * Full-width 1.dp row separator.
 */
@Composable
fun LedgerHairline(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(HandsetColors.LedgerDivider),
    )
}
