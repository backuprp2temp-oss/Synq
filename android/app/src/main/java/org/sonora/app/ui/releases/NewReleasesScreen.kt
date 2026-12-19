package org.sonora.app.ui.releases

import android.app.Application
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.Album
import org.sonora.app.core.model.HomeItem
import org.sonora.app.core.model.HomeItemKind
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.ShelfItemCard
import org.sonora.app.ui.components.sonoraHeading

/** UI state for the followed-artists new releases screen. */
data class NewReleasesUiState(
    val loading: Boolean = false,
    val since: String = "",
    val appearances: Boolean = false,
    val albums: List<Album> = emptyList(),
    val error: String? = null,
)

/** Loads recent releases from followed artists on the active provider. */
class NewReleasesViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient

    private val _state = MutableStateFlow(NewReleasesUiState())
    val state: StateFlow<NewReleasesUiState> = _state.asStateFlow()

    fun load(days: Long = 30, appearances: Boolean = _state.value.appearances) {
        _state.value = _state.value.copy(loading = true, appearances = appearances, error = null)
        viewModelScope.launch {
            try {
                val result = coreClient.newReleases(days = days, appearances = appearances)
                _state.value = NewReleasesUiState(
                    loading = false,
                    since = result.since,
                    appearances = appearances,
                    albums = result.albums,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("releases", "Cannot load new releases", error)
                _state.value = _state.value.copy(
                    loading = false,
                    error = error.message ?: "Unable to load new releases",
                )
            }
        }
    }

    fun toggleAppearances() {
        load(appearances = !_state.value.appearances)
    }
}

/** Shows recent releases from followed artists on the active provider. */
@Composable
fun NewReleasesScreen(
    state: NewReleasesUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleAppearances: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                )
            }
            Text(
                text = stringResource(R.string.new_releases_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
            FilterChip(
                selected = state.appearances,
                onClick = onToggleAppearances,
                label = { Text(stringResource(R.string.new_releases_appearances)) },
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        when {
            state.loading -> LoadingState(Modifier.fillMaxSize())
            state.error != null -> ErrorState(
                message = state.error,
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
            state.albums.isEmpty() -> EmptyState(
                message = stringResource(R.string.new_releases_empty),
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(
                    state.albums,
                    key = { index, album -> "${index}:${album.id ?: album.name}" },
                ) { _, album ->
                    ShelfItemCard(
                        item = HomeItem(
                            kind = HomeItemKind.Album,
                            id = album.id,
                            title = album.name,
                            subtitle = album.artistNames,
                            cover = album.cover,
                            album = album,
                        ),
                        onClick = { album.id?.let(onOpenAlbum) },
                    )
                }
            }
        }
    }
}
