package org.sonora.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.sonora.app.R
import org.sonora.app.core.model.DownloadState
import org.sonora.app.core.model.HistoryPlay
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.TrackRow
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.downloads.DownloadActions

/**
 * The time a play was made, as the history shows it.
 *
 * A play made today shows the hour it was made, a play made this year shows the day, and an
 * older one shows the day and the year. A play the provider reported without a time shows
 * nothing.
 */
internal fun playedAtLabel(playedAt: Long?): String? {
    if (playedAt == null) return null
    val local = Instant.ofEpochSecond(playedAt).atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    val pattern = when {
        local.toLocalDate() == today -> "HH:mm"
        local.year == today.year -> "d MMM"
        else -> "d MMM yyyy"
    }
    return local.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

/** The listening history, with the plays the listener made and the provider reported. */
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onQueueTrack: (Track) -> Unit,
    onPlayNextTrack: (Track) -> Unit,
    onPlayLastTrack: (Track) -> Unit,
    onRemove: (HistoryPlay) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    downloads: DownloadActions? = null,
) {
    var confirmingClear by remember { mutableStateOf(false) }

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
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
            if (state.plays.isNotEmpty()) {
                IconButton(onClick = { confirmingClear = true }) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.history_clear),
                    )
                }
            }
        }
        when {
            state.loading && state.plays.isEmpty() -> LoadingState()
            state.error != null && state.plays.isEmpty() -> ErrorState(
                message = state.error,
                onRetry = onRetry,
            )
            state.plays.isEmpty() -> EmptyState(message = stringResource(R.string.history_empty))
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = state.plays,
                    key = { index, play ->
                        "${play.track.id}:${play.playedAt}:${play.track.name}:$index"
                    },
                ) { index, play ->
                    TrackRow(
                        track = play.track,
                        onPlay = { onPlayTrack(play.track) },
                        onQueue = { onQueueTrack(play.track) },
                        onPlayNext = { onPlayNextTrack(play.track) },
                        onPlayLast = { onPlayLastTrack(play.track) },
                        detail = playedAtLabel(play.playedAt),
                        downloadState = downloads?.stateOf(play.track) ?: DownloadState.NONE,
                        downloadProgress = downloads?.progressOf(play.track),
                        onDownload = downloads?.let { action ->
                            { action.onToggle(play.track) }
                        },
                        onRemove = { onRemove(play) },
                        removeLabel = stringResource(R.string.history_remove),
                        position = RowPosition(index, state.plays.size),
                    )
                }
            }
        }
    }

    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingClear = false
                        onClear()
                    },
                ) {
                    Text(stringResource(R.string.history_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingClear = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}
