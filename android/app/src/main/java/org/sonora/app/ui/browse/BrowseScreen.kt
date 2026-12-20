package org.sonora.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.sonoraHeading

/**
 * Muted accent stripes used when a provider returns mood or genre buttons without artwork
 * (for example YouTube Music's `FEmusic_moods_and_genres`).
 */
private val CategoryAccents = listOf(
    Color(0xFF7CA7E8),
    Color(0xFF74C7B8),
    Color(0xFFE09F67),
    Color(0xFFB593E6),
    Color(0xFFE2879B),
    Color(0xFF8EC57B),
    Color(0xFFD9C06C),
    Color(0xFF6CBBD9),
)

/** Picks a deterministic accent color for a category label. */
private fun categoryAccent(name: String): Color {
    val index = (name.hashCode() and Int.MAX_VALUE) % CategoryAccents.size
    return CategoryAccents[index]
}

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
    val hasAnyCover = state.categories.any { !it.cover.isNullOrBlank() }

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
                columns = GridCells.Adaptive(minSize = 152.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = 28.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(if (hasAnyCover) 18.dp else 12.dp),
            ) {
                if (hasNewReleases) {
                    item(key = "new-releases") {
                        CategoryCard(
                            name = stringResource(R.string.new_releases_title),
                            cover = null,
                            showArtworkGrid = hasAnyCover,
                            badgeIcon = Icons.Rounded.NewReleases,
                            onClick = onOpenNewReleases,
                        )
                    }
                }
                if (hasEditorsPicks) {
                    item(key = "editors-picks") {
                        CategoryCard(
                            name = stringResource(R.string.browse_editors_picks),
                            cover = null,
                            showArtworkGrid = hasAnyCover,
                            badgeIcon = Icons.Rounded.AutoAwesome,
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
                        showArtworkGrid = hasAnyCover,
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
    showArtworkGrid: Boolean,
    badgeIcon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val accent = categoryAccent(name)
    if (!showArtworkGrid) {
        val shape = RoundedCornerShape(12.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = if (badgeIcon != null) 8.dp else 14.dp),
            )
            if (badgeIcon != null) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = accent.copy(alpha = 0.85f),
                    modifier = Modifier
                        .padding(end = 14.dp)
                        .size(20.dp),
                )
            }
        }
        return
    }

    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!cover.isNullOrBlank()) {
            Artwork(
                url = cover,
                contentDescription = null,
                shape = shape,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(shape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .padding(14.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                if (badgeIcon != null) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = accent.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(24.dp),
                    )
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
