package org.sonora.app.ui.lyrics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.LyricsHit
import org.sonora.app.core.model.LyricsRequest

/** The state of the lyrics sheet. */
data class LyricsUiState(
    /** The song the sheets on screen belong to. */
    val trackId: String? = null,
    val loading: Boolean = false,
    /** Every sheet the sources answered with, best first. */
    val hits: List<LyricsHit> = emptyList(),
    /** The sheet the listener is looking at. */
    val selected: Int = 0,
    val error: String? = null,
) {
    /** The sheet on screen, when a source answered with one. */
    val hit: LyricsHit?
        get() = hits.getOrNull(selected)
}

/** Loads the lyrics of the song on screen and keeps the source the listener chose. */
class LyricsViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val appSettings = (application as SonoraApplication).appSettings
    private val mutableState = MutableStateFlow(LyricsUiState())
    private val cache = object : LinkedHashMap<Pair<String, LyricsRequest>, List<LyricsHit>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Pair<String, LyricsRequest>, List<LyricsHit>>?,
        ): Boolean = size > 16
    }
    private var loadJob: Job? = null
    private var lastRequest: LyricsRequest? = null

    /** The current lyrics state. */
    val state: StateFlow<LyricsUiState> = mutableState.asStateFlow()

    /**
     * Loads the lyrics of one song.
     *
     * A song that changes while the sheets are loading replaces them, so the screen never
     * shows the words of the song before it. Changing lyrics settings also triggers a reload
     * so source priority, word-sync preference, and romanization take effect immediately.
     */
    fun load(trackId: String, force: Boolean = false) {
        if (trackId.isBlank()) return
        val request = appSettings.state.value.lyrics.request
        val cacheKey = trackId to request
        if (!force) {
            if (mutableState.value.trackId == trackId &&
                lastRequest == request &&
                mutableState.value.hits.isNotEmpty()
            ) {
                return
            }
            cache[cacheKey]?.let { cachedHits ->
                loadJob?.cancel()
                lastRequest = request
                mutableState.value = LyricsUiState(
                    trackId = trackId,
                    loading = false,
                    hits = cachedHits,
                )
                return
            }
        }
        loadJob?.cancel()
        lastRequest = request
        mutableState.value = LyricsUiState(trackId = trackId, loading = true)
        loadJob = viewModelScope.launch {
            try {
                val sheet = coreClient.lyrics(trackId, request)
                if (sheet.hits.isNotEmpty()) {
                    cache[cacheKey] = sheet.hits
                }
                mutableState.update {
                    if (it.trackId != trackId) {
                        it
                    } else {
                        it.copy(loading = false, hits = sheet.hits, error = null)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    if (it.trackId != trackId) {
                        it
                    } else {
                        it.copy(
                            loading = false,
                            error = error.message ?: error::class.java.simpleName,
                        )
                    }
                }
            }
        }
    }

    /** Shows another source's sheet, keeping the one the listener chose. */
    fun select(index: Int) {
        if (index !in mutableState.value.hits.indices) return
        mutableState.update { it.copy(selected = index) }
    }
}
