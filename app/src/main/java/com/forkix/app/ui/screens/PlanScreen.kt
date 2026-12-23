package com.forkix.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.PriceEntry
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.repo.ReceiptEngine
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.ui.ForkixUiState
import com.forkix.app.ui.components.ActionPillVariant
import com.forkix.app.ui.components.AppIconWell
import com.forkix.app.ui.components.ForkixMotion
import com.forkix.app.ui.components.IosAppActionPill
import com.forkix.app.ui.components.IosGroupedCard
import com.forkix.app.ui.components.IosLiquidGlassCircleButton
import com.forkix.app.ui.components.IosProgressiveStatusBarBlur
import com.forkix.app.ui.components.LargeScreenHeader
import com.forkix.app.ui.components.LedProgressMeter
import com.forkix.app.ui.components.LocalDockVisible
import com.forkix.app.ui.components.LocalHazeState
import com.forkix.app.ui.scanner.QrGenerator
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalForkixSounds
import com.forkix.app.ui.theme.LocalStrings
import com.forkix.app.ui.theme.ScrollTickEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(
    state: ForkixUiState,
    prices: Map<String, PriceEntry>,
    onOpenDetail: (ForkixAppItem) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onRemoveFromPlan: (String) -> Unit,
    onUndoRemove: () -> Unit,
    onInstall: (ForkixAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onExecutePlan: () -> Unit,
    onCancelAllDownloads: () -> Unit = {},
    onReprintReceipt: () -> Unit,
    onOpenScan: () -> Unit,
    onExportObtainium: () -> String,
    onToast: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val sounds = LocalForkixSounds.current
    val str = LocalStrings.current
    val listState = rememberLazyListState()
    ScrollTickEffect(listState)
    val rows = state.planApps
    val pendingRows = remember(rows) { rows.filter { !it.second } }
    val completedRows = remember(rows) { rows.filter { it.second } }
    val total = state.planTotalCount
    val done = state.planCompletedCount
    val fraction = state.planProgressFraction
    val allDone = total > 0 && done == total

    var showQrModal by remember { mutableStateOf(false) }

    val savingsPairs = rows.map { (app, _) ->
        if (!state.includeUnofficialInTotal && app.trustTier == TrustTier.UNOFFICIAL) null
        else ReceiptEngine.computeSavingsDetail(app.savingsKey?.let { prices[it] }, state.currency)
    }
    val totalReclaimed = savingsPairs.sumOf { it?.amount ?: 0.0 }
    val hasOneTime = savingsPairs.any { it?.isOneTime == true && it.amount > 0.0 }
    val activeDownloadCount = remember(rows, state.downloadStates) {
        rows.count { (app, _) ->
            val prog = state.downloadStates[app.id]
            prog != null && (prog.isActiveDownload || prog is AppInstallProgress.Installing)
        }
    }

    val showStatusBlur by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }
    val screenHaze = LocalHazeState.current ?: rememberHazeState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(screenHaze),
            contentPadding = PaddingValues(bottom = 128.dp),
        ) {
            item("header") {
                LargeScreenHeader(
                    title = str.tabPlan,
                    subtitle = "$done / $total ${str.planSwappedLabel}",
                    actions = {
                        if (rows.isNotEmpty()) {
                            IosLiquidGlassCircleButton(
                                onClick = { showQrModal = true },
                                size = 38.dp,
                                contentDescription = "Compartir QR",
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            IosLiquidGlassCircleButton(
                                onClick = onReprintReceipt,
                                size = 38.dp,
                                contentDescription = str.printReceipt,
                            ) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = ForkixColors.AccentBlue, modifier = Modifier.size(18.dp))
                            }
                        }
                        IosLiquidGlassCircleButton(
                            onClick = onOpenSettings,
                            size = 38.dp,
                            contentDescription = "Ajustes",
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                    },
                )
            }

            if (rows.isEmpty()) {
                item("empty") {
                    IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = str.planEmptyTitle,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = str.planEmptyBody,
                                color = ForkixColors.InkSecondary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                            )
                            Spacer(Modifier.height(14.dp))
                            IosAppActionPill(
                                label = str.scanTitle,
                                variant = ActionPillVariant.PRIMARY_BLUE,
                                onClick = onOpenScan,
                            )
                        }
                    }
                }
            } else {
                item("summary_card") {
                    IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (allDone) "TODOS LOS REEMPLAZOS COMPLETOS" else "PROGRESO",
                                        color = if (allDone) ForkixColors.TrustVerified else ForkixColors.AccentBlue,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.4.sp,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (totalReclaimed > 0) {
                                            "${ReceiptEngine.formatMoney(totalReclaimed, state.currency)}${if (hasOneTime) "" else "/año"} de ahorro estimado"
                                        } else {
                                            "$done de $total reemplazos instalados"
                                        },
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                if (activeDownloadCount > 0) {
                                    IosAppActionPill(
                                        label = "Detener ($activeDownloadCount)",
                                        variant = ActionPillVariant.MUTED,
                                        onClick = {
                                            sounds?.tap()
                                            onCancelAllDownloads()
                                        },
                                    )
                                } else {
                                    IosAppActionPill(
                                        label = if (allDone) str.btnDone else str.executePlan,
                                        variant = if (allDone) ActionPillVariant.DONE_GREEN else ActionPillVariant.PRIMARY_BLUE,
                                        enabled = !allDone,
                                        onClick = {
                                            sounds?.lock()
                                            onExecutePlan()
                                        },
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            LedProgressMeter(fraction = fraction, complete = allDone)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }

                if (pendingRows.isNotEmpty()) {
                    item("hdr_pending") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = str.pendingSwapsTitle,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            )
                            Text("${pendingRows.size}", color = ForkixColors.InkSecondary, fontSize = 14.sp)
                        }
                    }
                    planLedgerItems(
                        rows = pendingRows,
                        isCompletedSection = false,
                        state = state,
                        prices = prices,
                        onOpenDetail = onOpenDetail,
                        onToggleCompleted = onToggleCompleted,
                        onRemoveFromPlan = onRemoveFromPlan,
                        onInstall = onInstall,
                        onCancelDownload = onCancelDownload,
                    )
                }

                if (completedRows.isNotEmpty()) {
                    item("hdr_completed") {
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Completado",
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            )
                            Text("${completedRows.size}", color = ForkixColors.InkSecondary, fontSize = 14.sp)
                        }
                    }
                    planLedgerItems(
                        rows = completedRows,
                        isCompletedSection = true,
                        state = state,
                        prices = prices,
                        onOpenDetail = onOpenDetail,
                        onToggleCompleted = onToggleCompleted,
                        onRemoveFromPlan = onRemoveFromPlan,
                        onInstall = onInstall,
                        onCancelDownload = onCancelDownload,
                    )
                }

                item("export_obtainium") {
                    Spacer(Modifier.height(18.dp))
                    IosGroupedCard(
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .clickable {
                                val json = onExportObtainium()
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                context.startActivity(Intent.createChooser(send, "Exportar configuración de Obtainium"))
                                onToast("Exportación JSON de Obtainium preparada")
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Exportar a Obtainium (JSON)", color = ForkixColors.AccentBlue, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                            Text("↗", color = ForkixColors.AccentBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        text = "Desliza una fila hacia el lado para quitarla del plan.",
                        color = ForkixColors.InkTelemetry,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }
            }
        }

        if (showStatusBlur) {
            IosProgressiveStatusBarBlur(
                hazeState = screenHaze,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        AnimatedVisibility(
            visible = state.recentlyRemovedPlan != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 18.dp, end = 18.dp, bottom = if (LocalDockVisible.current) 96.dp else 20.dp),
        ) {
            state.recentlyRemovedPlan?.let { (_, removedName) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color(0xFF2C2C2E))
                        .border(0.5.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Se quitó $removedName",
                        color = Color.White,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(10.dp))
                    IosAppActionPill(
                        label = "Deshacer",
                        variant = ActionPillVariant.PRIMARY_BLUE,
                        onClick = onUndoRemove,
                    )
                }
            }
        }
    }

    if (showQrModal) {
        val shareUri = ReceiptEngine.encodeShareUri(rows.map { it.first })
        val qrBitmap = remember(shareUri) { QrGenerator.createThermalQrBitmap(shareUri, 480) }
        AlertDialog(
            onDismissRequest = { showQrModal = false },
            containerColor = Color(0xFF1C1C1E),
            shape = RoundedCornerShape(22.dp),
            title = { Text("Compartir plan de reemplazo", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Tu contacto abre FORKIX con este enlace o escanea el código QR.",
                        color = ForkixColors.InkSecondary,
                        fontSize = 13.5.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(ForkixColors.PaperStock)
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR Code",
                            modifier = Modifier.size(190.dp),
                        )
                        Text(
                            "ESCANEA PARA CARGAR $total REEMPLAZOS · FORKIX",
                            style = ForkixType.Telemetry.copy(fontSize = 10.sp),
                            color = ForkixColors.PaperInkMuted,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Plan FORKIX", shareUri))
                    onToast("Enlace forkix://plan copiado")
                    showQrModal = false
                }) {
                    Text("Copiar enlace", color = ForkixColors.AccentBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQrModal = false }) {
                    Text("Cerrar", color = ForkixColors.InkSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun LazyListScope.planLedgerItems(
    rows: List<Pair<ForkixAppItem, Boolean>>,
    isCompletedSection: Boolean,
    state: ForkixUiState,
    prices: Map<String, PriceEntry>,
    onOpenDetail: (ForkixAppItem) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onRemoveFromPlan: (String) -> Unit,
    onInstall: (ForkixAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
) {
    itemsIndexed(rows, key = { _, it -> "plan:${it.first.id}" }) { idx, (app, isDone) ->
        val sounds = LocalForkixSounds.current
        val savings = ReceiptEngine.computeSavingsDetail(app.savingsKey?.let { prices[it] }, state.currency)
        val dl = state.downloadStates[app.id]
        val isInstalled = app.packageName in state.installedPackageNames

        val currentOnRemove by rememberUpdatedState(onRemoveFromPlan)
        val dismissState = rememberSwipeToDismissBoxState()

        LaunchedEffect(dismissState.currentValue, app.id) {
            if (dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd ||
                dismissState.currentValue == SwipeToDismissBoxValue.EndToStart
            ) {
                currentOnRemove(app.id)
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
        }

        SwipeToDismissBox(
            state = dismissState,
            modifier = Modifier.animateItem(
                fadeInSpec = null,
                fadeOutSpec = null,
                placementSpec = ForkixMotion.defaultSpatial(state.reducedMotion),
            ),
            backgroundContent = {
                if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ForkixColors.DangerLockedDim)
                            .padding(horizontal = 20.dp),
                        contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                    ) {
                        Text("Quitar", color = ForkixColors.DangerLocked, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .clickable {
                        sounds?.tap()
                        onOpenDetail(app)
                    }
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .drawBehind {
                        if (idx < rows.lastIndex) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.10f),
                                start = Offset(102.dp.toPx(), size.height + 10.dp.toPx()),
                                end = Offset(size.width, size.height + 10.dp.toPx()),
                                strokeWidth = 0.5.dp.toPx(),
                            )
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isDone) ForkixColors.TrustVerified else Color.Transparent)
                        .border(1.5.dp, if (isDone) ForkixColors.TrustVerified else ForkixColors.InkTelemetry, CircleShape)
                        .clickable { onToggleCompleted(app.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isDone) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }

                Spacer(Modifier.width(12.dp))
                AppIconWell(app = app, sizeDp = 50, sharedKey = "plan:${app.id}", progress = dl)
                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.name.removeSuffix("*"),
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = when {
                        dl is AppInstallProgress.Downloading && dl.totalBytes > 0L ->
                            "Descargando ${(dl.fraction * 100).toInt()}%…"
                        dl is AppInstallProgress.Failed -> dl.reason
                        app.isCurated -> "Reemplaza a ${app.replacesLabel}"
                        savings != null -> ReceiptEngine.formatSavingsInline(savings.amount, state.currency, savings.isOneTime)
                        else -> humanPayoffSubtitle(app)
                    }
                    Text(
                        text = meta,
                        color = if (dl is AppInstallProgress.Failed) ForkixColors.DangerLocked else ForkixColors.InkSecondary,
                        fontSize = 13.sp,
                        textDecoration = if (isDone && app.isCurated) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(10.dp))
                if (isCompletedSection && dl?.isActiveDownload != true) {
                    IosAppActionPill(
                        label = LocalStrings.current.btnDone,
                        variant = ActionPillVariant.DONE_GREEN,
                        onClick = { onToggleCompleted(app.id) },
                    )
                } else {
                    StoreActionPill(
                        isInstalled = isInstalled,
                        progress = dl ?: AppInstallProgress.Idle,
                        packageName = app.packageName,
                        doneStyleWhenInstalled = true,
                        onInstall = { onInstall(app) },
                        onCancel = { onCancelDownload(app.id) },
                    )
                }
            }
        }
    }
}
