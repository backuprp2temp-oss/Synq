package org.sonora.app.ui.browse

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.GenreDetail

/** The kinds of browse page the app can show. */
enum class BrowsePageKind {
    /** A category of the provider's browse page. */
    Category,

    /** A shelf of the provider's home feed in full. */
    Shelf,

    /** The page of what the provider's editors picked as new. */
    Picks,
}

/** The state of one browse page: a category, a shelf or the editors' picks. */
data class GenreUiState(
    /** The kind of page on screen, once one has been asked for. */
    val kind: BrowsePageKind? = null,
    /** Whether the page is being read. */
    val loading: Boolean = false,
    /** The page as the provider answered it. */
    val detail: GenreDetail? = null,
    /** The last failure, when one happened. */
    val error: String? = null,
)

/**
 * One browse page of the selected provider.
 *
 * A category, a shelf of the home feed and the editors' picks are all pages of shelves, so
 * they are read the same way and drawn the same way.
 */
class GenreViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient
    private val mutableState = MutableStateFlow(GenreUiState())
    private var loadJob: Job? = null

    /** The current page state. */
    val state: StateFlow<GenreUiState> = mutableState.asStateFlow()

    /** Reads one category of the provider's browse page. */
    fun loadCategory(id: String) {
        load(BrowsePageKind.Category) { coreClient.genre(id) }
    }

    /** Reads one shelf of the provider's home feed in full. */
    fun loadShelf(name: String) {
        load(BrowsePageKind.Shelf) { coreClient.shelf(name) }
    }

    /** Reads the page of what the provider's editors picked as new. */
    fun loadEditorsPicks() {
        load(BrowsePageKind.Picks) { coreClient.editorsPicks() }
    }

    /** Reads the page again, keeping what is on screen until the new one lands. */
    fun refresh() {
        val kind = mutableState.value.kind ?: return
        val id = mutableState.value.detail?.id
        when (kind) {
            BrowsePageKind.Category ->
                if (id != null) loadCategory(id)
            BrowsePageKind.Shelf ->
                if (id != null) loadShelf(id)
            BrowsePageKind.Picks -> loadEditorsPicks()
        }
    }

    /** Reads one page, keeping what is on screen until the new one lands. */
    private fun load(kind: BrowsePageKind, read: suspend () -> GenreDetail) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutableState.value = mutableState.value.copy(
                kind = kind,
                loading = true,
                error = null,
            )
            try {
                val detail = read()
                mutableState.value = GenreUiState(
                    kind = kind,
                    loading = false,
                    detail = detail,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(
                    loading = false,
                    error = error.message ?: error::class.java.simpleName,
                )
            }
        }
    }
}
