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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sonora.app.R
import org.sonora.app.core.AppTheme

/** Core Obsidian Listening Room tokens shared across custom chrome and players. */
object SonoraColors {
    val ObsidianCanvas = Color(0xFF0B0B0D)
    val ObsidianSurface = Color(0xFF141418)
    val ObsidianSurfaceHigh = Color(0xFF1C1C22)
    val ObsidianSurfaceHighest = Color(0xFF24242C)
    val ObsidianHairline = Color(0xFF26262E)
    val ObsidianOutline = Color(0xFF3A3A46)
    val ObsidianInk = Color(0xFFF2F2F5)
    val ObsidianInkMuted = Color(0xFF9A9AA6)
    val ObsidianInkSubtle = Color(0xFF6E6E7A)
    val ObsidianError = Color(0xFFF27474)
}

/** Bundled Inter family reused from Sonora's desktop font assets. */
val SonoraInterFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Crisp dark-first monochrome scheme where album artwork supplies all color. */
private val ObsidianDarkColorScheme = darkColorScheme(
    primary = SonoraColors.ObsidianInk,
    onPrimary = SonoraColors.ObsidianCanvas,
    primaryContainer = SonoraColors.ObsidianSurfaceHigh,
    onPrimaryContainer = SonoraColors.ObsidianInk,
    secondary = SonoraColors.ObsidianInkMuted,
    onSecondary = SonoraColors.ObsidianCanvas,
    secondaryContainer = SonoraColors.ObsidianSurfaceHigh,
    onSecondaryContainer = SonoraColors.ObsidianInk,
    tertiary = SonoraColors.ObsidianInkMuted,
    onTertiary = SonoraColors.ObsidianCanvas,
    background = SonoraColors.ObsidianCanvas,
    onBackground = SonoraColors.ObsidianInk,
    surface = SonoraColors.ObsidianCanvas,
    onSurface = SonoraColors.ObsidianInk,
    surfaceVariant = SonoraColors.ObsidianSurface,
    onSurfaceVariant = SonoraColors.ObsidianInkMuted,
    surfaceContainerLowest = Color(0xFF070709),
    surfaceContainerLow = Color(0xFF101014),
    surfaceContainer = SonoraColors.ObsidianSurface,
    surfaceContainerHigh = SonoraColors.ObsidianSurfaceHigh,
    surfaceContainerHighest = SonoraColors.ObsidianSurfaceHighest,
    outline = SonoraColors.ObsidianOutline,
    outlineVariant = SonoraColors.ObsidianHairline,
    inverseSurface = SonoraColors.ObsidianSurfaceHighest,
    inverseOnSurface = SonoraColors.ObsidianInk,
    inversePrimary = SonoraColors.ObsidianInk,
    error = SonoraColors.ObsidianError,
    onError = SonoraColors.ObsidianCanvas,
)

/** Clean monochrome light scheme so Light mode never falls back to default M3 purple. */
private val ObsidianLightColorScheme = lightColorScheme(
    primary = Color(0xFF121216),
    onPrimary = Color(0xFFF7F7FA),
    primaryContainer = Color(0xFFE7E7EE),
    onPrimaryContainer = Color(0xFF121216),
    secondary = Color(0xFF5C5C68),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFECECF2),
    onSecondaryContainer = Color(0xFF121216),
    background = Color(0xFFFAFAFC),
    onBackground = Color(0xFF121216),
    surface = Color(0xFFFAFAFC),
    onSurface = Color(0xFF121216),
    surfaceVariant = Color(0xFFF0F0F5),
    onSurfaceVariant = Color(0xFF5C5C68),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F6FA),
    surfaceContainer = Color(0xFFF0F0F5),
    surfaceContainerHigh = Color(0xFFE9E9F0),
    surfaceContainerHighest = Color(0xFFE0E0E8),
    outline = Color(0xFFC4C4D0),
    outlineVariant = Color(0xFFE0E0E8),
    error = Color(0xFFD13C3C),
    onError = Color(0xFFFFFFFF),
)

/** Tight grotesk typography scale modeled after the Obsidian Listening Room system. */
val SonoraTypography: Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp,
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
        fontSize = 14.sp,
        lineHeight = 20.sp,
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
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = SonoraInterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.15.sp,
    ),
)

/** Restrained tactile corner radii matching `android/DESIGN.md`. */
val SonoraShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Text style helper for timestamps and numeric counters so digits never jitter. */
val TabularNumberStyle: TextStyle = TextStyle(
    fontFamily = SonoraInterFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp,
    fontFeatureSettings = "tnum",
)

/** Obsidian Listening Room theme for Sonora, with optional Android 12+ wallpaper colors. */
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
        darkTheme -> ObsidianDarkColorScheme
        else -> ObsidianLightColorScheme
    }

    MaterialTheme(
        colorScheme = colors,
        typography = SonoraTypography,
        shapes = SonoraShapes,
        content = content,
    )
}
