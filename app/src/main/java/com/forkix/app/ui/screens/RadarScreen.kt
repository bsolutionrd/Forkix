package com.forkix.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.data.local.RadarRepoEntity
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.radar.RadarDiscoveryPreset
import com.forkix.app.engine.AppInstallProgress
import com.forkix.app.ui.ForkixUiState
import com.forkix.app.ui.components.ActionPillVariant
import com.forkix.app.ui.components.AppIconWell
import com.forkix.app.ui.components.IosAppActionPill
import com.forkix.app.ui.components.IosGroupedCard
import com.forkix.app.ui.components.IosGroupedNavigationRow
import com.forkix.app.ui.components.IosLiquidGlassCircleButton
import com.forkix.app.ui.components.IosLiquidSwitch
import com.forkix.app.ui.components.IosProgressiveStatusBarBlur
import com.forkix.app.ui.components.LargeScreenHeader
import com.forkix.app.ui.components.LocalHazeState
import com.forkix.app.ui.components.StorePtrIndicator
import com.forkix.app.ui.theme.ForkixColors
import com.forkix.app.ui.theme.ForkixType
import com.forkix.app.ui.theme.LocalForkixSounds
import com.forkix.app.ui.theme.LocalStrings
import com.forkix.app.ui.theme.ScrollTickEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarScreen(
    state: ForkixUiState,
    discoveryPresets: List<RadarDiscoveryPreset>,
    toAppItem: (RadarRepoEntity) -> ForkixAppItem,
    onAddRepo: (url: String, customName: String, customPkg: String, includePre: Boolean) -> Unit,
    onRefreshRadar: () -> Unit,
    onTogglePreRelease: (RadarRepoEntity) -> Unit,
    onRemoveRepo: (String) -> Unit,
    onOpenDetail: (ForkixAppItem, String) -> Unit,
    onInstall: (ForkixAppItem) -> Unit,
    onCancelDownload: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val sounds = LocalForkixSounds.current
    val str = LocalStrings.current
    val listState = rememberLazyListState()
    ScrollTickEffect(listState)
    var showAddDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(state.radarEntries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) state.radarEntries
        else state.radarEntries.filter {
            it.name.contains(q, true) || it.author.contains(q, true) || it.repoUrl.contains(q, true)
        }
    }

    val showStatusBlur by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }
    val screenHaze = LocalHazeState.current ?: rememberHazeState()
    val ptrState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = state.isRefreshingRadar,
        onRefresh = onRefreshRadar,
        state = ptrState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        indicator = {
            StorePtrIndicator(
                state = ptrState,
                refreshing = state.isRefreshingRadar,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(screenHaze),
                contentPadding = PaddingValues(bottom = 128.dp),
            ) {
                item("radar_header") {
                    LargeScreenHeader(
                        title = str.tabRadar,
                        subtitle = "${state.radarEntries.size} ${str.radarTrackedSuffix}",
                        actions = {
                            if (state.radarEntries.isNotEmpty()) {
                                IosLiquidGlassCircleButton(
                                    onClick = onRefreshRadar,
                                    size = 38.dp,
                                    contentDescription = "Actualizar radar",
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            }
                            IosLiquidGlassCircleButton(
                                onClick = { showAddDialog = true },
                                size = 38.dp,
                                contentDescription = "Añadir repo",
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = ForkixColors.AccentBlue, modifier = Modifier.size(21.dp))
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

                if (state.radarEntries.isNotEmpty()) {
                    item("radar_search") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp)
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                                .padding(horizontal = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = ForkixColors.InkSecondary, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(9.dp))
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = ForkixType.Body.copy(fontSize = 15.sp, color = Color.White),
                                cursorBrush = SolidColor(ForkixColors.AccentBlue),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text(str.radarFilterHint, color = ForkixColors.InkSecondary, fontSize = 15.sp)
                                        }
                                        inner()
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }

                item("radar_discover") {
                    Text(
                        text = "Descubrir repositorios",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(discoveryPresets, key = { it.repoUrl }) { preset ->
                            val alreadyAdded = state.radarEntries.any { it.repoUrl.equals(preset.repoUrl, ignoreCase = true) }
                            IosGroupedCard(
                                modifier = Modifier
                                    .width(248.dp)
                                    .clickable(enabled = !alreadyAdded) {
                                        onAddRepo(preset.repoUrl, preset.name, preset.packageName, false)
                                    },
                                cornerRadius = 20.dp,
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = preset.name,
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        IosAppActionPill(
                                            label = if (alreadyAdded) "AÑADIDO" else "SEGUIR",
                                            variant = if (alreadyAdded) ActionPillVariant.DONE_GREEN else ActionPillVariant.SECONDARY_GRAY,
                                            enabled = !alreadyAdded,
                                            onClick = { onAddRepo(preset.repoUrl, preset.name, preset.packageName, false) },
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = preset.description,
                                        color = ForkixColors.InkSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        minLines = 2,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                item("radar_feeds_hdr") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Fuentes en seguimiento",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        )
                        Text("${filtered.size}", color = ForkixColors.InkSecondary, fontSize = 14.sp)
                    }
                }

                if (filtered.isEmpty()) {
                    item("radar_empty") {
                        IosGroupedCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = if (state.radarEntries.isEmpty()) "El radar está vacío" else "No hay repositorios coincidentes",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Pulsa + o sigue un repositorio sugerido para recibir versiones de GitHub, GitLab, Codeberg o F-Droid.",
                                    color = ForkixColors.InkSecondary,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                )
                                Spacer(Modifier.height(14.dp))
                                IosAppActionPill(
                                    label = "Añadir repositorio",
                                    variant = ActionPillVariant.PRIMARY_BLUE,
                                    onClick = { showAddDialog = true },
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(filtered, key = { _, it -> it.id }, contentType = { _, _ -> "radar_row" }) { idx, entry ->
                        val app = remember(entry) { toAppItem(entry) }
                        val dl = state.downloadStates[app.id] ?: AppInstallProgress.Idle
                        val isInstalled = app.packageName.isNotBlank() && app.packageName in state.installedPackageNames
                        val currentOnRemove by rememberUpdatedState(onRemoveRepo)
                        val dismissState = rememberSwipeToDismissBoxState()

                        LaunchedEffect(dismissState.currentValue, entry.id) {
                            if (dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd ||
                                dismissState.currentValue == SwipeToDismissBoxValue.EndToStart
                            ) {
                                currentOnRemove(entry.id)
                                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                            }
                        }

                        SwipeToDismissBox(
                            state = dismissState,
                            backgroundContent = {
                                if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(ForkixColors.DangerLockedDim)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                                    ) {
                                        Text("Dejar de seguir", color = ForkixColors.DangerLocked, fontWeight = FontWeight.SemiBold)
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
                                        onOpenDetail(app, "radar")
                                    }
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                    .drawBehind {
                                        if (idx < filtered.lastIndex) {
                                            drawLine(
                                                color = Color.White.copy(alpha = 0.10f),
                                                start = Offset(70.dp.toPx(), size.height + 10.dp.toPx()),
                                                end = Offset(size.width, size.height + 10.dp.toPx()),
                                                strokeWidth = 0.5.dp.toPx(),
                                            )
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppIconWell(app = app, sizeDp = 54, sharedKey = "radar:${app.id}", progress = dl)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = listOfNotNull(
                                        entry.latestVersion.takeIf { it.isNotBlank() },
                                        entry.sizeLabel.takeIf { it.isNotBlank() },
                                        if (entry.includePreReleases) "Preliminares" else "Estable",
                                    ).joinToString(" · ")
                                    Text(
                                        text = sub.ifBlank { "${entry.sourceKind} · ${app.repoSlug}" },
                                        color = ForkixColors.InkSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (entry.includePreReleases) str.radarSwitchToStable else str.radarTrackPreReleases,
                                        color = ForkixColors.AccentBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.clickable { onTogglePreRelease(entry) },
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                StoreActionPill(
                                    isInstalled = isInstalled,
                                    progress = dl,
                                    packageName = app.packageName,
                                    subtleGetPill = true,
                                    onInstall = { onInstall(app) },
                                    onCancel = { onCancelDownload(app.id) },
                                )
                            }
                        }
                    }
                }
            }

            if (showStatusBlur) {
                IosProgressiveStatusBarBlur(
                    hazeState = screenHaze,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }

    if (showAddDialog) {
        var repoUrl by remember { mutableStateOf("") }
        var customName by remember { mutableStateOf("") }
        var customPkg by remember { mutableStateOf("") }
        var includePre by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = Color(0xFF1C1C1E),
            shape = RoundedCornerShape(22.dp),
            title = { Text("Añadir repositorio", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Introduce un repositorio de GitHub, GitLab, Codeberg o un paquete de F-Droid.",
                        color = ForkixColors.InkSecondary,
                        fontSize = 13.5.sp,
                    )
                    RadarField(repoUrl, { repoUrl = it }, "owner/repo or https://github.com/...")
                    RadarField(customName, { customName = it }, "Nombre visible (opcional)")
                    RadarField(customPkg, { customPkg = it }, "ID de paquete Android (opcional)")
                    IosGroupedNavigationRow(
                        title = "Seguir versiones preliminares",
                        showChevron = false,
                        showDivider = false,
                        trailing = {
                            IosLiquidSwitch(checked = includePre, onCheckedChange = { includePre = it })
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = repoUrl.trim().isNotEmpty(),
                    onClick = {
                        onAddRepo(repoUrl, customName, customPkg, includePre)
                        showAddDialog = false
                    },
                ) {
                    Text("Añadir", color = ForkixColors.AccentBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancelar", color = ForkixColors.InkSecondary)
                }
            },
        )
    }
}

@Composable
private fun RadarField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF2C2C2E))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = ForkixColors.InkTelemetry, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = ForkixType.BodySmall.copy(fontSize = 14.sp, color = Color.White),
            cursorBrush = SolidColor(ForkixColors.AccentBlue),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
