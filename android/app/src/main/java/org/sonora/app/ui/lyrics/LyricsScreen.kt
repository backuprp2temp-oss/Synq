package org.sonora.app.ui.lyrics

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.LyricsHit
import org.sonora.app.core.model.LyricsLine
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState

/** The full-screen lyrics sheet of the song on screen. */
@Composable
fun LyricsScreen(
    state: LyricsUiState,
    positionMillis: Long,
    onBack: () -> Unit,
    onSelectSource: (Int) -> Unit,
    onRetry: () -> Unit,
    immersive: Boolean = false,
    onToggleImmersive: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        LyricsHeader(
            onBack = onBack,
            immersive = immersive,
            onToggleImmersive = onToggleImmersive,
        )
        val hit = state.hit
        when {
            state.trackId == null -> EmptyState(
                message = stringResource(R.string.lyrics_nothing),
            )
            state.loading -> LoadingState(Modifier.fillMaxSize())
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
                hits = state.hits,
                selected = state.selected,
                onSelectSource = onSelectSource,
            )
        }
    }
}

@Composable
private fun LyricsHeader(
    onBack: () -> Unit,
    immersive: Boolean,
    onToggleImmersive: () -> Unit,
) {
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
            text = stringResource(R.string.lyrics_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onToggleImmersive) {
            Icon(
                imageVector = if (immersive) {
                    Icons.Rounded.FullscreenExit
                } else {
                    Icons.Rounded.Fullscreen
                },
                contentDescription = stringResource(
                    if (immersive) {
                        R.string.now_playing_exit_fullscreen
                    } else {
                        R.string.now_playing_enter_fullscreen
                    },
                ),
            )
        }
    }
}

@Composable
private fun LyricsBody(
    hit: LyricsHit,
    positionMillis: Long,
    hits: List<LyricsHit>,
    selected: Int,
    onSelectSource: (Int) -> Unit,
) {
    val lines = remember(hit) { hit.displayLines }
    val listState = rememberLazyListState()
    val position by rememberUpdatedState(positionMillis)
    val activeLine by remember(lines) {
        derivedStateOf { activeLine(lines, position) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // The sheet follows the song: every line that starts is brought into view, and the
        // line being sung is the one the sheet scrolls to.
        LaunchedEffect(activeLine, lines.size) {
            val line = activeLine
            if (line != null) {
                listState.animateScrollToItem(line)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(lines) { index, line ->
                LyricsRow(
                    line = line,
                    active = index == activeLine,
                    positionMillis = positionMillis,
                )
            }
        }
        LyricsCredit(hit)
        if (hits.size > 1) {
            LyricsSources(hits = hits, selected = selected, onSelectSource = onSelectSource)
        }
    }
}

@Composable
private fun LyricsRow(line: LyricsLine, active: Boolean, positionMillis: Long) {
    val sung = MaterialTheme.colorScheme.onSurface
    val current = MaterialTheme.colorScheme.primary
    val pending = MaterialTheme.colorScheme.onSurfaceVariant
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (line.words.isEmpty()) {
            Text(
                text = line.text,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleMedium,
                color = if (active) sung else pending,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = karaokeLine(line, positionMillis, active, sung, current, pending),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
        val romanized = line.romanized?.text.orEmpty()
        if (romanized.isNotBlank()) {
            Text(
                text = romanized,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = pending,
                textAlign = TextAlign.Center,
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.lyrics_source, source),
            style = MaterialTheme.typography.labelMedium,
            color = if (url.isNullOrBlank()) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            },
            textAlign = TextAlign.Center,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        val submitter = hit.attribution?.submitter?.name.orEmpty()
        if (submitter.isNotBlank()) {
            Text(
                text = stringResource(R.string.lyrics_submitted_by, submitter),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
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
            )
        }
    }
}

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

