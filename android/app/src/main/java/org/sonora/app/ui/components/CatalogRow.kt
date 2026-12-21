package org.sonora.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

/**
 * One row of a catalogue: a name, what else is known about it, and its picture.
 *
 * The row carries the position it sits at and the kind of thing it is, so a screen reader
 * announces where it is in the list and what it is.
 */
@Composable
fun CatalogRow(
    name: String,
    detail: String,
    cover: String?,
    tag: String,
    position: RowPosition,
    onClick: () -> Unit,
    actions: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .sonoraRow(position, tag)
            .padding(
                start = ResonanceSpacing.gutter,
                end = ResonanceSpacing.sm,
                top = ResonanceSpacing.sm,
                bottom = ResonanceSpacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Artwork(
            url = cover,
            contentDescription = null,
            shape = RoundedCornerShape(ResonanceRadii.sm),
            modifier = Modifier.size(ResonanceSizes.trackArt),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actions != null) {
            MoreActionsMenu(
                contentDescription = stringResource(R.string.common_row_options, name),
                actions = actions,
            )
        }
    }
}
