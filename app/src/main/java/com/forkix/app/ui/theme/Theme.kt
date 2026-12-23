package com.forkix.app.ui.theme

import android.os.Build
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkix.app.data.model.AppColorMode
import com.forkix.app.data.model.AppThemeStyle
import com.forkix.app.data.model.ForkixStrings
import com.forkix.app.data.model.LanguageCatalog

val LocalStrings = staticCompositionLocalOf { ForkixStrings() }
val LocalAppThemeStyle = staticCompositionLocalOf { AppThemeStyle.MATERIAL }

private val ForkixDarkScheme = darkColorScheme(
    primary = ForkixDarkPalette.primary,
    onPrimary = ForkixDarkPalette.onPrimary,
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = ForkixDarkPalette.secondary,
    onSecondary = Color(0xFF083344),
    secondaryContainer = Color(0xFF164E63),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = ForkixDarkPalette.warning,
    onTertiary = Color(0xFF3F2A00),
    tertiaryContainer = Color(0xFF5B3B00),
    onTertiaryContainer = Color(0xFFFFE8B0),
    background = ForkixDarkPalette.bg,
    onBackground = ForkixDarkPalette.ink,
    surface = ForkixDarkPalette.bg,
    onSurface = ForkixDarkPalette.ink,
    surfaceContainerLowest = ForkixDarkPalette.well,
    surfaceContainerLow = ForkixDarkPalette.bg,
    surfaceContainer = ForkixDarkPalette.surface,
    surfaceContainerHigh = ForkixDarkPalette.surfaceHigh,
    surfaceContainerHighest = ForkixDarkPalette.surfaceHigh,
    surfaceVariant = ForkixDarkPalette.surfaceHigh,
    onSurfaceVariant = ForkixDarkPalette.inkMuted,
    outline = ForkixDarkPalette.borderStrong,
    outlineVariant = ForkixDarkPalette.border,
    error = ForkixDarkPalette.danger,
    onError = Color(0xFF3F0A0A),
    errorContainer = Color(0xFF5C1A1A),
    onErrorContainer = Color(0xFFFFD4D4),
)

private val ForkixLightScheme = lightColorScheme(
    primary = ForkixLightPalette.primary,
    onPrimary = ForkixLightPalette.onPrimary,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = ForkixLightPalette.secondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF164E63),
    tertiary = ForkixLightPalette.warning,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEDD5),
    onTertiaryContainer = Color(0xFF7C2D12),
    background = ForkixLightPalette.bg,
    onBackground = ForkixLightPalette.ink,
    surface = ForkixLightPalette.surface,
    onSurface = ForkixLightPalette.ink,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = ForkixLightPalette.bg,
    surfaceContainer = ForkixLightPalette.surface,
    surfaceContainerHigh = ForkixLightPalette.surfaceHigh,
    surfaceContainerHighest = ForkixLightPalette.surfaceHigh,
    surfaceVariant = ForkixLightPalette.surfaceHigh,
    onSurfaceVariant = ForkixLightPalette.inkMuted,
    outline = ForkixLightPalette.borderStrong,
    outlineVariant = ForkixLightPalette.border,
    error = ForkixLightPalette.danger,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val HardwareShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val HardwareTypography = Typography(
    displayLarge = ForkixType.HeroTotal,
    headlineMedium = ForkixType.ScreenTitle,
    headlineSmall = ForkixType.CardTitle,
    titleLarge = ForkixType.CardTitle,
    titleMedium = ForkixType.CardTitle.copy(fontSize = 15.5.sp, lineHeight = 20.sp),
    titleSmall = ForkixType.Body.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = ForkixType.Body,
    bodyMedium = ForkixType.BodySmall,
    bodySmall = ForkixType.MonoData,
    labelLarge = ForkixType.Telemetry,
    labelMedium = ForkixType.MonoData,
    labelSmall = ForkixType.Telemetry.copy(fontSize = 9.5.sp),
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
fun ForkixTheme(
    reducedMotion: Boolean = false,
    languageTag: String = "es",
    themeStyle: AppThemeStyle = AppThemeStyle.MATERIAL,
    colorMode: AppColorMode = AppColorMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val motion = remember(reducedMotion) {
        if (reducedMotion) InstantMotion else MotionScheme.expressive()
    }
    val strings = remember(languageTag) { LanguageCatalog.stringsFor(languageTag) }
    val dir = remember(languageTag) {
        if (LanguageCatalog.isRtl(languageTag)) LayoutDirection.Rtl else LayoutDirection.Ltr
    }
    val systemDark = isSystemInDarkTheme()
    val dark = when (colorMode) {
        AppColorMode.DARK -> true
        AppColorMode.LIGHT -> false
        AppColorMode.SYSTEM -> systemDark
    }
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> ForkixDarkScheme
        else -> ForkixLightScheme
    }
    val palette = if (dark) ForkixDarkPalette else ForkixLightPalette
    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalLayoutDirection provides dir,
        LocalAppThemeStyle provides themeStyle,
        LocalForkixPalette provides palette,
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
