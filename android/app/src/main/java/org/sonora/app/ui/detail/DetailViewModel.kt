package org.sonora.app.ui.detail

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.AlbumCatalogue
import org.sonora.app.core.model.AlbumDetail
import org.sonora.app.core.model.ArtistCatalogue
import org.sonora.app.core.model.ArtistDetail
import org.sonora.app.core.model.Comment
import org.sonora.app.core.model.CommentParent
import org.sonora.app.core.model.CommentPost
import org.sonora.app.core.model.CoverQuery
import org.sonora.app.core.model.PlaylistDetail
import org.sonora.app.core.model.SongComments
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.TrackDetail
import org.sonora.app.ui.navigation.DetailKind

/** What a comment the listener wrote reported to the listener. */
sealed interface CommentMessage {
    /** The comment could not be deleted. */
    data object DeleteFailed : CommentMessage
}

/** The state of one native album, artist, playlist, or song page. */
data class DetailUiState(
    val kind: DetailKind? = null,
    val id: String? = null,
    val loading: Boolean = true,
    val album: AlbumDetail? = null,
    val artist: ArtistDetail? = null,
    val playlist: PlaylistDetail? = null,
    val song: TrackDetail? = null,
    /** The releases a release page lists as related, loaded after the page itself. */
    val albumCatalogue: AlbumCatalogue? = null,
    /** The rest of an artist page, loaded after the page itself. */
    val artistCatalogue: ArtistCatalogue? = null,
    /** The comments listeners left on the song, loaded after the page itself. */
    val comments: SongComments? = null,
    /** Whether the comments of the song could not be read. */
    val commentsFailed: Boolean = false,
    /** Whether a comment the listener wrote is on its way. */
    val postingComment: Boolean = false,
    /** Whether the comment the listener wrote last did not go through. */
    val commentRefused: Boolean = false,
    /** What the app knows about the public cover of the song. */
    val cover: CoverState = CoverState.Idle,
    val error: String? = null,
) {
    val tracks: List<Track>
        get() = album?.tracks ?: artist?.topTracks ?: playlist?.tracks.orEmpty()
}

