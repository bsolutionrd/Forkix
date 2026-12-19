package app.handset.store.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.PriceEntry
import app.handset.store.data.model.TrustTier
import app.handset.store.data.repo.ReceiptEngine
import app.handset.store.engine.AppInstallProgress
import app.handset.store.ui.HandsetUiState
import app.handset.store.ui.components.AppIconWell
import app.handset.store.ui.components.HandsetMotion
import app.handset.store.ui.components.HardwareKeyButton
import app.handset.store.ui.components.HardwareKeyTone
import app.handset.store.ui.components.HardwareSectionHeader
import app.handset.store.ui.components.LedProgressMeter
import app.handset.store.ui.components.LocalDockVisible
import app.handset.store.ui.components.bottomHairline
import app.handset.store.ui.components.reveal
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetSoundEvent
import app.handset.store.ui.theme.HandsetType
import app.handset.store.ui.theme.LocalHandsetSounds
import app.handset.store.ui.theme.ScrollTickEffect
import app.handset.store.ui.scanner.QrGenerator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(
    state: HandsetUiState,
    prices: Map<String, PriceEntry>,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onRemoveFromPlan: (String) -> Unit,
    onUndoRemove: () -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onExecutePlan: () -> Unit,
    onReprintReceipt: () -> Unit,
    onOpenScan: () -> Unit,
    onExportObtainium: () -> String,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val sounds = LocalHandsetSounds.current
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HandsetColors.BgChassis),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 14.dp, bottom = 104.dp),
        ) {
            item("header") {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("UPGRADE DRAWER", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
                            Text("$done / $total Swapped", style = HandsetType.ScreenTitle, color = HandsetColors.InkPrimary)
                        }
                        HardwareKeyButton(
                            label = "REPRINT RECEIPT",
                            tone = HardwareKeyTone.DARK_ACTIVE,
                            onClick = onReprintReceipt,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LedProgressMeter(fraction = fraction, complete = allDone)

                    if (allDone) {
                        Spacer(Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                .background(HandsetColors.PaperStock)
                                .padding(14.dp),
                        ) {
                            Text("PHONE UPGRADED · $total/$total COMPLETE", style = HandsetType.ReceiptBody.copy(fontWeight = FontWeight.Bold), color = HandsetColors.PaperInk)
                            Text(
                                if (totalReclaimed > 0) {
                                    "${ReceiptEngine.formatMoney(totalReclaimed, state.currency)}${if (hasOneTime) "" else "/YR"} RECLAIMED."
                                } else {
                                    "Your device is cleaner and quieter."
                                },
                                style = HandsetType.MonoData,
                                color = HandsetColors.PaperInkMuted,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }

            if (rows.isEmpty()) {
                item("empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(HandsetDimens.CardRadius))
                            .background(HandsetColors.BgSurface)
                            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.CardRadius))
                            .padding(16.dp),
                    ) {
                        Text("Your Upgrade Plan is empty", style = HandsetType.CardTitle, color = HandsetColors.InkPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text("Run a 2-second scan or tap + PLAN on any app card.", style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                        Spacer(Modifier.height(12.dp))
                        HardwareKeyButton(
                            label = "SCAN MY PHONE",
                            tone = HardwareKeyTone.PRIMARY_ORANGE,
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 42.dp,
                            onClick = onOpenScan,
                        )
                    }
                }
            } else {
                item("actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HardwareKeyButton(
                            label = "EXECUTE PLAN",
                            tone = HardwareKeyTone.PRIMARY_ORANGE,
                            modifier = Modifier.weight(1.3f),
                            minHeight = 40.dp,
                            onClick = {
                                sounds?.lock()
                                onExecutePlan()
                            },
                        )
                        HardwareKeyButton(
                            label = "SHARE & QR",
                            tone = HardwareKeyTone.DARK_ACTIVE,
                            modifier = Modifier.weight(1f),
                            minHeight = 40.dp,
                            onClick = { showQrModal = true },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (pendingRows.isNotEmpty()) {
                    item("hdr_pending") {
                        HardwareSectionHeader(
                            title = "PENDING SWAPS",
                            count = pendingRows.size,
                            active = true,
                        )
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
                        Spacer(Modifier.height(6.dp))
                        HardwareSectionHeader(
                            title = "COMPLETED",
                            count = completedRows.size,
                            active = false,
                        )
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
                    Spacer(Modifier.height(14.dp))
                    HardwareKeyButton(
                        label = "EXPORT TO OBTAINIUM (JSON)",
                        tone = HardwareKeyTone.MUTED,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        minHeight = 40.dp,
                        onClick = {
                            val json = onExportObtainium()
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            context.startActivity(Intent.createChooser(send, "Export Obtainium Config"))
                            onToast("Prepared Obtainium JSON export")
                        },
                    )
                    Text(
                        text = "Tip: Swipe any row sideways to remove it from your plan.",
                        style = HandsetType.MonoData.copy(fontSize = 10.sp),
                        color = HandsetColors.InkTelemetry,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }

        // 3-Second Floating Undo Banner for Swipe-to-Remove
        AnimatedVisibility(
            visible = state.recentlyRemovedPlan != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = if (LocalDockVisible.current) 86.dp else 18.dp),
        ) {
            state.recentlyRemovedPlan?.let { (_, removedName) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                        .background(HandsetColors.BgElevated)
                        .border(1.dp, HandsetColors.SignalOrange, RoundedCornerShape(HandsetDimens.KeyRadius))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Removed $removedName",
                        style = HandsetType.MonoData,
                        color = HandsetColors.InkPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(10.dp))
                    HardwareKeyButton(
                        label = "UNDO",
                        tone = HardwareKeyTone.DARK_ACTIVE,
                        minHeight = 28.dp,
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
            containerColor = HandsetColors.BgSurface,
            shape = RoundedCornerShape(HandsetDimens.CardRadius),
            title = { Text("Share Upgrade Plan", style = HandsetType.CardTitle, color = HandsetColors.InkPrimary) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Friend opens Handset with this link or scans the thermal QR card.",
                        style = HandsetType.BodySmall,
                        color = HandsetColors.InkSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                            .background(HandsetColors.PaperStock)
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR Code",
                            modifier = Modifier.size(190.dp),
                        )
                        Text(
                            "SCAN TO LOAD $total SWAPS · handset.",
                            style = HandsetType.Telemetry.copy(fontSize = 10.sp),
                            color = HandsetColors.PaperInkMuted,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Handset Plan", shareUri))
                    onToast("Copied handset://plan link")
                    showQrModal = false
                }) {
                    Text("COPY LINK", style = HandsetType.Telemetry, color = HandsetColors.SignalOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQrModal = false }) {
                    Text("CLOSE", style = HandsetType.Telemetry, color = HandsetColors.InkSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun LazyListScope.planLedgerItems(
    rows: List<Pair<HandsetAppItem, Boolean>>,
    isCompletedSection: Boolean,
    state: HandsetUiState,
    prices: Map<String, PriceEntry>,
    onOpenDetail: (HandsetAppItem) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onRemoveFromPlan: (String) -> Unit,
    onInstall: (HandsetAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
) {
    itemsIndexed(rows, key = { _, it -> "plan:${it.first.id}" }) { idx, (app, isDone) ->
        val sounds = LocalHandsetSounds.current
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
                placementSpec = HandsetMotion.defaultSpatial(state.reducedMotion),
            ),
            backgroundContent = {
                if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(HandsetColors.DangerLockedDim)
                            .padding(horizontal = 18.dp),
                        contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                            Alignment.CenterStart
                        } else {
                            Alignment.CenterEnd
                        },
                    ) {
                        Text("REMOVE FROM PLAN", style = HandsetType.Telemetry, color = HandsetColors.DangerLocked)
                    }
                }
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .reveal(idx)
                    .background(if (isDone) HandsetColors.TrustVerifiedRowTint else HandsetColors.BgChassis)
                    .bottomHairline()
                    .clickable {
                        sounds?.play(HandsetSoundEvent.CLICK)
                        onOpenDetail(app)
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                        .background(if (isDone) HandsetColors.TrustVerified else HandsetColors.BgWell)
                        .border(1.5.dp, if (isDone) HandsetColors.TrustVerified else HandsetColors.BorderActive, RoundedCornerShape(HandsetDimens.KeyRadius))
                        .clickable { onToggleCompleted(app.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isDone) Text("✓", style = HandsetType.Telemetry, color = HandsetColors.BgChassis)
                }

                Spacer(Modifier.width(10.dp))
                AppIconWell(app = app, sizeDp = 42, sharedKey = "plan_icon:${app.id}", progress = dl)
                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    if (app.isCurated) {
                        Text(
                            text = "${app.replacesLabel} →",
                            style = HandsetType.MonoData.copy(
                                fontSize = 10.sp,
                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                            color = HandsetColors.InkTelemetry,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = app.name.removeSuffix("*"),
                        style = HandsetType.CardTitle.copy(fontSize = 15.5.sp),
                        color = HandsetColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = when {
                        dl is AppInstallProgress.Downloading && dl.totalBytes > 0L ->
                            "Downloading ${(dl.fraction * 100).toInt()}%…"
                        dl is AppInstallProgress.Downloading ->
                            "Downloading ${String.format("%.1f", dl.downloadedBytes / (1024f * 1024f))} MB…"
                        dl is AppInstallProgress.Failed -> dl.reason
                        isInstalled || dl is AppInstallProgress.Installed -> "Installed on device"
                        savings != null -> ReceiptEngine.formatSavingsInline(savings.amount, state.currency, savings.isOneTime)
                        else -> humanPayoffSubtitle(app)
                    }
                    Text(
                        text = meta,
                        style = HandsetType.MonoData.copy(fontSize = 10.5.sp),
                        color = if (dl is AppInstallProgress.Failed) HandsetColors.DangerLocked else HandsetColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(8.dp))
                if (isCompletedSection && !dl.let { it?.isActiveDownload == true }) {
                    // Compact DONE pill keeps completed rows readable; swipe left to remove
                    HardwareKeyButton(
                        label = "DONE",
                        tone = HardwareKeyTone.DONE_GREEN,
                        horizontalPad = 10.dp,
                        onClick = { onToggleCompleted(app.id) },
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StoreActionPill(
                            isInstalled = isInstalled,
                            progress = dl ?: AppInstallProgress.Idle,
                            compact = true,
                            doneStyleWhenInstalled = true,
                            onInstall = { onInstall(app) },
                            onCancel = { onCancelDownload(app.id) },
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(HandsetDimens.KeyRadius))
                                .background(HandsetColors.BgElevated)
                                .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.KeyRadius))
                                .clickable {
                                    sounds?.tap()
                                    onRemoveFromPlan(app.id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("×", style = HandsetType.CardTitle.copy(fontSize = 14.sp), color = HandsetColors.InkSecondary)
                        }
                    }
                }
            }
        }
    }
}
