package org.sonora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import kotlin.math.roundToInt
import org.sonora.app.ui.theme.Resonance

/** Target longer edge in pixels for full-screen / hero artwork. */
internal const val HIGH_RES_ARTWORK_PX = 1200

private val GOOGLE_IMAGE_HOST_REGEX = Regex("""https?://[^/]*(?:\.googleusercontent\.com|\.ggpht\.com)/""")
private val WIDTH_OPT_REGEX = Regex("""^w(\d+)$""")
private val HEIGHT_OPT_REGEX = Regex("""^h(\d+)$""")
private val SIZE_OPT_REGEX = Regex("""^s(\d+)$""")

/**
 * Rewrites Google cover URLs (`googleusercontent.com` / `ggpht.com`) so their longer edge
 * matches [targetPx], keeping aspect ratio and crop flags intact. Other URLs are returned as-is.
 */
internal fun artworkUrlForSize(url: String?, targetPx: Int): String? {
    if (url.isNullOrBlank() || targetPx <= 0) return url
    val sep = url.lastIndexOf('=')
    if (sep <= 0) return url
    val base = url.substring(0, sep)
    val options = url.substring(sep + 1)
    if (!GOOGLE_IMAGE_HOST_REGEX.containsMatchIn(base) || base.contains('?') ||
        options.any { it == '/' || it == '?' || it == '&' }
    ) {
        return url
    }

    val parts = options.split('-')
    val width = parts.firstNotNullOfOrNull { WIDTH_OPT_REGEX.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }
    val height = parts.firstNotNullOfOrNull { HEIGHT_OPT_REGEX.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }
    val size = parts.firstNotNullOfOrNull { SIZE_OPT_REGEX.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }

    val updated = when {
        width != null && height != null && maxOf(width, height) > 0 -> {
            val longer = maxOf(width, height)
            val newW = (width.toLong() * targetPx / longer).toInt().coerceAtLeast(1)
            val newH = (height.toLong() * targetPx / longer).toInt().coerceAtLeast(1)
            parts.joinToString("-") { part ->
                when {
                    WIDTH_OPT_REGEX.matches(part) -> "w$newW"
                    HEIGHT_OPT_REGEX.matches(part) -> "h$newH"
                    else -> part
                }
            }
        }
        size != null && size > 0 -> {
            parts.joinToString("-") { part ->
                if (SIZE_OPT_REGEX.matches(part)) "s$targetPx" else part
            }
        }
        else -> return url
    }
    return "$base=$updated"
}

/**
 * Draws cover art sized for its actual slot so hero covers stay crisp (`1200px`) while scrolling
 * rows stay fast and light on memory.
 */
@Composable
fun Artwork(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    showBorder: Boolean = false,
    highRes: Boolean = false,
    targetSize: Dp = 160.dp,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = Resonance.colors
    val targetPx = remember(highRes, targetSize, density) {
        if (highRes) {
            HIGH_RES_ARTWORK_PX
        } else {
            with(density) { targetSize.toPx() }.roundToInt().coerceIn(96, 600)
        }
    }
    val resolvedUrl = remember(url, targetPx) { artworkUrlForSize(url, targetPx) }
    val request = remember(context, resolvedUrl, targetPx, highRes) {
        ImageRequest.Builder(context)
            .data(resolvedUrl)
            .size(targetPx, targetPx)
            .precision(Precision.INEXACT)
            .crossfade(if (highRes) 150 else 0)
            .build()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceHigh)
            .then(
                if (showBorder) {
                    Modifier.border(width = 0.5.dp, color = colors.hairline, shape = shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (resolvedUrl.isNullOrBlank()) {
            Icon(
                painter = ResonanceIcons.music,
                contentDescription = contentDescription,
                tint = colors.inkSubtle,
                modifier = Modifier.size(22.dp),
            )
        } else {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
