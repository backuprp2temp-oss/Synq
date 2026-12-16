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
    private var loadJob: Job? = null

    /** The current lyrics state. */
    val state: StateFlow<LyricsUiState> = mutableState.asStateFlow()

    /**
     * Loads the lyrics of one song.
     *
     * A song that changes while the sheets are loading replaces them, so the screen never
     * shows the words of the song before it.
     */
    fun load(trackId: String) {
        if (trackId.isBlank()) return
        if (mutableState.value.trackId == trackId && mutableState.value.hits.isNotEmpty()) return
        loadJob?.cancel()
        mutableState.value = LyricsUiState(trackId = trackId, loading = true)
        loadJob = viewModelScope.launch {
            try {
                val request = appSettings.state.value.lyrics.request
                val sheet = coreClient.lyrics(trackId, request)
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
