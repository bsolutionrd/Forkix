package app.handset.store.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object HandsetColors {
    // Pure black OLED dark gallery surfaces
    val BgChassis = Color(0xFF000000)
    val BgSurface = Color(0xFF1C1C1E)
    val BgWell = Color(0xFF121214)
    val BgElevated = Color(0xFF2C2C2E)
    val BorderHairline = Color(0x14FFFFFF)
    val BorderActive = Color(0x2EFFFFFF)
    val InkPrimary = Color(0xFFFFFFFF)
    val InkSecondary = Color(0xFF98989D)
    val InkTelemetry = Color(0xFF6E6E73)

    // Thermal paper receipt palette (used by Receipt sheet and PNG export)
    val PaperStock = Color(0xFFF4F1EA)
    val PaperCrease = Color(0xFFE6E0D3)
    val PaperInk = Color(0xFF171614)
    val PaperInkMuted = Color(0xFF625D54)
    val PaperStamp = Color(0xFFD9381E)

    // Primary accent & semantic colors
    val AccentBlue = Color(0xFF0A84FF)
    val SignalOrange = AccentBlue
    val SignalOrangeDim = Color(0x260A84FF)
    val TrustVerified = Color(0xFF30D158)
    val TrustVerifiedDim = Color(0x1F30D158)
    val TrustUnofficial = Color(0xFFFF9F0A)
    val TrustUnofficialDim = Color(0x1FFF9F0A)
    val DangerLocked = Color(0xFFFF453A)
    val DangerLockedDim = Color(0x1FFF453A)
    val CatDeGoogle = Color(0xFF64D2FF)
    val CatDeGoogleDim = Color(0x1F64D2FF)
    val CatCustom = Color(0xFFBF5AF2)

    // Floating glass surfaces
    val DockBg = Color(0xE01C1C1E)
    val GlassFill = Color(0xC4222226)
    val GlassRim = Color(0x2FFFFFFF)
    val IconWellBorder = Color(0x1AFFFFFF)

    val LedgerDivider = Color(0x14FFFFFF)
    val SectionRule = Color(0x14FFFFFF)
    val TrustVerifiedRowTint = Color(0x0D30D158)
    val KeyHighlight = Color(0x24FFFFFF)
}

object HandsetDimens {
    val KeyRadius = 22.dp
    val CardRadius = 20.dp
    val WellRadius = 14.dp
    val BadgeRadius = 12.dp
    val DockHeight = 58.dp
    val TopBarHeight = 48.dp
    val ScreenPad = 20.dp
    val CardGap = 14.dp
}
