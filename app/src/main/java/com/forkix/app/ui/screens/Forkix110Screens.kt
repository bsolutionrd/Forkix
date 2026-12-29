package com.forkix.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.data.discover.DiscoverFeed
import com.forkix.app.data.local.FdroidRepoEntity
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.reviews.ReviewsClient
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.engine.AppVersionEntry
import com.forkix.app.engine.InstalledAppPrivacy
import com.forkix.app.engine.PrivacyScore
import com.forkix.app.ui.ForkixUiState
import com.forkix.app.ui.components.AppIconWell
import com.forkix.app.ui.theme.ForkixColors
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun PrivacyBadge(
    grade: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = when (grade) {
        "A", "B" -> Color(0xFF30D158)
        "C", "D" -> Color(0xFFFF9F0A)
        else -> Color(0xFFFF453A)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.18f))
            .border(0.5.dp, color.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = grade, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun DiscoverScreen(
    state: ForkixUiState,
    feed: DiscoverFeed,
    onBack: () -> Unit,
    onOpenDetail: (ForkixAppItem) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        ScreenTopBar(title = "Descubrir", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            val recent = feed.recentlyAdded.mapNotNull { id -> state.appsById[id] }
                .ifEmpty { state.allApps.take(8) }
            item {
                Text(
                    "Recién llegadas",
                    color = colors.onBackground,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recent, key = { it.id }) { app ->
                        MiniAppCard(app) { onOpenDetail(app) }
                    }
                }
            }
            feed.collections.forEach { collection ->
                val apps = collection.appIds.mapNotNull { state.appsById[it] }
                item {
                    Text(
                        collection.title,
                        color = colors.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp),
                    )
                    Text(
                        collection.subtitle,
                        color = ForkixColors.InkSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
                items(apps, key = { "${collection.id}:${it.id}" }) { app ->
                    SimpleAppRow(app, state, onOpenDetail)
                }
            }
        }
    }
}

