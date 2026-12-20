package org.sonora.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.sonora.app.R
import org.sonora.app.core.AppTheme

/** Core Resonance color aliases kept for existing references across screens. */
object SonoraColors {
    val ObsidianCanvas = ResonanceDarkPalette.canvas
    val ObsidianSurface = ResonanceDarkPalette.surface
    val ObsidianSurfaceHigh = ResonanceDarkPalette.surfaceHigh
    val ObsidianSurfaceHighest = ResonanceDarkPalette.surfaceHighest
    val ObsidianHairline = Color(0xFF23232A)
    val ObsidianOutline = Color(0xFF393944)
    val ObsidianInk = ResonanceDarkPalette.ink
    val ObsidianInkMuted = ResonanceDarkPalette.inkMuted
    val ObsidianInkSubtle = ResonanceDarkPalette.inkSubtle
    val ObsidianError = ResonanceDarkPalette.error
    val Accent = ResonanceDarkPalette.accent
    val AccentSoft = ResonanceDarkPalette.accentSoft
    val OnAccent = ResonanceDarkPalette.onAccent
}

/** Bundled Inter family reused from Sonora's desktop font assets. */
val SonoraInterFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private val ResonanceDarkColorScheme = darkColorScheme(
    primary = ResonanceDarkPalette.accent,
    onPrimary = ResonanceDarkPalette.onAccent,
    primaryContainer = ResonanceDarkPalette.accentSoft,
    onPrimaryContainer = ResonanceDarkPalette.accent,
    secondary = ResonanceDarkPalette.inkMuted,
    onSecondary = ResonanceDarkPalette.canvas,
    secondaryContainer = ResonanceDarkPalette.surfaceHigh,
    onSecondaryContainer = ResonanceDarkPalette.ink,
    tertiary = ResonanceDarkPalette.accentDeep,
    onTertiary = ResonanceDarkPalette.onAccent,
    background = ResonanceDarkPalette.canvas,
    onBackground = ResonanceDarkPalette.ink,
    surface = ResonanceDarkPalette.canvas,
    onSurface = ResonanceDarkPalette.ink,
    surfaceVariant = ResonanceDarkPalette.surface,
    onSurfaceVariant = ResonanceDarkPalette.inkMuted,
    surfaceContainerLowest = ResonanceDarkPalette.surfaceLowest,
    surfaceContainerLow = ResonanceDarkPalette.surfaceLow,
    surfaceContainer = ResonanceDarkPalette.surface,
    surfaceContainerHigh = ResonanceDarkPalette.surfaceHigh,
    surfaceContainerHighest = ResonanceDarkPalette.surfaceHighest,
    outline = Color(0xFF393944),
    outlineVariant = Color(0xFF24242C),
    inverseSurface = ResonanceDarkPalette.surfaceHighest,
    inverseOnSurface = ResonanceDarkPalette.ink,
    inversePrimary = ResonanceDarkPalette.accentDeep,
    error = ResonanceDarkPalette.error,
    onError = ResonanceDarkPalette.canvas,
)

private val ResonanceLightColorScheme = lightColorScheme(
    primary = ResonanceLightPalette.accent,
    onPrimary = ResonanceLightPalette.onAccent,
    primaryContainer = ResonanceLightPalette.accentSoft,
    onPrimaryContainer = ResonanceLightPalette.accent,
    secondary = ResonanceLightPalette.inkMuted,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = ResonanceLightPalette.surfaceHigh,
    onSecondaryContainer = ResonanceLightPalette.ink,
    tertiary = ResonanceLightPalette.accentDeep,
    onTertiary = ResonanceLightPalette.onAccent,
    background = ResonanceLightPalette.canvas,
    onBackground = ResonanceLightPalette.ink,
    surface = ResonanceLightPalette.canvas,
    onSurface = ResonanceLightPalette.ink,
    surfaceVariant = ResonanceLightPalette.surfaceHigh,
    onSurfaceVariant = ResonanceLightPalette.inkMuted,
    surfaceContainerLowest = ResonanceLightPalette.surfaceLowest,
    surfaceContainerLow = ResonanceLightPalette.surfaceLow,
    surfaceContainer = ResonanceLightPalette.surface,
    surfaceContainerHigh = ResonanceLightPalette.surfaceHigh,
    surfaceContainerHighest = ResonanceLightPalette.surfaceHighest,
    outline = Color(0xFFC5C1B6),
    outlineVariant = Color(0xFFE3DFD6),
    inverseSurface = Color(0xFF262420),
    inverseOnSurface = Color(0xFFF5F3EE),
    inversePrimary = ResonanceDarkPalette.accent,
    error = ResonanceLightPalette.error,
    onError = Color(0xFFFFFFFF),
)

/** Editorial grotesk scale pairing tight display headlines with calm UI copy. */
val SonoraTypography: Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-1.1).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.65).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.45).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.35).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.1).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.05).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.05.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.05.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.9.sp,
    ),
)

/** Restrained concentric corner radii matching `android/DESIGN.md`. */
val SonoraShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(ResonanceRadii.xs),
    small = RoundedCornerShape(ResonanceRadii.sm),
    medium = RoundedCornerShape(ResonanceRadii.md),
    large = RoundedCornerShape(ResonanceRadii.lg),
    extraLarge = RoundedCornerShape(ResonanceRadii.sheet),
)

/** Text style helper for timestamps, counts, and bitrates so digits never jitter. */
val TabularNumberStyle: TextStyle = TextStyle(
    fontFamily = SonoraInterFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp,
    fontFeatureSettings = "tnum",
)

/** Resonance theme for Sonora, with optional Android 12+ wallpaper colors. */
@Composable
fun SonoraTheme(
    theme: AppTheme = AppTheme.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (theme) {
        AppTheme.SYSTEM -> isSystemInDarkTheme()
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
    }
    val context = LocalContext.current
    val wallpaperColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dynamicColor
    val colors = when {
        wallpaperColors && darkTheme -> dynamicDarkColorScheme(context)
        wallpaperColors -> dynamicLightColorScheme(context)
        darkTheme -> ResonanceDarkColorScheme
        else -> ResonanceLightColorScheme
    }
    val resonance = if (wallpaperColors) {
        val base = if (darkTheme) ResonanceDarkPalette else ResonanceLightPalette
        base.copy(
            accent = colors.primary,
            accentDeep = colors.tertiary,
            accentSoft = colors.primary.copy(alpha = if (darkTheme) 0.16f else 0.12f),
            onAccent = colors.onPrimary,
            canvas = colors.background,
            surface = colors.surfaceContainer,
            surfaceLow = colors.surfaceContainerLow,
            surfaceHigh = colors.surfaceContainerHigh,
            surfaceHighest = colors.surfaceContainerHighest,
            ink = colors.onSurface,
            inkMuted = colors.onSurfaceVariant,
        )
    } else if (darkTheme) {
        ResonanceDarkPalette
    } else {
        ResonanceLightPalette
    }

    CompositionLocalProvider(LocalResonanceColors provides resonance) {
        MaterialTheme(
            colorScheme = colors,
            typography = SonoraTypography,
            shapes = SonoraShapes,
            content = content,
        )
    }
}
