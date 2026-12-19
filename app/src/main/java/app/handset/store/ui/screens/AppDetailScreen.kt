package app.handset.store.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.AppTierDetail
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.PriceEntry
import app.handset.store.data.model.TrustTier
import app.handset.store.data.repo.ReceiptEngine
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HardwareSectionHeader
import app.handset.store.ui.components.HorizontalHairline
import app.handset.store.ui.components.WavyDownloadBar
import app.handset.store.ui.components.optimizedImageUrl
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetIcon
import app.handset.store.ui.theme.HandsetSoundEvent
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.NavIconKind
import app.handset.store.ui.theme.PagerScrollTickEffect
import app.handset.store.ui.theme.ScrollTickEffect
import coil3.compose.AsyncImage

@Composable
fun AppDetailScreen(
    app: HandsetAppItem,
    sharedOrigin: String = "app_icon",
    remoteDetail: AppTierDetail?,
    priceEntry: PriceEntry?,
    currency: String,
    inPlan: Boolean,
    bookmarked: Boolean,
    isInstalled: Boolean,
    progress: AppInstallProgress,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onTogglePlan: () -> Unit,
    onInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenVirusTotal: () -> Unit,
    onOpenInspect: () -> Unit,
    onTrackRadar: (() -> Unit)? = null,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val sounds = LocalHandsetSounds.current
    val bodyScroll = rememberScrollState()
    val screenshotsRow = rememberLazyListState()
    ScrollTickEffect(bodyScroll)
    ScrollTickEffect(screenshotsRow)
    val savings = ReceiptEngine.computeSavingsDetail(priceEntry, currency)
    val screenshots = remoteDetail?.screenshots?.takeIf { it.isNotEmpty() } ?: app.screenshots
    val fullDescription = remoteDetail?.description?.takeIf { it.isNotBlank() } ?: app.summary
    var descExpanded by remember(app.id) { mutableStateOf(false) }
    val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
    val hostUrl = remember(app.id, app.repoSlug, app.downloadUrl, app.packageName, remoteDetail?.officialSite) {
        resolveRepoUrl(app, remoteDetail)
    }
    var previewIndex by remember(app.id) { mutableStateOf<Int?>(null) }

    BackHandler(enabled = previewIndex != null) {
        previewIndex = null
    }

    val scrolled = bodyScroll.value > 110
    val topBarBg by animateColorAsState(
        targetValue = if (scrolled) HandsetColors.BgSurface else HandsetColors.BgChassis,
        label = "detailTopBg",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = HandsetColors.BgChassis,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(topBarBg)
                        .statusBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                .clickable(onClick = onBack)
                                .padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HandsetIcon(NavIconKind.BACK, HandsetColors.InkPrimary, size = 16.dp)
                            Text("BACK", style = HandsetType.Telemetry, color = HandsetColors.InkPrimary)
                        }

                        Box(modifier = Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = scrolled,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                Text(
                                    text = app.name.removeSuffix("*"),
                                    style = HandsetType.CardTitle.copy(fontSize = 15.sp),
                                    color = HandsetColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!scrolled) {
                                Text(
                                    text = app.category.label.uppercase(),
                                    style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                                    color = HandsetColors.InkSecondary,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (onTrackRadar != null) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                        .background(HandsetColors.BgSurface)
                                        .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.KeyRadius))
                                        .clickable(onClick = onTrackRadar),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    HandsetIcon(NavIconKind.RADAR, HandsetColors.InkSecondary, size = 15.dp)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                    .background(HandsetColors.BgSurface)
                                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.KeyRadius))
                                    .clickable(onClick = onToggleBookmark),
                                contentAlignment = Alignment.Center,
                            ) {
                                HandsetIcon(
                                    if (bookmarked) NavIconKind.BOOKMARK_FILLED else NavIconKind.BOOKMARK_OUTLINE,
                                    if (bookmarked) HandsetColors.SignalOrange else HandsetColors.InkSecondary,
                                    size = 16.dp,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                    .background(HandsetColors.BgSurface)
                                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.KeyRadius))
                                    .clickable {
                                        val cleanName = app.name.removeSuffix("*")
                                        val shareText = if (app.isCurated) {
                                            "Replace ${app.replacesLabel} with $cleanName via handset://plan/v1=${app.shortCode.ifBlank { app.id }}"
                                        } else {
                                            "Check out $cleanName (${app.packageName}) via handset."
                                        }
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share $cleanName"))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                HandsetIcon(NavIconKind.SHARE, HandsetColors.InkSecondary, size = 15.dp)
                            }
                        }
                    }
                    HorizontalHairline()
                }
            },
            bottomBar = {
                // Bottom action bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = HandsetColors.BgSurface,
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    border = BorderStroke(1.dp, HandsetColors.BorderHairline),
                    shadowElevation = 12.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        InstallActionStrip(
                            app = app,
                            isInstalled = isInstalled,
                            inPlan = inPlan,
                            progress = progress,
                            onInstall = onInstall,
                            onCancelDownload = onCancelDownload,
                            onTogglePlan = onTogglePlan,
                        )
                    }
                }
            },
        ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(bodyScroll)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            // Header with icon and name
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconWell(
                    app = app,
                    sizeDp = 72,
                    sharedKey = "$sharedOrigin:${app.id}",
                    isSharedTarget = true,
                    progress = progress,
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.name.removeSuffix("*"), style = HandsetType.ScreenTitle, color = HandsetColors.InkPrimary)
                    Text(
                        "${app.author.ifBlank { "Open Source" }} · ${app.license}",
                        style = HandsetType.MonoData,
                        color = HandsetColors.InkSecondary,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 4-column summary strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DetailStatCell("VERSION", app.version.ifBlank { "Latest" }.removePrefix("v"), Modifier.weight(1f))
                VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 4.dp), color = HandsetColors.BorderHairline)
                DetailStatCell("SIZE", displayAssetTelemetry(app), Modifier.weight(1f))
                VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 4.dp), color = HandsetColors.BorderHairline)
                DetailStatCell("ABI", primaryAbi.substringBefore('-').uppercase(), Modifier.weight(0.8f))
                VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 4.dp), color = HandsetColors.BorderHairline)
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable {
                            sounds?.tap()
                            onOpenInspect()
                        }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("INSPECT →", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.SignalOrange)
                    Text("APK CODE", style = HandsetType.MonoData.copy(fontSize = 9.5.sp), color = HandsetColors.InkTelemetry)
                }
            }

            if (app.isCurated) {
                Spacer(Modifier.height(14.dp))

                // Replacement banner
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HandsetDimens.WellRadius))
                        .background(HandsetColors.BgSurface)
                        .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.WellRadius))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = app.replacesLabel,
                            style = HandsetType.MonoData.copy(textDecoration = TextDecoration.LineThrough),
                            color = HandsetColors.InkTelemetry,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(" -> ", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                        Text(
                            text = app.name.removeSuffix("*"),
                            style = HandsetType.MonoData.copy(fontWeight = FontWeight.Bold),
                            color = HandsetColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (savings != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(HandsetColors.SignalOrangeDim)
                                    .border(1.dp, HandsetColors.SignalOrange.copy(alpha = 0.4f), RoundedCornerShape(3.dp))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = ReceiptEngine.formatSavingsBadge(savings.amount, currency, savings.isOneTime),
                                    style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
                                    color = Color(0xFFFF7A40),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            Text(
                                text = savings.planBasis,
                                style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                color = HandsetColors.InkTelemetry,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            if (hostUrl != null) {
                Spacer(Modifier.height(12.dp))
                val actionTitle = when {
                    hostUrl.contains("github.com", true) -> "OPEN GITHUB ↗"
                    hostUrl.contains("gitlab.com", true) -> "OPEN GITLAB ↗"
                    hostUrl.contains("codeberg.org", true) -> "OPEN CODEBERG ↗"
                    hostUrl.contains("f-droid.org", true) -> "OPEN F-DROID ↗"
                    else -> "OPEN REPO ↗"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(HandsetDimens.WellRadius))
                        .background(HandsetColors.BgSurface)
                        .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.WellRadius))
                        .clickable {
                            sounds?.tap()
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hostUrl)))
                            }.onFailure {
                                onToast("Could not open $hostUrl")
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = actionTitle,
                        style = HandsetType.Telemetry.copy(fontSize = 11.sp),
                        color = HandsetColors.SignalOrange,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(HandsetDimens.WellRadius))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.WellRadius))
                    .clickable {
                        sounds?.tap()
                        onOpenVirusTotal()
                    }
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SCAN WITH VIRUSTOTAL",
                    style = HandsetType.Telemetry.copy(fontSize = 11.sp),
                    color = HandsetColors.InkPrimary,
                )
                Text(
                    text = "70+ ENGINES →",
                    style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
                    color = HandsetColors.InkTelemetry,
                )
            }

            Spacer(Modifier.height(14.dp))

            if (screenshots.isNotEmpty()) {
                LazyRow(
                    state = screenshotsRow,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                ) {
                    itemsIndexed(screenshots) { idx, url ->
                        var stage by remember(url) { mutableIntStateOf(0) }
                        val proxied = remember(url) { optimizedImageUrl(url, 720, null) }
                        val skeleton = remember { ColorPainter(HandsetColors.BgSurface) }
                        Box(
                            modifier = Modifier
                                .width(150.dp)
                                .height(260.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(HandsetColors.BgSurface)
                                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(10.dp))
                                .clickable { previewIndex = idx },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (stage < 2) {
                                AsyncImage(
                                    model = if (stage == 0) proxied else url,
                                    contentDescription = "${app.name} screenshot ${idx + 1}",
                                    placeholder = skeleton,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    onError = { stage = if (stage == 0 && proxied != url) 1 else 2 },
                                )
                            } else {
                                Text(
                                    "Couldn't load preview",
                                    style = HandsetType.MonoData,
                                    color = HandsetColors.InkTelemetry,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Column(modifier = Modifier.animateContentSize()) {
                Text(
                    text = fullDescription,
                    style = HandsetType.Body,
                    color = HandsetColors.InkPrimary,
                    maxLines = if (descExpanded) Int.MAX_VALUE else 4,
                    overflow = if (descExpanded) TextOverflow.Clip else TextOverflow.Ellipsis,
                )
                if (fullDescription.length > 160) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (descExpanded) "SHOW LESS ↑" else "READ MORE ↓",
                        style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                        color = HandsetColors.SignalOrange,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                sounds?.tap()
                                descExpanded = !descExpanded
                            }
                            .padding(vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // Pros and cons
            Text("PROS & CONS", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(HandsetDimens.WellRadius))
                    .background(HandsetColors.BgWell)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.WellRadius))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row {
                    Text("+", style = HandsetType.MonoData.copy(fontWeight = FontWeight.Bold), color = HandsetColors.TrustVerified)
                    Spacer(Modifier.width(8.dp))
                    Text(app.tradeoffGain, style = HandsetType.BodySmall, color = HandsetColors.InkPrimary)
                }
                Row {
                    Text("−", style = HandsetType.MonoData.copy(fontWeight = FontWeight.Bold), color = HandsetColors.InkSecondary)
                    Spacer(Modifier.width(8.dp))
                    Text(app.tradeoffLoss, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                }
            }

            Spacer(Modifier.height(16.dp))

            // Package metadata
            Text("APP DETAILS", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(10.dp)),
            ) {
                LedgerRow("VERSION", app.version.ifBlank { "Latest" })
                LedgerRow(
                    key = "HOST",
                    value = app.repoSlug.ifBlank { "F-Droid / Official" },
                    actionLabel = "OPEN REPO",
                    onClick = hostUrl?.let { target ->
                        {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                            }.onFailure {
                                onToast("Could not open $target")
                            }
                        }
                    },
                )
                LedgerRow("PACKAGE", app.packageName)
                LedgerRow("DEVICE ABI", primaryAbi)
                LedgerRow(
                    key = "SIGNING SHA-256",
                    value = app.signingFingerprint.ifBlank { "Unpinned (Community)" },
                    onClick = if (app.signingFingerprint.isNotBlank()) {
                        {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", app.signingFingerprint))
                            onToast("Signing fingerprint copied")
                        }
                    } else null,
                )
                LedgerRow("PERMISSIONS", app.permissionsNote, isLast = true)
            }
        }
        }

        // Screenshot gallery viewer
        previewIndex?.let { startIdx ->
            if (screenshots.isNotEmpty()) {
                PreviewLightboxOverlay(
                    screenshots = screenshots,
                    initialIndex = startIdx.coerceIn(0, screenshots.lastIndex),
                    appName = app.name.removeSuffix("*"),
                    onClose = { previewIndex = null },
                )
            }
        }
    }
}