@Composable
fun WishlistScreen(
    state: ForkixUiState,
    onBack: () -> Unit,
    onOpenDetail: (ForkixAppItem) -> Unit,
    onToggleWish: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val apps = state.bookmarks.mapNotNull { state.appsById[it] }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        ScreenTopBar(title = "Mis deseos", onBack = onBack)
        if (apps.isEmpty()) {
            Text(
                "Todavía no guardaste apps. Toca el corazón en una ficha para agregarlas.",
                color = ForkixColors.InkSecondary,
                modifier = Modifier.padding(20.dp),
            )
        } else {
            LazyColumn {
                items(apps, key = { it.id }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDetail(app) }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconWell(app = app, sizeDp = 48)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.name.removeSuffix("*"), color = colors.onBackground, fontWeight = FontWeight.Medium)
                            Text(app.version, color = ForkixColors.InkSecondary, fontSize = 12.sp)
                        }
                        Icon(
                            Icons.Rounded.Favorite,
                            contentDescription = "Quitar de deseos",
                            tint = Color(0xFFFF375F),
                            modifier = Modifier.clickable { onToggleWish(app.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExternalScanScreen(
    items: List<Pair<InstalledAppPrivacy, ForkixAppItem?>>,
    scanning: Boolean,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onOpenDetail: (ForkixAppItem) -> Unit,
    onAddPlan: (ForkixAppItem) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        ScreenTopBar(title = "Apps fuera de FORKIX", onBack = onBack)
        Text(
            "Analiza rastreadores y permisos de las apps del teléfono y sugiere alternativas libres del catálogo.",
            color = ForkixColors.InkSecondary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        TextButton(onClick = onScan, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(if (scanning) "Analizando…" else "Escanear teléfono")
        }
        LazyColumn {
            items(items, key = { it.first.packageName }) { (info, alt) ->
                Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(info.label, color = colors.onBackground, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        PrivacyBadge(info.privacy.label, onClick = {})
                    }
                    Text(
                        "${info.trackerCount} rastreadores · ${info.privacy.sensitivePermissionCount} permisos sensibles",
                        color = ForkixColors.InkSecondary,
                        fontSize = 12.sp,
                    )
                    if (alt != null) {
                        Text(
                            "Alternativa: ${alt.name.removeSuffix("*")}",
                            color = colors.primary,
                            modifier = Modifier.clickable { onOpenDetail(alt) }.padding(top = 4.dp),
                        )
                        TextButton(onClick = { onAddPlan(alt) }) { Text("Agregar al plan") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(
    version: String,
    items: List<String>,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Novedades de FORKIX $version", color = colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            items.forEach { line ->
                Text("• $line", color = colors.onSurface, modifier = Modifier.padding(vertical = 4.dp))
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Entendido") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareQrSheet(
    title: String,
    deepLink: String,
    webLink: String,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bitmap = remember(deepLink) { qrBitmap(deepLink, 640) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(12.dp))
            if (bitmap != null) {
                Image(bitmap.asImageBitmap(), contentDescription = "Código QR", modifier = Modifier.size(220.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(deepLink, color = colors.primary, fontSize = 13.sp)
            Text(webLink, color = ForkixColors.InkSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionHistorySheet(
    appName: String,
    versions: List<AppVersionEntry>,
    loading: Boolean,
    onInstall: (AppVersionEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text("Versiones de $appName", color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
                "Instalar una versión anterior puede pedir desinstalar la app si Android no deja bajar de versión.",
                color = ForkixColors.InkSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            if (loading) Text("Cargando historial…", color = ForkixColors.InkSecondary)
            versions.take(20).forEach { entry ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(entry.versionTag, color = colors.onSurface, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onInstall(entry) }) { Text("Instalar") }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun ReviewsSection(
    available: Boolean,
    summary: ReviewsClient.ReviewsResponse?,
    onSubmit: (Int, String) -> Unit,
) {
    if (!available) return
    val colors = MaterialTheme.colorScheme
    var stars by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Reseñas", color = colors.onBackground, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        val avg = summary?.average ?: 0.0
        val count = summary?.count ?: 0
        Text(
            if (count == 0) "Sé la primera persona en opinar" else "★ ${"%.1f".format(avg)} · $count reseñas",
            color = ForkixColors.InkSecondary,
        )
        Row(Modifier.padding(vertical = 8.dp)) {
            (1..5).forEach { value ->
                Text(
                    if (value <= stars) "★" else "☆",
                    color = Color(0xFFFFD60A),
                    fontSize = 22.sp,
                    modifier = Modifier.clickable { stars = value }.padding(end = 4.dp),
                )
            }
        }
        BasicTextField(
            value = comment,
            onValueChange = { if (it.length <= 280) comment = it },
            textStyle = androidx.compose.ui.text.TextStyle(color = colors.onBackground, fontSize = 14.sp),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainer)
                .padding(12.dp),
            decorationBox = { inner ->
                if (comment.isBlank()) Text("Comentario corto", color = ForkixColors.InkSecondary)
                inner()
            },
        )
        TextButton(onClick = { onSubmit(stars, comment) }) { Text("Publicar reseña") }
        summary?.reviews?.take(8)?.forEach { review ->
            Text("★ ${review.stars}  ${review.comment}", color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp))
        }
    }
}

@Composable
fun FdroidReposPanel(
    repos: List<FdroidRepoEntity>,
    onAdd: (String, String) -> Unit,
    onToggle: (FdroidRepoEntity) -> Unit,
    onRemove: (FdroidRepoEntity) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
        Text("Repositorios F-Droid", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        BasicTextField(
            value = url,
            onValueChange = { url = it },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(10.dp)).padding(10.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = MaterialTheme.colorScheme.onBackground),
            decorationBox = { inner -> if (url.isBlank()) Text("URL del repo", color = ForkixColors.InkSecondary); inner() },
        )
        BasicTextField(
            value = fingerprint,
            onValueChange = { fingerprint = it },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(10.dp)).padding(10.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = MaterialTheme.colorScheme.onBackground),
            decorationBox = { inner -> if (fingerprint.isBlank()) Text("Huella (opcional)", color = ForkixColors.InkSecondary); inner() },
        )
        TextButton(onClick = { onAdd(url, fingerprint); url = ""; fingerprint = "" }) { Text("Agregar repositorio") }
        repos.forEach { repo ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(repo.name, color = MaterialTheme.colorScheme.onBackground)
                    Text("${repo.appCount} apps · ${if (repo.enabled) "activo" else "pausado"}", color = ForkixColors.InkSecondary, fontSize = 12.sp)
                }
                TextButton(onClick = { onToggle(repo) }) { Text(if (repo.enabled) "Pausar" else "Activar") }
                TextButton(onClick = { onRemove(repo) }) { Text("Quitar") }
            }
        }
    }
}

@Composable
fun BatchQueueBar(
    selectedCount: Int,
    queue: List<Pair<String, AppInstallProgress>>,
    onInstallSelected: () -> Unit,
    onClear: () -> Unit,
) {
    if (selectedCount == 0 && queue.isEmpty()) return
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$selectedCount seleccionadas", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
            TextButton(onClick = onClear) { Text("Limpiar") }
            TextButton(onClick = onInstallSelected) { Text("Instalar en lote") }
        }
        queue.forEach { (name, progress) ->
            val label = when (progress) {
                is AppInstallProgress.Downloading -> "Descargando ${(progress.fraction * 100).toInt()}%"
                AppInstallProgress.Installing -> "Instalando"
                AppInstallProgress.Installed -> "Lista"
                is AppInstallProgress.Failed -> progress.reason
                else -> "En cola"
            }
            Text("$name · $label", fontSize = 12.sp, color = ForkixColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PermissionWarningDialog(
    appName: String,
    permissions: List<String>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permisos nuevos") },
        text = { Text("$appName pide permisos sensibles nuevos:\n${permissions.joinToString("\n") { it.substringAfterLast('.') }}") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Actualizar igual") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun RestoreBatchDialog(
    count: Int,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Copia restaurada") },
        text = { Text("Se restauraron los ajustes. Hay $count apps de la copia que puedes instalar en lote.") },
        confirmButton = { TextButton(onClick = onInstall) { Text("Instalar en lote") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Ahora no") } },
    )
}

@Composable
private fun ScreenTopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Volver",
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onBack).padding(8.dp),
        )
        Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniAppCard(app: ForkixAppItem, onClick: () -> Unit) {
    Column(
        Modifier
            .width(92.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIconWell(app = app, sizeDp = 64)
        Text(app.name.removeSuffix("*"), maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun SimpleAppRow(app: ForkixAppItem, state: ForkixUiState, onOpenDetail: (ForkixAppItem) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpenDetail(app) }.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconWell(app = app, sizeDp = 48)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name.removeSuffix("*"), color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Medium)
            val rating = state.ratings[app.id]
            val extra = buildString {
                if (app.sourceLabel.isNotBlank()) append(app.sourceLabel)
                if (rating != null && rating.count > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("★ ${"%.1f".format(rating.average)}")
                }
            }
            if (extra.isNotBlank()) Text(extra, color = ForkixColors.InkSecondary, fontSize = 12.sp)
        }
        state.privacyGrades[app.id]?.let { PrivacyBadge(it, onClick = {}) }
        Icon(
            if (app.id in state.bookmarks) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = null,
            tint = if (app.id in state.bookmarks) Color(0xFFFF375F) else ForkixColors.InkSecondary,
        )
    }
}

fun qrBitmap(text: String, size: Int): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) {
        for (y in 0 until size) {
            bmp.setPixel(x, y, if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
        }
    }
    bmp
}.getOrNull()
