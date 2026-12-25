package org.sonora.app.ui.playlists

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.sonora.app.SonoraApplication
import org.sonora.app.core.AndroidOperation
import org.sonora.app.core.AndroidOperations
import org.sonora.app.core.model.LocalPlaylist
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.UnmatchedTrack

private const val MAX_CONCURRENT_MATCHES = 4
private const val FETCH_TIMEOUT_MS = 12_000
private const val MAX_HTML_BYTES = 4 * 1024 * 1024
private const val MIN_MATCH_SCORE_WITH_ARTIST = 30
private const val MIN_MATCH_SCORE_TITLE_ONLY = 45
private const val EARLY_ACCEPT_SCORE = 72
private const val SEARCH_RETRY_DELAY_MS = 350L

/** Which import source tab the user selected. */
enum class ImportSourceTab {
    SPOTIFY,
    FILE,
    TEXT,
}

/** Which stage the playlist importer is currently displaying. */
enum class ImportStage {
    CHOOSE,
    PREVIEW,
    SAVING,
}

/** One parsed track alongside its YouTube Music search match (if found). */
data class MatchedImportRow(
    val index: Int,
    val seed: ImportedTrackSeed,
    val matchedTrack: Track? = null,
    val matchScore: Int = 0,
    val resolved: Boolean = false,
    val selected: Boolean = false,
)

/** Outcome returned once an imported playlist finishes saving. */
sealed interface ImportResult {
    data class Local(val playlistId: String) : ImportResult
    data class Remote(val playlistId: String) : ImportResult
}

/** Complete UI state for the playlist importer screen. */
data class PlaylistImportUiState(
    val tab: ImportSourceTab = ImportSourceTab.SPOTIFY,
    val stage: ImportStage = ImportStage.CHOOSE,
    val spotifyUrl: String = "",
    val textList: String = "",
    val playlistName: String = "",
    val sourceLabel: String = "",
    val truncatedAtEmbedLimit: Boolean = false,
    val fetching: Boolean = false,
    val matching: Boolean = false,
    val rows: List<MatchedImportRow> = emptyList(),
    val resolvedCount: Int = 0,
    val savingAdded: Int = 0,
    val savingTotal: Int = 0,
    val saveToAccount: Boolean = false,
    val error: String? = null,
    val result: ImportResult? = null,
) {
    val matchedCount: Int
        get() = rows.count { it.matchedTrack != null }

    val unmatchedCount: Int
        get() = rows.count { it.resolved && it.matchedTrack == null }

    val selectedCount: Int
        get() = rows.count { it.selected && it.matchedTrack != null }
}

