package org.sonora.app.ui.theme

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Harmonized primary + secondary ambient colors sampled from album artwork. */
@Immutable
data class AmbientPalette(
    val primary: Color,
    val secondary: Color,
)

private val ambientCache = LruCache<String, AmbientPalette>(48)

internal val DefaultAmbientTint = Color(0xFF232127)
internal val DefaultAmbientSecondary = Color(0xFF17161B)
internal val DefaultAmbientPalette = AmbientPalette(
    primary = DefaultAmbientTint,
    secondary = DefaultAmbientSecondary,
)

/**
 * Samples and smoothly animates a dual-stop ambient palette from [artworkUrl] for rich radial
 * blooms behind Now Playing, Lyrics, Mini-Player, and Detail hero headers.
 */
@Composable
fun rememberCoverPalette(artworkUrl: String?): AmbientPalette {
    val context = LocalContext.current
    var target by remember(artworkUrl) {
        mutableStateOf(
            if (artworkUrl.isNullOrBlank()) {
                DefaultAmbientPalette
            } else {
                ambientCache.get(artworkUrl) ?: DefaultAmbientPalette
            },
        )
    }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            target = DefaultAmbientPalette
            return@LaunchedEffect
        }
        ambientCache.get(artworkUrl)?.let { cached ->
            target = cached
            return@LaunchedEffect
        }
        val sampled = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(32, 32)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult
                val bitmap = (result?.drawable as? BitmapDrawable)?.bitmap
                bitmap?.let(::extractAmbientPalette)
            }.getOrNull()
        }
        if (sampled != null) {
            ambientCache.put(artworkUrl, sampled)
            target = sampled
        }
    }

    val animatedPrimary by animateColorAsState(
        targetValue = target.primary,
        animationSpec = tween(durationMillis = 320, easing = ResonanceMotionTokens.easeOut),
        label = "cover_ambient_primary",
    )
    val animatedSecondary by animateColorAsState(
        targetValue = target.secondary,
        animationSpec = tween(durationMillis = 380, easing = ResonanceMotionTokens.easeOut),
        label = "cover_ambient_secondary",
    )
    return AmbientPalette(primary = animatedPrimary, secondary = animatedSecondary)
}

/** Backwards-compatible single-tint accessor returning the primary cover ambient color. */
@Composable
fun rememberCoverTint(artworkUrl: String?): Color = rememberCoverPalette(artworkUrl).primary

/** Extracts a rich, dark-legible dominant ambient color from [bitmap]. */
internal fun extractAmbientColor(bitmap: Bitmap): Color = extractAmbientPalette(bitmap).primary

/**
 * Extracts a harmonized primary + secondary ambient pair from [bitmap].
 *
 * The secondary tone favors a hue at least 35° away from the primary when present, otherwise a
 * deeper shaded analogue so radial washes always feel dimensional instead of flat.
 */
internal fun extractAmbientPalette(bitmap: Bitmap): AmbientPalette {
    val scaled = if (bitmap.width > 32 || bitmap.height > 32) {
        Bitmap.createScaledBitmap(bitmap, 32, 32, true)
    } else {
        bitmap
    }
    val pixels = IntArray(scaled.width * scaled.height)
    scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
    if (scaled !== bitmap) {
        scaled.recycle()
    }

    val hsl = FloatArray(3)
    var bestScore = -1f
    var bestColor = DefaultAmbientTint.toArgb()
    var bestHue = 0f
    var secondScore = -1f
    var secondColor = DefaultAmbientSecondary.toArgb()

    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var count = 0L

    for (pixel in pixels) {
        if (android.graphics.Color.alpha(pixel) < 128) continue
        sumR += android.graphics.Color.red(pixel)
        sumG += android.graphics.Color.green(pixel)
        sumB += android.graphics.Color.blue(pixel)
        count += 1

        ColorUtils.colorToHSL(pixel, hsl)
        val hue = hsl[0]
        val sat = hsl[1]
        val lum = hsl[2]
        if (lum < 0.08f || lum > 0.92f) continue
        val lumWeight = (1f - abs(lum - 0.45f) * 1.5f).coerceAtLeast(0.15f)
        val score = sat * sat * lumWeight
        if (score > bestScore) {
            bestScore = score
            bestColor = pixel
            bestHue = hue
        }
    }

    val primaryRaw = when {
        bestScore > 0.04f -> bestColor
        count > 0 -> android.graphics.Color.rgb(
            (sumR / count).toInt(),
            (sumG / count).toInt(),
            (sumB / count).toInt(),
        )
        else -> return DefaultAmbientPalette
    }

    // Second pass picks a complementary/distinct mid-tone for the second radial light source.
    for (pixel in pixels) {
        if (android.graphics.Color.alpha(pixel) < 128) continue
        ColorUtils.colorToHSL(pixel, hsl)
        val hue = hsl[0]
        val sat = hsl[1]
        val lum = hsl[2]
        if (lum < 0.08f || lum > 0.90f) continue
        val rawDiff = abs(hue - bestHue)
        val hueDiff = minOf(rawDiff, 360f - rawDiff)
        if (hueDiff < 35f) continue
        val lumWeight = (1f - abs(lum - 0.42f) * 1.5f).coerceAtLeast(0.15f)
        val score = sat * sat * lumWeight
        if (score > secondScore) {
            secondScore = score
            secondColor = pixel
        }
    }

    ColorUtils.colorToHSL(primaryRaw, hsl)
    hsl[1] = hsl[1].coerceIn(0f, 0.62f)
    hsl[2] = hsl[2].coerceIn(0.20f, 0.36f)
    val primary = Color(ColorUtils.HSLToColor(hsl))

    val secondary = if (secondScore > 0.03f) {
        ColorUtils.colorToHSL(secondColor, hsl)
        hsl[1] = hsl[1].coerceIn(0f, 0.52f)
        hsl[2] = hsl[2].coerceIn(0.15f, 0.28f)
        Color(ColorUtils.HSLToColor(hsl))
    } else {
        ColorUtils.colorToHSL(primaryRaw, hsl)
        hsl[0] = (hsl[0] + 28f) % 360f
        hsl[1] = (hsl[1] * 0.72f).coerceIn(0f, 0.48f)
        hsl[2] = (hsl[2] * 0.65f).coerceIn(0.12f, 0.22f)
        Color(ColorUtils.HSLToColor(hsl))
    }

    return AmbientPalette(primary = primary, secondary = secondary)
}
