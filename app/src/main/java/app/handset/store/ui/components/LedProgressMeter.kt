package app.handset.store.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.handset.store.ui.theme.HandsetColors

@Composable
fun LedProgressMeter(
    fraction: Float,
    complete: Boolean = false,
    segments: Int = 20,
    modifier: Modifier = Modifier,
) {
    val filledCount = (fraction.coerceIn(0f, 1f) * segments).toInt()
    val fillColor = if (complete) HandsetColors.TrustVerified else HandsetColors.SignalOrange
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(segments) { idx ->
            val lit = idx < filledCount
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (lit) fillColor else HandsetColors.BgWell)
                    .border(
                        1.dp,
                        if (lit) fillColor else HandsetColors.BorderHairline,
                        RoundedCornerShape(2.dp),
                    ),
            )
        }
    }
}
