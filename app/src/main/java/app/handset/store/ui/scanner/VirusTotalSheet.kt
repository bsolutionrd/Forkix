package app.handset.store.ui.scanner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.repo.CatalogRepository
import app.handset.store.engine.ApkDownloadManager
import app.handset.store.engine.VirusTotalScanner
import app.handset.store.engine.VtResult
import app.handset.store.engine.VtScanTarget
import app.handset.store.engine.VtView
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetHaptics
import app.handset.store.ui.theme.HandsetIcon
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.NavIconKind
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val VT_API_KEY_URL = "https://www.virustotal.com/gui/my-apikey"

@Composable
fun VirusTotalOverlay(
    app: HandsetAppItem,
    savedApiKey: String,
    repo: CatalogRepository,
    downloader: ApkDownloadManager,
    haptics: HandsetHaptics,
    reducedMotion: Boolean,
    onSaveApiKey: (String) -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val sounds = LocalHandsetSounds.current
    val scope = rememberCoroutineScope()

    val target = remember(app.id, app.packageName, app.downloadUrl) {
        VirusTotalScanner.resolveTarget(context, app, downloader)
    }

    var view by remember(savedApiKey.isBlank()) {
        mutableStateOf(if (savedApiKey.isNotBlank()) VtView.READY else VtView.KEY)
    }
    var statusNote by remember { mutableStateOf("Preparing scan...") }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<VtResult?>(null) }
    var errorMsg by remember { mutableStateOf("") }

    BackHandler(enabled = true) { onClose() }

    fun launchScan(activeKey: String) {
        view = VtView.SCANNING
        statusNote = "Starting VirusTotal check..."
        progress = 0.04f
        errorMsg = ""
        result = null
        scope.launch {
            try {
                val res = VirusTotalScanner.scan(
                    context = context,
                    app = app,
                    target = target,
                    apiKey = activeKey,
                    repo = repo,
                ) { msg, pct ->
                    statusNote = msg
                    progress = pct
                }
                result = res
                view = VtView.RESULTS
                if (res.stats.flagged >= 5) {
                    haptics.heavyClick(reducedMotion)
                } else {
                    sounds?.lock()
                }
            } catch (t: Throwable) {
                errorMsg = t.message ?: "VirusTotal scan failed."
                view = VtView.ERROR
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HandsetColors.BgChassis)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
                    .clickable {
                        sounds?.tap()
                        onClose()
                    }
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HandsetIcon(NavIconKind.BACK, HandsetColors.InkPrimary, size = 16.dp)
                Text("BACK", style = HandsetType.Telemetry, color = HandsetColors.InkPrimary)
            }
            Text("VIRUSTOTAL CHECK", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(app.name.removeSuffix("*"), style = HandsetType.ScreenTitle, color = HandsetColors.InkPrimary)
            Text(
                app.packageName.ifBlank { app.author.ifBlank { app.id } },
                style = HandsetType.MonoData,
                color = HandsetColors.InkTelemetry,
            )

            when (view) {
                VtView.KEY -> VtKeySetupCard(
                    initialKey = savedApiKey,
                    onSaveAndContinue = { newKey ->
                        sounds?.tap()
                        onSaveApiKey(newKey)
                        view = VtView.READY
                    },
                    onRemoveKey = {
                        sounds?.tap()
                        onSaveApiKey("")
                    },
                    onOpenKeyPage = {
                        sounds?.tap()
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(VT_API_KEY_URL)))
                        }.onFailure { onToast("Could not open browser") }
                    },
                )

                VtView.READY -> VtReadyCard(
                    target = target,
                    maskedKey = maskApiKey(savedApiKey),
                    onStartScan = {
                        sounds?.tap()
                        launchScan(savedApiKey)
                    },
                    onChangeKey = {
                        sounds?.tap()
                        view = VtView.KEY
                    },
                    onRemoveKey = {
                        sounds?.tap()
                        onSaveApiKey("")
                        view = VtView.KEY
                    },
                )

                VtView.SCANNING -> VtScanningCard(
                    note = statusNote,
                    progress = progress,
                )

                VtView.RESULTS -> result?.let { res ->
                    VtResultsCard(
                        result = res,
                        onCopySha256 = {
                            sounds?.tap()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("SHA-256", res.sha256))
                            onToast("SHA-256 copied")
                        },
                        onOpenPermalink = {
                            sounds?.tap()
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.permalink)))
                            }.onFailure { onToast("Could not open browser") }
                        },
                        onScanAgain = {
                            sounds?.tap()
                            launchScan(savedApiKey)
                        },
                        onClose = {
                            sounds?.tap()
                            onClose()
                        },
                    )
                }

                VtView.ERROR -> VtErrorCard(
                    errorMsg = errorMsg,
                    onRetry = {
                        sounds?.tap()
                        view = if (savedApiKey.isNotBlank()) VtView.READY else VtView.KEY
                    },
                    onEditKey = {
                        sounds?.tap()
                        view = VtView.KEY
                    },
                )
            }
        }
    }
}

