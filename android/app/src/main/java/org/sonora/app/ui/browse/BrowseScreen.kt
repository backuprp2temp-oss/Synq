package org.sonora.app.ui.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.MusicGenre
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.sonoraHeading

/** The browse page, which lists the categories the selected provider offers. */
@Composable
fun BrowseScreen(
    state: BrowseUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenEditorsPicks: () -> Unit,
    hasEditorsPicks: Boolean,
    hasNewReleases: Boolean = false,
    onOpenNewReleases: () -> Unit = {},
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
                text = stringResource(R.string.browse_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
        }
        when {
            state.loading && state.categories.isEmpty() -> LoadingState()
            state.error != null && state.categories.isEmpty() -> ErrorState(
                message = state.error,
                onRetry = onRetry,
            )
            state.categories.isEmpty() && !hasEditorsPicks && !hasNewReleases -> EmptyState(
                message = stringResource(R.string.browse_empty),
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 24.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (hasNewReleases) {
                    item(key = "new-releases") {
                        CategoryCard(
                            name = stringResource(R.string.new_releases_title),
                            cover = null,
                            onClick = onOpenNewReleases,
                        )
                    }
                }
                if (hasEditorsPicks) {
                    item(key = "editors-picks") {
                        CategoryCard(
                            name = stringResource(R.string.browse_editors_picks),
                            cover = null,
                            onClick = onOpenEditorsPicks,
                        )
                    }
                }
                itemsIndexed(
                    items = state.categories,
                    key = { index, category -> "${index}:${category.id ?: category.name}" },
                ) { _, category ->
                    CategoryCard(
                        name = category.name,
                        cover = category.cover,
                        onClick = {
                            category.id?.let(onOpenCategory)
                        },
                    )
                }
            }
        }
    }
}

/** One category of the provider's browse page. */
@Composable
private fun CategoryCard(
    name: String,
    cover: String?,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Artwork(
            url = cover,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
