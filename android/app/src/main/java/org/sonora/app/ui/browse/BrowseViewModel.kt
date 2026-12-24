package org.sonora.app.ui.browse

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.MusicGenre

/** Maximum simultaneous category cover lookups so the provider is never flooded. */
private const val MAX_CONCURRENT_COVERS = 4

/** The state of the browse page, which lists the provider's own categories. */
data class BrowseUiState(
    /** Whether the categories are being read. */
    val loading: Boolean = false,
    /** The categories the provider offers. */
    val categories: List<MusicGenre> = emptyList(),
    /** The last failure, when one happened. */
    val error: String? = null,
)

/**
 * The browse page, which lists the categories the selected provider offers.
 *
 * The categories come from the provider's own catalogue, so a provider that has none shows an
 * empty page rather than the bridge naming one. Covers are resolved progressively after the list
 * lands so both Search and Browse share the same thumbnails without blocking the initial list.
 */
class BrowseViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(BrowseUiState())
    private val coverCache = mutableMapOf<String, String>()
    private val attemptedCoverIds = mutableSetOf<String>()
    private var cachedSessionEpoch: Long? = null
    private var loadJob: Job? = null
    private var coverJob: Job? = null

    /** The current browse state. */
    val state: StateFlow<BrowseUiState> = mutableState.asStateFlow()

    /**
     * Reads the categories for the active session and fills in missing thumbnails progressively.
     *
     * When [force] is false and categories are already loaded for the current session, the list
     * is reused and only unattempted covers are fetched.
     */
    fun refresh(force: Boolean = false) {
        val epoch = coreClient.session.value?.sessionEpoch
        if (epoch != cachedSessionEpoch) {
            coverJob?.cancel()
            loadJob?.cancel()
            coverCache.clear()
            attemptedCoverIds.clear()
            cachedSessionEpoch = epoch
            mutableState.value = BrowseUiState()
        } else if (!force && mutableState.value.categories.isNotEmpty() && mutableState.value.error == null) {
            fetchMissingCovers(mutableState.value.categories, epoch)
            return
        }

        if (force) {
            attemptedCoverIds.clear()
            coverJob?.cancel()
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.update { it.copy(loading = true, error = null) }
            try {
                val categories = coreClient.genres().map { genre ->
                    val id = genre.id
                    if (genre.cover.isNullOrBlank() && id != null) {
                        coverCache[id]?.let { cached -> genre.copy(cover = cached) } ?: genre
                    } else {
                        genre
                    }
                }
                if (coreClient.session.value?.sessionEpoch != epoch) return@launch
                mutableState.value = BrowseUiState(loading = false, categories = categories)
                fetchMissingCovers(categories, epoch)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (coreClient.session.value?.sessionEpoch != epoch) return@launch
                mutableState.update {
                    it.copy(
                        loading = false,
                        error = error.message ?: error::class.java.simpleName,
                    )
                }
            }
        }
    }

    private fun fetchMissingCovers(categories: List<MusicGenre>, epoch: Long?) {
        if (coverJob?.isActive == true) return
        val missingIds = categories.mapNotNull { genre ->
            val id = genre.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (!genre.cover.isNullOrBlank() || id in attemptedCoverIds) return@mapNotNull null
            id
        }.distinct()
        if (missingIds.isEmpty()) return

        coverJob = viewModelScope.launch {
            val semaphore = Semaphore(MAX_CONCURRENT_COVERS)
            coroutineScope {
                for (id in missingIds) {
                    attemptedCoverIds += id
                    launch {
                        semaphore.withPermit {
                            val cover = try {
                                coreClient.genreCover(id)?.takeIf { it.isNotBlank() }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                null
                            } ?: return@withPermit

                            if (coreClient.session.value?.sessionEpoch != epoch) return@withPermit
                            coverCache[id] = cover
                            mutableState.update { current ->
                                current.copy(
                                    categories = current.categories.map { genre ->
                                        if (genre.id == id && genre.cover.isNullOrBlank()) {
                                            genre.copy(cover = cover)
                                        } else {
                                            genre
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
