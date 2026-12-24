package org.sonora.app.ui.detail

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import org.sonora.app.R
import org.sonora.app.core.model.Album
import org.sonora.app.core.model.AlbumDetail
import org.sonora.app.core.model.Artist
import org.sonora.app.core.model.ArtistDetail
import org.sonora.app.core.model.ArtistRef
import org.sonora.app.core.model.Credit
import org.sonora.app.core.model.CreditSection
import org.sonora.app.core.model.Comment
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.Pin
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.Track
import org.sonora.app.playback.RadioSeedKind
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.DetailHeroSkeleton
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.MoreActionsMenu
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.downloads.DownloadActions
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import org.sonora.app.ui.navigation.DetailKind
import org.sonora.app.ui.theme.rememberCoverTint

/** One native detail page for an album, artist, playlist, or song. */
@Composable
fun DetailScreen(
    state: DetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
    savedAlbum: Boolean = false,
    savedArtist: Boolean = false,
    savedPlaylist: Boolean = false,
    savedTrackIds: Set<String> = emptySet(),
    savedSongs: List<Track> = emptyList(),
    hasArtistBios: Boolean = false,
    pinnedTrackIds: Set<String> = emptySet(),
    pinnedAlbum: Boolean = false,
    pinnedArtist: Boolean = false,
    pinnedPlaylist: Boolean = false,
    onTogglePin: ((Pin, Boolean) -> Unit)? = null,
    onToggleTrackPin: ((Track) -> Unit)? = null,
    onToggleTrackSaved: ((Track) -> Unit)? = null,
    onMoveTrack: ((Int, Int) -> Unit)? = null,
    onToggleAlbumSaved: ((Album) -> Unit)? = null,
    onToggleArtistSaved: ((Artist) -> Unit)? = null,
    onRenamePlaylist: ((Playlist) -> Unit)? = null,
    onDeletePlaylist: ((Playlist) -> Unit)? = null,
    onTogglePlaylistVisibility: ((Playlist) -> Unit)? = null,
    onChangePlaylistCover: ((Playlist) -> Unit)? = null,
    onResetPlaylistCover: ((Playlist) -> Unit)? = null,
    onEditSmartRules: ((Playlist) -> Unit)? = null,
    smartConverts: Boolean = false,
    onSavePlaylist: ((Playlist) -> Unit)? = null,
    onRemoveTrackFromPlaylist: ((String, Track) -> Unit)? = null,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onShowSongDetails: ((Track) -> Unit)? = null,
    onStartRadio: ((RadioSeedKind, String) -> Unit)? = null,
    onPlayFrom: ((Track, Long) -> Unit)? = null,
    downloads: DownloadActions? = null,
    onDownloadAll: ((List<Track>) -> Unit)? = null,
    onLikeComment: ((Comment, Boolean) -> Unit)? = null,
    onPostComment: ((String, Comment?) -> Unit)? = null,
    onDeleteComment: ((Comment) -> Unit)? = null,
    onFindPublicCover: (() -> Unit)? = null,
    onUploadPublicCover: ((String?) -> Unit)? = null,
    onUsePublicCover: (() -> Unit)? = null,
    listenerId: String? = null,
    postingComment: Boolean = false,
    commentRefused: Boolean = false,
    repostedIds: Set<String> = emptySet(),
    onToggleRepost: ((Track) -> Unit)? = null,
    onFindByIsrc: ((String) -> Unit)? = null,
) {
    // The artist's biography and the songs the listener favorited by the artist open in
    // dialogs of their own, so the page keeps the rest of the artist in one list.
    var aboutOpen by remember { mutableStateOf(false) }
    var favoritesOpen by remember { mutableStateOf(false) }
    // The public cover of the song opens in a sheet of its own, since the cover is found
    // and uploaded away from the page.
    var coverOpen by remember { mutableStateOf(false) }
    // What the listener is writing, and the comment it answers. The field lives outside the
    // list of the page, so the words survive the comments scrolling out of view.
    var commentDraft by rememberSaveable { mutableStateOf("") }
    var commentReplyTo by rememberSaveable { mutableStateOf<String?>(null) }
    Column(modifier = modifier.fillMaxSize()) {
        DetailTopBar(
            kind = state.kind,
            onBack = onBack,
            actions = {
                when (state.kind) {
                    DetailKind.Album -> state.album?.album?.let { album ->
                        if (
                            (onToggleAlbumSaved != null && !album.local) ||
                            (onStartRadio != null && !album.local) ||
                            (onTogglePin != null && !album.local) ||
                            (onDownloadAll != null && !album.local)
                        ) {
                            MoreActionsMenu(
                                contentDescription = stringResource(
                                    R.string.common_row_options,
                                    album.name,
                                ),
                            ) { dismiss ->
                                if (onDownloadAll != null && !album.local) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.downloads_download_all))
                                        },
                                        onClick = {
                                            dismiss()
                                            onDownloadAll(state.album?.tracks.orEmpty())
                                        },
                                    )
                                }
                                if (onStartRadio != null && album.id != null && !album.local) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.common_start_radio))
                                        },
                                        onClick = {
                                            dismiss()
                                            onStartRadio(RadioSeedKind.ALBUM, album.id)
                                        },
                                    )
                                }
                                if (onTogglePin != null && album.id != null && !album.local) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (pinnedAlbum) {
                                                        R.string.common_unpin
                                                    } else {
                                                        R.string.common_pin
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onTogglePin(
                                                Pin(
                                                    kind = Pin.KIND_ALBUM,
                                                    id = album.id,
                                                    name = album.name,
                                                    subtitle = album.artistNames,
                                                    cover = album.cover,
                                                ),
                                                !pinnedAlbum,
                                            )
                                        },
                                    )
                                }
                                if (onToggleAlbumSaved != null && !album.local) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (savedAlbum) {
                                                        R.string.common_remove_saved
                                                    } else {
                                                        R.string.common_save
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onToggleAlbumSaved(album)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    DetailKind.Artist -> state.artist?.let { detail ->
                        val artist = detail.artist
                        if (
                            (onToggleArtistSaved != null && !artist.local) ||
                            (onStartRadio != null && !artist.local) ||
                            (onTogglePin != null && !artist.local)
                        ) {
                            MoreActionsMenu(
                                contentDescription = stringResource(
                                    R.string.common_row_options,
                                    artist.name,
                                ),
                            ) { dismiss ->
                                if (onStartRadio != null && artist.id != null && !artist.local) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.common_start_radio))
                                        },
                                        onClick = {
                                            dismiss()
                                            onStartRadio(RadioSeedKind.ARTIST, artist.id)
                                        },
                                    )
                                }
                                if (onTogglePin != null && artist.id != null && !artist.local) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (pinnedArtist) {
                                                        R.string.common_unpin
                                                    } else {
                                                        R.string.common_pin
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onTogglePin(
                                                Pin(
                                                    kind = Pin.KIND_ARTIST,
                                                    id = artist.id,
                                                    name = artist.name,
                                                    cover = artist.artworkUrl,
                                                ),
                                                !pinnedArtist,
                                            )
                                        },
                                    )
                                }
                                if (onToggleArtistSaved != null && !artist.local) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (savedArtist) {
                                                        R.string.common_remove_saved
                                                    } else {
                                                        R.string.common_save
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onToggleArtistSaved(artist)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    DetailKind.Playlist -> state.playlist?.playlist?.let { playlist ->
                        if (
                            onRenamePlaylist != null ||
                            onDeletePlaylist != null ||
                            onTogglePlaylistVisibility != null ||
                            onChangePlaylistCover != null ||
                            onResetPlaylistCover != null ||
                            onEditSmartRules != null ||
                            onSavePlaylist != null ||
                            onStartRadio != null ||
                            onTogglePin != null ||
                            onDownloadAll != null
                        ) {
                            MoreActionsMenu(
                                contentDescription = stringResource(
                                    R.string.common_row_options,
                                    playlist.name,
                                ),
                            ) { dismiss ->
                                if (onDownloadAll != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.downloads_download_all))
                                        },
                                        onClick = {
                                            dismiss()
                                            onDownloadAll(state.playlist?.tracks.orEmpty())
                                        },
                                    )
                                }
                                if (onStartRadio != null && playlist.id != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.common_start_radio))
                                        },
                                        onClick = {
                                            dismiss()
                                            onStartRadio(RadioSeedKind.PLAYLIST, playlist.id)
                                        },
                                    )
                                }
                                if (onTogglePin != null && playlist.id != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (pinnedPlaylist) {
                                                        R.string.common_unpin
                                                    } else {
                                                        R.string.common_pin
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onTogglePin(
                                                Pin(
                                                    kind = Pin.KIND_PLAYLIST,
                                                    id = playlist.id,
                                                    name = playlist.name,
                                                    subtitle = playlist.owner,
                                                    cover = playlist.artworkUrl,
                                                ),
                                                !pinnedPlaylist,
                                            )
                                        },
                                    )
                                }
                                if (playlist.owned && onRenamePlaylist != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.playlist_rename)) },
                                        onClick = {
                                            dismiss()
                                            onRenamePlaylist(playlist)
                                        },
                                    )
                                }
                                if (playlist.owned && onTogglePlaylistVisibility != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (playlist.isPublic) {
                                                        R.string.playlist_make_private
                                                    } else {
                                                        R.string.playlist_make_public
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onTogglePlaylistVisibility(playlist)
                                        },
                                    )
                                }
                                if (playlist.owned && onChangePlaylistCover != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.playlist_change_cover))
                                        },
                                        onClick = {
                                            dismiss()
                                            onChangePlaylistCover(playlist)
                                        },
                                    )
                                }
                                if (
                                    playlist.owned &&
                                    onResetPlaylistCover != null &&
                                    playlist.cover != null
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.playlist_remove_cover))
                                        },
                                        onClick = {
                                            dismiss()
                                            onResetPlaylistCover(playlist)
                                        },
                                    )
                                }
                                if (playlist.owned && onDeletePlaylist != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.playlist_delete)) },
                                        onClick = {
                                            dismiss()
                                            onDeletePlaylist(playlist)
                                        },
                                    )
                                }
                                if (
                                    playlist.owned &&
                                    onEditSmartRules != null &&
                                    (smartConverts || playlist.readOnly)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.smart_rules_edit_title)) },
                                        onClick = {
                                            dismiss()
                                            onEditSmartRules(playlist)
                                        },
                                    )
                                }
                                if (!playlist.owned && onSavePlaylist != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (savedPlaylist) {
                                                        R.string.common_remove_saved
                                                    } else {
                                                        R.string.common_save
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onSavePlaylist(playlist)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    DetailKind.Song -> state.song?.track?.let { track ->
                        // A file of the listener's own music is not in the provider's library,
                        // so the provider cannot take it back out of it.
                        val canSave = onToggleTrackSaved != null && !track.local
                        val canRepost = onToggleRepost != null && !track.local && track.id != null
                        val canIsrc = onFindByIsrc != null && !track.isrc.isNullOrBlank()
                        if (canSave || canRepost || canIsrc || onFindPublicCover != null) {
                            MoreActionsMenu(
                                contentDescription = stringResource(
                                    R.string.common_row_options,
                                    track.name,
                                ),
                            ) { dismiss ->
                                if (canSave) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (track.id in savedTrackIds) {
                                                        R.string.common_remove_saved
                                                    } else {
                                                        R.string.common_save
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onToggleTrackSaved(track)
                                        },
                                    )
                                }
                                if (canRepost) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (track.id in repostedIds) {
                                                        R.string.repost_undo
                                                    } else {
                                                        R.string.repost_action
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            dismiss()
                                            onToggleRepost(track)
                                        },
                                    )
                                }
                                if (canIsrc) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.isrc_lookup_action))
                                        },
                                        onClick = {
                                            dismiss()
                                            onFindByIsrc(track.isrc.orEmpty())
                                        },
                                    )
                                }
                                if (onFindPublicCover != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.cover_public))
                                        },
                                        onClick = {
                                            dismiss()
                                            coverOpen = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                    null -> Unit
                }
            },
        )
        when {
            state.loading -> DetailHeroSkeleton()
            state.error != null -> ErrorState(message = state.error, onRetry = onRetry)
            else -> DetailContent(
                state = state,
                onPlayTrack = onPlayTrack,
                onQueueTrack = onQueueTrack,
                onPlayNextTrack = onPlayNextTrack,
                onPlayLastTrack = onPlayLastTrack,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                onAddTrackToPlaylist = onAddTrackToPlaylist,
                onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
                savedTrackIds = savedTrackIds,
                savedSongs = savedSongs,
                hasArtistBios = hasArtistBios,
                pinnedTrackIds = pinnedTrackIds,
                onToggleTrackSaved = onToggleTrackSaved,
                onToggleTrackPin = onToggleTrackPin,
                onMoveTrack = onMoveTrack,
                onShowSongDetails = onShowSongDetails,
                onStartRadio = onStartRadio,
                onPlayFrom = onPlayFrom,
                downloads = downloads,
                onDownloadAll = onDownloadAll,
                onLikeComment = onLikeComment,
                onPostComment = onPostComment,
                onDeleteComment = onDeleteComment,
                listenerId = listenerId,
                postingComment = postingComment,
                commentRefused = commentRefused,
                commentDraft = commentDraft,
                onCommentDraftChange = { commentDraft = it },
                commentReplyTo = commentReplyTo,
                onCommentReplyTo = { commentReplyTo = it },
                onOpenAbout = { aboutOpen = true },
                onOpenFavorites = { favoritesOpen = true },
            )
        }
        state.artist?.let { artist ->
            if (aboutOpen) {
                AboutArtistDialog(
                    name = artist.name,
                    biography = artist.biography,
                    onDismiss = { aboutOpen = false },
                )
            }
            if (favoritesOpen) {
                val favorites = remember(savedSongs, artist.id) {
                    favoritesByArtist(savedSongs, artist.id)
                }
                ArtistFavoritesDialog(
                    songs = favorites,
                    onPlay = onPlayTrack,
                    onRemove = onToggleTrackSaved?.let { toggle ->
                        { song: Track -> toggle(song) }
                    },
                    onDismiss = { favoritesOpen = false },
                    downloads = downloads,
                )
            }
        }
        state.song?.track?.let { track ->
            if (coverOpen && onFindPublicCover != null) {
                SongCoverSheet(
                    track = track,
                    cover = state.cover,
                    onLookUp = { onFindPublicCover() },
                    onUpload = { path -> onUploadPublicCover?.invoke(path) },
                    onUse = { onUsePublicCover?.invoke() },
                    onDismiss = { coverOpen = false },
                )
            }
        }
    }
}

