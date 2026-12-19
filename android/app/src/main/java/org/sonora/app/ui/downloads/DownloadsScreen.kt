package org.sonora.app.ui.downloads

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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import org.sonora.app.R
import org.sonora.app.core.model.DownloadEntry
import org.sonora.app.core.model.DownloadStatus
import org.sonora.app.core.model.RunningDownload
import org.sonora.app.ui.components.CatalogRow
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.MoreActionsMenu
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraRow

/** The songs the listener downloaded, and the ones on their way. */
@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    onBack: () -> Unit,
    onPlay: (DownloadEntry) -> Unit,
    onRemove: (DownloadEntry) -> Unit,
    onCancel: (RunningDownload) -> Unit,
    onCancelAll: () -> Unit,
    onRemoveAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var removingAll by remember { mutableStateOf(false) }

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
                text = stringResource(R.string.downloads_title),
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
            MoreActionsMenu(
                contentDescription = stringResource(R.string.downloads_title),
            ) { dismiss ->
                if (state.running.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.downloads_cancel_all)) },
                        onClick = {
                            dismiss()
                            onCancelAll()
                        },
                    )
                }
                if (state.downloaded.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.downloads_remove_all)) },
                        onClick = {
                            dismiss()
                            removingAll = true
                        },
                    )
                }
            }
        }
        when {
            state.running.isEmpty() && state.downloaded.isEmpty() -> EmptyState(
                message = stringResource(R.string.downloads_empty),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (state.running.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.downloads_active),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                .sonoraHeading(),
                        )
                    }
                    itemsIndexed(
                        items = state.running,
                        key = { _, running -> "${running.scope}:${running.trackId}" },
                    ) { index, running ->
                        RunningDownloadRow(
                            running = running,
                            position = RowPosition(index, state.running.size),
                            onCancel = { onCancel(running) },
                        )
                    }
                }
                if (state.downloaded.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.downloads_kept),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                .sonoraHeading(),
                        )
                    }
                    itemsIndexed(
                        items = state.downloaded,
                        key = { _, entry -> "${entry.scope}:${entry.trackId}" },
                    ) { index, entry ->
                        CatalogRow(
                            name = entry.name,
                            detail = downloadDetail(entry),
                            cover = entry.cover,
                            tag = "download:${entry.scope}:${entry.trackId}",
                            position = RowPosition(index, state.downloaded.size),
                            onClick = { onPlay(entry) },
                            actions = { dismiss ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_remove_download)) },
                                    onClick = {
                                        dismiss()
                                        onRemove(entry)
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (removingAll) {
        AlertDialog(
            onDismissRequest = { removingAll = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.downloads_remove_all_title)) },
            text = { Text(stringResource(R.string.downloads_remove_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        removingAll = false
                        onRemoveAll()
                    },
                ) {
                    Text(stringResource(R.string.downloads_remove_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { removingAll = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

/**
 * One download on its way.
 *
 * The row says how much of the song has arrived and offers to stop it, the way the desktop
 * offers to stop a download.
 */
@Composable
private fun RunningDownloadRow(
    running: RunningDownload,
    position: RowPosition,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .sonoraRow(position, "download-running:${running.scope}:${running.trackId}")
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = running.name,
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (running.artist.isNotBlank()) {
                    Text(
                        text = running.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.downloads_cancel),
                )
            }
        }
        val fraction = running.fraction
        when {
            fraction != null -> LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
            )
            running.status == DownloadStatus.RUNNING -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            // A song that is waiting for its turn says so, rather than showing a bar that
            // never fills.
            else -> Text(
                text = stringResource(R.string.downloads_waiting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** What one downloaded song says about itself: who made it and how much room it takes. */
@Composable
private fun downloadDetail(entry: DownloadEntry): String {
    val size = downloadSizeLabel(entry.sizeBytes)
    return if (entry.artist.isBlank()) {
        size
    } else {
        "${entry.artist} · $size"
    }
}

/** How much room one download takes, as the listener reads it. */
@Composable
internal fun downloadSizeLabel(bytes: Long): String {
    val size = downloadSize(bytes)
    val value = downloadSizeValue(size.first)
    return when (size.second) {
        DownloadSizeUnit.GIGABYTES -> stringResource(R.string.unit_gb, value)
        DownloadSizeUnit.MEGABYTES -> stringResource(R.string.unit_mb, value)
        DownloadSizeUnit.KILOBYTES -> stringResource(R.string.unit_kb, value)
        DownloadSizeUnit.BYTES -> value
    }
}

/**
 * A size as the listener reads it.
 *
 * A whole number keeps its shape, and a fraction keeps one digit, so a size never says more
 * than it knows.
 */
internal fun downloadSizeValue(value: Double): String {
    val whole = value.toLong()
    return if (value == whole.toDouble()) {
        whole.toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

/** The shapes a size is read in. */
internal enum class DownloadSizeUnit {
    BYTES,
    KILOBYTES,
    MEGABYTES,
    GIGABYTES,
}

/**
 * How much room a download takes.
 *
 * The size is read in the largest unit that keeps it whole enough to be worth reading.
 */
internal fun downloadSize(bytes: Long): Pair<Double, DownloadSizeUnit> = when {
    bytes >= GIGABYTE -> bytes.toDouble() / GIGABYTE to DownloadSizeUnit.GIGABYTES
    bytes >= MEGABYTE -> bytes.toDouble() / MEGABYTE to DownloadSizeUnit.MEGABYTES
    bytes >= KILOBYTE -> bytes.toDouble() / KILOBYTE to DownloadSizeUnit.KILOBYTES
    else -> bytes.toDouble() to DownloadSizeUnit.BYTES
}

/** How many bytes a kilobyte holds. */
private const val KILOBYTE = 1024.0

/** How many bytes a megabyte holds. */
private const val MEGABYTE = KILOBYTE * 1024.0

/** How many bytes a gigabyte holds. */
private const val GIGABYTE = MEGABYTE * 1024.0
