package app.handset.store.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object HandsetColors {
    // Chassis Dark Mode (Default)
    val BgChassis = Color(0xFF0B0C0E)
    val BgSurface = Color(0xFF131518)
    val BgWell = Color(0xFF08090B)
    val BgElevated = Color(0xFF1C1F25)
    val BorderHairline = Color(0xFF23272F)
    val BorderActive = Color(0xFF3B4250)
    val InkPrimary = Color(0xFFF3F4F6)
    val InkSecondary = Color(0xFF9CA3AF)
    val InkTelemetry = Color(0xFF636B78)

    // Thermal Paper Palette
    val PaperStock = Color(0xFFF4F1EA)
    val PaperCrease = Color(0xFFE6E0D3)
    val PaperInk = Color(0xFF171614)
    val PaperInkMuted = Color(0xFF625D54)
    val PaperStamp = Color(0xFFD9381E)

    // Signal & Trust Palette
    val SignalOrange = Color(0xFFFF4D00)
    val SignalOrangeDim = Color(0x24FF4D00)
    val TrustVerified = Color(0xFF22C55E)
    val TrustVerifiedDim = Color(0x1F22C55E)
    val TrustUnofficial = Color(0xFFF59E0B)
    val TrustUnofficialDim = Color(0x1FF59E0B)
    val DangerLocked = Color(0xFFEF4444)
    val DangerLockedDim = Color(0x1FEF4444)
    val CatDeGoogle = Color(0xFF38BDF8)
    val CatDeGoogleDim = Color(0x1F38BDF8)
    val CatCustom = Color(0xFFA78BFA)

    // Well & Dock
    val DockBg = Color(0xFF14161A)
    val IconWellBorder = Color(0xFF2A2F38)

    // List dividers and subtle states
    val LedgerDivider = Color(0xFF1A1D24)
    val SectionRule = Color(0xFF1F242C)
    val TrustVerifiedRowTint = Color(0x0A22C55E) // Light green tint for completed rows
    val KeyHighlight = Color(0x1FFFFFFF)         // Top edge highlight on buttons
}

object HandsetDimens {
    val KeyRadius = 6.dp
    val CardRadius = 14.dp
    val WellRadius = 10.dp
    val BadgeRadius = 6.dp
    val DockHeight = 64.dp
    val TopBarHeight = 48.dp
    val ScreenPad = 16.dp
    val CardGap = 12.dp
}
