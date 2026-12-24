package org.sonora.app.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.ArtistDetail
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.ObsidianCard
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.downloads.DownloadActions

/**
 * A biography as the app draws it.
 *
 * A provider may mark the words inside a biography with `<i>` tags, as Apple does. The tags are
 * not shown; the words inside them are drawn slanted, the way the desktop draws them.
 */
data class Biography(
    /** The biography as plain text, without the tags. */
    val text: String = "",
    /** The parts of the text that are drawn slanted. */
    val italics: List<IntRange> = emptyList(),
)

/**
 * Reads a biography the way the provider writes it.
 *
 * A tag without its partner, or one this does not know, is dropped rather than shown, so a
 * biography never shows markup to the listener.
 */
fun readBiography(biography: String?): Biography {
    val text = biography ?: return Biography()
    if (text.isEmpty()) {
        return Biography()
    }
    val plain = StringBuilder()
    val italics = mutableListOf<IntRange>()
    var open: Int? = null
    var rest: String = text
    while (true) {
        val at = rest.indexOf('<')
        if (at < 0) {
            break
        }
        plain.append(rest, 0, at)
        val end = rest.indexOf('>', at)
        if (end < 0) {
            // A tag that is never closed is dropped, and the words after it are kept.
            plain.append(rest, at, rest.length)
            rest = ""
            break
        }
        when (rest.substring(at, end + 1)) {
            "<i>", "<I>" -> open = plain.length
            "</i>", "</I>" -> {
                val start = open
                open = null
                if (start != null && start < plain.length) {
                    italics += start until plain.length
                }
            }
            else -> {}
        }
        rest = rest.substring(end + 1)
    }
    plain.append(rest)
    return Biography(plain.toString(), italics)
}

/**
 * The songs the listener favorited by one artist.
 *
 * A song belongs to an artist by the id the provider gave that artist, so a song with no
 * artist of its own belongs to nobody.
 */
fun favoritesByArtist(songs: List<Track>, artistId: String?): List<Track> {
    if (artistId.isNullOrEmpty()) {
        return emptyList()
    }
    return songs.filter { song -> song.artistRefs.any { it.id == artistId } }
}

/**
 * The card that tells what an artist is about.
 *
 * The card holds a few lines of the artist's biography and opens the whole of it, so a long
 * one does not push the rest of the page away.
 */
@Composable
fun AboutArtistCard(
    artist: ArtistDetail,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val biography = readBiography(artist.biography)
    ObsidianCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(
                url = artist.coverLarge,
                contentDescription = null,
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.artist_about),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = biography.text.ifBlank {
                        stringResource(R.string.artist_about_fallback)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The whole of an artist's biography, in a dialog of its own. */
@Composable
fun AboutArtistDialog(
    name: String,
    biography: String?,
    onDismiss: () -> Unit,
) {
    val text = readBiography(biography)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.artist_about)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = name, style = MaterialTheme.typography.titleMedium)
                if (text.text.isBlank()) {
                    Text(
                        text = stringResource(R.string.artist_about_fallback),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = text.annotated(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

/** The row that opens the songs the listener favorited by one artist. */
@Composable
fun ArtistFavoritesButton(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Icon(imageVector = Icons.Rounded.Favorite, contentDescription = null)
        Text(
            text = pluralStringResource(R.plurals.artist_favorite_songs_count, count, count),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** The songs the listener favorited by one artist, in a dialog of their own. */
@Composable
fun ArtistFavoritesDialog(
    songs: List<Track>,
    onPlay: (Track) -> Unit,
    onRemove: ((Track) -> Unit)?,
    onDismiss: () -> Unit,
    downloads: DownloadActions? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.artist_favorite_songs)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                songs.forEach { song ->
                    TrackRow(
                        track = song,
                        onPlay = { onPlay(song) },
                        onQueue = {},
                        onPlayNext = {},
                        onPlayLast = {},
                        // A file of the listener's own music is not in the provider's library,
                        // so the provider cannot take it back out of it.
                        onRemove = onRemove
                            ?.takeIf { !song.local }
                            ?.let { remove -> { remove(song) } },
                        removeLabel = stringResource(R.string.common_remove_saved),
                        downloadState = downloads?.stateOf(song) ?: DownloadState.NONE,
                        downloadProgress = downloads?.progressOf(song),
                        onDownload = downloads?.let { action ->
                            { action.onToggle(song) }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

/** The biography as the app draws it, with the marked words slanted. */
private fun Biography.annotated(): AnnotatedString = AnnotatedString.Builder().apply {
    append(text)
    italics.forEach { range ->
        addStyle(SpanStyle(fontStyle = FontStyle.Italic), range.first, range.last + 1)
    }
}.toAnnotatedString()
