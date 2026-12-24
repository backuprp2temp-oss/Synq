package org.sonora.app.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import org.sonora.app.R
import org.sonora.app.core.model.DownloadEntry
import org.sonora.app.core.model.DownloadStatus
import org.sonora.app.core.model.RunningDownload
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.MoreActionsMenu
import org.sonora.app.ui.components.ResonanceEyebrow
import org.sonora.app.ui.components.ResonanceGroup
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraRow
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.TabularNumberStyle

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
    val colors = Resonance.colors
    var removingAll by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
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
                    tint = colors.ink,
                    modifier = Modifier.size(22.dp),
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
            if (state.running.isNotEmpty() || state.downloaded.isNotEmpty()) {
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
                            text = {
                                Text(
                                    stringResource(R.string.downloads_remove_all),
                                    color = colors.error,
                                )
                            },
                            onClick = {
                                dismiss()
                                removingAll = true
                            },
                        )
                    }
                }
            }
        }

        if (state.running.isEmpty() && state.downloaded.isEmpty()) {
            DownloadsEmptyState(modifier = Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = ResonanceSpacing.gutter,
                    end = ResonanceSpacing.gutter,
                    top = ResonanceSpacing.sm,
                    bottom = 36.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xl),
            ) {
                item(key = "summary") {
                    OfflineSummaryCard(
                        downloadedCount = state.downloaded.size,
                        activeCount = state.running.size,
                        usedBytes = state.usedBytes,
                        onPlayOffline = state.downloaded.firstOrNull()?.let { first ->
                            { onPlay(first) }
                        },
                        onShuffleOffline = if (state.downloaded.size > 1) {
                            { onPlay(state.downloaded.random()) }
                        } else {
                            null
                        },
                    )
                }

                if (state.running.isNotEmpty()) {
                    item(key = "active-section") {
                        Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                            ResonanceEyebrow(text = stringResource(R.string.downloads_active))
                            ResonanceGroup {
                                state.running.forEachIndexed { index, running ->
                                    RunningDownloadRow(
                                        running = running,
                                        position = RowPosition(index, state.running.size),
                                        onCancel = { onCancel(running) },
                                    )
                                    if (index < state.running.lastIndex) {
                                        SonoraDivider(
                                            modifier = Modifier.padding(
                                                horizontal = ResonanceSpacing.lg,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.downloaded.isNotEmpty()) {
                    item(key = "kept-section") {
                        Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                            ResonanceEyebrow(text = stringResource(R.string.downloads_kept))
                            ResonanceGroup {
                                state.downloaded.forEachIndexed { index, entry ->
                                    DownloadedTrackRow(
                                        entry = entry,
                                        position = RowPosition(index, state.downloaded.size),
                                        onPlay = { onPlay(entry) },
                                        onRemove = { onRemove(entry) },
                                    )
                                    if (index < state.downloaded.lastIndex) {
                                        SonoraDivider(
                                            modifier = Modifier.padding(
                                                horizontal = ResonanceSpacing.lg,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (removingAll) {
        AlertDialog(
            onDismissRequest = { removingAll = false },
            containerColor = colors.surfaceHigh,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(ResonanceRadii.group),
            title = {
                Text(
                    text = stringResource(R.string.downloads_remove_all_title),
                    color = colors.ink,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.downloads_remove_all_body),
                    color = colors.inkMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        removingAll = false
                        onRemoveAll()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.downloads_remove_all),
                        color = colors.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { removingAll = false }) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        color = colors.inkMuted,
                    )
                }
            },
        )
    }
}

@Composable
private fun OfflineSummaryCard(
    downloadedCount: Int,
    activeCount: Int,
    usedBytes: Long,
    onPlayOffline: (() -> Unit)?,
    onShuffleOffline: (() -> Unit)?,
) {
    val colors = Resonance.colors
    val sizeText = downloadSizeLabel(usedBytes)
    val summaryText = when {
        downloadedCount == 1 -> stringResource(R.string.downloads_summary_one, sizeText)
        downloadedCount > 1 -> stringResource(
            R.string.downloads_summary_meta,
            downloadedCount,
            sizeText,
        )
        else -> stringResource(R.string.downloads_summary_active, activeCount)
    }

    ResonanceGroup {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(ResonanceSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(ResonanceRadii.md))
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = ResonanceIcons.download,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink,
                    )
                    if (activeCount > 0 && downloadedCount > 0) {
                        Text(
                            text = stringResource(R.string.downloads_summary_active, activeCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accent,
                        )
                    }
                }
            }
            if (onPlayOffline != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onPlayOffline,
                        shape = RoundedCornerShape(ResonanceRadii.pill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                    ) {
                        Icon(
                            painter = ResonanceIcons.play,
                            contentDescription = null,
                            modifier = Modifier.size(ResonanceSizes.iconSm),
                        )
                        Text(
                            text = stringResource(R.string.downloads_play_offline),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = ResonanceSpacing.sm),
                        )
                    }
                    if (onShuffleOffline != null) {
                        IconButton(
                            onClick = onShuffleOffline,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceHigh),
                        ) {
                            Icon(
                                painter = ResonanceIcons.shuffle,
                                contentDescription = stringResource(
                                    R.string.downloads_shuffle_offline,
                                ),
                                tint = colors.ink,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsEmptyState(modifier: Modifier = Modifier) {
    val colors = Resonance.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(ResonanceRadii.card))
                .background(colors.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = ResonanceIcons.download,
                contentDescription = null,
                tint = colors.inkMuted,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(modifier = Modifier.height(ResonanceSpacing.lg))
        Text(
            text = stringResource(R.string.downloads_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(ResonanceSpacing.xs))
        Text(
            text = stringResource(R.string.downloads_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
            textAlign = TextAlign.Center,
        )
    }
}

/** One active download row with artwork, live byte/percent progress, and a cancel control. */
@Composable
private fun RunningDownloadRow(
    running: RunningDownload,
    position: RowPosition,
    onCancel: () -> Unit,
) {
    val colors = Resonance.colors
    val fraction = running.fraction
    val statusText = when {
        fraction != null && running.totalBytes > 0L -> stringResource(
            R.string.downloads_progress_bytes,
            downloadSizeLabel(running.receivedBytes),
            downloadSizeLabel(running.totalBytes),
            (fraction * 100f).roundToInt(),
        )
        running.status == DownloadStatus.RUNNING -> stringResource(
            R.string.downloads_progress_downloading,
        )
        else -> stringResource(R.string.downloads_waiting)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .sonoraRow(position, "download-running:${running.scope}:${running.trackId}")
            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
        ) {
            Artwork(
                url = running.cover,
                contentDescription = null,
                shape = RoundedCornerShape(ResonanceRadii.sm),
                targetSize = 48.dp,
                modifier = Modifier.size(48.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = running.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (running.artist.isBlank()) {
                        statusText
                    } else {
                        "${running.artist} · $statusText"
                    },
                    style = TabularNumberStyle.copy(color = colors.inkMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = ResonanceIcons.close,
                    contentDescription = stringResource(R.string.downloads_cancel),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        when {
            fraction != null -> LinearProgressIndicator(
                progress = { fraction },
                color = colors.accent,
                trackColor = colors.surfaceHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(ResonanceRadii.pill)),
            )
            running.status == DownloadStatus.RUNNING -> LinearProgressIndicator(
                color = colors.accent,
                trackColor = colors.surfaceHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(ResonanceRadii.pill)),
            )
        }
    }
}

@Composable
private fun DownloadedTrackRow(
    entry: DownloadEntry,
    position: RowPosition,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .sonoraRow(position, "download:${entry.scope}:${entry.trackId}")
            .padding(
                start = ResonanceSpacing.lg,
                end = ResonanceSpacing.sm,
                top = ResonanceSpacing.md,
                bottom = ResonanceSpacing.md,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Artwork(
            url = entry.cover,
            contentDescription = null,
            shape = RoundedCornerShape(ResonanceRadii.sm),
            targetSize = 48.dp,
            modifier = Modifier.size(48.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = ResonanceIcons.verified,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = downloadDetail(entry),
                    style = TabularNumberStyle.copy(color = colors.inkMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        MoreActionsMenu(contentDescription = entry.name) { dismiss ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_remove_download)) },
                onClick = {
                    dismiss()
                    onRemove()
                },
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
