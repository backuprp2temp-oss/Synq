package org.sonora.app.ui.lyrics

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.sonora.app.R
import org.sonora.app.core.model.LyricsHit
import org.sonora.app.core.model.LyricsLine
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.rememberCoverPalette

private const val LYRIC_TICK_MS = 64L
private const val ACTIVE_LINE_TOP_FRACTION = 0.32f

/** Full-screen Obsidian Listening Room lyrics sheet with ambient cover backdrop. */
@Composable
fun LyricsScreen(
    state: LyricsUiState,
    positionMillis: Long,
    onBack: () -> Unit,
    onSelectSource: (Int) -> Unit,
    onRetry: () -> Unit,
    playing: Boolean = false,
    onSeek: (Long) -> Unit = {},
    immersive: Boolean = false,
    onToggleImmersive: () -> Unit = {},
    modifier: Modifier = Modifier,
    trackTitle: String? = null,
    trackArtist: String? = null,
    trackCover: String? = null,
) {
    val colors = Resonance.colors
    val palette = rememberCoverPalette(trackCover)
    val primaryWash = remember(palette.primary, colors.isDark) {
        Brush.radialGradient(
            colors = listOf(
                palette.primary.copy(alpha = if (colors.isDark) 0.76f else 0.24f),
                Color.Transparent,
            ),
            center = Offset(220f, 360f),
            radius = 1050f,
        )
    }
    val secondaryWash = remember(palette.secondary, colors.isDark) {
        Brush.radialGradient(
            colors = listOf(
                palette.secondary.copy(alpha = if (colors.isDark) 0.58f else 0.18f),
                Color.Transparent,
            ),
            center = Offset(860f, 1180f),
            radius = 960f,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .background(primaryWash)
            .background(secondaryWash),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            LyricsHeader(
                trackTitle = trackTitle,
                trackArtist = trackArtist,
                trackCover = trackCover,
                onBack = onBack,
                immersive = immersive,
                onToggleImmersive = onToggleImmersive,
            )
            val hit = state.hit
            when {
                state.trackId == null -> EmptyState(
                    message = stringResource(R.string.lyrics_nothing),
                )
                state.loading -> LyricsLoadingPlaceholder(Modifier.fillMaxSize())
                state.error != null -> ErrorState(
                    message = state.error,
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                hit == null || !hit.hasContent -> EmptyState(
                    message = stringResource(R.string.lyrics_empty),
                )
                else -> LyricsBody(
                    hit = hit,
                    positionMillis = positionMillis,
                    playing = playing,
                    hits = state.hits,
                    selected = state.selected,
                    onSelectSource = onSelectSource,
                    onSeek = onSeek,
                )
            }
        }
    }
}

@Composable
private fun LyricsLoadingPlaceholder(modifier: Modifier = Modifier) {
    val lineColor = Resonance.colors.ink.copy(alpha = 0.12f)
    Column(
        modifier = modifier.padding(horizontal = 28.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        listOf(0.72f, 0.54f, 0.86f, 0.62f, 0.78f, 0.45f, 0.68f).forEach { fraction ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .padding(vertical = 2.dp)
                    .background(lineColor, RoundedCornerShape(8.dp))
                    .padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun LyricsHeader(
    trackTitle: String?,
    trackArtist: String?,
    trackCover: String?,
    onBack: () -> Unit,
    immersive: Boolean,
    onToggleImmersive: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = ResonanceIcons.chevronDown,
                contentDescription = stringResource(R.string.common_back),
                tint = Resonance.colors.ink,
                modifier = Modifier.size(24.dp),
            )
        }
        if (!trackTitle.isNullOrBlank()) {
            Artwork(
                url = trackCover,
                contentDescription = null,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(38.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = trackTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!trackArtist.isNullOrBlank()) {
                    Text(
                        text = trackArtist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Text(
                text = stringResource(R.string.lyrics_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
        IconButton(onClick = onToggleImmersive) {
            Icon(
                painter = if (immersive) {
                    ResonanceIcons.collapse
                } else {
                    ResonanceIcons.expand
                },
                contentDescription = stringResource(
                    if (immersive) {
                        R.string.now_playing_exit_fullscreen
                    } else {
                        R.string.now_playing_enter_fullscreen
                    },
                ),
                tint = Resonance.colors.ink.copy(alpha = 0.84f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun rememberInterpolatedPosition(
    positionMillis: Long,
    playing: Boolean,
    enabled: Boolean,
): Long {
    var displayPosition by remember { mutableLongStateOf(positionMillis) }
    LaunchedEffect(positionMillis, playing, enabled) {
        displayPosition = positionMillis
        if (!enabled || !playing) return@LaunchedEffect
        val anchorRealtime = SystemClock.elapsedRealtime()
        while (true) {
            delay(LYRIC_TICK_MS)
            displayPosition = positionMillis + (SystemClock.elapsedRealtime() - anchorRealtime)
        }
    }
    return if (enabled) displayPosition else positionMillis
}

@Composable
private fun LyricsBody(
    hit: LyricsHit,
    positionMillis: Long,
    playing: Boolean,
    hits: List<LyricsHit>,
    selected: Int,
    onSelectSource: (Int) -> Unit,
    onSeek: (Long) -> Unit,
) {
    val lines = remember(hit) { hit.displayLines }
    val isSynced = hit.synced
    val displayPosition = rememberInterpolatedPosition(
        positionMillis = positionMillis,
        playing = playing,
        enabled = isSynced,
    )
    val listState = rememberLazyListState()
    val position by rememberUpdatedState(displayPosition)
    val activeLine by remember(lines, isSynced) {
        derivedStateOf { activeLineForSheet(isSynced, lines, position) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val scrollOffset = -(constraints.maxHeight * ACTIVE_LINE_TOP_FRACTION).toInt()
            // Bring each newly active synced lyric line comfortably into view.
            LaunchedEffect(isSynced, activeLine, lines.size, scrollOffset) {
                if (!isSynced) return@LaunchedEffect
                val line = activeLine
                if (line != null) {
                    listState.animateScrollToItem(index = line, scrollOffset = scrollOffset)
                }
            }
            // Start plain sheets back at the top when switching sources.
            LaunchedEffect(hit, isSynced) {
                if (!isSynced) {
                    listState.scrollToItem(0)
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                itemsIndexed(
                    items = lines,
                    key = { index, line -> "$index:${line.startMs}" },
                    contentType = { _, line ->
                        if (isSynced && line.words.isNotEmpty()) "karaoke" else "line"
                    },
                ) { index, line ->
                    val isActive = isSynced && index == activeLine
                    LyricsRow(
                        line = line,
                        synced = isSynced,
                        active = isActive,
                        positionMillis = if (isActive) displayPosition else 0L,
                        onClick = if (isSynced && line.text.isNotBlank()) {
                            { onSeek(line.startMs) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        LyricsCredit(hit)
        if (hits.size > 1) {
            LyricsSources(hits = hits, selected = selected, onSelectSource = onSelectSource)
        }
    }
}

@Composable
private fun LyricsRow(
    line: LyricsLine,
    synced: Boolean,
    active: Boolean,
    positionMillis: Long,
    onClick: (() -> Unit)? = null,
) {
    val colors = Resonance.colors
    val sung = colors.ink
    val current = colors.accent
    val pending = if (synced) {
        colors.ink.copy(alpha = if (active) 0.58f else 0.42f)
    } else {
        colors.ink
    }
    val targetColor = when {
        !synced -> colors.ink
        active -> sung
        else -> pending
    }
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 220),
        label = "lyric_line_color",
    )
    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(vertical = 2.dp)
    Column(
        modifier = rowModifier,
        horizontalAlignment = Alignment.Start,
    ) {
        if (line.words.isEmpty() || !synced || !active) {
            Text(
                text = line.text,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    lineHeight = 31.sp,
                    letterSpacing = (-0.35).sp,
                    fontWeight = if (synced && active) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = animatedColor,
                textAlign = TextAlign.Start,
            )
        } else {
            Text(
                text = karaokeLine(line, positionMillis, active, sung, current, pending),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    lineHeight = 31.sp,
                    letterSpacing = (-0.35).sp,
                    fontWeight = FontWeight.Bold,
                ),
                textAlign = TextAlign.Start,
            )
        }
        val romanized = line.romanized?.text.orEmpty()
        if (romanized.isNotBlank()) {
            Text(
                text = romanized,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted.copy(alpha = if (!synced || active) 0.9f else 0.55f),
                textAlign = TextAlign.Start,
            )
        }
    }
}

/**
 * The line with every word in the colour its own moment calls for.
 *
 * Only the line being sung is lit: a word of it already sung keeps the sung colour, the
 * word being sung is the brightest, and the words still to come stay muted. A line that
 * is not the one being sung stays muted whole.
 */
internal fun karaokeLine(
    line: LyricsLine,
    positionMillis: Long,
    active: Boolean,
    sung: Color,
    current: Color,
    pending: Color,
): AnnotatedString = buildAnnotatedString {
    line.words.forEachIndexed { index, word ->
        val color = when {
            !active -> pending
            positionMillis >= word.endMs -> sung
            positionMillis >= word.startMs -> current
            else -> pending
        }
        withStyle(SpanStyle(color = color)) {
            append(word.text)
        }
        if (index < line.words.lastIndex) {
            val next = line.words[index + 1].text
            val alreadySpaced = word.text.lastOrNull()?.isWhitespace() == true ||
                next.firstOrNull()?.isWhitespace() == true
            if (!alreadySpaced) {
                append(" ")
            }
        }
    }
}

@Composable
private fun LyricsCredit(hit: LyricsHit) {
    val context = LocalContext.current
    val source = hit.credit?.name ?: hit.source
    val url = hit.credit?.url ?: hit.attribution?.page
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = stringResource(R.string.lyrics_source, source),
            style = MaterialTheme.typography.labelMedium,
            color = if (url.isNullOrBlank()) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
            },
            modifier = if (url.isNullOrBlank()) {
                Modifier
            } else {
                Modifier.clickable { context.openUrl(url) }
            },
        )
        if (hit.writers.isNotEmpty()) {
            Text(
                text = stringResource(R.string.lyrics_writers, hit.writers.joinToString(", ")),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
        val submitter = hit.attribution?.submitter?.name.orEmpty()
        if (submitter.isNotBlank()) {
            Text(
                text = stringResource(R.string.lyrics_submitted_by, submitter),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
    }
}

/** Opens the source's own page in a browser, which is where a credited source is found. */
private fun Context.openUrl(url: String) {
    runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

/**
 * How many sheets of the same source came before each sheet.
 *
 * A source that answers with more than one sheet is numbered, so two sheets of one source are
 * told apart.
 */
internal fun sourceNumbers(hits: List<LyricsHit>): List<Int> {
    val seen = mutableMapOf<String, Int>()
    return hits.map { hit ->
        val name = hit.credit?.name ?: hit.source
        val number = seen.getOrDefault(name, 0) + 1
        seen[name] = number
        number
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LyricsSources(
    hits: List<LyricsHit>,
    selected: Int,
    onSelectSource: (Int) -> Unit,
) {
    val numbers = sourceNumbers(hits)
    val totals = hits.groupingBy { hit -> hit.credit?.name ?: hit.source }.eachCount()
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(hits) { index, hit ->
            val name = hit.credit?.name ?: hit.source
            val label = if (totals[name] == 1) {
                name
            } else {
                stringResource(R.string.lyrics_source_again, name, numbers[index])
            }
            FilterChip(
                selected = index == selected,
                onClick = { onSelectSource(index) },
                label = { Text(label) },
                shape = RoundedCornerShape(999.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}

/**
 * Returns the active line for a sheet, or `null` when the sheet is unsynced so plain text
 * stays readable from the top instead of jumping to the final line.
 */
internal fun activeLineForSheet(
    synced: Boolean,
    lines: List<LyricsLine>,
    positionMillis: Long,
): Int? = if (synced) activeLine(lines, positionMillis) else null

/**
 * The line the song is on, or `null` before the first one starts.
 *
 * A line stays on until the next one starts, so a gap between two lines leaves the last
 * one lit.
 */
internal fun activeLine(lines: List<LyricsLine>, positionMillis: Long): Int? {
    var active: Int? = null
    for (index in lines.indices) {
        if (lines[index].startMs > positionMillis) break
        active = index
    }
    return active
}
