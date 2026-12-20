package app.handset.store.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetType

/** Current floating dock visibility, consumed by scroll-to-top buttons and sheets. */
val LocalDockVisible = compositionLocalOf { true }

/** App launcher callback provided at root so OPEN pills work on every screen without prop-drilling. */
val LocalLaunchApp = compositionLocalOf<(String) -> Unit> { {} }

/**
 * Corner radii for grouped list items: 16.dp outer corners and 4.dp inner gaps.
 */
fun segmentedCardShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 16.dp else 4.dp
    val bottom = if (index >= count - 1) 16.dp else 4.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

/**
 * Pull-to-refresh indicator styled with Handset colors.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StorePtrIndicator(
    state: PullToRefreshState,
    refreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val frac = state.distanceFraction
    if (frac <= 0f && !refreshing) return
    Box(
        modifier = modifier
            .padding(top = 12.dp)
            .size(52.dp)
            .graphicsLayer {
                val f = if (refreshing) 1f else frac.coerceIn(0f, 1.25f)
                alpha = f.coerceIn(0f, 1f)
                translationY = (f.coerceAtMost(1f) - 1f) * 36.dp.toPx()
                val s = 0.65f + 0.35f * f.coerceAtMost(1.08f)
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center,
    ) {
        if (refreshing) {
            ContainedLoadingIndicator(
                modifier = Modifier.fillMaxSize(),
                containerColor = HandsetColors.BgElevated,
                indicatorColor = HandsetColors.SignalOrange,
            )
        } else {
            ContainedLoadingIndicator(
                progress = { frac.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxSize(),
                containerColor = HandsetColors.BgElevated,
                indicatorColor = HandsetColors.SignalOrange,
            )
        }
    }
}

/**
 * Wavy download progress bar inside an orange-bordered container.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WavyDownloadBar(
    label: String,
    fraction: Float?,
    modifier: Modifier = Modifier,
    percentText: String? = null,
    onCancel: (() -> Unit)? = null,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (fraction ?: 0f).coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "wavyDownloadBar",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HandsetDimens.WellRadius))
            .background(HandsetColors.BgElevated)
            .border(1.dp, HandsetColors.SignalOrange.copy(alpha = 0.7f), RoundedCornerShape(HandsetDimens.WellRadius))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(20.dp),
                    color = HandsetColors.SignalOrange,
                )
                Text(
                    text = label,
                    style = HandsetType.Telemetry.copy(fontSize = 10.5.sp),
                    color = HandsetColors.InkPrimary,
                    maxLines = 1,
                )
            }
            if (percentText != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = percentText,
                    style = HandsetType.MonoData.copy(fontSize = 12.sp),
                    color = HandsetColors.SignalOrange,
                )
            }
            if (onCancel != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                        .background(HandsetColors.DangerLockedDim)
                        .border(1.dp, HandsetColors.DangerLocked.copy(alpha = 0.75f), RoundedCornerShape(HandsetDimens.KeyRadius))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "CANCEL",
                        style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
                        color = HandsetColors.DangerLocked,
                    )
                }
            }
        }
        if (fraction == null || fraction <= 0f) {
            LinearWavyProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(10.dp),
                color = HandsetColors.SignalOrange,
                trackColor = HandsetColors.BorderHairline,
            )
        } else {
            LinearWavyProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(10.dp),
                color = HandsetColors.SignalOrange,
                trackColor = HandsetColors.BorderHairline,
            )
        }
    }
}

/**
 * Compact circular wavy progress indicator for row download buttons.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CircularDownloadKey(
    fraction: Float?,
    enabled: Boolean = true,
    onCancel: () -> Unit,
) {
    val animFrac by animateFloatAsState(
        targetValue = (fraction ?: 0f).coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "ringFrac",
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(HandsetColors.BgElevated)
            .border(0.5.dp, HandsetColors.BorderActive, androidx.compose.foundation.shape.CircleShape)
            .then(if (enabled) Modifier.clickable(onClick = onCancel) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (fraction == null || fraction <= 0f) {
            CircularWavyProgressIndicator(
                modifier = Modifier.size(34.dp),
                color = HandsetColors.SignalOrange,
                trackColor = HandsetColors.BorderHairline,
            )
        } else {
            CircularWavyProgressIndicator(
                progress = { animFrac },
                modifier = Modifier.size(34.dp),
                color = HandsetColors.SignalOrange,
                trackColor = HandsetColors.BorderHairline,
            )
        }
        Text(
            text = if (fraction != null && fraction > 0f) "${(fraction * 100).toInt()}" else "✕",
            style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
            color = HandsetColors.InkPrimary,
        )
    }
}

/**
 * Loading shimmer block and skeleton list placeholder.
 */
@Composable
fun StoreShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    val calm = LocalReducedMotion.current
    val shift = if (calm) {
        0.5f
    } else {
        val inf = rememberInfiniteTransition(label = "shimmer")
        inf.animateFloat(
            initialValue = -0.3f,
            targetValue = 1.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerSweep",
        ).value
    }
    val brush = remember(shift) {
        Brush.linearGradient(
            colors = listOf(
                HandsetColors.BgSurface,
                HandsetColors.BgElevated,
                HandsetColors.BgSurface,
            ),
            start = Offset(shift * 600f - 220f, 0f),
            end = Offset(shift * 600f + 220f, 180f),
        )
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

@Composable
fun StoreSkeleton(
    rowCount: Int = 6,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(rowCount) { idx ->
            val shape = segmentedCardShape(idx, rowCount)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(HandsetColors.BgSurface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StoreShimmerBox(Modifier.size(46.dp), RoundedCornerShape(10.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StoreShimmerBox(Modifier.fillMaxWidth(0.56f).height(14.dp))
                    StoreShimmerBox(Modifier.fillMaxWidth(0.82f).height(11.dp))
                }
                Spacer(Modifier.width(12.dp))
                StoreShimmerBox(Modifier.width(52.dp).height(30.dp), RoundedCornerShape(6.dp))
            }
        }
    }
}
