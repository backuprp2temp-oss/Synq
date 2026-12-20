package org.sonora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import org.sonora.app.ui.theme.Resonance

/**
 * Draws cover art with a clean tonal placeholder, whisper-soft edge separation, and smooth
 * crossfade loading.
 */
@Composable
fun Artwork(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    showBorder: Boolean = false,
) {
    val context = LocalContext.current
    val colors = Resonance.colors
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
        if (url.isNullOrBlank()) {
            Icon(
                painter = ResonanceIcons.music,
                contentDescription = contentDescription,
                tint = colors.inkSubtle,
                modifier = Modifier.size(22.dp),
            )
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(220)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