@Composable
private fun DetailTopBar(
    kind: DetailKind?,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
            )
        }
        Text(
            text = when (kind) {
                DetailKind.Album -> stringResource(R.string.detail_album)
                DetailKind.Artist -> stringResource(R.string.detail_artist)
                DetailKind.Playlist -> stringResource(R.string.detail_playlist)
                DetailKind.Song -> stringResource(R.string.detail_song)
                null -> stringResource(R.string.app_name)
            },
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .sonoraHeading(),
        )
        actions()
    }
}

@Composable
private fun DetailContent(
    state: DetailUiState,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onAddTrackToPlaylist: ((Track) -> Unit)?,
    onRemoveTrackFromPlaylist: ((String, Track) -> Unit)?,
    savedTrackIds: Set<String>,
    savedSongs: List<Track>,
    hasArtistBios: Boolean,
    pinnedTrackIds: Set<String>,
    onToggleTrackSaved: ((Track) -> Unit)?,
    onToggleTrackPin: ((Track) -> Unit)?,
    onMoveTrack: ((Int, Int) -> Unit)?,
    onShowSongDetails: ((Track) -> Unit)?,
    onStartRadio: ((RadioSeedKind, String) -> Unit)?,
    onPlayFrom: ((Track, Long) -> Unit)?,
    downloads: DownloadActions?,
    onDownloadAll: ((List<Track>) -> Unit)?,
    onLikeComment: ((Comment, Boolean) -> Unit)?,
    onPostComment: ((String, Comment?) -> Unit)?,
    onDeleteComment: ((Comment) -> Unit)?,
    listenerId: String?,
    postingComment: Boolean,
    commentRefused: Boolean,
    commentDraft: String,
    onCommentDraftChange: (String) -> Unit,
    commentReplyTo: String?,
    onCommentReplyTo: (String?) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenFavorites: () -> Unit,
) {
    when (state.kind) {
        DetailKind.Album -> state.album?.let { album ->
            DetailBody {
                item {
                    DetailHeader(
                        title = album.album.name.ifBlank {
                            stringResource(R.string.detail_unknown_title)
                        },
                        subtitle = album.album.artistNames,
                        artwork = album.album.coverLarge ?: album.album.cover,
                        eyebrow = stringResource(R.string.detail_album),
                    )
                }
                item { AlbumFacts(album) }
                item {
                    DetailActionStrip(
                        firstTrack = album.tracks.firstOrNull(),
                        onPlayFirst = album.tracks.firstOrNull()?.let { track ->
                            { onPlayTrack(track) }
                        },
                        onStartRadio = if (onStartRadio != null && album.album.id != null) {
                            { onStartRadio(RadioSeedKind.ALBUM, album.album.id) }
                        } else {
                            null
                        },
                        onDownloadAll = if (onDownloadAll != null && album.tracks.isNotEmpty()) {
                            { onDownloadAll(album.tracks) }
                        } else {
                            null
                        },
                        collectionTracks = album.tracks,
                        downloads = downloads,
                    )
                }
                item {
                    TrackList(
                        title = stringResource(R.string.detail_tracks),
                        tracks = album.tracks,
                        onPlayTrack = onPlayTrack,
                        onQueueTrack = onQueueTrack,
                        onPlayNextTrack = onPlayNextTrack,
                        onPlayLastTrack = onPlayLastTrack,
                        onAddTrackToPlaylist = onAddTrackToPlaylist,
                        savedTrackIds = savedTrackIds,
                        pinnedTrackIds = pinnedTrackIds,
                        onToggleTrackSaved = onToggleTrackSaved,
                        onToggleTrackPin = onToggleTrackPin,
                        onShowSongDetails = onShowSongDetails,
                        onStartRadio = onStartRadio,
                        downloads = downloads,
                        showPlayCounts = true,
                    )
                }
                item { Copyrights(album.copyrights) }
                state.albumCatalogue?.let { catalogue ->
                    item {
                        AlbumRail(
                            title = stringResource(R.string.detail_more_from_artist),
                            albums = catalogue.alsoLike,
                            onOpenAlbum = onOpenAlbum,
                        )
                    }
                    item {
                        ArtistRail(
                            title = stringResource(R.string.detail_similar_artists),
                            artists = catalogue.similar,
                            onOpenArtist = onOpenArtist,
                        )
                    }
                }
            }
        }
        DetailKind.Artist -> state.artist?.let { artist ->
            val releases = state.artistCatalogue?.albums?.ifEmpty { artist.albums }
                ?: artist.albums
            val topTracks = state.artistCatalogue?.topTracks?.ifEmpty { artist.topTracks }
                ?: artist.topTracks
            // The songs the listener favorited by this artist, which the page opens in a
            // dialog of their own.
            val favorites = remember(savedSongs, artist.id) {
                favoritesByArtist(savedSongs, artist.id)
            }
            DetailBody {
                item {
                    DetailHeader(
                        title = artist.name.ifBlank {
                            stringResource(R.string.detail_unknown_title)
                        },
                        subtitle = null,
                        artwork = artist.coverLarge ?: artist.banner,
                        circular = true,
                        eyebrow = stringResource(R.string.detail_artist),
                    )
                }
                item { ArtistFacts(artist) }
                item {
                    DetailActionStrip(
                        firstTrack = topTracks.firstOrNull(),
                        onPlayFirst = topTracks.firstOrNull()?.let { track ->
                            { onPlayTrack(track) }
                        },
                        onStartRadio = if (onStartRadio != null && artist.id != null && !artist.local) {
                            { onStartRadio(RadioSeedKind.ARTIST, artist.id) }
                        } else {
                            null
                        },
                        onDownloadAll = null,
                    )
                }
                if (hasArtistBios && !artist.local) {
                    item {
                        AboutArtistCard(
                            artist = artist,
                            onOpen = onOpenAbout,
                        )
                    }
                }
                if (favorites.isNotEmpty()) {
                    item {
                        ArtistFavoritesButton(
                            count = favorites.size,
                            onClick = onOpenFavorites,
                        )
                    }
                }
                item {
                    AlbumRail(
                        title = stringResource(R.string.detail_albums),
                        albums = releases,
                        onOpenAlbum = onOpenAlbum,
                    )
                }
                item {
                    TrackList(
                        title = stringResource(R.string.detail_top_tracks),
                        tracks = topTracks,
                        onPlayTrack = onPlayTrack,
                        onQueueTrack = onQueueTrack,
                        onPlayNextTrack = onPlayNextTrack,
                        onPlayLastTrack = onPlayLastTrack,
                        onAddTrackToPlaylist = onAddTrackToPlaylist,
                        savedTrackIds = savedTrackIds,
                        pinnedTrackIds = pinnedTrackIds,
                        onToggleTrackSaved = onToggleTrackSaved,
                        onToggleTrackPin = onToggleTrackPin,
                        onShowSongDetails = onShowSongDetails,
                        onStartRadio = onStartRadio,
                        downloads = downloads,
                        showPlayCounts = true,
                    )
                }
                state.artistCatalogue?.let { catalogue ->
                    item {
                        AlbumRail(
                            title = stringResource(R.string.detail_appears_on),
                            albums = catalogue.appearsOn,
                            onOpenAlbum = onOpenAlbum,
                        )
                    }
                    item {
                        PlaylistRail(
                            title = stringResource(R.string.detail_playlists),
                            playlists = catalogue.playlists,
                        )
                    }
                }
            }
        }
        DetailKind.Playlist -> state.playlist?.let { playlist ->
            DetailBody {
                item {
                    DetailHeader(
                        title = playlist.playlist.name.ifBlank {
                            stringResource(R.string.detail_unknown_title)
                        },
                        subtitle = playlist.playlist.owner,
                        artwork = playlist.playlist.artworkUrl,
                        eyebrow = stringResource(R.string.detail_playlist),
                    )
                }
                item { PlaylistFacts(playlist.playlist) }
                item {
                    DetailActionStrip(
                        firstTrack = playlist.tracks.firstOrNull(),
                        onPlayFirst = playlist.tracks.firstOrNull()?.let { track ->
                            { onPlayTrack(track) }
                        },
                        onStartRadio = if (onStartRadio != null && playlist.playlist.id != null) {
                            { onStartRadio(RadioSeedKind.PLAYLIST, playlist.playlist.id) }
                        } else {
                            null
                        },
                        onDownloadAll = if (onDownloadAll != null && playlist.tracks.isNotEmpty()) {
                            { onDownloadAll(playlist.tracks) }
                        } else {
                            null
                        },
                        collectionTracks = playlist.tracks,
                        downloads = downloads,
                    )
                }
                item {
                    TrackList(
                        title = stringResource(R.string.detail_tracks),
                        tracks = playlist.tracks,
                        onPlayTrack = onPlayTrack,
                        onQueueTrack = onQueueTrack,
                        onPlayNextTrack = onPlayNextTrack,
                        onPlayLastTrack = onPlayLastTrack,
                        onAddTrackToPlaylist = onAddTrackToPlaylist,
                        onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
                        playlistId = playlist.playlist.id,
                        savedTrackIds = savedTrackIds,
                        pinnedTrackIds = pinnedTrackIds,
                        onToggleTrackSaved = onToggleTrackSaved,
                        onToggleTrackPin = onToggleTrackPin,
                        onMoveTrack = onMoveTrack,
                        onShowSongDetails = onShowSongDetails,
                        onStartRadio = onStartRadio,
                        downloads = downloads,
                    )
                }
            }
        }
        DetailKind.Song -> state.song?.let { song ->
            DetailBody {
                item {
                    SongHeader(
                        name = song.track.name.ifBlank {
                            stringResource(R.string.detail_unknown_title)
                        },
                        artwork = song.track.cover,
                        artists = song.track.artistRefs,
                        artistNames = song.track.artistNames,
                        albumName = song.track.album,
                        albumId = song.track.albumId,
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                    )
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(onClick = { onPlayTrack(song.track) }) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                            )
                            Text(
                                text = stringResource(R.string.common_play),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        Button(onClick = { onQueueTrack(song.track) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = null,
                            )
                            Text(
                                text = stringResource(R.string.common_queue),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        val trackId = song.track.id
                        if (
                            onStartRadio != null &&
                            trackId != null &&
                            song.track.playable &&
                            !song.track.local
                        ) {
                            Button(onClick = { onStartRadio(RadioSeedKind.TRACK, trackId) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Radio,
                                    contentDescription = null,
                                )
                                Text(
                                    text = stringResource(R.string.common_start_radio),
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                }
                item {
                    SongFacts(
                        song.playCount,
                        song.engagement.likes,
                        song.engagement.reposts,
                        song.engagement.comments,
                        song.engagement.closed,
                    )
                }
                if (!song.description.isNullOrBlank()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_description),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = song.description,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!song.label.isNullOrBlank()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_label, song.label),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item { Credits(song.credits) }
                item {
                    SongCommentsSection(
                        track = song.track,
                        comments = state.comments,
                        failed = state.commentsFailed,
                        onPlayFrom = onPlayFrom,
                        onLikeComment = onLikeComment,
                        onPostComment = onPostComment,
                        onDeleteComment = onDeleteComment,
                        listenerId = listenerId,
                        posting = postingComment,
                        refused = commentRefused,
                        draft = commentDraft,
                        onDraftChange = onCommentDraftChange,
                        replyToId = commentReplyTo,
                        onReplyTo = onCommentReplyTo,
                    )
                }
            }
        }
        null -> EmptyState(message = stringResource(R.string.detail_empty))
    }
}

@Composable
private fun DetailBody(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        content = content,
    )
}

@Composable
private fun DetailHeader(
    title: String,
    subtitle: String?,
    artwork: String?,
    circular: Boolean = false,
    eyebrow: String? = null,
) {
    val colors = org.sonora.app.ui.theme.Resonance.colors
    val palette = org.sonora.app.ui.theme.rememberCoverPalette(artwork)
    val artShape = if (circular) CircleShape else RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to palette.primary.copy(alpha = if (colors.isDark) 0.78f else 0.24f),
                        0.55f to palette.secondary.copy(alpha = if (colors.isDark) 0.28f else 0.10f),
                        1f to colors.canvas,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Artwork(
                url = artwork,
                contentDescription = stringResource(R.string.common_artist_artwork, title),
                shape = artShape,
                modifier = Modifier
                    .size(216.dp)
                    .aspectRatio(1f)
                    .shadow(
                        elevation = if (colors.isDark) 28.dp else 12.dp,
                        shape = artShape,
                        ambientColor = palette.primary,
                        spotColor = Color.Black,
                    ),
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!eyebrow.isNullOrBlank()) {
                    org.sonora.app.ui.components.ResonanceEyebrow(
                        text = eyebrow,
                        color = colors.accent,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.ink,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.inkMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Prominent Play / Radio / Download hero action strip on Album, Artist, and Playlist pages. */
@Composable
private fun DetailActionStrip(
    firstTrack: Track?,
    onPlayFirst: (() -> Unit)?,
    onStartRadio: (() -> Unit)?,
    onDownloadAll: (() -> Unit)?,
    collectionTracks: List<Track> = emptyList(),
    downloads: DownloadActions? = null,
) {
    if (onPlayFirst == null && onStartRadio == null && onDownloadAll == null) return
    val colors = org.sonora.app.ui.theme.Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onPlayFirst != null && firstTrack != null) {
            Button(
                onClick = onPlayFirst,
                shape = RoundedCornerShape(999.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp),
            ) {
                Icon(
                    painter = org.sonora.app.ui.components.ResonanceIcons.play,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.common_play),
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        if (onStartRadio != null) {
            IconButton(
                onClick = onStartRadio,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceHigh),
            ) {
                Icon(
                    painter = org.sonora.app.ui.components.ResonanceIcons.radio,
                    contentDescription = stringResource(R.string.common_start_radio),
                    tint = colors.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (onDownloadAll != null) {
            val anyRunning = downloads != null && collectionTracks.any {
                downloads.stateOf(it) == DownloadState.RUNNING
            }
            val allDone = downloads != null && collectionTracks.isNotEmpty() && collectionTracks.all {
                downloads.stateOf(it) == DownloadState.DONE
            }
            IconButton(
                onClick = onDownloadAll,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (anyRunning || allDone) colors.accentSoft else colors.surfaceHigh),
            ) {
                when {
                    anyRunning -> androidx.compose.material3.CircularProgressIndicator(
                        color = colors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    allDone -> Icon(
                        painter = org.sonora.app.ui.components.ResonanceIcons.verified,
                        contentDescription = stringResource(R.string.downloads_all_downloaded),
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    else -> Icon(
                        painter = org.sonora.app.ui.components.ResonanceIcons.download,
                        contentDescription = stringResource(R.string.downloads_download_all),
                        tint = colors.ink,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** The facts a release page states about itself: when it came out, who put it out, how long it is. */
@Composable
private fun AlbumFacts(album: AlbumDetail) {
    val facts = buildList {
        val released = album.releaseDate?.takeIf { it.isNotBlank() }
        released?.let { add(stringResource(R.string.detail_release_date, it)) }
        album.album.year.takeIf { it > 0 && released == null }?.let { add(it.toString()) }
        album.label?.takeIf { it.isNotBlank() }?.let {
            add(stringResource(R.string.detail_label, it))
        }
        if (album.tracks.isNotEmpty()) {
            add(
                pluralStringResource(
                    R.plurals.detail_track_count,
                    album.tracks.size,
                    album.tracks.size,
                ),
            )
        }
    }
    if (facts.isEmpty()) return
    Text(
        text = facts.joinToString(" · "),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The facts an artist page states about itself: how many listen, and how many follow. */
@Composable
private fun ArtistFacts(artist: org.sonora.app.core.model.ArtistDetail) {
    val facts = buildList {
        artist.monthlyListeners?.let {
            add(stringResource(R.string.detail_listeners, formatCount(it)))
        }
        artist.followers?.let {
            add(stringResource(R.string.detail_followers, formatCount(it)))
        }
    }
    if (facts.isEmpty()) return
    Text(
        text = facts.joinToString(" · "),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The facts a playlist page states about itself: how long it is and who may see it. */
@Composable
private fun PlaylistFacts(playlist: Playlist) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (playlist.trackCount > 0) {
            Text(
                text = pluralStringResource(
                    R.plurals.detail_track_count,
                    playlist.trackCount,
                    playlist.trackCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (playlist.isPublic) {
            AssistChip(
                onClick = {},
                label = { Text(stringResource(R.string.common_playlist_public)) },
            )
        }
        if (playlist.collaborative) {
            AssistChip(
                onClick = {},
                label = { Text(stringResource(R.string.common_playlist_collaborative)) },
            )
        }
    }
}

/** The copyright lines a release carries. */
@Composable
private fun Copyrights(copyrights: List<String>) {
    if (copyrights.isEmpty()) return
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        copyrights.forEach { line ->
            Text(
                text = stringResource(R.string.detail_copyright, line),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The counts a song page states about itself. */
@Composable
private fun SongFacts(
    plays: Long?,
    likes: Long?,
    reposts: Long?,
    comments: Long?,
    closed: Boolean,
) {
    val facts = buildList {
        plays?.let { add(stringResource(R.string.detail_plays, formatCount(it))) }
        likes?.let { add(stringResource(R.string.detail_likes, formatCount(it))) }
        reposts?.let { add(stringResource(R.string.detail_reposts, formatCount(it))) }
        comments?.let { add(stringResource(R.string.detail_comments, formatCount(it))) }
    }
    if (facts.isEmpty() && !closed) return
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (facts.isNotEmpty()) {
            Text(
                text = facts.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (closed) {
            Text(
                text = stringResource(R.string.detail_comments_closed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The people a song credits, grouped by what they did. */
@Composable
private fun Credits(credits: List<Credit>) {
    Text(
        text = stringResource(R.string.detail_credits),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.titleLarge,
    )
    if (credits.isEmpty()) {
        EmptyState(message = stringResource(R.string.detail_no_credits))
        return
    }
    val sections = listOf(
        CreditSection.PERFORMANCE,
        CreditSection.WRITING,
        CreditSection.PRODUCTION,
        CreditSection.SOURCE,
    )
    sections.forEach { section ->
        val inSection = credits.filter { it.section == section }
        if (inSection.isEmpty()) return@forEach
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            inSection.forEach { credit ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = credit.name,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = credit.role,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The header of a song page: what it is, who made it, and where it sits. */
@Composable
private fun SongHeader(
    name: String,
    artwork: String?,
    artists: List<org.sonora.app.core.model.ArtistRef>,
    artistNames: String,
    albumName: String,
    albumId: String?,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
) {
    val ambientTint = rememberCoverTint(artwork)
    val canvas = MaterialTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to ambientTint.copy(alpha = 0.72f),
                        0.72f to ambientTint.copy(alpha = 0.16f),
                        1f to canvas,
                    ),
                ),
            ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            Artwork(
                url = artwork,
                contentDescription = stringResource(R.string.common_artwork, name),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .size(200.dp)
                    .aspectRatio(1f)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(16.dp),
                        ambientColor = ambientTint,
                        spotColor = Color.Black,
                    ),
            )
            Text(
                text = name,
                modifier = Modifier.padding(top = 18.dp),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        if (artists.isNotEmpty()) {
            artists.forEach { artist ->
                val id = artist.id
                if (id != null) {
                    Text(
                        text = artist.name,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clickable { onOpenArtist(id) },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = artist.name,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else if (artistNames.isNotBlank()) {
            Text(
                text = artistNames,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (albumName.isNotBlank()) {
            val id = albumId
            Text(
                text = albumName,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .then(if (id != null) Modifier.clickable { onOpenAlbum(id) } else Modifier),
                style = MaterialTheme.typography.bodyMedium,
                color = if (id != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    }
}

@Composable
private fun TrackList(
    title: String,
    tracks: List<Track>,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onAddTrackToPlaylist: ((Track) -> Unit)? = null,
    onRemoveTrackFromPlaylist: ((String, Track) -> Unit)? = null,
    playlistId: String? = null,
    savedTrackIds: Set<String> = emptySet(),
    pinnedTrackIds: Set<String> = emptySet(),
    onToggleTrackSaved: ((Track) -> Unit)? = null,
    onToggleTrackPin: ((Track) -> Unit)? = null,
    onMoveTrack: ((Int, Int) -> Unit)? = null,
    onShowSongDetails: ((Track) -> Unit)? = null,
    onStartRadio: ((RadioSeedKind, String) -> Unit)? = null,
    showPlayCounts: Boolean = false,
    downloads: DownloadActions? = null,
) {
    Column {
        Text(
            text = title,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .sonoraHeading(),
            style = MaterialTheme.typography.titleLarge,
        )
        if (tracks.isEmpty()) {
            EmptyState(message = stringResource(R.string.detail_empty))
        } else {
            tracks.forEachIndexed { index, track ->
                TrackRow(
                    track = track,
                    onPlay = { onPlayTrack(track) },
                    onQueue = { onQueueTrack(track) },
                    onPlayNext = { onPlayNextTrack(track) },
                    onPlayLast = { onPlayLastTrack(track) },
                    // The desktop keeps the plays of a song in a column of its own, which a
                    // phone has no room for, so they sit under the song instead.
                    detail = if (showPlayCounts) {
                        track.playCount?.let { stringResource(R.string.detail_plays, formatCount(it)) }
                    } else {
                        null
                    },
                    onAddToPlaylist = if (onAddTrackToPlaylist != null) {
                        { onAddTrackToPlaylist(track) }
                    } else {
                        null
                    },
                    onRemoveFromPlaylist = if (playlistId != null) {
                        { onRemoveTrackFromPlaylist?.invoke(playlistId, track) }
                    } else {
                        null
                    },
                    saved = track.id in savedTrackIds,
                    onToggleSaved = if (onToggleTrackSaved != null) {
                        { onToggleTrackSaved(track) }
                    } else {
                        null
                    },
                    pinned = track.id in pinnedTrackIds,
                    onTogglePin = if (onToggleTrackPin != null) {
                        { onToggleTrackPin(track) }
                    } else {
                        null
                    },
                    onMoveUp = if (onMoveTrack != null && index > 0) {
                        { onMoveTrack(index, index - 1) }
                    } else {
                        null
                    },
                    onMoveDown = if (onMoveTrack != null && index < tracks.lastIndex) {
                        { onMoveTrack(index, index + 1) }
                    } else {
                        null
                    },
                    onShowDetails = if (onShowSongDetails != null) {
                        { onShowSongDetails(track) }
                    } else {
                        null
                    },
                    onStartRadio = if (onStartRadio != null && track.id != null) {
                        { onStartRadio(RadioSeedKind.TRACK, track.id) }
                    } else {
                        null
                    },
                    downloadState = downloads?.stateOf(track) ?: DownloadState.NONE,
                    downloadProgress = downloads?.progressOf(track),
                    onDownload = downloads?.let { action ->
                        { action.onToggle(track) }
                    },
                    position = RowPosition(index, tracks.size),
                )
            }
        }
    }
}

@Composable
private fun AlbumRail(
    title: String,
    albums: List<Album>,
    onOpenAlbum: (String) -> Unit,
) {
    if (albums.isEmpty()) return
    Column {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = albums,
                key = { index, album -> "${index}:${album.id ?: album.name}" },
            ) { _, album ->
                AlbumCard(album = album, onClick = { album.id?.let(onOpenAlbum) })
            }
        }
    }
}

@Composable
private fun ArtistRail(
    title: String,
    artists: List<Artist>,
    onOpenArtist: (String) -> Unit,
) {
    if (artists.isEmpty()) return
    Column {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = artists,
                key = { index, artist -> "${index}:${artist.id ?: artist.name}" },
            ) { _, artist ->
                ArtistCard(artist = artist, onClick = { artist.id?.let(onOpenArtist) })
            }
        }
    }
}

@Composable
private fun PlaylistRail(
    title: String,
    playlists: List<Playlist>,
) {
    if (playlists.isEmpty()) return
    Column {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = playlists,
                key = { index, playlist -> "${index}:${playlist.id ?: playlist.name}" },
            ) { _, playlist ->
                PlaylistCard(playlist = playlist)
            }
        }
    }
}

@Composable
private fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .size(width = 160.dp, height = 196.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Artwork(
            url = album.coverLarge ?: album.cover,
            contentDescription = stringResource(R.string.common_artist_artwork, album.name),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = RoundedCornerShape(12.dp),
        )
        Text(
            text = album.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = album.artistNames,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistCard(
    artist: Artist,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .size(width = 140.dp, height = 176.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(
            url = artist.artworkUrl,
            contentDescription = stringResource(R.string.common_artist_artwork, artist.name),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = CircleShape,
        )
        Text(
            text = artist.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
) {
    Column(
        modifier = Modifier.size(width = 160.dp, height = 196.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Artwork(
            url = playlist.artworkUrl,
            contentDescription = stringResource(R.string.common_artist_artwork, playlist.name),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = RoundedCornerShape(12.dp),
        )
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = playlist.owner,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A count as the listener reads it: thousands and millions lose their last digits. */
internal fun formatCount(count: Long): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}