private fun maskApiKey(key: String): String {
    val clean = key.trim()
    return if (clean.length > 10) "${clean.take(4)}••••••••${clean.takeLast(4)}" else "••••••••"
}

@Composable
private fun VtKeySetupCard(
    initialKey: String,
    onSaveAndContinue: (String) -> Unit,
    onRemoveKey: () -> Unit,
    onOpenKeyPage: () -> Unit,
) {
    var inputKey by remember(initialKey) { mutableStateOf(initialKey) }
    var reveal by remember { mutableStateOf(false) }
    var localErr by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("CONNECT VIRUSTOTAL (BYOK)", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
        Text(
            "Paste your personal VirusTotal API key. It stays stored on your device only and is sent directly to VirusTotal when you run a scan.",
            style = HandsetType.BodySmall,
            color = HandsetColors.InkSecondary,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(HandsetColors.BgWell)
                .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (inputKey.isEmpty()) {
                    Text(
                        "64-char VirusTotal API key",
                        style = HandsetType.MonoData,
                        color = HandsetColors.InkTelemetry,
                    )
                }
                BasicTextField(
                    value = inputKey,
                    onValueChange = {
                        inputKey = it
                        localErr = ""
                    },
                    singleLine = true,
                    visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    textStyle = HandsetType.MonoData.copy(color = HandsetColors.InkPrimary),
                    cursorBrush = SolidColor(HandsetColors.SignalOrange),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (reveal) "HIDE" else "SHOW",
                style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                color = HandsetColors.SignalOrange,
                modifier = Modifier.clickable { reveal = !reveal },
            )
        }

        if (localErr.isNotEmpty()) {
            Text(localErr, style = HandsetType.BodySmall, color = HandsetColors.DangerLocked)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(HandsetColors.SignalOrange)
                .clickable {
                    val trimmed = inputKey.trim()
                    if (trimmed.length < 16) {
                        localErr = "Paste a valid VirusTotal API key first."
                    } else {
                        onSaveAndContinue(trimmed)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("SAVE KEY & CONTINUE", style = HandsetType.Telemetry, color = HandsetColors.BgChassis)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HandsetColors.BgElevated)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenKeyPage),
                contentAlignment = Alignment.Center,
            ) {
                Text("GET FREE KEY ↗", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkPrimary)
            }
            if (initialKey.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(HandsetColors.DangerLockedDim)
                        .clickable(onClick = onRemoveKey),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("REMOVE SAVED KEY", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.DangerLocked)
                }
            }
        }

        Text(
            "Free VirusTotal keys allow ~4 lookups/minute and upload files only when no existing report matches the APK SHA-256.",
            style = HandsetType.BodySmall.copy(fontSize = 11.5.sp),
            color = HandsetColors.InkTelemetry,
        )
    }
}

@Composable
private fun VtReadyCard(
    target: VtScanTarget,
    maskedKey: String,
    onStartScan: () -> Unit,
    onChangeKey: () -> Unit,
    onRemoveKey: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("READY TO CHECK", style = HandsetType.Telemetry, color = HandsetColors.TrustVerified)
        Text(
            "Computes the APK SHA-256 first and checks existing VirusTotal reports before uploading anything.",
            style = HandsetType.BodySmall,
            color = HandsetColors.InkSecondary,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(HandsetColors.BgWell)
                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(target.label.uppercase(), style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.SignalOrange)
            Text(target.detail, style = HandsetType.MonoData, color = HandsetColors.InkPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(HandsetColors.BgWell)
                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("API KEY", style = HandsetType.Telemetry.copy(fontSize = 9.5.sp), color = HandsetColors.InkTelemetry)
                Text(maskedKey, style = HandsetType.MonoData, color = HandsetColors.InkPrimary)
            }
            Text(
                "CHANGE",
                style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                color = HandsetColors.SignalOrange,
                modifier = Modifier.clickable(onClick = onChangeKey),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(HandsetColors.SignalOrange)
                .clickable(onClick = onStartScan),
            contentAlignment = Alignment.Center,
        ) {
            Text("START VIRUSTOTAL SCAN", style = HandsetType.Telemetry, color = HandsetColors.BgChassis)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clickable(onClick = onRemoveKey),
            contentAlignment = Alignment.Center,
        ) {
            Text("REMOVE SAVED KEY", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.DangerLocked)
        }
    }
}

@Composable
private fun VtScanningCard(note: String, progress: Float) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("SCANNING IN PROGRESS", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
        Text(note, style = HandsetType.CardTitle, color = HandsetColors.InkPrimary)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(HandsetColors.BgWell),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                    .height(10.dp)
                    .background(HandsetColors.SignalOrange),
            )
        }

        Text(
            "${(progress * 100f).roundToInt()}% · Keep this screen open until VirusTotal finishes.",
            style = HandsetType.MonoData,
            color = HandsetColors.InkTelemetry,
        )
    }
}

