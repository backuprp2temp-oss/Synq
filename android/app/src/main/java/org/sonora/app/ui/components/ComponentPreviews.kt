package org.sonora.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.sonora.app.core.model.Track
import org.sonora.app.ui.theme.SonoraTheme

/** A local preview of the common song row. */
@Preview(showBackground = true)
@Composable
private fun TrackRowPreview() {
    SonoraTheme {
        TrackRow(
            track = Track(
                id = "preview-track",
                name = "A quiet song",
                artists = listOf("An artist"),
                album = "An album",
            ),
            onPlay = {},
            onQueue = {},
            onPlayNext = {},
            onPlayLast = {},
        )
    }
}