/** Loads a detail page from the route arguments and native bridge. */
class DetailViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val coverStore = (application as SonoraApplication).coverStore
    private val kind = savedStateHandle.get<String>("kind")
        ?.lowercase()
        ?.let { value -> DetailKind.entries.firstOrNull { it.name.lowercase() == value } }
    private val id = savedStateHandle.get<String>("id").orEmpty()
    private val mutableState = MutableStateFlow(DetailUiState(kind = kind, id = id))
    private var loadJob: Job? = null
    private val mutableMessages = MutableSharedFlow<CommentMessage>(extraBufferCapacity = 4)
    private val commentLikeSeq = mutableMapOf<String, Long>()

    /** The current detail-page state. */
    val state: StateFlow<DetailUiState> = mutableState.asStateFlow()

    /** What each comment the listener wrote reported to the listener. */
    val messages: SharedFlow<CommentMessage> = mutableMessages.asSharedFlow()

    init {
        refresh()
    }

    /** Reloads the current detail page. */
    fun refresh() {
        val pageKind = kind
        if (pageKind == null || id.isBlank()) {
            mutableState.value = DetailUiState(
                kind = pageKind,
                id = id,
                loading = false,
                error = getApplication<Application>().getString(R.string.detail_missing_id),
            )
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update { it.copy(loading = true, error = null) }
            try {
                when (pageKind) {
                    DetailKind.Album -> {
                        val album = coreClient.album(id)
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            album = album,
                        )
                        loadAlbumCatalogue(album)
                    }
                    DetailKind.Artist -> {
                        val artist = coreClient.artist(id)
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            artist = artist,
                        )
                        loadArtistCatalogue()
                    }
                    DetailKind.Playlist -> {
                        val playlist = coreClient.playlist(id)
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            playlist = playlist,
                        )
                    }
                    DetailKind.Song -> {
                        val song = coreClient.track(id)
                        // The public cover the listener chose for this song is the one the
                        // page shows, rather than the one the provider names.
                        val chosen = coverStore.coverOf(song.track.id)
                        val shown = if (chosen == null) {
                            song
                        } else {
                            song.copy(track = song.track.copy(cover = chosen))
                        }
                        mutableState.value = DetailUiState(
                            kind = pageKind,
                            id = id,
                            loading = false,
                            song = shown,
                        )
                        loadComments()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        loading = false,
                        error = error.message ?: error::class.java.simpleName,
                    )
                }
            }
        }
    }

    /**
     * Loads the releases a release page lists as related.
     *
     * The rail is a second read that may fail on its own, so a page whose songs are already
     * on screen keeps them rather than turning into an error.
     */
    private suspend fun loadAlbumCatalogue(album: AlbumDetail) {
        val artistId = album.album.artistRefs.firstNotNullOfOrNull { it.id }
        val catalogue = try {
            coreClient.albumCatalogue(id, artistId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (catalogue != null) {
            mutableState.update { it.copy(albumCatalogue = catalogue) }
        }
    }

    /**
     * Loads the rest of an artist page.
     *
     * The discography is a second read that may fail on its own, so a page whose overview is
     * already on screen keeps it rather than turning into an error.
     */
    private suspend fun loadArtistCatalogue() {
        val catalogue = try {
            coreClient.artistCatalogue(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (catalogue != null) {
            mutableState.update { it.copy(artistCatalogue = catalogue) }
        }
    }

    /**
     * Loads the comments listeners left on the song.
     *
     * The comments are a second read that may fail on its own, so a page whose song is already
     * on screen keeps it rather than turning into an error.
     */
    private suspend fun loadComments() {
        try {
            val comments = coreClient.songComments(id)
            mutableState.update { it.copy(comments = comments, commentsFailed = false) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.update { it.copy(commentsFailed = true) }
        }
    }

    /**
     * Likes a comment on the song, or takes the like back.
     *
     * The like is shown at once and put back as it was when the provider refuses it, the way
     * the desktop app does it.
     */
    fun setCommentLiked(comment: Comment, liked: Boolean) {
        val trackId = id
        if (trackId.isBlank()) return
        val prior = mutableState.value.comments?.comments?.firstOrNull { it.id == comment.id }
        val seq = (commentLikeSeq[comment.id] ?: 0L) + 1L
        commentLikeSeq[comment.id] = seq
        mutableState.update { state ->
            val comments = state.comments ?: return@update state
            state.copy(
                comments = comments.copy(
                    comments = comments.comments.map { held ->
                        if (held.id != comment.id) {
                            held
                        } else {
                            held.copy(
                                liked = liked,
                                likes = held.likes?.let { count ->
                                    if (liked) count + 1 else (count - 1).coerceAtLeast(0)
                                },
                            )
                        }
                    },
                ),
            )
        }
        viewModelScope.launch {
            try {
                coreClient.setCommentLiked(trackId, comment.id, liked)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (commentLikeSeq[comment.id] != seq) return@launch
                mutableState.update { state ->
                    val comments = state.comments ?: return@update state
                    state.copy(
                        comments = comments.copy(
                            comments = comments.comments.map { held ->
                                if (held.id != comment.id) {
                                    held
                                } else {
                                    held.copy(
                                        liked = prior?.liked ?: !liked,
                                        likes = prior?.likes ?: held.likes,
                                    )
                                }
                            },
                        ),
                    )
                }
            }
        }
    }

    /**
     * Writes a comment on the song, or answers another one.
     *
     * The comment comes back as the song now lists it, so it lands where it belongs without
     * reading the listing again. The moment it is left at is the one the song is at when it
     * plays, and the start of the song when it does not.
     */
    fun postComment(body: String, parent: Comment?, atMillis: Long = 0L) {
        val trackId = id
        val words = body.trim()
        if (trackId.isBlank() || words.isEmpty()) return
        mutableState.update { it.copy(postingComment = true, commentRefused = false) }
        viewModelScope.launch {
            try {
                val written = coreClient.postComment(
                    trackId,
                    CommentPost(
                        body = words,
                        atMs = parent?.atMs ?: atMillis.coerceAtLeast(0L),
                        parent = parent?.let { CommentParent.of(it) },
                    ),
                )
                mutableState.update { state ->
                    val comments = state.comments
                    if (comments == null) {
                        state.copy(postingComment = false)
                    } else {
                        state.copy(
                            postingComment = false,
                            comments = comments.copy(
                                comments = place(written, comments.comments),
                            ),
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("comments", "Cannot write a comment", error)
                mutableState.update {
                    it.copy(
                        postingComment = false,
                        commentRefused = true,
                    )
                }
            }
        }
    }

    /** Deletes a comment the listener wrote, taking it off the song. */
    fun deleteComment(comment: Comment) {
        val trackId = id
        if (trackId.isBlank()) return
        mutableState.update { state ->
            val comments = state.comments ?: return@update state
            state.copy(
                comments = comments.copy(
                    comments = comments.comments.filterNot { held -> held.id == comment.id },
                ),
            )
        }
        viewModelScope.launch {
            try {
                coreClient.deleteComment(trackId, comment.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("comments", "Cannot delete a comment", error)
                mutableMessages.emit(CommentMessage.DeleteFailed)
            }
        }
    }

    /**
     * Where a written comment belongs.
     *
     * A reply goes under the comment it answers, any other comment first, the way the desktop
     * app puts it.
     */
    private fun place(written: Comment, comments: List<Comment>): List<Comment> =
        placeComment(written, comments)

    /**
     * Looks up a public cover for the song by name.
     *
     * The public catalogues are asked in the desktop's own order, so a song with a cover in
     * Deezer, iTunes or MusicBrainz is found the same way on both apps. A song no catalogue
     * has a cover for says so rather than failing.
     */
    fun findPublicCover() {
        val song = mutableState.value.song?.track ?: return
        mutableState.update { it.copy(cover = CoverState.Busy) }
        viewModelScope.launch {
            try {
                val found = coreClient.findPublicCover(
                    CoverQuery(
                        artists = song.artists.ifEmpty { song.artistRefs.map { it.name } },
                        album = song.album,
                        title = song.name,
                    ),
                )
                val url = found.url
                mutableState.update {
                    it.copy(cover = coverFound(url))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("covers", "Cannot look up a cover", error)
                mutableState.update { it.copy(cover = CoverState.Failed(upload = false)) }
            }
        }
    }

    /**
     * Uploads a picture to the cover server and keeps the address it is kept at.
     *
     * The address lives at the cover server for a few hours only, so it is not kept as the
     * cover of the song. A picture the app could not read is refused the same way an
     * upload that failed is.
     */
    fun uploadPublicCover(path: String?) {
        if (path == null) {
            mutableState.update { it.copy(cover = CoverState.Failed(upload = true)) }
            return
        }
        mutableState.update { it.copy(cover = CoverState.Busy) }
        viewModelScope.launch {
            try {
                val url = coreClient.uploadPublicCover(path)
                mutableState.update {
                    it.copy(cover = CoverState.Found(url, temporary = true))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("covers", "Cannot upload a cover", error)
                mutableState.update { it.copy(cover = CoverState.Failed(upload = true)) }
            }
        }
    }

    /**
     * Keeps the public cover of the song, so the app shows it from now on.
     *
     * Only a cover found by name is kept: an uploaded one lives at the cover server for a
     * few hours only, and an address that dies is worse than none.
     */
    fun usePublicCover() {
        val cover = mutableState.value.cover
        if (!mayKeep(cover)) return
        val url = (cover as CoverState.Found).url
        // The song's own id is the key the player knows the song by, so the cover is the
        // one the player shows too.
        val trackId = mutableState.value.song?.track?.id ?: id
        if (trackId.isBlank()) return
        coverStore.setCover(trackId, url)
        mutableState.update { state ->
            val song = state.song ?: return@update state
            state.copy(song = song.copy(track = song.track.copy(cover = url)))
        }
    }
}

/**
 * Where a written comment belongs among the comments the song lists.
 *
 * A reply goes under the comment it answers, and a comment of its own goes first, the way the
 * desktop app puts it. A reply whose parent the song no longer lists goes first too, since
 * there is nothing to put it under.
 */
internal fun placeComment(written: Comment, comments: List<Comment>): List<Comment> {
    val parent = written.parent ?: return listOf(written) + comments
    val index = comments.indexOfFirst { held -> held.id == parent }
    if (index < 0) return listOf(written) + comments
    return comments.toMutableList().apply { add(index + 1, written) }
}
