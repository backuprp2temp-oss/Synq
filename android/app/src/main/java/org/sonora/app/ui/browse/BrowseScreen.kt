package org.sonora.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.MusicGenre
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.GridSkeleton
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.pressScale

/** Curated low-saturation palette cycled by index so adjacent mood tiles never repeat hues. */
internal val CategoryAccents = listOf(
    Color(0xFF4F81B8), // slate blue
    Color(0xFFB56E5D), // warm terracotta
    Color(0xFF4E9484), // deep sage teal
    Color(0xFF8C6FB0), // dusty plum
    Color(0xFFB38E4E), // burnished ochre
    Color(0xFF5E8F5F), // moss green
    Color(0xFFA85F78), // muted rose
    Color(0xFF4C8BA3), // steel cyan
)

internal fun categoryAccentAt(index: Int): Color =
    CategoryAccents[(index and Int.MAX_VALUE) % CategoryAccents.size]

/** The full browse page listing the categories the selected provider offers. */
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
    val showArtworkGrid = state.categories.isNotEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(ResonanceSizes.touchTarget),
            ) {
                Icon(
                    painter = ResonanceIcons.chevronLeft,
                    contentDescription = stringResource(R.string.common_back),
                    modifier = Modifier.size(22.dp),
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
            state.loading && state.categories.isEmpty() -> GridSkeleton()
            state.error != null && state.categories.isEmpty() -> ErrorState(
                message = state.error,
                onRetry = onRetry,
            )
            state.categories.isEmpty() && !hasEditorsPicks && !hasNewReleases -> EmptyState(
                message = stringResource(R.string.browse_empty),
                icon = ResonanceIcons.grid,
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 152.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = ResonanceSpacing.gutter,
                    end = ResonanceSpacing.gutter,
                    top = 8.dp,
                    bottom = 28.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(if (showArtworkGrid) 18.dp else 12.dp),
            ) {
                if (hasNewReleases) {
                    item(key = "new-releases") {
                        CategoryCard(
                            name = stringResource(R.string.new_releases_title),
                            cover = null,
                            accent = categoryAccentAt(0),
                            showArtworkGrid = showArtworkGrid,
                            badgeIcon = ResonanceIcons.disc,
                            onClick = onOpenNewReleases,
                        )
                    }
                }
                if (hasEditorsPicks) {
                    item(key = "editors-picks") {
                        CategoryCard(
                            name = stringResource(R.string.browse_editors_picks),
                            cover = null,
                            accent = categoryAccentAt(1),
                            showArtworkGrid = showArtworkGrid,
                            badgeIcon = ResonanceIcons.sparkles,
                            onClick = onOpenEditorsPicks,
                        )
                    }
                }
                itemsIndexed(
                    items = state.categories,
                    key = { index, category -> "${index}:${category.id ?: category.name}" },
                ) { index, category ->
                    CategoryCard(
                        name = category.name,
                        cover = category.cover,
                        accent = categoryAccentAt(index + 2),
                        showArtworkGrid = showArtworkGrid,
                        onClick = { category.id?.let(onOpenCategory) },
                    )
                }
            }
        }
    }
}

/** Inline 2-column mood/genre grid embedded inside Search's idle state. */
@Composable
fun InlineCategoryGrid(
    categories: List<MusicGenre>,
    onOpenCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.gutter),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        categories.chunked(2).forEachIndexed { rowIndex, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEachIndexed { colIndex, category ->
                    val globalIndex = rowIndex * 2 + colIndex
                    CategoryCard(
                        name = category.name,
                        cover = category.cover,
                        accent = categoryAccentAt(globalIndex),
                        showArtworkGrid = false,
                        onClick = { category.id?.let(onOpenCategory) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Gradient-washed borderless category tile (or real artwork square when supplied). */
@Composable
internal fun CategoryCard(
    name: String,
    cover: String?,
    accent: Color,
    showArtworkGrid: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeIcon: Painter? = null,
) {
    val colors = Resonance.colors
    val shape = RoundedCornerShape(ResonanceRadii.md)
    val thumbShape = RoundedCornerShape(ResonanceRadii.sm)
    val interaction = remember { MutableInteractionSource() }

    if (!showArtworkGrid) {
        val hasCover = !cover.isNullOrBlank()
        val cardBrush = remember(accent, colors.isDark, colors.surface) {
            Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = if (colors.isDark) 0.42f else 0.24f),
                    accent.copy(alpha = if (colors.isDark) 0.14f else 0.10f),
                    colors.surface,
                ),
                center = Offset(340f, 180f),
                radius = 360f,
            )
        }
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(80.dp)
                .pressScale(interaction)
                .clip(shape)
                .background(cardBrush)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(start = 14.dp, end = if (hasCover) 10.dp else 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            when {
                hasCover -> Artwork(
                    url = cover,
                    contentDescription = null,
                    shape = thumbShape,
                    targetSize = 56.dp,
                    modifier = Modifier.size(56.dp),
                )
                badgeIcon != null -> Icon(
                    painter = badgeIcon,
                    contentDescription = null,
                    tint = colors.ink.copy(alpha = 0.26f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!cover.isNullOrBlank()) {
            Artwork(
                url = cover,
                contentDescription = null,
                shape = shape,
                targetSize = 200.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        } else {
            val tileBrush = remember(accent, colors.isDark, colors.surface) {
                Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = if (colors.isDark) 0.45f else 0.25f),
                        accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f),
                        colors.surface,
                    ),
                    center = Offset(260f, 260f),
                    radius = 360f,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(shape)
                    .background(tileBrush),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = badgeIcon ?: ResonanceIcons.grid,
                    contentDescription = null,
                    tint = colors.ink.copy(alpha = 0.30f),
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
