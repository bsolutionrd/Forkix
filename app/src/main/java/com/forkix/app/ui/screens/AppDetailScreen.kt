package com.forkix.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.data.model.AppTierDetail
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.PriceEntry
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.repo.ReceiptEngine
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.engine.AppUpdateAction
import com.forkix.app.engine.AppUpdateActionResolver
import com.forkix.app.engine.CatalogInstallState
import com.forkix.app.engine.InstallFailureMessages
import com.forkix.app.ui.components.ActionPillVariant
import com.forkix.app.ui.components.AppIconWell
import com.forkix.app.ui.components.IosAppActionPill
import com.forkix.app.ui.components.IosGroupedCard
import com.forkix.app.ui.components.IosGroupedNavigationRow
import com.forkix.app.ui.components.IosLiquidGlassCircleButton
import com.forkix.app.ui.components.IosProgressiveStatusBarBlur
import com.forkix.app.ui.components.WavyDownloadBar
import com.forkix.app.ui.components.optimizedImageUrl
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.LocalAppThemeStyle
import com.forkix.app.ui.theme.LocalForkixSounds
import com.forkix.app.ui.theme.LocalStrings
import com.forkix.app.ui.theme.ScrollTickEffect
import coil3.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

@Composable
fun AppDetailScreen(
    app: ForkixAppItem,
    sharedOrigin: String = "app_icon",
    remoteDetail: AppTierDetail?,
    priceEntry: PriceEntry?,
    currency: String,
    inPlan: Boolean,
    @Suppress("UNUSED_PARAMETER") bookmarked: Boolean,
    isInstalled: Boolean,
    installedVersion: String? = null,
    hasUpdate: Boolean = false,
    signatureMismatch: Boolean = false,
    presentForOtherUser: Boolean = false,
    morpheLocalPatch: Boolean = false,
    progress: AppInstallProgress,
    onBack: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleBookmark: () -> Unit,
    onTogglePlan: () -> Unit,
    onInstall: () -> Unit,
    onOpenApp: () -> Unit = {},
    onSwitchToForkix: () -> Unit = onInstall,
    onIgnoreApp: () -> Unit = {},
    onUninstall: () -> Unit = {},
    onOpenAppInfo: () -> Unit = {},
    onCancelDownload: () -> Unit,
    onOpenVirusTotal: () -> Unit,
    onOpenInspect: () -> Unit,
    onTrackRadar: (() -> Unit)? = null,
    onToast: (String) -> Unit,
    privacyGrade: String? = null,
    verified: Boolean = false,
    reviewsAvailable: Boolean = false,
    reviews: com.forkix.app.data.reviews.ReviewsClient.ReviewsResponse? = null,
    ratingAverage: Double? = null,
    onToggleWish: () -> Unit = onToggleBookmark,
    onShareQr: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onExplainPrivacy: () -> Unit = {},
    onFreezeUpdates: () -> Unit = {},
    onSkipVersion: () -> Unit = {},
    onSubmitReview: (Int, String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val sounds = LocalForkixSounds.current
    val str = LocalStrings.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    ScrollTickEffect(listState)

    val detailBackdrop = rememberLayerBackdrop()
    val detailHaze = rememberHazeState()

    val detailInstallUi = CatalogInstallState.resolveUi(
        installedForCurrentUser = progress is AppInstallProgress.Installed || isInstalled,
        hasUpdate = hasUpdate,
        signatureMismatch = signatureMismatch,
        presentForOtherUser = presentForOtherUser,
        failedReason = (progress as? AppInstallProgress.Failed)?.reason,
        readyToInstall = progress is AppInstallProgress.ReadyToInstall,
    )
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

    val shareApp: () -> Unit = {
        val cleanName = app.name.removeSuffix("*")
        val shareText = buildString {
            if (app.isCurated) {
                append("Reemplaza ${app.replacesLabel} con $cleanName vía forkix://plan/v1=${app.shortCode.ifBlank { app.id }}")
            } else {
                append("Mira $cleanName (${app.packageName}) en FORKIX.")
            }
            if (hostUrl != null) {
                append("\n$hostUrl")
            }
        }
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(share, "Compartir $cleanName"))
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val heroThresholdPx = with(density) { 96.dp.toPx() }
    val showStickyMiniHeader by remember(listState, heroThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > heroThresholdPx
        }
    }
    val miniAlpha by animateFloatAsState(
        targetValue = if (showStickyMiniHeader) 1f else 0f,
        animationSpec = tween(180),
        label = "detailMiniAlpha",
    )
    val miniScale by animateFloatAsState(
        targetValue = if (showStickyMiniHeader) 1f else 0.88f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 500f),
        label = "detailMiniScale",
    )

    val useGlassBlur = LocalAppThemeStyle.current.usesGlassBlur
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (useGlassBlur) {
                        Modifier.hazeSource(detailHaze).layerBackdrop(detailBackdrop)
                    } else {
                        Modifier
                    },
                )
                .background(Color.Black),
            contentPadding = PaddingValues(
                top = statusTop + 62.dp,
                bottom = navBottom + 44.dp,
            ),
        ) {
            // 1. Hero Header matching phone-detail.jpg
            item("detail_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 6.dp, bottom = 18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(114.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .border(0.5.dp, Color(0xFF2C2C2E), RoundedCornerShape(26.dp)),
                        ) {
                            AppIconWell(
                                app = app,
                                sizeDp = 114,
                                sharedKey = "$sharedOrigin:${app.id}",
                                isSharedTarget = true,
                                progress = progress,
                            )
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 114.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = app.name.removeSuffix("*"),
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    lineHeight = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = app.author.ifBlank { app.category.label },
                                    color = ForkixColors.InkSecondary,
                                    fontSize = 15.sp,
                                    lineHeight = 19.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    privacyGrade?.let { PrivacyBadge(it, onClick = onExplainPrivacy) }
                                    if (verified) {
                                        Text("Verificada", color = Color(0xFF30D158), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    ratingAverage?.let {
                                        Text("★ ${"%.1f".format(it)}", color = Color(0xFFFFD60A), fontSize = 12.sp)
                                    }
                                    if (app.sourceLabel.isNotBlank()) {
                                        Text(app.sourceLabel, color = ForkixColors.InkSecondary, fontSize = 12.sp)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val action = detailInstallUi.action
                                    IosAppActionPill(
                                        label = when {
                                            progress is AppInstallProgress.Installing -> "..."
                                            else -> AppUpdateActionResolver.labelEs(action)
                                        },
                                        variant = if (action == AppUpdateAction.OPEN) ActionPillVariant.SECONDARY_GRAY else ActionPillVariant.PRIMARY_BLUE,
                                        progress = progress,
                                        enabled = progress !is AppInstallProgress.Installing,
                                        onClick = {
                                            when (action) {
                                                AppUpdateAction.OPEN -> onOpenApp()
                                                AppUpdateAction.SWITCH_TO_FORKIX -> onSwitchToForkix()
                                                else -> onInstall()
                                            }
                                        },
                                        onCancel = onCancelDownload,
                                    )
                                    val sideCaption = when {
                                        savings != null -> {
                                            val money = ReceiptEngine.formatMoney(savings.amount, currency)
                                            if (savings.isOneTime) "Ahorra $money\nPago único" else "Ahorra $money\nAl año"
                                        }
                                        app.isCurated && app.replacesLabel.isNotBlank() && app.replacesLabel != "Legacy Android App" ->
                                            "Reemplaza\n${app.replacesLabel}"
                                        else -> null
                                    }
                                    if (sideCaption != null) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = sideCaption,
                                            fontSize = 10.sp,
                                            lineHeight = 11.5.sp,
                                            color = ForkixColors.InkSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onShareQr),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share",
                                        tint = ForkixColors.AccentBlue,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Active download progress detail banner when downloading/verifying
                    if (progress.isActiveDownload || progress is AppInstallProgress.Installing || detailInstallUi.showFailureBanner) {
                        Spacer(Modifier.height(14.dp))
                        when (progress) {
                            is AppInstallProgress.Resolving -> WavyDownloadBar(
                                label = "Buscando versión para $primaryAbi...",
                                fraction = null,
                                onCancel = onCancelDownload,
                            )
                            is AppInstallProgress.Downloading -> {
                                val mb = String.format("%.1f", progress.downloadedBytes / (1024f * 1024f))
                                WavyDownloadBar(
                                    label = "Descargando · $mb MB",
                                    fraction = if (progress.totalBytes > 0L) progress.fraction else null,
                                    percentText = if (progress.totalBytes > 0L) "${(progress.fraction * 100).toInt()}%" else null,
                                    onCancel = onCancelDownload,
                                )
                            }
                            is AppInstallProgress.VerifyingSignature -> WavyDownloadBar(
                                label = "Verificando la firma del APK...",
                                fraction = 0.92f,
                                percentText = "92%",
                                onCancel = null,
                            )
                            is AppInstallProgress.Installing -> WavyDownloadBar(
                                label = "Instalando en el teléfono...",
                                fraction = 0.98f,
                                percentText = "98%",
                                onCancel = null,
                            )
                            is AppInstallProgress.Failed -> {
                                if (detailInstallUi.showFailureBanner) Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ForkixColors.DangerLocked.copy(alpha = 0.14f))
                                        .border(0.5.dp, ForkixColors.DangerLocked.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = detailInstallUi.failureMessage.ifBlank { progress.reason },
                                        color = ForkixColors.DangerLocked,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "Copiar",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .clickable {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                val detail = listOf(progress.reason, progress.technicalDetail)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString("\n")
                                                cm?.setPrimaryClip(ClipData.newPlainText("Error", detail))
                                                onToast("Detalles del error copiados")
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }

                    // Secondary pill actions row (Plan, Uninstall, App Info, VirusTotal, Inspect, Source, Radar)
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DetailSecondaryPill(
                            label = if (inPlan) str.inPlanLabel else str.addToPlan,
                            icon = if (inPlan) Icons.Rounded.Check else Icons.Rounded.Add,
                            active = inPlan,
                            onClick = onTogglePlan,
                        )
                        if (isInstalled && app.packageName.isNotBlank()) {
                            DetailSecondaryPill(
                                label = str.btnUninstall,
                                icon = Icons.Rounded.DeleteOutline,
                                onClick = onUninstall,
                            )
                            DetailSecondaryPill(
                                label = str.btnAppInfo,
                                icon = Icons.Rounded.Tune,
                                onClick = onOpenAppInfo,
                            )
                        }
                        DetailSecondaryPill(
                            label = "VirusTotal",
                            icon = Icons.Rounded.Security,
                            onClick = onOpenVirusTotal,
                        )
                        DetailSecondaryPill(
                            label = str.apkInfoLabel,
                            icon = Icons.Rounded.Info,
                            onClick = onOpenInspect,
                        )
                        if (hostUrl != null) {
                            DetailSecondaryPill(
                                label = str.sourceLinkLabel,
                                icon = Icons.Rounded.OpenInNew,
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hostUrl)))
                                    }.onFailure { onToast("No se pudo abrir el enlace") }
                                },
                            )
                        }
                        if (onTrackRadar != null) {
                            DetailSecondaryPill(
                                label = "Radar",
                                icon = Icons.Rounded.Radar,
                                onClick = onTrackRadar,
                            )
                        }
                    }
                }
            }

            // 2. 4-Column Metadata Stats Strip matching phone-detail.jpg (zero invented ratings!)
            item("detail_stats") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(0.5.dp)
                            .background(Color(0xFF2C2C2E)),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 14.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val sizeOrVer = displayAssetTelemetry(app)
                        DetailStatCol(
                            top = str.detailPackageCol,
                            middle = sizeOrVer,
                            bottom = if (sizeOrVer.contains("MB", true)) "Tamaño del APK" else "Versión",
                            modifier = Modifier.weight(1f),
                        )
                        DetailStatVerticalDivider()
                        DetailStatCol(
                            top = str.detailSourceCol,
                            middle = if (app.trustTier == TrustTier.UNOFFICIAL) "Mod" else "FOSS",
                            bottom = if (app.trustTier == TrustTier.UNOFFICIAL) "Comunidad" else "Código abierto",
                            modifier = Modifier.weight(1f),
                        )
                        DetailStatVerticalDivider()
                        DetailStatCol(
                            top = str.detailCategoryCol,
                            middle = app.category.label.take(8),
                            bottom = app.effort.badge.lowercase().replaceFirstChar { it.uppercase() },
                            modifier = Modifier.weight(1f),
                        )
                        DetailStatVerticalDivider()
                        DetailStatCol(
                            top = if (savings != null) "AHORRO" else "ABI",
                            middle = if (savings != null) ReceiptEngine.formatMoney(savings.amount, currency) else primaryAbi.substringBefore('-'),
                            bottom = if (savings != null) {
                                if (savings.isOneTime) "Pago único" else "Al año"
                            } else "Android 8+",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(0.5.dp)
                            .background(Color(0xFF2C2C2E)),
                    )
                }
            }

            // 3. Why Switch (only if curated replacement details exist)
            if (app.isCurated && app.tradeoffGain.isNotBlank()) {
                item("detail_why_switch") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = str.detailWhySwitch,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (app.version.isNotBlank()) app.version else "Latest",
                                color = ForkixColors.InkSecondary,
                                fontSize = 13.5.sp,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = app.tradeoffGain,
                            color = Color(0xFFEBEBF5),
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                        )
                        if (app.tradeoffLoss.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Nota: ${app.tradeoffLoss}",
                                color = ForkixColors.InkSecondary,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                            )
                        }
                    }
                }
            }

            // 4. Preview Screenshot Gallery matching phone-detail.jpg
            if (screenshots.isNotEmpty()) {
                item("detail_preview") {
                    val shotsRowState = rememberLazyListState()
                    ScrollTickEffect(shotsRowState)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .height(0.5.dp)
                                .background(Color(0xFF2C2C2E)),
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = str.detailPreview,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            state = shotsRowState,
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(screenshots) { idx, shotUrl ->
                                var stage by remember(shotUrl) { mutableIntStateOf(0) }
                                val proxied = remember(shotUrl) { optimizedImageUrl(shotUrl, 900, null) }
                                Box(
                                    modifier = Modifier
                                        .size(width = 216.dp, height = 384.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color(0xFF1C1C1E))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                                        .clickable {
                                            sounds?.tap()
                                            previewIndex = idx
                                        },
                                ) {
                                    if (stage < 2) {
                                        AsyncImage(
                                            model = if (stage == 0) proxied else shotUrl,
                                            contentDescription = "Captura ${idx + 1}",
                                            placeholder = ColorPainter(Color(0xFF1C1C1E)),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                            onError = { stage = if (stage == 0 && proxied != shotUrl) 1 else 2 },
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }

            // 5. About / Description
            item("detail_description") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(Color(0xFF2C2C2E)),
                    )
                    Spacer(Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(),
                    ) {
                        Text(
                            text = fullDescription,
                            color = Color(0xFFEBEBF5),
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            maxLines = if (descExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (fullDescription.length > 160) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (descExpanded) "Menos" else "más",
                                color = ForkixColors.AccentBlue,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { descExpanded = !descExpanded },
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }

            // 6. Clean Grouped Information Table
            item("detail_info") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Text(
                        text = str.detailInformation,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(10.dp))
                    val versionDisplay = when {
                        isInstalled && !installedVersion.isNullOrBlank() ->
                            com.forkix.app.engine.VersionLabels.displayLine(
                                installedVersion = installedVersion,
                                catalogVersion = app.version,
                                hasUpdate = hasUpdate,
                            )
                        else -> app.version.ifBlank { "Latest" }
                    }
                    IosGroupedCard(cornerRadius = 18.dp) {
                        IosGroupedNavigationRow(
                            title = "Versión",
                            valueText = versionDisplay,
                            showChevron = false,
                        )
                        IosGroupedNavigationRow(
                            title = "Paquete",
                            valueText = app.packageName.ifBlank { "—" },
                            showChevron = false,
                            onClick = if (app.packageName.isNotBlank()) {
                                {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Paquete", app.packageName))
                                    onToast("ID del paquete copiado")
                                }
                            } else null,
                        )
                        IosGroupedNavigationRow(
                            title = "Host",
                            valueText = app.repoSlug.ifBlank { "Versión oficial" },
                            showChevron = hostUrl != null,
                            onClick = hostUrl?.let { target ->
                                {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                                    }.onFailure { onToast("No se pudo abrir $target") }
                                }
                            },
                        )
                        IosGroupedNavigationRow(
                            title = "Firma SHA-256",
                            valueText = if (app.signingFingerprint.isBlank()) "Comunidad" else app.signingFingerprint.take(12) + "…",
                            showChevron = false,
                            onClick = if (app.signingFingerprint.isNotBlank()) {
                                {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", app.signingFingerprint))
                                    onToast("Huella de firma copiada")
                                }
                            } else null,
                        )
                        IosGroupedNavigationRow(
                            title = "Permisos",
                            valueText = app.permissionsNote,
                            showChevron = false,
                            showDivider = false,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onToggleWish) { Text(if (bookmarked) "Quitar de deseos" else "Agregar a deseos") }
                        TextButton(onClick = onOpenHistory) { Text("Versiones") }
                    }
                    if (detailInstallUi.showOtherSourceBanner) {
                        Text(
                            text = if (morpheLocalPatch) {
                                "Instalada desde otra fuente. Esta copia de Morphe está firmada con la clave local de Morphe Manager, distinta de la del catálogo de FORKIX. Puedes actualizarla volviendo a parchear desde Morphe Manager, o cambiar a la versión de FORKIX. Para cambiar hay que desinstalar la actual y puedes perder sus datos."
                            } else {
                                "Instalada desde otra fuente. La firma no coincide con la versión de FORKIX, así que Android no puede actualizarla encima."
                            },
                            color = ForkixColors.SignalOrange,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (detailInstallUi.showOtherUserBanner) {
                        Text(
                            text = InstallFailureMessages.OTHER_USER,
                            color = ForkixColors.SignalOrange,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onFreezeUpdates) { Text("Congelar versión") }
                        TextButton(onClick = onSkipVersion) { Text("Saltar esta versión") }
                    }
                    if (detailInstallUi.showOtherSourceBanner) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onSwitchToForkix) { Text("Cambiar a la versión de FORKIX") }
                            TextButton(onClick = onIgnoreApp) { Text("Ignorar esta app") }
                        }
                    }
                    ReviewsSection(
                        available = reviewsAvailable,
                        summary = reviews,
                        onSubmit = onSubmitReview,
                    )
                }
            }
        }

        // Progressive top status blur
        IosProgressiveStatusBarBlur(
            hazeState = detailHaze,
            modifier = Modifier.align(Alignment.TopCenter),
            extraHeightBelowStatusBar = 48.dp,
        )

        // Sticky Floating Glass Back Button + Mini Hero Header
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                .height(44.dp),
        ) {
            IosLiquidGlassCircleButton(
                onClick = onBack,
                backdrop = detailBackdrop,
                size = 40.dp,
                contentDescription = "Back",
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (showStickyMiniHeader || miniAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer {
                            alpha = miniAlpha
                            scaleX = miniScale
                            scaleY = miniScale
                        }
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(0.5.dp, Color(0xFF2C2C2E), RoundedCornerShape(8.dp))
                        .clickable(enabled = showStickyMiniHeader) {
                            scope.launch { listState.animateScrollToItem(0) }
                        },
                ) {
                    AppIconWell(app = app, sizeDp = 32, progress = null)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .graphicsLayer {
                            alpha = miniAlpha
                            scaleX = miniScale
                            scaleY = miniScale
                        },
                ) {
                    val stickyAction = detailInstallUi.action
                    IosAppActionPill(
                        label = when {
                            progress is AppInstallProgress.Installing -> "..."
                            else -> AppUpdateActionResolver.labelEs(stickyAction)
                        },
                        variant = if (stickyAction == AppUpdateAction.OPEN) ActionPillVariant.SECONDARY_GRAY else ActionPillVariant.PRIMARY_BLUE,
                        progress = progress,
                        enabled = progress !is AppInstallProgress.Installing,
                        onClick = {
                            when (stickyAction) {
                                AppUpdateAction.OPEN -> onOpenApp()
                                AppUpdateAction.SWITCH_TO_FORKIX -> onSwitchToForkix()
                                else -> onInstall()
                            }
                        },
                        onCancel = onCancelDownload,
                    )
                }
            }
        }

        // Screenshot Fullscreen Lightbox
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
private fun DetailSecondaryPill(
    label: String,
    icon: ImageVector,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val sounds = LocalForkixSounds.current
    val bg = if (active) ForkixColors.AccentBlue else Color(0xFF2C2C2E)
    val fg = if (active) Color.White else Color.White.copy(alpha = 0.90f)
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable {
                sounds?.tap()
                onClick()
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun DetailStatCol(
    top: String,
    middle: String,
    bottom: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = top,
            color = Color(0xFF636366),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = middle,
            color = Color(0xFFAEAEB2),
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = bottom,
            color = ForkixColors.InkSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DetailStatVerticalDivider() {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .fillMaxHeight(0.68f)
            .background(Color(0xFF2C2C2E)),
    )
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
            .background(Color.Black.copy(alpha = 0.96f))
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
                                } else scale = 2.2f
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
                                    val ns = (scale * zoom).coerceIn(1f, 3.5f)
                                    scale = ns
                                    offset = if (ns > 1.05f) offset + pan else Offset.Zero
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
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$appName · ${pagerState.currentPage + 1} / ${screenshots.size}",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            IosLiquidGlassCircleButton(
                onClick = onClose,
                size = 36.dp,
                contentDescription = "Cerrar",
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun resolveRepoUrl(app: ForkixAppItem, remoteDetail: AppTierDetail?): String? {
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