@Composable
private fun PreviewLightboxOverlay(
    screenshots: List<String>,
    initialIndex: Int,
    appName: String,
    onClose: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialIndex) { screenshots.size }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF507080A))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val url = screenshots[page]
            var stage by remember(url) { mutableIntStateOf(0) }
            val proxied = remember(url) { optimizedImageUrl(url, 1440, null) }
            var scale by remember(url) { mutableFloatStateOf(1f) }
            var offset by remember(url) { mutableStateOf(Offset.Zero) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(url) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.2f
                                }
                            },
                        )
                    }
                    .pointerInput(url) {
                        awaitEachGesture {
                            while (true) {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (event.changes.size >= 2 || scale > 1.05f) {
                                    val newScale = (scale * zoom).coerceIn(1f, 3.5f)
                                    scale = newScale
                                    offset = if (newScale > 1.05f) offset + pan else Offset.Zero
                                    event.changes.forEach { it.consume() }
                                }
                                if (event.changes.none { it.pressed }) break
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 64.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (stage < 2) {
                    AsyncImage(
                        model = if (stage == 0) proxied else url,
                        contentDescription = "$appName preview ${page + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y,
                            ),
                        onError = { stage = if (stage == 0 && proxied != url) 1 else 2 },
                    )
                } else {
                    Text(
                        "Failed to load preview ${page + 1}",
                        style = HandsetType.MonoData,
                        color = HandsetColors.InkTelemetry,
                    )
                }
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$appName · ${pagerState.currentPage + 1} / ${screenshots.size}",
                style = HandsetType.Telemetry,
                color = HandsetColors.InkPrimary,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .background(HandsetColors.BgSurface)
                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text("✕ CLOSE", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkPrimary)
            }
        }

        // Page Dots Indicator
        if (screenshots.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(screenshots.size) { idx ->
                    val active = idx == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .size(if (active) 9.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (active) HandsetColors.SignalOrange else HandsetColors.InkTelemetry.copy(alpha = 0.5f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun InstallActionStrip(
    app: HandsetAppItem,
    isInstalled: Boolean,
    inPlan: Boolean,
    progress: AppInstallProgress,
    onInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onTogglePlan: () -> Unit,
) {
    when (progress) {
        is AppInstallProgress.Resolving -> WavyDownloadBar(
            label = "FINDING RELEASE FOR DEVICE ABI…",
            fraction = null,
            onCancel = onCancelDownload,
        )
        is AppInstallProgress.Downloading -> {
            val mbDone = String.format("%.1f", progress.downloadedBytes / (1024f * 1024f))
            val pct = if (progress.totalBytes > 0L) "${(progress.fraction * 100).toInt()}%" else null
            WavyDownloadBar(
                label = "DOWNLOADING · $mbDone MB",
                fraction = if (progress.totalBytes > 0L) progress.fraction else null,
                percentText = pct,
                onCancel = onCancelDownload,
            )
        }
        is AppInstallProgress.VerifyingSignature -> WavyDownloadBar(
            label = "VERIFYING SIGNATURE…",
            fraction = 0.92f,
            percentText = "92%",
            onCancel = null,
        )
        is AppInstallProgress.Installing -> WavyDownloadBar(
            label = "INSTALLING ON DEVICE…",
            fraction = 0.98f,
            percentText = "98%",
            onCancel = null,
        )
        else -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val mainLabel = when {
                        progress is AppInstallProgress.Installed -> "✓ INSTALLED"
                        progress is AppInstallProgress.Failed -> "RETRY INSTALL"
                        isInstalled -> "UPDATE / REINSTALL"
                        else -> "INSTALL · ${displayAssetTelemetry(app).uppercase()}"
                    }
                    HardwareKeyButton(
                        label = mainLabel,
                        tone = if (progress is AppInstallProgress.Installed || isInstalled) {
                            HardwareKeyTone.DONE_GREEN
                        } else {
                            HardwareKeyTone.PRIMARY_ORANGE
                        },
                        modifier = Modifier.weight(1.4f),
                        minHeight = 46.dp,
                        onClick = onInstall,
                    )

                    HardwareKeyButton(
                        label = if (inPlan) "✓ IN PLAN" else "+ PLAN",
                        tone = if (inPlan) HardwareKeyTone.DARK_ACTIVE else HardwareKeyTone.MUTED,
                        modifier = Modifier.weight(0.9f),
                        minHeight = 46.dp,
                        onClick = onTogglePlan,
                    )
                }
                if (progress is AppInstallProgress.Failed) {
                    Spacer(Modifier.height(6.dp))
                    Text(progress.reason, style = HandsetType.MonoData, color = HandsetColors.DangerLocked)
                }
            }
        }
    }
}

@Composable
private fun LedgerRow(
    key: String,
    value: String,
    isLast: Boolean = false,
    actionLabel: String = "COPY",
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(key, style = HandsetType.MonoData.copy(fontSize = 10.5.sp), color = HandsetColors.InkTelemetry)
        Spacer(Modifier.width(12.dp))
        Text(
            text = if (onClick != null) "$value [$actionLabel]" else value,
            style = HandsetType.MonoData.copy(fontSize = 11.sp),
            color = HandsetColors.InkPrimary,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
    if (!isLast) HorizontalHairline()
}

@Composable
private fun DetailStatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = HandsetType.CardTitle.copy(fontSize = 14.sp), color = HandsetColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = HandsetType.Telemetry.copy(fontSize = 9.sp), color = HandsetColors.InkTelemetry)
    }
}

private fun resolveRepoUrl(app: HandsetAppItem, remoteDetail: AppTierDetail?): String? {
    val official = remoteDetail?.officialSite?.trim().orEmpty()
    return when {
        official.startsWith("https://") -> official
        app.downloadUrl.contains("codeberg.org", true) && app.repoSlug.isNotBlank() ->
            "https://codeberg.org/${app.repoSlug}"
        app.downloadUrl.contains("gitlab.com", true) && app.repoSlug.isNotBlank() ->
            "https://gitlab.com/${app.repoSlug}"
        app.repoSlug.isNotBlank() -> "https://github.com/${app.repoSlug}"
        app.packageName.isNotBlank() -> "https://f-droid.org/packages/${app.packageName}"
        else -> null
    }
}
