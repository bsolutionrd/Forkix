package app.handset.store.ui.components

import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetType
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import java.util.Collections

private val deadImages: MutableSet<String> = Collections.synchronizedSet(HashSet())
private val PLAY_SIZE_TAIL = Regex("=[^/?#]+$")
private val IconSkeletonPainter by lazy(LazyThreadSafetyMode.NONE) { ColorPainter(HandsetColors.BgWell) }

/**
 * Rewrites remote icon URLs to request lightweight 256px WebP thumbnails where supported.
 */
fun optimizedImageUrl(url: String?, width: Int? = 256, height: Int? = 256): String {
    if (url.isNullOrBlank()) return ""
    if (url.startsWith("data:") || url.startsWith("file:") || url.startsWith("/")) return url
    if ("googleusercontent.com" in url || "ggpht.com" in url) {
        val base = if (PLAY_SIZE_TAIL.containsMatchIn(url)) url.replace(PLAY_SIZE_TAIL, "") else url
        val dims = listOfNotNull(width?.let { "w$it" }, height?.let { "h$it" }).ifEmpty { listOf("w256", "h256") }
        return "$base=${dims.joinToString("-")}-rw"
    }
    val q = if (width != null && width <= 256) 68 else 90
    return buildString {
        append("https://wsrv.nl/?url=${Uri.encode(url)}&output=webp&q=$q&l=1&maxage=31d&n=-1")
        width?.let { append("&w=$it") }
        height?.let { append("&h=$it") }
    }
}

@Composable
fun FastRemoteIcon(
    url: String,
    name: String,
    iconSize: Dp,
    cornerRadius: Dp = 7.dp,
    fallbackTextColor: Color = HandsetColors.SignalOrange,
) {
    var stage by remember(url) { mutableIntStateOf(if (url.isBlank() || url in deadImages) 2 else 0) }
    val proxied = remember(url) { optimizedImageUrl(url, 256, 256) }
    val ctx = LocalContext.current

    if (stage < 2) {
        // Shared 256px cache key so list, carousel, and detail screens reuse decoded icons
        val req = remember(ctx, url, proxied, stage) {
            ImageRequest.Builder(ctx)
                .data(if (stage == 0) proxied else url)
                .size(256, 256)
                .precision(Precision.INEXACT)
                .build()
        }
        AsyncImage(
            model = req,
            contentDescription = name,
            placeholder = IconSkeletonPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(iconSize)
                .clip(RoundedCornerShape(cornerRadius)),
            onError = {
                if (stage == 0 && proxied == url) {
                    deadImages += url
                    stage = 2
                } else {
                    val next = stage + 1
                    if (next >= 2) deadImages += url
                    stage = next
                }
            },
        )
    } else {
        MonogramGlyph(name = name, color = fallbackTextColor)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppIconWell(
    app: HandsetAppItem,
    sizeDp: Int = 44,
    sharedKey: String? = null,
    isSharedTarget: Boolean = false,
    progress: AppInstallProgress? = null,
) {
    val activeDl = progress?.isActiveDownload == true || progress is AppInstallProgress.Installing
    val calm = LocalReducedMotion.current
    var everDl by remember(app.id) { mutableStateOf(activeDl) }
    if (activeDl && !everDl) everDl = true

    val inset = if (calm || !everDl) {
        if (activeDl) (sizeDp * 0.16f).dp else 0.dp
    } else {
        animateDpAsState(
            targetValue = if (activeDl) (sizeDp * 0.16f).dp else 0.dp,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "iconInset",
        ).value
    }
    val roundPct = if (calm || !everDl) {
        if (activeDl) 50 else 22
    } else {
        animateIntAsState(
            targetValue = if (activeDl) 50 else 22,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "iconRound",
        ).value
    }
    val corner = (sizeDp * roundPct / 100f).dp

    Box(
        modifier = Modifier
            .sharedAppIcon(sharedKey, isTarget = isSharedTarget)
            .size(sizeDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size((sizeDp.dp - inset * 2).coerceAtLeast(16.dp))
                .clip(RoundedCornerShape(corner))
                .background(HandsetColors.BgElevated),
            contentAlignment = Alignment.Center,
        ) {
            FastRemoteIcon(
                url = app.iconUrl,
                name = app.name,
                iconSize = (sizeDp.dp - inset * 2).coerceAtLeast(16.dp),
                cornerRadius = corner,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(corner)),
            )
        }
        if (activeDl) {
            val rawFrac = when (progress) {
                is AppInstallProgress.Downloading -> if (progress.totalBytes > 0L) progress.fraction else 0f
                is AppInstallProgress.VerifyingSignature -> 0.92f
                is AppInstallProgress.Installing -> 0.98f
                else -> 0f
            }
            val animFrac by animateFloatAsState(
                targetValue = rawFrac.coerceIn(0f, 1f),
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "iconWavyRing",
            )
            if (rawFrac <= 0f) {
                CircularWavyProgressIndicator(
                    modifier = Modifier.fillMaxSize(),
                    color = HandsetColors.SignalOrange,
                    trackColor = HandsetColors.BorderHairline,
                )
            } else {
                CircularWavyProgressIndicator(
                    progress = { animFrac },
                    modifier = Modifier.fillMaxSize(),
                    color = HandsetColors.SignalOrange,
                    trackColor = HandsetColors.BorderHairline,
                )
            }
        }
    }
}

@Composable
private fun MonogramGlyph(name: String, color: Color = HandsetColors.SignalOrange) {
    Text(
        text = name.take(1).uppercase(),
        style = HandsetType.CardTitle,
        color = color,
    )
}

@Composable
fun HorizontalHairline(color: Color = HandsetColors.BorderHairline) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color),
    )
}
