package app.handset.store.ui.scanner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.network.HttpClientProvider
import app.handset.store.data.repo.CatalogRepository
import app.handset.store.engine.ApkDownloadManager
import app.handset.store.engine.ApkInsights
import app.handset.store.engine.Bundles
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HardwareSectionHeader
import app.handset.store.ui.components.LedgerHairline
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetIcon
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.NavIconKind
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

private object InspectReportCache {
    val reports = mutableMapOf<String, ApkInsights.Report>()
}

/**
 * Offline APK analyzer dialog showing frameworks, ABIs, 16 KB page alignment,
 * tracker SDKs, permissions, exported components, and signer SHA-256.
 * Third-party GPL-3.0 credits: see NOTICE.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InspectOverlay(
    app: HandsetAppItem,
    repo: CatalogRepository,
    downloader: ApkDownloadManager,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val sounds = LocalHandsetSounds.current
    val scroll = rememberScrollState()
    val cacheKey = "${app.id}|${app.version}|${app.packageName}"

    var phase by remember(cacheKey) {
        mutableStateOf(if (InspectReportCache.reports[cacheKey] != null) "done" else "loading")
    }
    var report by remember(cacheKey) { mutableStateOf(InspectReportCache.reports[cacheKey]) }
    var statusText by remember(cacheKey) { mutableStateOf("Locating package binary…") }
    var progress by remember(cacheKey) { mutableFloatStateOf(0f) }
    var errorMsg by remember(cacheKey) { mutableStateOf("") }
    var retryToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(cacheKey, retryToken) {
        if (InspectReportCache.reports[cacheKey] != null) {
            report = InspectReportCache.reports[cacheKey]
            phase = "done"
            return@LaunchedEffect
        }
        phase = "loading"
        progress = 0f
        errorMsg = ""
        runCatching {
            val file = withContext(Dispatchers.IO) {
                val cached = downloader.findCachedApk(app.id)
                if (cached != null && cached.exists()) {
                    statusText = "Reading cached APK…"
                    return@withContext cached
                }
                val installedPath = app.packageName.takeIf { it.isNotBlank() }?.let { pkg ->
                    runCatching { context.packageManager.getApplicationInfo(pkg, 0).sourceDir }.getOrNull()
                }?.let { File(it) }?.takeIf { it.exists() }
                if (installedPath != null) {
                    statusText = "Reading installed package…"
                    return@withContext installedPath
                }

                statusText = "Resolving release asset…"
                val resolved = repo.resolveBestApk(app).getOrThrow()
                val apkDir = File(context.cacheDir, "apks").apply { mkdirs() }
                val safeName = resolved.assetName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val dest = File(apkDir, "${ApkDownloadManager.cacheKey(app.id)}_$safeName")
                statusText = "Downloading APK to inspect…"
                HttpClientProvider.downloadClient.prepareGet(resolved.downloadUrl).execute { resp ->
                    if (!resp.status.isSuccess()) error("HTTP ${resp.status.value}")
                    val total = resp.contentLength() ?: resolved.sizeBytes
                    val ch = resp.bodyAsChannel()
                    val buf = ByteArray(16 * 1024)
                    var got = 0L
                    FileOutputStream(dest).use { out ->
                        while (!ch.isClosedForRead) {
                            val n = ch.readAvailable(buf, 0, buf.size)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            got += n
                            if (total > 0L) progress = (got.toFloat() / total).coerceIn(0f, 1f)
                        }
                    }
                }
                downloader.refreshLeftoverApkCount()
                dest
            }

            statusText = "Scanning DEX bytecode & ELF alignment…"
            val inspectedFile = withContext(Dispatchers.IO) {
                Bundles.parts(context, file).firstOrNull() ?: file
            }
            val parsed = withContext(Dispatchers.IO) {
                ApkInsights.read(context, inspectedFile)
            } ?: error("APK archive could not be parsed.")

            InspectReportCache.reports[cacheKey] = parsed
            report = parsed
            phase = "done"
            sounds?.chime()
        }.onFailure { err ->
            errorMsg = err.message ?: "Inspection failed"
            phase = "failed"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HandsetColors.BgChassis)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .border(1.dp, HandsetColors.BorderHairline)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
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
            Text("APK INSPECTOR", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
            Spacer(Modifier.width(48.dp))
        }

        AnimatedContent(
            targetState = phase,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "inspectPhase",
        ) { currentPhase ->
            when (currentPhase) {
                "loading" -> Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppIconWell(app = app, sizeDp = 56)
                        Text(app.name.removeSuffix("*"), style = HandsetType.CardTitle, color = HandsetColors.InkPrimary)
                        Text(statusText, style = HandsetType.MonoData, color = HandsetColors.InkSecondary)
                        if (progress > 0f) {
                            LinearProgressIndicator(
                                progress = { progress },
                                color = HandsetColors.SignalOrange,
                                trackColor = HandsetColors.BorderHairline,
                                modifier = Modifier.fillMaxWidth(0.7f),
                            )
                        } else {
                            LinearProgressIndicator(
                                color = HandsetColors.SignalOrange,
                                trackColor = HandsetColors.BorderHairline,
                                modifier = Modifier.fillMaxWidth(0.7f),
                            )
                        }
                    }
                }

                "failed" -> Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("COULD NOT INSPECT PACKAGE", style = HandsetType.Telemetry, color = HandsetColors.DangerLocked)
                        Text(errorMsg, style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                        HardwareKeyButton(
                            label = "RETRY SCAN",
                            tone = HardwareKeyTone.PRIMARY_ORANGE,
                            onClick = { retryToken++ },
                        )
                    }
                }

                else -> report?.let { r ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .padding(bottom = 28.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIconWell(app = app, sizeDp = 48)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.name.removeSuffix("*"), style = HandsetType.CardTitle, color = HandsetColors.InkPrimary)
                                Text(
                                    "${r.packageName.ifBlank { app.packageName }} · ${r.versionName.ifBlank { app.version }}",
                                    style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                                    color = HandsetColors.InkTelemetry,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Summary Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                                .background(HandsetColors.BgSurface)
                                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            InspectMetric("TRACKERS", "${r.trackers.size}", if (r.trackers.isEmpty()) HandsetColors.TrustVerified else HandsetColors.TrustUnofficial)
                            InspectMetric("PERMS", "${r.perms.size}", HandsetColors.InkPrimary)
                            InspectMetric("CLASSES", "${r.classCount}", HandsetColors.InkPrimary)
                            InspectMetric(
                                "16KB PAGE",
                                when (r.pageReady) {
                                    null -> "N/A"
                                    true -> "READY"
                                    false -> "LEGACY"
                                },
                                if (r.pageReady == false) HandsetColors.TrustUnofficial else HandsetColors.TrustVerified,
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        HardwareSectionHeader("EMBEDDED TRACKERS", r.trackers.size, active = r.trackers.isNotEmpty())
                        if (r.trackers.isEmpty()) {
                            Text(
                                "No known advertising, analytics, or attribution tracker SDK signatures found in DEX code.",
                                style = HandsetType.BodySmall,
                                color = HandsetColors.TrustVerified,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        } else {
                            r.trackers.forEach { (name, kind) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(name, style = HandsetType.MonoData, color = HandsetColors.InkPrimary)
                                    Text(kind.uppercase(), style = HandsetType.Telemetry.copy(fontSize = 9.5.sp), color = HandsetColors.TrustUnofficial)
                                }
                                LedgerHairline()
                            }
                        }

                        if (r.frameworks.isNotEmpty() || r.abis.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            HardwareSectionHeader("STACK & ARCHITECTURES", r.frameworks.size + r.abis.size, active = false)
                            FlowRow(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                r.frameworks.forEach { fw ->
                                    HardwareTagChip(fw, HandsetColors.InkPrimary)
                                }
                                r.abis.forEach { abi ->
                                    HardwareTagChip(abi, HandsetColors.SignalOrange)
                                }
                                if (r.debuggable) HardwareTagChip("DEBUGGABLE", HandsetColors.DangerLocked)
                                if (r.debugSigned) HardwareTagChip("DEBUG KEY", HandsetColors.TrustUnofficial)
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        HardwareSectionHeader("SDK & SIGNER TELEMETRY", null, active = false)
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            Text(
                                "Min Android ${ApkInsights.androidName(r.minSdk)} (API ${r.minSdk}) · Target Android ${ApkInsights.androidName(r.targetSdk)} (API ${r.targetSdk})",
                                style = HandsetType.MonoData.copy(fontSize = 11.sp),
                                color = HandsetColors.InkSecondary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "SHA-256: ${r.signer ?: "Unread"}",
                                style = HandsetType.MonoData.copy(fontSize = 10.sp),
                                color = HandsetColors.InkTelemetry,
                            )
                        }

                        if (r.sizes.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            HardwareSectionHeader("SIZE BREAKDOWN", r.sizes.size, active = false)
                            r.sizes.forEach { (group, bytes) ->
                                val mb = String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(group, style = HandsetType.MonoData, color = HandsetColors.InkPrimary)
                                    Text(mb, style = HandsetType.MonoData, color = HandsetColors.InkSecondary)
                                }
                                LedgerHairline()
                            }
                        }

                        if (r.perms.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            HardwareSectionHeader("PERMISSIONS", r.perms.size, active = false)
                            r.perms.take(24).forEach { perm ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        ApkInsights.permLabel(perm.name),
                                        style = HandsetType.BodySmall,
                                        color = HandsetColors.InkPrimary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (perm.isNew) {
                                        Text("NEW", style = HandsetType.Telemetry.copy(fontSize = 9.sp), color = HandsetColors.SignalOrange)
                                    } else if (perm.dangerous) {
                                        Text("SENSITIVE", style = HandsetType.Telemetry.copy(fontSize = 9.sp), color = HandsetColors.TrustUnofficial)
                                    }
                                }
                                LedgerHairline()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = HandsetType.CardTitle.copy(fontWeight = FontWeight.Bold), color = color)
        Text(label, style = HandsetType.Telemetry.copy(fontSize = 9.sp), color = HandsetColors.InkTelemetry)
    }
}

@Composable
private fun HardwareTagChip(text: String, tint: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.KeyRadius))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, style = HandsetType.MonoData.copy(fontSize = 10.5.sp), color = tint)
    }
}
