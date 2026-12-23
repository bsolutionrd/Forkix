package com.forkix.app.ui.scanner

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
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.repo.CatalogRepository
import com.forkix.app.engine.ApkDownloadManager
import com.forkix.app.engine.VirusTotalScanner
import com.forkix.app.engine.VtResult
import com.forkix.app.engine.VtScanTarget
import com.forkix.app.engine.VtView
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixDimens
import com.forkix.app.ui.theme.ForkixHaptics
import com.forkix.app.ui.theme.ForkixIcon
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalForkixSounds
import com.forkix.app.ui.theme.NavIconKind
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val VT_API_KEY_URL = "https://www.virustotal.com/gui/my-apikey"

@Composable
fun VirusTotalOverlay(
    app: ForkixAppItem,
    savedApiKey: String,
    repo: CatalogRepository,
    downloader: ApkDownloadManager,
    haptics: ForkixHaptics,
    reducedMotion: Boolean,
    onSaveApiKey: (String) -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val sounds = LocalForkixSounds.current
    val scope = rememberCoroutineScope()

    val target = remember(app.id, app.packageName, app.downloadUrl) {
        VirusTotalScanner.resolveTarget(context, app, downloader)
    }

    var view by remember(savedApiKey.isBlank()) {
        mutableStateOf(if (savedApiKey.isNotBlank()) VtView.READY else VtView.KEY)
    }
    var statusNote by remember { mutableStateOf("Preparando el análisis...") }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<VtResult?>(null) }
    var errorMsg by remember { mutableStateOf("") }

    BackHandler(enabled = true) { onClose() }

    fun launchScan(activeKey: String) {
        view = VtView.SCANNING
        statusNote = "Iniciando el análisis de VirusTotal..."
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
                errorMsg = t.message ?: "El análisis de VirusTotal falló."
                view = VtView.ERROR
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ForkixColors.BgChassis)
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
                    .clip(RoundedCornerShape(ForkixDimens.BadgeRadius))
                    .clickable {
                        sounds?.tap()
                        onClose()
                    }
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ForkixIcon(NavIconKind.BACK, ForkixColors.InkPrimary, size = 16.dp)
                Text("ATRÁS", style = ForkixType.Telemetry, color = ForkixColors.InkPrimary)
            }
            Text("ANÁLISIS DE VIRUSTOTAL", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(app.name.removeSuffix("*"), style = ForkixType.ScreenTitle, color = ForkixColors.InkPrimary)
            Text(
                app.packageName.ifBlank { app.author.ifBlank { app.id } },
                style = ForkixType.MonoData,
                color = ForkixColors.InkTelemetry,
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
                        }.onFailure { onToast("No se pudo abrir el navegador") }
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
                            onToast("SHA-256 copiado")
                        },
                        onOpenPermalink = {
                            sounds?.tap()
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.permalink)))
                            }.onFailure { onToast("No se pudo abrir el navegador") }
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
            .clip(RoundedCornerShape(ForkixDimens.CardRadius))
            .background(ForkixColors.BgSurface)
            .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(ForkixDimens.CardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("CONECTAR VIRUSTOTAL", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
        Text(
            "Pega tu clave API personal de VirusTotal. Se guarda solo en tu dispositivo y se envía directamente a VirusTotal cuando ejecutas un análisis.",
            style = ForkixType.BodySmall,
            color = ForkixColors.InkSecondary,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ForkixColors.BgWell)
                .border(1.dp, ForkixColors.BorderActive, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (inputKey.isEmpty()) {
                    Text(
                        "Clave API de VirusTotal de 64 caracteres",
                        style = ForkixType.MonoData,
                        color = ForkixColors.InkTelemetry,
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
                    textStyle = ForkixType.MonoData.copy(color = ForkixColors.InkPrimary),
                    cursorBrush = SolidColor(ForkixColors.SignalOrange),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (reveal) "OCULTAR" else "MOSTRAR",
                style = ForkixType.Telemetry.copy(fontSize = 10.sp),
                color = ForkixColors.SignalOrange,
                modifier = Modifier.clickable { reveal = !reveal },
            )
        }

        if (localErr.isNotEmpty()) {
            Text(localErr, style = ForkixType.BodySmall, color = ForkixColors.DangerLocked)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ForkixColors.SignalOrange)
                .clickable {
                    val trimmed = inputKey.trim()
                    if (trimmed.length < 16) {
                        localErr = "Pega primero una clave API válida de VirusTotal."
                    } else {
                        onSaveAndContinue(trimmed)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("GUARDAR CLAVE Y CONTINUAR", style = ForkixType.Telemetry, color = ForkixColors.BgChassis)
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
                    .background(ForkixColors.BgElevated)
                    .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenKeyPage),
                contentAlignment = Alignment.Center,
            ) {
                Text("OBTENER CLAVE GRATIS ↗", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.InkPrimary)
            }
            if (initialKey.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ForkixColors.DangerLockedDim)
                        .clickable(onClick = onRemoveKey),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("QUITAR CLAVE GUARDADA", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.DangerLocked)
                }
            }
        }

        Text(
            "Las claves gratuitas de VirusTotal permiten unas 4 consultas por minuto y solo suben el archivo si no hay un informe previo con el SHA-256 del APK.",
            style = ForkixType.BodySmall.copy(fontSize = 11.5.sp),
            color = ForkixColors.InkTelemetry,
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
            .clip(RoundedCornerShape(ForkixDimens.CardRadius))
            .background(ForkixColors.BgSurface)
            .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(ForkixDimens.CardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("LISTO PARA ANALIZAR", style = ForkixType.Telemetry, color = ForkixColors.TrustVerified)
        Text(
            "Primero calcula el SHA-256 del APK y consulta informes existentes de VirusTotal antes de subir nada.",
            style = ForkixType.BodySmall,
            color = ForkixColors.InkSecondary,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ForkixColors.BgWell)
                .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(target.label.uppercase(), style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.SignalOrange)
            Text(target.detail, style = ForkixType.MonoData, color = ForkixColors.InkPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ForkixColors.BgWell)
                .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("CLAVE API", style = ForkixType.Telemetry.copy(fontSize = 9.5.sp), color = ForkixColors.InkTelemetry)
                Text(maskedKey, style = ForkixType.MonoData, color = ForkixColors.InkPrimary)
            }
            Text(
                "CAMBIAR",
                style = ForkixType.Telemetry.copy(fontSize = 10.sp),
                color = ForkixColors.SignalOrange,
                modifier = Modifier.clickable(onClick = onChangeKey),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ForkixColors.SignalOrange)
                .clickable(onClick = onStartScan),
            contentAlignment = Alignment.Center,
        ) {
            Text("INICIAR ANÁLISIS DE VIRUSTOTAL", style = ForkixType.Telemetry, color = ForkixColors.BgChassis)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clickable(onClick = onRemoveKey),
            contentAlignment = Alignment.Center,
        ) {
            Text("QUITAR CLAVE GUARDADA", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.DangerLocked)
        }
    }
}

