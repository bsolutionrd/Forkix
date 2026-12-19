package app.handset.store.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Vector icons with 1.75dp square strokes.
 */
@Composable
fun HandsetIcon(
    kind: NavIconKind,
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = Stroke(width = 1.85.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter)
        val w = this.size.width
        val h = this.size.height
        when (kind) {
            NavIconKind.HOME -> {
                val box = w * 0.3f
                drawRect(tint, Offset(w * 0.14f, h * 0.14f), Size(box, box), style = stroke)
                drawRect(tint, Offset(w * 0.56f, h * 0.14f), Size(box, box), style = stroke)
                drawRect(tint, Offset(w * 0.14f, h * 0.56f), Size(box, box), style = stroke)
                drawRect(tint, Offset(w * 0.56f, h * 0.56f), Size(box, box), style = stroke)
            }
            NavIconKind.FIND -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.26f,
                    center = Offset(w * 0.43f, h * 0.43f),
                    style = stroke,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.62f, h * 0.62f),
                    end = Offset(w * 0.84f, h * 0.84f),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Square,
                )
            }
            NavIconKind.PLAN -> {
                drawRect(tint, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), style = stroke)
                val p = Path().apply {
                    moveTo(w * 0.32f, h * 0.52f)
                    lineTo(w * 0.45f, h * 0.65f)
                    lineTo(w * 0.70f, h * 0.36f)
                }
                drawPath(p, tint, style = stroke)
            }
            NavIconKind.UPDATES -> {
                drawArc(
                    color = tint,
                    startAngle = 35f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(w * 0.16f, h * 0.16f),
                    size = Size(w * 0.68f, h * 0.68f),
                    style = stroke,
                )
                drawLine(tint, Offset(w * 0.74f, h * 0.22f), Offset(w * 0.86f, h * 0.34f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                drawLine(tint, Offset(w * 0.86f, h * 0.18f), Offset(w * 0.86f, h * 0.34f), strokeWidth = stroke.width, cap = StrokeCap.Square)
            }
            NavIconKind.LAB -> {
                val p = Path().apply {
                    moveTo(w * 0.36f, h * 0.16f)
                    lineTo(w * 0.64f, h * 0.16f)
                    moveTo(w * 0.42f, h * 0.16f)
                    lineTo(w * 0.42f, h * 0.44f)
                    lineTo(w * 0.20f, h * 0.82f)
                    lineTo(w * 0.80f, h * 0.82f)
                    lineTo(w * 0.58f, h * 0.44f)
                    lineTo(w * 0.58f, h * 0.16f)
                }
                drawPath(p, tint, style = stroke)
            }
            NavIconKind.UPGRADE -> {
                drawLine(tint, Offset(w * 0.5f, h * 0.80f), Offset(w * 0.5f, h * 0.20f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                drawLine(tint, Offset(w * 0.25f, h * 0.45f), Offset(w * 0.5f, h * 0.20f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                drawLine(tint, Offset(w * 0.75f, h * 0.45f), Offset(w * 0.5f, h * 0.20f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                drawLine(tint, Offset(w * 0.22f, h * 0.82f), Offset(w * 0.78f, h * 0.82f), strokeWidth = stroke.width, cap = StrokeCap.Square)
            }
            NavIconKind.BACK -> {
                drawLine(tint, Offset(w * 0.78f, h * 0.5f), Offset(w * 0.22f, h * 0.5f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                drawLine(tint, Offset(w * 0.45f, h * 0.25f), Offset(w * 0.22f, h * 0.5f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                drawLine(tint, Offset(w * 0.45f, h * 0.75f), Offset(w * 0.22f, h * 0.5f), strokeWidth = stroke.width, cap = StrokeCap.Square)
            }
            NavIconKind.BOOKMARK_OUTLINE -> {
                val p = Path().apply {
                    moveTo(w * 0.26f, h * 0.18f)
                    lineTo(w * 0.74f, h * 0.18f)
                    lineTo(w * 0.74f, h * 0.84f)
                    lineTo(w * 0.50f, h * 0.66f)
                    lineTo(w * 0.26f, h * 0.84f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            NavIconKind.BOOKMARK_FILLED -> {
                val p = Path().apply {
                    moveTo(w * 0.26f, h * 0.18f)
                    lineTo(w * 0.74f, h * 0.18f)
                    lineTo(w * 0.74f, h * 0.84f)
                    lineTo(w * 0.50f, h * 0.66f)
                    lineTo(w * 0.26f, h * 0.84f)
                    close()
                }
                drawPath(p, tint)
            }
            NavIconKind.RECEIPT -> {
                val p = Path().apply {
                    moveTo(w * 0.22f, h * 0.16f)
                    lineTo(w * 0.78f, h * 0.16f)
                    lineTo(w * 0.78f, h * 0.84f)
                    lineTo(w * 0.64f, h * 0.76f)
                    lineTo(w * 0.50f, h * 0.84f)
                    lineTo(w * 0.36f, h * 0.76f)
                    lineTo(w * 0.22f, h * 0.84f)
                    close()
                }
                drawPath(p, tint, style = stroke)
                drawLine(tint, Offset(w * 0.34f, h * 0.36f), Offset(w * 0.66f, h * 0.36f), strokeWidth = stroke.width)
                drawLine(tint, Offset(w * 0.34f, h * 0.52f), Offset(w * 0.58f, h * 0.52f), strokeWidth = stroke.width)
            }
            NavIconKind.SHARE -> {
                drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.72f, h * 0.25f), style = stroke)
                drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.28f, h * 0.50f), style = stroke)
                drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.72f, h * 0.75f), style = stroke)
                drawLine(tint, Offset(w * 0.38f, h * 0.45f), Offset(w * 0.62f, h * 0.30f), strokeWidth = stroke.width)
                drawLine(tint, Offset(w * 0.38f, h * 0.55f), Offset(w * 0.62f, h * 0.70f), strokeWidth = stroke.width)
            }
            NavIconKind.CLEANER -> {
                // Minimal bin + lid icon for clearing downloaded APKs
                drawLine(tint, Offset(w * 0.22f, h * 0.28f), Offset(w * 0.78f, h * 0.28f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                drawLine(tint, Offset(w * 0.40f, h * 0.16f), Offset(w * 0.60f, h * 0.16f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                val p = Path().apply {
                    moveTo(w * 0.28f, h * 0.28f)
                    lineTo(w * 0.32f, h * 0.82f)
                    lineTo(w * 0.68f, h * 0.82f)
                    lineTo(w * 0.72f, h * 0.28f)
                }
                drawPath(p, tint, style = stroke)
                drawLine(tint, Offset(w * 0.44f, h * 0.44f), Offset(w * 0.44f, h * 0.68f), strokeWidth = stroke.width, cap = StrokeCap.Square)
                drawLine(tint, Offset(w * 0.56f, h * 0.44f), Offset(w * 0.56f, h * 0.68f), strokeWidth = stroke.width, cap = StrokeCap.Square)
            }
            NavIconKind.RADAR -> {
                drawCircle(tint, radius = w * 0.10f, center = Offset(w * 0.50f, h * 0.54f))
                drawArc(
                    color = tint,
                    startAngle = -145f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(w * 0.28f, h * 0.30f),
                    size = Size(w * 0.44f, h * 0.44f),
                    style = stroke,
                )
                drawArc(
                    color = tint,
                    startAngle = -145f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(w * 0.14f, h * 0.16f),
                    size = Size(w * 0.72f, h * 0.72f),
                    style = stroke,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.54f),
                    end = Offset(w * 0.72f, h * 0.30f),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Square,
                )
            }
            NavIconKind.SETTINGS -> {
                drawCircle(tint, radius = w * 0.15f, center = Offset(w * 0.50f, h * 0.50f), style = stroke)
                val pts = listOf(
                    Offset(w * 0.50f, h * 0.14f) to Offset(w * 0.50f, h * 0.24f),
                    Offset(w * 0.50f, h * 0.76f) to Offset(w * 0.50f, h * 0.86f),
                    Offset(w * 0.14f, h * 0.50f) to Offset(w * 0.24f, h * 0.50f),
                    Offset(w * 0.76f, h * 0.50f) to Offset(w * 0.86f, h * 0.50f),
                    Offset(w * 0.24f, h * 0.24f) to Offset(w * 0.32f, h * 0.32f),
                    Offset(w * 0.68f, h * 0.68f) to Offset(w * 0.76f, h * 0.76f),
                    Offset(w * 0.76f, h * 0.24f) to Offset(w * 0.68f, h * 0.32f),
                    Offset(w * 0.32f, h * 0.68f) to Offset(w * 0.24f, h * 0.76f),
                )
                pts.forEach { (a, b) -> drawLine(tint, a, b, strokeWidth = stroke.width, cap = StrokeCap.Square) }
            }
            NavIconKind.MORPHE -> {
                // M badge inside a rounded frame
                drawRect(tint, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), style = stroke)
                val p = Path().apply {
                    moveTo(w * 0.31f, h * 0.66f)
                    lineTo(w * 0.31f, h * 0.34f)
                    lineTo(w * 0.50f, h * 0.53f)
                    lineTo(w * 0.69f, h * 0.34f)
                    lineTo(w * 0.69f, h * 0.66f)
                }
                drawPath(p, tint, style = stroke)
            }
        }
    }
}

enum class NavIconKind {
    HOME, MORPHE, UPGRADE, FIND, PLAN, UPDATES, RADAR, LAB, BACK, BOOKMARK_OUTLINE, BOOKMARK_FILLED, RECEIPT, SHARE, CLEANER, SETTINGS
}
