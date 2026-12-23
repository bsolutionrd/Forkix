package com.forkix.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.forkix.app.ui.theme.ForkixColors

@Composable
fun LedProgressMeter(
    fraction: Float,
    complete: Boolean = false,
    @Suppress("UNUSED_PARAMETER") segments: Int = 20,
    modifier: Modifier = Modifier,
) {
    val animFrac by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "progressMeter",
    )
    val fillColor = if (complete) ForkixColors.TrustVerified else ForkixColors.AccentBlue
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(CircleShape)
            .background(ForkixColors.BgElevated),
    ) {
        if (animFrac > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animFrac)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(fillColor),
            )
        }
    }
}