@Composable
private fun VtResultsCard(
    result: VtResult,
    onCopySha256: () -> Unit,
    onOpenPermalink: () -> Unit,
    onScanAgain: () -> Unit,
    onClose: () -> Unit,
) {
    val st = result.stats
    val total = st.total
    val pct = if (total > 0) (st.flagged * 100f / total).roundToInt() else 0
    val (verdictTitle, verdictSub, verdictColor) = when {
        st.flagged == 0 -> Triple(
            "CLEAN · 0 DETECTIONS",
            "No security engines flagged this APK hash.",
            HandsetColors.TrustVerified,
        )
        st.flagged <= 4 -> Triple(
            "LOW FLAGS (${st.flagged}) · LIKELY FALSE POSITIVE",
            "1 to 4 heuristic flags are common on modified or re-signed community builds.",
            HandsetColors.TrustUnofficial,
        )
        else -> Triple(
            "HIGH CAUTION (${st.flagged} DETECTIONS)",
            "Review the engines below and verify the upstream source before installing.",
            HandsetColors.DangerLocked,
        )
    }
    val detections = result.engines.filter { it.category == "malicious" || it.category == "suspicious" }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, verdictColor.copy(alpha = 0.45f), RoundedCornerShape(HandsetDimens.CardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(verdictTitle, style = HandsetType.Telemetry, color = verdictColor)
        Text(verdictSub, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VtStatTile("FLAGGED", "${st.flagged}", if (st.flagged > 0) HandsetColors.DangerLocked else HandsetColors.TrustVerified, Modifier.weight(1f))
            VtStatTile("CLEAN", "${st.harmless}", HandsetColors.TrustVerified, Modifier.weight(1f))
            VtStatTile("ENGINES", "$total", HandsetColors.InkPrimary, Modifier.weight(1f))
            VtStatTile("RATE", "$pct%", verdictColor, Modifier.weight(1f))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(HandsetColors.BgWell)
                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("HOW TO READ RESULTS", style = HandsetType.Telemetry.copy(fontSize = 9.5.sp), color = HandsetColors.InkTelemetry)
            Text("0 detections: generally clean across engines.", style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
            Text("1 to 4 detections: often heuristic false positives on re-signed builds.", style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
            Text("5+ detections: exercise caution and inspect source code.", style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
        }

        if (detections.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("FLAGGING ENGINES", style = HandsetType.Telemetry.copy(fontSize = 9.5.sp), color = HandsetColors.InkTelemetry)
                detections.take(12).forEach { e ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(HandsetColors.BgElevated)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(e.engine, style = HandsetType.CardTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = HandsetColors.InkPrimary)
                            Text(e.result ?: e.category, style = HandsetType.MonoData.copy(fontSize = 10.sp), color = HandsetColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            e.category.uppercase(),
                            style = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
                            color = if (e.category == "malicious") HandsetColors.DangerLocked else HandsetColors.TrustUnofficial,
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HandsetColors.BgElevated)
                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(8.dp))
                    .clickable(onClick = onCopySha256),
                contentAlignment = Alignment.Center,
            ) {
                Text("COPY SHA-256", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkPrimary)
            }
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HandsetColors.SignalOrange)
                    .clickable(onClick = onOpenPermalink),
                contentAlignment = Alignment.Center,
            ) {
                Text("FULL REPORT ↗", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.BgChassis)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HandsetColors.BgWell)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(8.dp))
                    .clickable(onClick = onScanAgain),
                contentAlignment = Alignment.Center,
            ) {
                Text("SCAN AGAIN", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkPrimary)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HandsetColors.BgWell)
                    .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(8.dp))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text("CLOSE", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkSecondary)
            }
        }
    }
}

@Composable
private fun VtStatTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(HandsetColors.BgWell)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(8.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = HandsetType.CardTitle, color = valueColor)
        Text(label, style = HandsetType.Telemetry.copy(fontSize = 9.sp), color = HandsetColors.InkTelemetry)
    }
}

@Composable
private fun VtErrorCard(
    errorMsg: String,
    onRetry: () -> Unit,
    onEditKey: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.DangerLocked.copy(alpha = 0.5f), RoundedCornerShape(HandsetDimens.CardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("SCAN STOPPED", style = HandsetType.Telemetry, color = HandsetColors.DangerLocked)
        Text(errorMsg, style = HandsetType.BodySmall, color = HandsetColors.InkPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HandsetColors.SignalOrange)
                    .clickable(onClick = onRetry),
                contentAlignment = Alignment.Center,
            ) {
                Text("TRY AGAIN", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.BgChassis)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HandsetColors.BgElevated)
                    .border(1.dp, HandsetColors.BorderActive, RoundedCornerShape(8.dp))
                    .clickable(onClick = onEditKey),
                contentAlignment = Alignment.Center,
            ) {
                Text("CHANGE KEY", style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkPrimary)
            }
        }
    }
}
