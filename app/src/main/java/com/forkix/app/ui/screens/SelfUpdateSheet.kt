package com.forkix.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.BuildConfig
import com.forkix.app.data.model.SelfUpdatePrompt
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.engine.SelfUpdateSupport
import com.forkix.app.ui.components.HardwareKeyButton
import com.forkix.app.ui.components.HardwareKeyTone
import com.forkix.app.ui.theme.ForkixType
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelfUpdateSheet(
    prompt: SelfUpdatePrompt,
    progress: AppInstallProgress,
    onUpdateNow: () -> Unit,
    onRetry: () -> Unit,
    onLater: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val changelog = prompt.changelogItems.ifEmpty {
        SelfUpdateSupport.changelogItems(prompt.releaseNotes)
    }
    val failed = progress as? AppInstallProgress.Failed
    val errorText = prompt.errorMessage ?: failed?.reason
    val busy = progress.isActiveDownload ||
        progress is AppInstallProgress.Installing ||
        progress is AppInstallProgress.ReadyToInstall

    ModalBottomSheet(
        onDismissRequest = onLater,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Actualización de FORKIX disponible",
                style = ForkixType.ScreenTitle.copy(fontSize = 22.sp),
                color = colors.onSurface,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Instalada: v${SelfUpdateSupport.normalizeVersion(BuildConfig.VERSION_NAME)} → Nueva: v${SelfUpdateSupport.normalizeVersion(prompt.latestVersion)}",
                    style = ForkixType.MonoData.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryContainer,
                )
            }

            Text(
                text = "Novedades",
                style = ForkixType.CardTitle.copy(fontSize = 16.sp),
                color = colors.onSurface,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainerHigh)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (changelog.isEmpty()) {
                    Text(
                        text = "Hay una versión nueva de FORKIX. Toca Actualizar ahora para descargarla e instalarla desde la app.",
                        style = ForkixType.BodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    changelog.forEach { item ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text("•", color = colors.primary, style = ForkixType.BodySmall)
                            Text(
                                text = item,
                                style = ForkixType.BodySmall,
                                color = colors.onSurface,
                            )
                        }
                    }
                }
            }

            if (!errorText.isNullOrBlank() && !busy) {
                Text(
                    text = errorText,
                    style = ForkixType.BodySmall,
                    color = colors.error,
                )
            }

            when {
                progress is AppInstallProgress.Downloading -> {
                    val downloadedMb = progress.downloadedBytes / (1024f * 1024f)
                    val totalMb = if (progress.totalBytes > 0L) {
                        progress.totalBytes / (1024f * 1024f)
                    } else {
                        0f
                    }
                    val percent = if (progress.totalBytes > 0L) {
                        (progress.fraction * 100f).toInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { if (progress.totalBytes > 0L) progress.fraction else 0f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = colors.primary,
                            trackColor = colors.surfaceContainerHighest,
                        )
                        val sizeLabel = if (progress.totalBytes > 0L) {
                            val speed = com.forkix.app.engine.ApkHttpDownloader.formatSpeed(progress.bytesPerSecond)
                            val eta = com.forkix.app.engine.ApkHttpDownloader.formatEta(progress.etaSeconds)
                            buildString {
                                append(String.format(Locale.US, "%d%% · %.1f / %.1f MB", percent, downloadedMb, totalMb))
                                if (speed.isNotBlank()) append(" · ").append(speed)
                                if (eta.isNotBlank()) append(" · ").append(eta)
                            }
                        } else {
                            String.format(Locale.US, "%.1f MB descargados", downloadedMb)
                        }
                        Text(
                            text = "Descargando FORKIX-release.apk · $sizeLabel",
                            style = ForkixType.MonoData,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                progress is AppInstallProgress.Resolving || progress is AppInstallProgress.VerifyingSignature -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = colors.primary,
                            trackColor = colors.surfaceContainerHighest,
                        )
                        Text(
                            text = if (progress is AppInstallProgress.VerifyingSignature) {
                                "Verificando el APK…"
                            } else {
                                "Preparando la descarga…"
                            },
                            style = ForkixType.MonoData,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                progress is AppInstallProgress.Installing || progress is AppInstallProgress.ReadyToInstall -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = colors.primary,
                            trackColor = colors.surfaceContainerHighest,
                        )
                        Text(
                            text = "Instalando FORKIX…",
                            style = ForkixType.MonoData,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HardwareKeyButton(
                            label = "Más tarde",
                            tone = HardwareKeyTone.MUTED,
                            modifier = Modifier.weight(1f),
                            minHeight = 44.dp,
                            onClick = onLater,
                        )
                        HardwareKeyButton(
                            label = if (!errorText.isNullOrBlank()) "Reintentar" else "Actualizar ahora",
                            tone = HardwareKeyTone.PRIMARY_ORANGE,
                            modifier = Modifier.weight(1.4f),
                            minHeight = 44.dp,
                            onClick = if (!errorText.isNullOrBlank()) onRetry else onUpdateNow,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
