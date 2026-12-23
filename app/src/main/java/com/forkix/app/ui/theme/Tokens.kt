package com.forkix.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class ForkixPalette(
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val well: Color,
    val ink: Color,
    val inkMuted: Color,
    val inkFaint: Color,
    val border: Color,
    val borderStrong: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryDim: Color,
    val secondary: Color,
    val verified: Color,
    val warning: Color,
    val danger: Color,
    val chip: Color,
    val isDark: Boolean,
)

val ForkixDarkPalette = ForkixPalette(
    bg = Color(0xFF0B1117),
    surface = Color(0xFF131C24),
    surfaceHigh = Color(0xFF1B2632),
    well = Color(0xFF0E161D),
    ink = Color(0xFFF4FBF7),
    inkMuted = Color(0xFF9BB0A8),
    inkFaint = Color(0xFF6E847C),
    border = Color(0x3322D3EE),
    borderStrong = Color(0x5522D3EE),
    primary = Color(0xFF00E599),
    onPrimary = Color(0xFF003824),
    primaryDim = Color(0x3300E599),
    secondary = Color(0xFF22D3EE),
    verified = Color(0xFF00E599),
    warning = Color(0xFFF5B942),
    danger = Color(0xFFFF6B6B),
    chip = Color(0xFF1B2632),
    isDark = true,
)

val ForkixLightPalette = ForkixPalette(
    bg = Color(0xFFF6FAF8),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE8F3EE),
    well = Color(0xFFEEF6F2),
    ink = Color(0xFF0B1117),
    inkMuted = Color(0xFF3F5A52),
    inkFaint = Color(0xFF5C746C),
    border = Color(0x33059669),
    borderStrong = Color(0x55059669),
    primary = Color(0xFF059669),
    onPrimary = Color(0xFFFFFFFF),
    primaryDim = Color(0x1F059669),
    secondary = Color(0xFF0891B2),
    verified = Color(0xFF059669),
    warning = Color(0xFFB45309),
    danger = Color(0xFFDC2626),
    chip = Color(0xFFE8F3EE),
    isDark = false,
)

val LocalForkixPalette = staticCompositionLocalOf { ForkixDarkPalette }

object ForkixColors {
    val BgChassis = Color(0xFF0B1117)
    val BgSurface = Color(0xFF131C24)
    val BgWell = Color(0xFF0E161D)
    val BgElevated = Color(0xFF1B2632)
    val BorderHairline = Color(0x3322D3EE)
    val BorderActive = Color(0x5522D3EE)
    val InkPrimary = Color(0xFFF4FBF7)
    val InkSecondary = Color(0xFF9BB0A8)
    val InkTelemetry = Color(0xFF6E847C)

    val PaperStock = Color(0xFFF4F1EA)
    val PaperCrease = Color(0xFFE6E0D3)
    val PaperInk = Color(0xFF171614)
    val PaperInkMuted = Color(0xFF625D54)
    val PaperStamp = Color(0xFFD9381E)

    val AccentBlue = Color(0xFF00E599)
    val SignalOrange = AccentBlue
    val SignalOrangeDim = Color(0x3300E599)
    val TrustVerified = Color(0xFF00E599)
    val TrustVerifiedDim = Color(0x1F00E599)
    val TrustUnofficial = Color(0xFFF5B942)
    val TrustUnofficialDim = Color(0x1FF5B942)
    val DangerLocked = Color(0xFFFF6B6B)
    val DangerLockedDim = Color(0x1FFF6B6B)
    val CatDeGoogle = Color(0xFF22D3EE)
    val CatDeGoogleDim = Color(0x1F22D3EE)
    val CatCustom = Color(0xFF22D3EE)

    val DockBg = Color(0xE0131C24)
    val GlassFill = Color(0xC4131C24)
    val GlassRim = Color(0x2F22D3EE)
    val IconWellBorder = Color(0x1AFFFFFF)

    val LedgerDivider = Color(0x3322D3EE)
    val SectionRule = Color(0x3322D3EE)
    val TrustVerifiedRowTint = Color(0x0D00E599)
    val KeyHighlight = Color(0x24FFFFFF)
}

object ForkixDimens {
    val KeyRadius = 22.dp
    val CardRadius = 20.dp
    val WellRadius = 14.dp
    val BadgeRadius = 12.dp
    val DockHeight = 72.dp
    val TopBarHeight = 48.dp
    val ScreenPad = 20.dp
    val CardGap = 14.dp
}