@Composable
private fun VtScanningCard(note: String, progress: Float) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ForkixDimens.CardRadius))
            .background(ForkixColors.BgSurface)
            .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(ForkixDimens.CardRadius))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("ANÁLISIS EN CURSO", style = ForkixType.Telemetry, color = ForkixColors.SignalOrange)
        Text(note, style = ForkixType.CardTitle, color = ForkixColors.InkPrimary)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(ForkixColors.BgWell),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                    .height(10.dp)
                    .background(ForkixColors.SignalOrange),
            )
        }

        Text(
            "${(progress * 100f).roundToInt()}% · Mantén esta pantalla abierta hasta que VirusTotal termine.",
            style = ForkixType.MonoData,
            color = ForkixColors.InkTelemetry,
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
            "LIMPIO · 0 DETECCIONES",
            "Ningún motor de seguridad marcó el hash de este APK.",
            ForkixColors.TrustVerified,
        )
        st.flagged <= 4 -> Triple(
            "POCAS MARCAS (${st.flagged}) · PROBABLE FALSO POSITIVO",
            "De 1 a 4 marcas heurísticas son habituales en compilaciones modificadas o refirmadas por la comunidad.",
            ForkixColors.TrustUnofficial,
        )
        else -> Triple(
            "MUCHA PRECAUCIÓN (${st.flagged} DETECCIONES)",
            "Revisa los motores de abajo y verifica el origen antes de instalar.",
            ForkixColors.DangerLocked,
        )
    }
    val detections = result.engines.filter { it.category == "malicious" || it.category == "suspicious" }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ForkixDimens.CardRadius))
            .background(ForkixColors.BgSurface)
            .border(1.dp, verdictColor.copy(alpha = 0.45f), RoundedCornerShape(ForkixDimens.CardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(verdictTitle, style = ForkixType.Telemetry, color = verdictColor)
        Text(verdictSub, style = ForkixType.BodySmall, color = ForkixColors.InkSecondary)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VtStatTile("MARCADOS", "${st.flagged}", if (st.flagged > 0) ForkixColors.DangerLocked else ForkixColors.TrustVerified, Modifier.weight(1f))
            VtStatTile("LIMPIOS", "${st.harmless}", ForkixColors.TrustVerified, Modifier.weight(1f))
            VtStatTile("MOTORES", "$total", ForkixColors.InkPrimary, Modifier.weight(1f))
            VtStatTile("TASA", "$pct%", verdictColor, Modifier.weight(1f))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ForkixColors.BgWell)
                .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("CÓMO LEER LOS RESULTADOS", style = ForkixType.Telemetry.copy(fontSize = 9.5.sp), color = ForkixColors.InkTelemetry)
            Text("0 detecciones: en general, limpio en todos los motores.", style = ForkixType.BodySmall, color = ForkixColors.InkSecondary)
            Text("1 a 4 detecciones: a menudo son falsos positivos heurísticos en compilaciones refirmadas.", style = ForkixType.BodySmall, color = ForkixColors.InkSecondary)
            Text("5 o más detecciones: extrema precaución e inspecciona el código fuente.", style = ForkixType.BodySmall, color = ForkixColors.InkSecondary)
        }

        if (detections.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("MOTORES QUE MARCARON", style = ForkixType.Telemetry.copy(fontSize = 9.5.sp), color = ForkixColors.InkTelemetry)
                detections.take(12).forEach { e ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(ForkixColors.BgElevated)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(e.engine, style = ForkixType.CardTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), color = ForkixColors.InkPrimary)
                            Text(e.result ?: e.category, style = ForkixType.MonoData.copy(fontSize = 10.sp), color = ForkixColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            e.category.uppercase(),
                            style = ForkixType.Telemetry.copy(fontSize = 9.5.sp),
                            color = if (e.category == "malicious") ForkixColors.DangerLocked else ForkixColors.TrustUnofficial,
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
                    .background(ForkixColors.BgElevated)
                    .border(1.dp, ForkixColors.BorderActive, RoundedCornerShape(8.dp))
                    .clickable(onClick = onCopySha256),
                contentAlignment = Alignment.Center,
            ) {
                Text("COPIAR SHA-256", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.InkPrimary)
            }
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ForkixColors.SignalOrange)
                    .clickable(onClick = onOpenPermalink),
                contentAlignment = Alignment.Center,
            ) {
                Text("INFORME COMPLETO ↗", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.BgChassis)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ForkixColors.BgWell)
                    .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(8.dp))
                    .clickable(onClick = onScanAgain),
                contentAlignment = Alignment.Center,
            ) {
                Text("ANALIZAR DE NUEVO", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.InkPrimary)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ForkixColors.BgWell)
                    .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(8.dp))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text("CERRAR", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.InkSecondary)
            }
        }
    }
}

