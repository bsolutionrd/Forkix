package com.forkix.app.ui.components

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixDimens
import com.forkix.app.ui.theme.ForkixSoundEvent
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalForkixSounds
import kotlinx.coroutines.delay

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransition = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimatedScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
val LocalReducedMotion = compositionLocalOf { false }
val LocalOpenDetailKey = compositionLocalOf<String?> { null }

/**
 * Spring specs tuned for 120Hz screens.
 */
object ForkixMotion {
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
            boundsTransform = ForkixMotion.SharedBoundsTransform,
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
        enter = fadeIn(ForkixMotion.fastEffects(calm)) +
            slideInVertically(ForkixMotion.defaultSpatial(calm)) { it / 12 } +
            scaleIn(ForkixMotion.defaultSpatial(calm), initialScale = 0.96f),
        exit = fadeOut(ForkixMotion.fastEffects(calm)) +
            slideOutVertically(ForkixMotion.defaultSpatial(calm)) { it / 14 } +
            scaleOut(ForkixMotion.defaultSpatial(calm), targetScale = 0.96f),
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
            animationSpec = ForkixMotion.slowSpatial(false),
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
    shape: Shape = RoundedCornerShape(ForkixDimens.CardRadius),
    scaleDown: Float = 0.955f,
    pressDrop: Dp = 1.5.dp,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val sounds = LocalForkixSounds.current
    val calm = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!calm && pressed) scaleDown else 1f,
        animationSpec = ForkixMotion.fastSpatial(calm),
        label = "keyScale",
    )
    val drop by animateDpAsState(
        targetValue = if (!calm && pressed) pressDrop else 0.dp,
        animationSpec = ForkixMotion.fastSpatial(calm),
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
                sounds?.play(ForkixSoundEvent.CLICK)
                onClick()
            },
        )
}

/**
 * Draws a 1.dp bottom divider inside the row modifier instead of adding extra divider items.
 */
fun Modifier.bottomHairline(color: Color = ForkixColors.LedgerDivider): Modifier =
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
 * Rounded capsule action button.
 */
@Composable
fun HardwareKeyButton(
    label: String,
    tone: HardwareKeyTone,
    modifier: Modifier = Modifier,
    minHeight: Dp = 32.dp,
    horizontalPad: Dp = 14.dp,
    verticalPad: Dp = 6.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val sounds = LocalForkixSounds.current
    val calm = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!calm && enabled && pressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
        label = "pillScale",
    )

    val shape = CircleShape
    val (bg, border, textColor) = when (tone) {
        HardwareKeyTone.PRIMARY_ORANGE -> Triple(
            if (enabled) ForkixColors.SignalOrange else ForkixColors.BgElevated,
            Color.White.copy(alpha = if (enabled) 0.22f else 0.06f),
            if (enabled) Color.White else ForkixColors.InkTelemetry,
        )
        HardwareKeyTone.DARK_ACTIVE -> Triple(
            ForkixColors.BgElevated,
            Color.White.copy(alpha = 0.14f),
            ForkixColors.SignalOrange,
        )
        HardwareKeyTone.MUTED -> Triple(
            ForkixColors.BgElevated.copy(alpha = 0.88f),
            ForkixColors.BorderHairline,
            ForkixColors.InkPrimary,
        )
        HardwareKeyTone.DONE_GREEN -> Triple(
            ForkixColors.TrustVerifiedDim,
            ForkixColors.TrustVerified.copy(alpha = 0.34f),
            ForkixColors.TrustVerified,
        )
        HardwareKeyTone.DANGER -> Triple(
            ForkixColors.DangerLockedDim,
            ForkixColors.DangerLocked.copy(alpha = 0.45f),
            ForkixColors.DangerLocked,
        )
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            .border(0.5.dp, border, shape)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) {
                        sounds?.play(ForkixSoundEvent.CLICK)
                        onClick()
                    }
                } else Modifier,
            )
            .padding(horizontal = horizontalPad, vertical = verticalPad),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = ForkixType.Telemetry.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp,
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Clean gallery-style section header.
 */
@Composable
fun HardwareSectionHeader(
    title: String,
    count: Int? = null,
    active: Boolean = true,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val normalized = remember(title) {
            title.trim()
                .lowercase()
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        }
        Text(
            text = normalized,
            style = ForkixType.CardTitle.copy(
                fontSize = 22.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            ),
            color = ForkixColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        } else if (count != null && count > 0 && active) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$count",
                style = ForkixType.BodySmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                color = ForkixColors.InkSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Soft subtle gradient card glow for spotlight cards.
 */
@Composable
fun DotMatrixSurface(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.drawWithCache {
            val glow = Brush.radialGradient(
                colors = listOf(Color(0x280A84FF), Color.Transparent),
                center = Offset(size.width * 0.15f, 0f),
                radius = size.maxDimension.coerceAtLeast(1f) * 0.9f,
            )
            onDrawBehind {
                drawRect(glow)
            }
        },
        content = content,
    )
}

/**
 * Translucent floating category capsule strip.
 */
@Composable
fun <T> UnderlineTabRail(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sounds = LocalForkixSounds.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            val bg = if (isSelected) ForkixColors.SignalOrange else Color.White.copy(alpha = 0.09f)
            val border = if (isSelected) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.12f)
            val fg = if (isSelected) Color.White else ForkixColors.InkPrimary
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(0.5.dp, border, CircleShape)
                    .clickable {
                        sounds?.play(ForkixSoundEvent.DIAL_TICK)
                        onSelect(item)
                    }
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelOf(item),
                    style = ForkixType.BodySmall.copy(
                        fontSize = 13.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * Inset hairline separator matching iOS grouped list cards.
 */
@Composable
fun LedgerHairline(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(ForkixColors.LedgerDivider),
    )
}
