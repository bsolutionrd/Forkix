package app.handset.store.ui.theme

import androidx.compose.animation.core.snap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.handset.store.data.model.AppThemeStyle
import app.handset.store.data.model.HandsetStrings
import app.handset.store.data.model.LanguageCatalog

val LocalStrings = staticCompositionLocalOf { HandsetStrings() }
val LocalAppThemeStyle = staticCompositionLocalOf { AppThemeStyle.LIQUID_GLASS }

private val ChassisDarkScheme = darkColorScheme(
    primary = HandsetColors.SignalOrange,
    onPrimary = HandsetColors.BgChassis,
    primaryContainer = HandsetColors.SignalOrangeDim,
    onPrimaryContainer = HandsetColors.SignalOrange,
    secondary = HandsetColors.TrustVerified,
    onSecondary = HandsetColors.BgChassis,
    secondaryContainer = HandsetColors.TrustVerifiedDim,
    onSecondaryContainer = HandsetColors.TrustVerified,
    tertiary = HandsetColors.TrustUnofficial,
    onTertiary = HandsetColors.BgChassis,
    tertiaryContainer = HandsetColors.TrustUnofficialDim,
    onTertiaryContainer = HandsetColors.TrustUnofficial,
    background = HandsetColors.BgChassis,
    onBackground = HandsetColors.InkPrimary,
    surface = HandsetColors.BgChassis,
    onSurface = HandsetColors.InkPrimary,
    surfaceContainerLowest = HandsetColors.BgWell,
    surfaceContainerLow = HandsetColors.BgChassis,
    surfaceContainer = HandsetColors.BgSurface,
    surfaceContainerHigh = HandsetColors.BgElevated,
    surfaceContainerHighest = HandsetColors.BgElevated,
    surfaceVariant = HandsetColors.BgElevated,
    onSurfaceVariant = HandsetColors.InkSecondary,
    outline = HandsetColors.BorderActive,
    outlineVariant = HandsetColors.BorderHairline,
    error = HandsetColors.DangerLocked,
    onError = HandsetColors.InkPrimary,
    errorContainer = HandsetColors.DangerLockedDim,
    onErrorContainer = HandsetColors.DangerLocked,
)

private val MaterialDarkScheme = darkColorScheme(
    primary = Color(0xFF7CACF8),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF6DD58C),
    onSecondary = Color(0xFF0A3818),
    secondaryContainer = Color(0xFF0F5223),
    onSecondaryContainer = Color(0xFFC4EED0),
    tertiary = Color(0xFFFFB951),
    onTertiary = Color(0xFF452B00),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C22),
    surfaceContainer = Color(0xFF1E2027),
    surfaceContainerHigh = Color(0xFF282A31),
    surfaceContainerHighest = Color(0xFF33353C),
    surfaceVariant = Color(0xFF44474F),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val HardwareShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val HardwareTypography = Typography(
    displayLarge = HandsetType.HeroTotal,
    headlineMedium = HandsetType.ScreenTitle,
    headlineSmall = HandsetType.CardTitle,
    titleLarge = HandsetType.CardTitle,
    titleMedium = HandsetType.CardTitle.copy(fontSize = 15.5.sp, lineHeight = 20.sp),
    titleSmall = HandsetType.Body.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = HandsetType.Body,
    bodyMedium = HandsetType.BodySmall,
    bodySmall = HandsetType.MonoData,
    labelLarge = HandsetType.Telemetry,
    labelMedium = HandsetType.MonoData,
    labelSmall = HandsetType.Telemetry.copy(fontSize = 9.5.sp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object InstantMotion : MotionScheme {
    override fun <T> defaultSpatialSpec() = snap<T>()
    override fun <T> fastSpatialSpec() = snap<T>()
    override fun <T> slowSpatialSpec() = snap<T>()
    override fun <T> defaultEffectsSpec() = snap<T>()
    override fun <T> fastEffectsSpec() = snap<T>()
    override fun <T> slowEffectsSpec() = snap<T>()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HandsetTheme(
    reducedMotion: Boolean = false,
    languageTag: String = "",
    themeStyle: AppThemeStyle = AppThemeStyle.LIQUID_GLASS,
    content: @Composable () -> Unit,
) {
    val motion = remember(reducedMotion) {
        if (reducedMotion) InstantMotion else MotionScheme.expressive()
    }
    val strings = remember(languageTag) { LanguageCatalog.stringsFor(languageTag) }
    val dir = remember(languageTag) {
        if (LanguageCatalog.isRtl(languageTag)) LayoutDirection.Rtl else LayoutDirection.Ltr
    }
    val scheme = if (themeStyle == AppThemeStyle.MATERIAL) MaterialDarkScheme else ChassisDarkScheme
    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalLayoutDirection provides dir,
        LocalAppThemeStyle provides themeStyle,
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = motion,
            shapes = HardwareShapes,
            typography = HardwareTypography,
            content = content,
        )
    }
}
