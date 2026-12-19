package app.handset.store.ui.scanner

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.repo.QuizInput
import app.handset.store.ui.theme.HandsetColors
import app.handset.store.ui.theme.HandsetDimens
import app.handset.store.ui.theme.HandsetHaptics
import app.handset.store.ui.theme.HandsetType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class QuizAppTile(val id: String, val label: String, val glyph: String)
private data class QuizBrowserRow(val id: String, val label: String, val tag: String)
private data class QuizBrandPlate(val id: String, val label: String, val sub: String)

private val QUIZ_APPS = listOf(
    QuizAppTile("youtube", "YouTube", "▶"),
    QuizAppTile("yt_music", "YT Music", "♪"),
    QuizAppTile("spotify", "Spotify", "♫"),
    QuizAppTile("netflix", "Netflix", "▣"),
    QuizAppTile("hotstar", "JioHotstar", "★"),
    QuizAppTile("prime_video", "Prime Video", "▷"),
    QuizAppTile("chatgpt", "ChatGPT", "◎"),
    QuizAppTile("canva", "Canva", "✦"),
    QuizAppTile("truecaller", "Truecaller", "☎"),
    QuizAppTile("smart_launcher", "Smart Launcher", "⌂"),
    QuizAppTile("nova_launcher", "Nova Launcher", "◈"),
    QuizAppTile("solid_explorer", "Solid Explorer", "▤"),
    QuizAppTile("camscanner", "CamScanner", "▥"),
    QuizAppTile("duolingo", "Duolingo", "◐"),
    QuizAppTile("lightroom", "Lightroom", "☀"),
    QuizAppTile("strava", "Strava", "⚡"),
    QuizAppTile("ticktick", "TickTick", "✓"),
    QuizAppTile("google_photos", "Google Photos", "❖"),
)

private val QUIZ_BROWSERS = listOf(
    QuizBrowserRow("chrome", "Chrome", "GOOGLE DEFAULT"),
    QuizBrowserRow("samsung", "Samsung Internet", "ONE UI"),
    QuizBrowserRow("edge", "Microsoft Edge", "MICROSOFT"),
    QuizBrowserRow("firefox", "Firefox", "MOZILLA"),
    QuizBrowserRow("other", "Brave / Other", "ALT BROWSER"),
)

private val QUIZ_BRANDS = listOf(
    QuizBrandPlate("xiaomi", "Xiaomi / Redmi / Poco", "MIUI / HyperOS"),
    QuizBrandPlate("samsung", "Samsung", "Galaxy / One UI"),
    QuizBrandPlate("pixel", "Google Pixel", "Stock Google"),
    QuizBrandPlate("oneplus", "OnePlus", "OxygenOS"),
    QuizBrandPlate("realme", "Realme", "Realme UI"),
    QuizBrandPlate("motorola", "Motorola", "MyUX"),
    QuizBrandPlate("other", "Other Android", "Nothing / Vivo / Asus"),
)

