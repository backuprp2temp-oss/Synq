package org.sonora.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.HomeItem
import org.sonora.app.core.model.HomeItemKind
import org.sonora.app.core.model.Track
import org.sonora.app.ui.theme.PlayingBarsIndicator
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.pressScale

/** Section shelf heading with crisp Lucide chevron affordance when navigable. */
@Composable
fun ShelfTitle(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = Resonance.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .heightIn(min = ResonanceSizes.touchTarget)
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = ResonanceSpacing.gutter, vertical = ResonanceSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            modifier = Modifier
                .weight(1f)
                .sonoraHeading(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onClick != null) {
            Icon(
                painter = ResonanceIcons.chevronRight,
                contentDescription = null,
                tint = colors.inkSubtle,
                modifier = Modifier.size(ResonanceSizes.iconMd),
            )
        }
    }
}

/** Borderless tonal tile for the 2-column Quick Picks grid on Home with press spring. */
@Composable
fun QuickPickTile(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    playing: Boolean = false,
) {
    val colors = Resonance.colors
    val shape = RoundedCornerShape(ResonanceRadii.md)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .height(ResonanceSizes.quickPickHeight)
            .pressScale(interaction)
            .clip(shape)
            .background(if (isCurrent) colors.accentSoft else colors.surface)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Artwork(
                url = track.cover,
                contentDescription = null,
                targetSize = ResonanceSizes.quickPickHeight,
                shape = RoundedCornerShape(
                    topStart = ResonanceRadii.md,
                    bottomStart = ResonanceRadii.md,
                ),
                showBorder = false,
                modifier = Modifier
                    .size(ResonanceSizes.quickPickHeight)
                    .fillMaxHeight(),
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .size(ResonanceSizes.quickPickHeight)
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    PlayingBarsIndicator(playing = playing, height = 14.dp)
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = ResonanceSpacing.md),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) colors.accent else colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One borderless card of a shelf that holds songs. */
@Composable
fun ShelfTrackCard(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Resonance.colors
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(ResonanceSizes.shelfCardWidth)
            .pressScale(interaction)
            .clip(RoundedCornerShape(ResonanceRadii.md))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
    ) {
        Artwork(
            url = track.cover,
            contentDescription = null,
            shape = RoundedCornerShape(ResonanceRadii.md),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artistNames.ifBlank {
                    stringResource(R.string.common_unknown_artist)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One borderless card of a shelf that holds releases, playlists, circular artists, or categories. */
@Composable
fun ShelfItemCard(
    item: HomeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Resonance.colors
    val isArtist = item.kind == HomeItemKind.Artist
    val shape = if (isArtist) CircleShape else RoundedCornerShape(ResonanceRadii.md)
    val icon = when (item.kind) {
        HomeItemKind.Track -> ResonanceIcons.music
        HomeItemKind.Album -> ResonanceIcons.disc
        HomeItemKind.Artist -> ResonanceIcons.user
        HomeItemKind.Playlist -> ResonanceIcons.queue
        HomeItemKind.Genre -> ResonanceIcons.audioLines
    }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(ResonanceSizes.shelfCardWidth)
            .pressScale(interaction)
            .clip(RoundedCornerShape(ResonanceRadii.md))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(colors.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (item.cover != null) {
                Artwork(
                    url = item.cover,
                    contentDescription = null,
                    shape = shape,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = icon,
                    contentDescription = null,
                    tint = colors.inkSubtle,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Column(
            horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
                )
            }
        }
    }
}
