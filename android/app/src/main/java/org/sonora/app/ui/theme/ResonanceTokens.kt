package org.sonora.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Extended semantic color tokens for the Resonance design system.
 *
 * Keeps accent jewelry, hairline dividers, subtle inks, and recessed dock layers separate from
 * Material 3's generic slots so every surface shares a single source of truth.
 */
@Immutable
data class ResonanceColors(
    val canvas: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val hairline: Color,
    val outline: Color,
    val outlineVariant: Color,
    val inverseSurface: Color,
    val inverseOnSurface: Color,
    val ink: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val error: Color,
    val onError: Color,
    val success: Color,
    val isDark: Boolean,
)

/** Warm carbon OLED dark palette accented sparingly with Champagne Amber. */
internal val ResonanceDarkPalette = ResonanceColors(
    canvas = Color(0xFF09090B),
    surfaceLowest = Color(0xFF050507),
    surfaceLow = Color(0xFF0F0F12),
    surface = Color(0xFF15151A),
    surfaceHigh = Color(0xFF1E1E25),
    surfaceHighest = Color(0xFF292933),
    hairline = Color(0x14FFFFFF), // 8% white internal divider
    outline = Color(0xFF393944),
    outlineVariant = Color(0xFF24242C),
    inverseSurface = Color(0xFF292933),
    inverseOnSurface = Color(0xFFF5F3EE),
    ink = Color(0xFFF5F3EE), // warm alabaster
    inkMuted = Color(0xFFA6A39C), // ~7.6:1 contrast on canvas
    inkSubtle = Color(0xFF817E77), // ~4.9:1 contrast on canvas (WCAG AA)
    accent = Color(0xFFE8B968), // Champagne Amber jewelry accent
    accentDeep = Color(0xFFC8943E),
    accentSoft = Color(0x24E8B968), // 14% amber wash
    onAccent = Color(0xFF161005),
    error = Color(0xFFF07178),
    onError = Color(0xFF09090B),
    success = Color(0xFF5FD39E),
    isDark = true,
)

/** Crisp warm-paper light palette with darkened amber for accessible contrast. */
internal val ResonanceLightPalette = ResonanceColors(
    canvas = Color(0xFFF7F6F2),
    surfaceLowest = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFF1EFE9),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFECEAE2),
    surfaceHighest = Color(0xFFE2DFD6),
    hairline = Color(0x14141210), // 8% warm ink divider
    outline = Color(0xFFC5C1B6),
    outlineVariant = Color(0xFFE3DFD6),
    inverseSurface = Color(0xFF262420),
    inverseOnSurface = Color(0xFFF5F3EE),
    ink = Color(0xFF171613),
    inkMuted = Color(0xFF5B5850),
    inkSubtle = Color(0xFF706C63),
    accent = Color(0xFF9A6D1F), // deep burnished amber (~4.8:1 on white)
    accentDeep = Color(0xFF7E5716),
    accentSoft = Color(0x1F9A6D1F),
    onAccent = Color(0xFFFFFCF5),
    error = Color(0xFFC73842),
    onError = Color(0xFFFFFFFF),
    success = Color(0xFF1C875A),
    isDark = false,
)

val LocalResonanceColors = staticCompositionLocalOf { ResonanceDarkPalette }

/** Convenience accessor for the active [ResonanceColors] palette. */
object Resonance {
    val colors: ResonanceColors
        @Composable
        @ReadOnlyComposable
        get() = LocalResonanceColors.current
}

/** Shared 4dp spacing scale balancing tight grouping with generous section separation. */
object ResonanceSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val gutter = 20.dp
    val xl = 24.dp
    val section = 28.dp
    val xxl = 32.dp
}

/** Shared corner radii obeying concentric nesting rules on the 4dp scale. */
object ResonanceRadii {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val card = 16.dp
    val group = 20.dp
    val hero = 20.dp
    val sheet = 28.dp
    val pill = 999.dp
}

/** Shared sizing constants enforcing >= 48dp touch targets and stable icon/art rhythm. */
object ResonanceSizes {
    val touchTarget = 48.dp
    val trackArt = 48.dp
    val quickPickHeight = 56.dp
    val shelfCardWidth = 156.dp
    val miniPlayerArt = 44.dp
    val playHeroButton = 72.dp
    val iconSm = 16.dp
    val iconMd = 18.dp
    val iconLg = 20.dp
    val iconXl = 24.dp
}