@Composable
fun ScanAndQuizOverlay(
    initialQuiz: QuizInput,
    haptics: HandsetHaptics,
    reducedMotion: Boolean,
    onSubmitQuiz: (QuizInput) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(1) }
    var selectedApps by remember { mutableStateOf(initialQuiz.selectedApps) }
    var selectedBrowser by remember { mutableStateOf(initialQuiz.browser) }
    var selectedBrand by remember { mutableStateOf(initialQuiz.brand) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HandsetColors.BgChassis)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuizSmallBtn(
                text = if (step <= 1) "✕ CLOSE" else "← BACK",
                onClick = {
                    if (step <= 1) onClose()
                    else step -= 1
                },
            )
            Text(
                text = "SIMULATE · 0$step / 03",
                style = HandsetType.MonoData,
                color = HandsetColors.InkSecondary,
            )
            QuizSmallBtn(
                text = "SKIP",
                onClick = {
                    if (step < 3) step += 1
                    else onSubmitQuiz(QuizInput(selectedApps, selectedBrowser, selectedBrand))
                },
            )
        }

        Spacer(Modifier.height(14.dp))

        // 3-Segment Top Progress Bar
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { idx ->
                val segColor = when {
                    idx + 1 < step -> HandsetColors.TrustVerified
                    idx + 1 == step -> HandsetColors.SignalOrange
                    else -> HandsetColors.BgElevated
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(segColor),
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        when (step) {
            1 -> {
                Text("What's on your phone?", style = HandsetType.ScreenTitle, color = HandsetColors.InkPrimary)
                Spacer(Modifier.height(4.dp))
                Text("Tap the apps you use or pay for.", style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                Spacer(Modifier.height(14.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(QUIZ_APPS) { item ->
                        val selected = item.id in selectedApps
                        Box(
                            modifier = Modifier
                                .height(88.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) HandsetColors.SignalOrangeDim else HandsetColors.BgSurface)
                                .border(
                                    1.5.dp,
                                    if (selected) HandsetColors.SignalOrange else HandsetColors.BorderHairline,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    haptics.tick(reducedMotion)
                                    selectedApps = if (selected) selectedApps - item.id else selectedApps + item.id
                                }
                                .padding(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) HandsetColors.SignalOrange else HandsetColors.BorderHairline),
                            )
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(item.glyph, fontSize = 20.sp, color = HandsetColors.InkPrimary)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = item.label,
                                    style = HandsetType.BodySmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                    color = HandsetColors.InkPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "${selectedApps.size} SELECTED",
                        style = HandsetType.MonoData,
                        color = HandsetColors.InkSecondary,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(HandsetColors.SignalOrange)
                            .clickable {
                                haptics.tick(reducedMotion)
                                step = 2
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "NEXT: BROWSER →",
                            style = HandsetType.Telemetry.copy(fontSize = 12.sp),
                            color = HandsetColors.BgChassis,
                        )
                    }
                }
            }

            2 -> {
                Text("Your daily browser?", style = HandsetType.ScreenTitle, color = HandsetColors.InkPrimary)
                Spacer(Modifier.height(4.dp))
                Text("Tap an option to continue.", style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                Spacer(Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QUIZ_BROWSERS.forEach { b ->
                        val selected = selectedBrowser == b.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) HandsetColors.SignalOrangeDim else HandsetColors.BgSurface)
                                .border(
                                    1.5.dp,
                                    if (selected) HandsetColors.SignalOrange else HandsetColors.BorderHairline,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    haptics.tick(reducedMotion)
                                    selectedBrowser = b.id
                                    scope.launch {
                                        delay(180)
                                        step = 3
                                    }
                                }
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(b.label, style = HandsetType.CardTitle.copy(fontSize = 16.sp), color = HandsetColors.InkPrimary)
                            Text(b.tag, style = HandsetType.Telemetry.copy(fontSize = 10.sp), color = HandsetColors.InkTelemetry)
                        }
                    }
                }
            }

            3 -> {
                Text("What phone are you holding?", style = HandsetType.ScreenTitle, color = HandsetColors.InkPrimary)
                Spacer(Modifier.height(4.dp))
                Text("Checks brand-specific bloat & defaults.", style = HandsetType.BodySmall, color = HandsetColors.InkSecondary)
                Spacer(Modifier.height(14.dp))

                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QUIZ_BRANDS.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { br ->
                                val selected = selectedBrand == br.id
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) HandsetColors.SignalOrangeDim else HandsetColors.BgSurface)
                                        .border(
                                            1.5.dp,
                                            if (selected) HandsetColors.SignalOrange else HandsetColors.BorderHairline,
                                            RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            haptics.heavyClick(reducedMotion)
                                            selectedBrand = br.id
                                            scope.launch {
                                                delay(180)
                                                onSubmitQuiz(QuizInput(selectedApps, selectedBrowser, br.id))
                                            }
                                        }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(br.label, style = HandsetType.CardTitle.copy(fontSize = 14.5.sp), color = HandsetColors.InkPrimary, maxLines = 1)
                                    Text(br.sub, style = HandsetType.MonoData.copy(fontSize = 10.sp), color = HandsetColors.InkTelemetry, maxLines = 1)
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizSmallBtn(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(HandsetDimens.BadgeRadius))
            .background(HandsetColors.BgSurface)
            .border(1.dp, HandsetColors.BorderHairline, RoundedCornerShape(HandsetDimens.BadgeRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = HandsetType.Telemetry, color = HandsetColors.InkPrimary)
    }
}
