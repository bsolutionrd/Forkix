package com.forkix.app.ui.components

import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixDimens
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalForkixSounds
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import java.util.Collections

private val deadImages: MutableSet<String> = Collections.synchronizedSet(HashSet())
private val PLAY_SIZE_TAIL = Regex("=[^/?#]+$")
private val IconSkeletonPainter by lazy(LazyThreadSafetyMode.NONE) { ColorPainter(ForkixColors.BgWell) }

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
    fallbackTextColor: Color = ForkixColors.SignalOrange,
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
            contentScale = ContentScale.Fit,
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
    app: ForkixAppItem,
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
                .background(ForkixColors.BgElevated),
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
                    color = ForkixColors.SignalOrange,
                    trackColor = ForkixColors.BorderHairline,
                )
            } else {
                CircularWavyProgressIndicator(
                    progress = { animFrac },
                    modifier = Modifier.fillMaxSize(),
                    color = ForkixColors.SignalOrange,
                    trackColor = ForkixColors.BorderHairline,
                )
            }
        }
    }
}

@Composable
private fun MonogramGlyph(name: String, color: Color = ForkixColors.SignalOrange) {
    Text(
        text = name.take(1).uppercase(),
        style = ForkixType.CardTitle,
        color = color,
    )
}

@Composable
fun HorizontalHairline(color: Color = ForkixColors.BorderHairline) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(color),
    )
}

@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 38.dp,
    badgeCount: Int = 0,
    content: @Composable BoxScope.() -> Unit,
) {
    IosLiquidGlassCircleButton(
        onClick = onClick,
        modifier = modifier,
        size = sizeDp,
        badgeCount = badgeCount,
        content = content,
    )
}

@Composable
fun LargeScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                leading()
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                val titleSize = when {
                    title.length >= 14 -> 26.sp
                    title.length >= 11 -> 30.sp
                    else -> 34.sp
                }
                Text(
                    text = title,
                    style = ForkixType.HeroTotal.copy(
                        fontSize = titleSize,
                        lineHeight = (titleSize.value + 6f).sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    ),
                    color = ForkixColors.InkPrimary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    softWrap = false,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = ForkixType.BodySmall.copy(fontSize = 13.5.sp),
                        color = ForkixColors.InkSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}