/** Orchestrates parsing external playlists, matching songs on YouTube Music, and saving them. */
class PlaylistImportViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SonoraApplication
    private val coreClient = app.coreClient
    private val localPlaylistStore = app.localPlaylistStore
    private val mutableState = MutableStateFlow(
        PlaylistImportUiState(
            saveToAccount = coreClient.session.value?.authenticated == true,
        ),
    )
    private var activeJob: Job? = null

    val state: StateFlow<PlaylistImportUiState> = mutableState.asStateFlow()

    fun selectTab(tab: ImportSourceTab) {
        mutableState.update { it.copy(tab = tab, error = null) }
    }

    fun updateSpotifyUrl(url: String) {
        mutableState.update { it.copy(spotifyUrl = url, error = null) }
    }

    fun updateTextList(text: String) {
        mutableState.update { it.copy(textList = text, error = null) }
    }

    fun updatePlaylistName(name: String) {
        mutableState.update { it.copy(playlistName = name) }
    }

    fun setSaveToAccount(saveToAccount: Boolean) {
        mutableState.update { it.copy(saveToAccount = saveToAccount) }
    }

    fun toggleRow(index: Int) {
        mutableState.update { current ->
            current.copy(
                rows = current.rows.map { row ->
                    if (row.index == index && row.matchedTrack != null) {
                        row.copy(selected = !row.selected)
                    } else {
                        row
                    }
                },
            )
        }
    }

    /** Manually links or replaces the match for row [index] and selects it for saving. */
    fun pickMatch(index: Int, track: Track) {
        mutableState.update { current ->
            current.copy(
                rows = current.rows.map { row ->
                    if (row.index == index) {
                        row.copy(
                            matchedTrack = track,
                            matchScore = 100,
                            resolved = true,
                            selected = true,
                        )
                    } else {
                        row
                    }
                },
                error = null,
            )
        }
    }

    /** Searches YouTube Music and local device files for a manual track picker query. */
    suspend fun searchManual(query: String): List<Track> =
        try {
            coreClient.search(query.trim()).tracks.filter { !it.id.isNullOrBlank() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }

    /** Re-runs automatic matching for every row that was not found yet. */
    fun retryUnmatched() {
        val current = mutableState.value
        if (current.matching) return
        val unmatched = current.rows.filter { it.resolved && it.matchedTrack == null }
        if (unmatched.isEmpty()) return

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val canIsrc = coreClient.session.value?.let { session ->
                AndroidOperations.supports(session, AndroidOperation.ISRC_LOOKUP)
            } == true
            val unmatchedIds = unmatched.map { it.index }.toSet()
            mutableState.update { state ->
                state.copy(
                    matching = true,
                    resolvedCount = (state.rows.size - unmatched.size).coerceAtLeast(0),
                    rows = state.rows.map { row ->
                        if (row.index in unmatchedIds) row.copy(resolved = false) else row
                    },
                    error = null,
                )
            }
            matchRows(unmatched, canIsrc)
            mutableState.update { it.copy(matching = false) }
        }
    }

    fun backToChoose() {
        activeJob?.cancel()
        mutableState.update {
            it.copy(
                stage = ImportStage.CHOOSE,
                fetching = false,
                matching = false,
                rows = emptyList(),
                resolvedCount = 0,
                error = null,
            )
        }
    }

    fun reset() {
        activeJob?.cancel()
        mutableState.value = PlaylistImportUiState(
            saveToAccount = coreClient.session.value?.authenticated == true,
        )
    }

    fun consumeResult() {
        mutableState.update { it.copy(result = null) }
    }

    fun clearError() {
        mutableState.update { it.copy(error = null) }
    }

    /** Loads a public Spotify playlist via its public embed HTML (no API key or login). */
    fun importSpotifyLink() {
        val rawUrl = mutableState.value.spotifyUrl
        val playlistId = parseSpotifyPlaylistId(rawUrl)
        if (playlistId == null) {
            mutableState.update { it.copy(error = "Enter a valid public Spotify playlist link.") }
            return
        }
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            mutableState.update { it.copy(fetching = true, error = null) }
            try {
                val html = withContext(Dispatchers.IO) { fetchSpotifyEmbedHtml(playlistId) }
                val parsed = parseSpotifyEmbedHtml(html)
                if (parsed == null || parsed.tracks.isEmpty()) {
                    mutableState.update {
                        it.copy(
                            fetching = false,
                            error = "Could not read songs from that link. Make sure the playlist is public, or import a CSV export instead.",
                        )
                    }
                    return@launch
                }
                startMatching(parsed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        fetching = false,
                        error = "Could not reach Spotify right now. Check your connection or try a CSV file.",
                    )
                }
            }
        }
    }

    /** Reads a CSV, M3U, M3U8, or plain text file chosen via Android's document picker. */
    fun importFile(uri: Uri, displayName: String?) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            mutableState.update { it.copy(fetching = true, error = null) }
            try {
                val content = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    }
                }
                if (content.isNullOrBlank()) {
                    mutableState.update {
                        it.copy(fetching = false, error = "That file appears to be empty.")
                    }
                    return@launch
                }
                val fallbackName = displayName
                    ?.substringBeforeLast('.')
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: "Imported playlist"
                val lowerName = displayName.orEmpty().lowercase()
                val parsed = when {
                    lowerName.endsWith(".m3u") ||
                        lowerName.endsWith(".m3u8") ||
                        content.contains("#EXTM3U", ignoreCase = true) ||
                        content.contains("#EXTINF", ignoreCase = true) -> {
                        parseM3uPlaylist(content, fallbackName)
                    }
                    lowerName.endsWith(".csv") || looksLikeCsv(content) -> {
                        parseCsvPlaylist(content, fallbackName)
                    }
                    else -> parseTextTrackList(content, fallbackName)
                }
                if (parsed.tracks.isEmpty()) {
                    mutableState.update {
                        it.copy(
                            fetching = false,
                            error = "No songs were found in that file. Supported formats: CSV, M3U, M3U8, and plain text.",
                        )
                    }
                    return@launch
                }
                startMatching(parsed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(fetching = false, error = "Could not read that file.")
                }
            }
        }
    }

    /** Parses pasted lines like `Song - Artist` and starts matching them on YouTube Music. */
    fun importTextList() {
        val current = mutableState.value
        val parsed = parseTextTrackList(
            content = current.textList,
            fallbackName = current.playlistName.ifBlank { "Imported playlist" },
        )
        if (parsed.tracks.isEmpty()) {
            mutableState.update {
                it.copy(error = "Paste at least one song (for example: Song Name - Artist).")
            }
            return
        }
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            startMatching(parsed)
        }
    }

    /** Saves the selected matches locally (preserving unmatched songs) or to YouTube Music. */
    fun savePlaylist() {
        val snapshot = mutableState.value
        val selectedTracks = snapshot.rows
            .filter { it.selected && it.matchedTrack != null }
            .mapNotNull { it.matchedTrack }
        val unmatched = snapshot.rows
            .filter { it.matchedTrack == null }
            .map { row ->
                UnmatchedTrack(
                    title = row.seed.title,
                    artist = row.seed.artist,
                    album = row.seed.album,
                    isrc = row.seed.isrc,
                    durationMs = row.seed.durationMillis,
                )
            }
        val finalName = snapshot.playlistName.trim().ifEmpty { "Imported playlist" }
        val signedIn = coreClient.session.value?.authenticated == true
        val saveRemotely = snapshot.saveToAccount && signedIn

        if (saveRemotely && selectedTracks.isEmpty()) {
            mutableState.update {
                it.copy(error = "No matched songs yet. Tap a song to search manually, or switch to Save on this device.")
            }
            return
        }
        if (!saveRemotely && selectedTracks.isEmpty() && unmatched.isEmpty()) {
            mutableState.update { it.copy(error = "There are no songs to save.") }
            return
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            if (!saveRemotely) {
                val created = withContext(Dispatchers.IO) {
                    localPlaylistStore.create(
                        name = finalName,
                        tracks = selectedTracks,
                        sourceLabel = snapshot.sourceLabel.ifBlank { null },
                        unmatchedTracks = unmatched,
                    )
                }
                mutableState.update { it.copy(result = ImportResult.Local(created.id)) }
                return@launch
            }

            mutableState.update {
                it.copy(
                    stage = ImportStage.SAVING,
                    savingAdded = 0,
                    savingTotal = selectedTracks.size,
                    error = null,
                )
            }
            try {
                val playlistId = coreClient.createPlaylist(finalName)
                var added = 0
                for (track in selectedTracks) {
                    val trackId = track.id
                    if (!trackId.isNullOrBlank()) {
                        try {
                            coreClient.addTrackToPlaylist(playlistId, trackId)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Keep adding the rest even if a single track is rejected.
                        }
                    }
                    added += 1
                    mutableState.update { it.copy(savingAdded = added) }
                }
                mutableState.update { it.copy(result = ImportResult.Remote(playlistId)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        stage = ImportStage.PREVIEW,
                        error = error.message ?: "Could not create the playlist on YouTube Music.",
                    )
                }
            }
        }
    }

    /** Copies an existing on-device playlist to the signed-in YouTube Music account. */
    suspend fun copyLocalToAccount(playlist: LocalPlaylist): String? {
        if (coreClient.session.value?.authenticated != true) return null
        val playlistId = coreClient.createPlaylist(playlist.name)
        for (track in playlist.tracks) {
            val trackId = track.id ?: continue
            try {
                coreClient.addTrackToPlaylist(playlistId, trackId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Continue copying remaining tracks.
            }
        }
        return playlistId
    }

    private suspend fun startMatching(parsed: ParsedPlaylist) {
        val initialRows = parsed.tracks.mapIndexed { index, seed ->
            MatchedImportRow(index = index, seed = seed)
        }
        val canIsrc = coreClient.session.value?.let { session ->
            AndroidOperations.supports(session, AndroidOperation.ISRC_LOOKUP)
        } == true

        mutableState.update {
            it.copy(
                stage = ImportStage.PREVIEW,
                fetching = false,
                matching = true,
                playlistName = parsed.name,
                sourceLabel = parsed.sourceLabel,
                truncatedAtEmbedLimit = parsed.truncatedAtEmbedLimit,
                rows = initialRows,
                resolvedCount = 0,
                saveToAccount = coreClient.session.value?.authenticated == true,
                error = null,
            )
        }

        matchRows(initialRows, canIsrc)
        mutableState.update { it.copy(matching = false) }
    }

    private suspend fun matchRows(
        rowsToMatch: List<MatchedImportRow>,
        canIsrc: Boolean,
    ) {
        val semaphore = Semaphore(MAX_CONCURRENT_MATCHES)
        coroutineScope {
            for (row in rowsToMatch) {
                launch {
                    semaphore.withPermit {
                        val (bestTrack, bestScore) = findBestMatch(row.seed, canIsrc)
                        val minScore = if (row.seed.artist.isBlank()) {
                            MIN_MATCH_SCORE_TITLE_ONLY
                        } else {
                            MIN_MATCH_SCORE_WITH_ARTIST
                        }
                        val accepted = bestTrack != null && bestScore >= minScore
                        mutableState.update { current ->
                            val updatedRows = current.rows.map { existing ->
                                if (existing.index == row.index) {
                                    existing.copy(
                                        matchedTrack = if (accepted) bestTrack else null,
                                        matchScore = if (accepted) bestScore else 0,
                                        resolved = true,
                                        selected = accepted,
                                    )
                                } else {
                                    existing
                                }
                            }
                            current.copy(
                                rows = updatedRows,
                                resolvedCount = (current.resolvedCount + 1).coerceAtMost(current.rows.size),
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun findBestMatch(
        seed: ImportedTrackSeed,
        canIsrc: Boolean,
    ): Pair<Track?, Int> {
        if (canIsrc && !seed.isrc.isNullOrBlank()) {
            val isrcTracks = try {
                coreClient.tracksByIsrc(seed.isrc)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            val first = isrcTracks.firstOrNull { !it.id.isNullOrBlank() }
            if (first != null) return first to 100
        }

        val queries = searchQueriesForSeed(seed)
        if (queries.isEmpty()) return null to 0

        var bestTrack: Track? = null
        var bestScore = 0
        for (query in queries) {
            val candidates = searchWithRetry(query)
            val bestForQuery = candidates
                .filter { !it.id.isNullOrBlank() }
                .map { candidate -> candidate to scoreTrackMatch(seed, candidate) }
                .maxByOrNull { (_, score) -> score }
            if (bestForQuery != null && bestForQuery.second > bestScore) {
                bestTrack = bestForQuery.first
                bestScore = bestForQuery.second
            }
            if (bestScore >= EARLY_ACCEPT_SCORE) break
        }
        return bestTrack to bestScore
    }

    private suspend fun searchWithRetry(query: String): List<Track> {
        repeat(2) { attempt ->
            try {
                return coreClient.search(query).tracks
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (attempt == 0) delay(SEARCH_RETRY_DELAY_MS)
            }
        }
        return emptyList()
    }

    private fun fetchSpotifyEmbedHtml(playlistId: String): String {
        val url = URL("https://open.spotify.com/embed/playlist/$playlistId")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = FETCH_TIMEOUT_MS
            readTimeout = FETCH_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36",
            )
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Spotify returned HTTP $code")
            }
            connection.inputStream.use { stream ->
                val bytes = ByteArray(8 * 1024)
                val out = java.io.ByteArrayOutputStream()
                while (out.size() < MAX_HTML_BYTES) {
                    val read = stream.read(bytes)
                    if (read <= 0) break
                    out.write(bytes, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun looksLikeCsv(content: String): Boolean {
        val firstLine = content.lineSequence().firstOrNull { it.isNotBlank() }?.lowercase() ?: return false
        return firstLine.contains(',') &&
            (
                firstLine.contains("track") ||
                    firstLine.contains("title") ||
                    firstLine.contains("artist") ||
                    firstLine.contains("song")
                )
    }
}