@Composable
private fun VtStatTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ForkixColors.BgWell)
            .border(1.dp, ForkixColors.BorderHairline, RoundedCornerShape(8.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = ForkixType.CardTitle, color = valueColor)
        Text(label, style = ForkixType.Telemetry.copy(fontSize = 9.sp), color = ForkixColors.InkTelemetry)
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
            .clip(RoundedCornerShape(ForkixDimens.CardRadius))
            .background(ForkixColors.BgSurface)
            .border(1.dp, ForkixColors.DangerLocked.copy(alpha = 0.5f), RoundedCornerShape(ForkixDimens.CardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("ANÁLISIS DETENIDO", style = ForkixType.Telemetry, color = ForkixColors.DangerLocked)
        Text(errorMsg, style = ForkixType.BodySmall, color = ForkixColors.InkPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ForkixColors.SignalOrange)
                    .clickable(onClick = onRetry),
                contentAlignment = Alignment.Center,
            ) {
                Text("REINTENTAR", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.BgChassis)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ForkixColors.BgElevated)
                    .border(1.dp, ForkixColors.BorderActive, RoundedCornerShape(8.dp))
                    .clickable(onClick = onEditKey),
                contentAlignment = Alignment.Center,
            ) {
                Text("CAMBIAR CLAVE", style = ForkixType.Telemetry.copy(fontSize = 10.sp), color = ForkixColors.InkPrimary)
            }
        }
    }
}
