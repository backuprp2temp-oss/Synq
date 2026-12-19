package org.sonora.app.ui.theme

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ambient tint derived from the active track's artwork, cached in memory. */
private val paletteCache = LruCache<String, Color>(48)

/** Neutral fallback tint when a track has no artwork or sampling fails. */
internal val DefaultAmbientTint = Color(0xFF23232B)

/**
 * Samples and smoothly animates a moody ambient tint from [artworkUrl].
 *
 * The extracted color is clamped in saturation and lightness so foreground `#F2F2F5` text
 * always remains crisp and legible over the gradient wash.
 */
@Composable
fun rememberCoverTint(artworkUrl: String?): Color {
    val context = LocalContext.current
    var target by remember(artworkUrl) {
        mutableStateOf(
            if (artworkUrl.isNullOrBlank()) {
                DefaultAmbientTint
            } else {
                paletteCache.get(artworkUrl) ?: DefaultAmbientTint
            },
        )
    }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            target = DefaultAmbientTint
            return@LaunchedEffect
        }
        paletteCache.get(artworkUrl)?.let { cached ->
            target = cached
            return@LaunchedEffect
        }
        val sampled = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(48, 48)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult
                val bitmap = (result?.drawable as? BitmapDrawable)?.bitmap
                bitmap?.let(::extractAmbientColor)
            }.getOrNull()
        }
        if (sampled != null) {
            paletteCache.put(artworkUrl, sampled)
            target = sampled
        }
    }

    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 550),
        label = "cover_ambient_tint",
    )
    return animated
}

/**
 * Extracts a single rich, moody ambient color from [bitmap] suitable for dark gradient washes.
 */
internal fun extractAmbientColor(bitmap: Bitmap): Color {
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

    // Accumulate weighted RGB for near-neutral fallback if the cover is monochrome.
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var count = 0L

    for (pixel in pixels) {
        val alpha = android.graphics.Color.alpha(pixel)
        if (alpha < 128) continue
        sumR += android.graphics.Color.red(pixel)
        sumG += android.graphics.Color.green(pixel)
        sumB += android.graphics.Color.blue(pixel)
        count += 1

        ColorUtils.colorToHSL(pixel, hsl)
        val sat = hsl[1]
        val lum = hsl[2]
        // Favor saturated, mid-luminance hues that create rich atmospheric washes on obsidian.
        if (lum < 0.08f || lum > 0.92f) continue
        val lumWeight = 1f - kotlin.math.abs(lum - 0.45f) * 1.6f
        val score = sat * sat * lumWeight.coerceAtLeast(0.15f)
        if (score > bestScore) {
            bestScore = score
            bestColor = pixel
        }
    }

    val chosen = if (bestScore > 0.04f) {
        bestColor
    } else if (count > 0) {
        android.graphics.Color.rgb(
            (sumR / count).toInt(),
            (sumG / count).toInt(),
            (sumB / count).toInt(),
        )
    } else {
        return DefaultAmbientTint
    }

    ColorUtils.colorToHSL(chosen, hsl)
    // Keep washes atmospheric and rich without turning neon or breaking text contrast.
    hsl[1] = hsl[1].coerceIn(0f, 0.58f)
    hsl[2] = hsl[2].coerceIn(0.18f, 0.34f)
    return Color(ColorUtils.HSLToColor(hsl))
}
