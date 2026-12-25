package org.sonora.app.ui.playlists

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Track
import org.sonora.app.ui.components.Artwork
import org.sonora.app.ui.components.ResonanceGroup
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

/** Multi-step playlist importer supporting public Spotify links, CSV/M3U files, and text lists. */
@Composable
fun PlaylistImportScreen(
    state: PlaylistImportUiState,
    signedIn: Boolean,
    onBack: () -> Unit,
    onSelectTab: (ImportSourceTab) -> Unit,
    onSpotifyUrlChange: (String) -> Unit,
    onTextListChange: (String) -> Unit,
    onPlaylistNameChange: (String) -> Unit,
    onSaveToAccountChange: (Boolean) -> Unit,
    onImportSpotify: () -> Unit,
    onImportFile: (android.net.Uri, String?) -> Unit,
    onImportText: () -> Unit,
    onToggleRow: (Int) -> Unit,
    onRetryUnmatched: () -> Unit = {},
    onPickMatch: (Int, Track) -> Unit = { _, _ -> },
    onSearchManual: suspend (String) -> List<Track> = { emptyList() },
    onBackToChoose: () -> Unit,
    onSavePlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Resonance.colors
    val context = LocalContext.current
    var pickerRow by remember { mutableStateOf<MatchedImportRow?>(null) }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val displayName = context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            onImportFile(uri, displayName)
        }
    }

    BackHandler(enabled = state.stage == ImportStage.PREVIEW) {
        onBackToChoose()
    }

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
                onClick = {
                    when (state.stage) {
                        ImportStage.PREVIEW -> onBackToChoose()
                        ImportStage.SAVING -> Unit
                        ImportStage.CHOOSE -> onBack()
                    }
                },
                enabled = state.stage != ImportStage.SAVING,
                modifier = Modifier.size(ResonanceSizes.touchTarget),
            ) {
                Icon(
                    painter = ResonanceIcons.chevronLeft,
                    contentDescription = stringResource(R.string.common_back),
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = stringResource(R.string.import_playlist_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
        }

        when (state.stage) {
            ImportStage.CHOOSE -> ChooseSourceContent(
                state = state,
                onSelectTab = onSelectTab,
                onSpotifyUrlChange = onSpotifyUrlChange,
                onTextListChange = onTextListChange,
                onPlaylistNameChange = onPlaylistNameChange,
                onImportSpotify = onImportSpotify,
                onPickFile = {
                    filePicker.launch(
                        arrayOf(
                            "text/*",
                            "text/csv",
                            "application/vnd.ms-excel",
                            "audio/x-mpegurl",
                            "application/x-mpegurl",
                            "application/octet-stream",
                        ),
                    )
                },
                onImportText = onImportText,
            )
            ImportStage.PREVIEW -> PreviewMatchesContent(
                state = state,
                signedIn = signedIn,
                onPlaylistNameChange = onPlaylistNameChange,
                onSaveToAccountChange = onSaveToAccountChange,
                onToggleRow = onToggleRow,
                onRetryUnmatched = onRetryUnmatched,
                onOpenManualSearch = { row -> pickerRow = row },
                onSavePlaylist = onSavePlaylist,
            )
            ImportStage.SAVING -> SavingPlaylistContent(state = state)
        }
    }

    pickerRow?.let { row ->
        val initialQuery = searchQueriesForSeed(row.seed).firstOrNull() ?: row.seed.title
        TrackMatchPickerSheet(
            title = listOf(row.seed.title, row.seed.artist).filter { it.isNotBlank() }.joinToString(" · "),
            initialQuery = initialQuery,
            onSearch = onSearchManual,
            onPick = { track ->
                onPickMatch(row.index, track)
                pickerRow = null
            },
            onDismiss = { pickerRow = null },
        )
    }
}

@Composable
private fun ChooseSourceContent(
    state: PlaylistImportUiState,
    onSelectTab: (ImportSourceTab) -> Unit,
    onSpotifyUrlChange: (String) -> Unit,
    onTextListChange: (String) -> Unit,
    onPlaylistNameChange: (String) -> Unit,
    onImportSpotify: () -> Unit,
    onPickFile: () -> Unit,
    onImportText: () -> Unit,
) {
    val colors = Resonance.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ResonanceSpacing.gutter)
            .padding(bottom = ResonanceSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg),
    ) {
        Text(
            text = stringResource(R.string.import_playlist_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ResonanceRadii.md))
                .background(colors.surface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ImportSourceSegment(
                label = stringResource(R.string.import_source_spotify),
                selected = state.tab == ImportSourceTab.SPOTIFY,
                onClick = { onSelectTab(ImportSourceTab.SPOTIFY) },
                modifier = Modifier.weight(1f),
            )
            ImportSourceSegment(
                label = stringResource(R.string.import_source_file),
                selected = state.tab == ImportSourceTab.FILE,
                onClick = { onSelectTab(ImportSourceTab.FILE) },
                modifier = Modifier.weight(1f),
            )
            ImportSourceSegment(
                label = stringResource(R.string.import_source_text),
                selected = state.tab == ImportSourceTab.TEXT,
                onClick = { onSelectTab(ImportSourceTab.TEXT) },
                modifier = Modifier.weight(1f),
            )
        }

        when (state.tab) {
            ImportSourceTab.SPOTIFY -> {
                OutlinedTextField(
                    value = state.spotifyUrl,
                    onValueChange = onSpotifyUrlChange,
                    label = { Text(stringResource(R.string.import_spotify_label)) },
                    placeholder = { Text(stringResource(R.string.import_spotify_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(ResonanceRadii.md),
                    colors = sonoraInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                NoticeBanner(text = stringResource(R.string.import_spotify_limit_note))
                Button(
                    onClick = onImportSpotify,
                    enabled = !state.fetching && state.spotifyUrl.isNotBlank(),
                    shape = RoundedCornerShape(ResonanceRadii.lg),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    if (state.fetching) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = colors.onAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.import_fetch_playlist),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            ImportSourceTab.FILE -> {
                ResonanceGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(ResonanceSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                    ) {
                        Text(
                            text = stringResource(R.string.import_file_heading),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink,
                        )
                        Text(
                            text = stringResource(R.string.import_file_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkMuted,
                        )
                    }
                }
                Button(
                    onClick = onPickFile,
                    enabled = !state.fetching,
                    shape = RoundedCornerShape(ResonanceRadii.lg),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    if (state.fetching) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = colors.onAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.import_choose_file),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            ImportSourceTab.TEXT -> {
                OutlinedTextField(
                    value = state.playlistName,
                    onValueChange = onPlaylistNameChange,
                    label = { Text(stringResource(R.string.import_playlist_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(ResonanceRadii.md),
                    colors = sonoraInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.textList,
                    onValueChange = onTextListChange,
                    label = { Text(stringResource(R.string.import_text_label)) },
                    placeholder = { Text(stringResource(R.string.import_text_placeholder)) },
                    minLines = 6,
                    maxLines = 12,
                    shape = RoundedCornerShape(ResonanceRadii.md),
                    colors = sonoraInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = onImportText,
                    enabled = !state.fetching && state.textList.isNotBlank(),
                    shape = RoundedCornerShape(ResonanceRadii.lg),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Text(
                        text = stringResource(R.string.import_find_songs),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        state.error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
    }
}

@Composable
private fun ImportSourceSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Resonance.colors
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(ResonanceRadii.sm))
            .background(if (selected) colors.surfaceHighest else colors.surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.ink else colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PreviewMatchesContent(
    state: PlaylistImportUiState,
    signedIn: Boolean,
    onPlaylistNameChange: (String) -> Unit,
    onSaveToAccountChange: (Boolean) -> Unit,
    onToggleRow: (Int) -> Unit,
    onRetryUnmatched: () -> Unit,
    onOpenManualSearch: (MatchedImportRow) -> Unit,
    onSavePlaylist: () -> Unit,
) {
    val colors = Resonance.colors
    val progress = if (state.rows.isNotEmpty()) {
        state.resolvedCount.toFloat() / state.rows.size.toFloat()
    } else {
        0f
    }
    val saveLocally = !signedIn || !state.saveToAccount
    val canSave = !state.matching && (state.selectedCount > 0 || (saveLocally && state.unmatchedCount > 0))

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ResonanceSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
        ) {
            OutlinedTextField(
                value = state.playlistName,
                onValueChange = onPlaylistNameChange,
                label = { Text(stringResource(R.string.import_playlist_name_label)) },
                singleLine = true,
                shape = RoundedCornerShape(ResonanceRadii.md),
                colors = sonoraInputColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            if (signedIn) {
                Row(horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                    FilterChip(
                        selected = state.saveToAccount,
                        onClick = { onSaveToAccountChange(true) },
                        label = { Text(stringResource(R.string.import_dest_youtube)) },
                    )
                    FilterChip(
                        selected = !state.saveToAccount,
                        onClick = { onSaveToAccountChange(false) },
                        label = { Text(stringResource(R.string.import_dest_device)) },
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.import_guest_device_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }

            if (state.truncatedAtEmbedLimit) {
                NoticeBanner(text = stringResource(R.string.import_spotify_truncated_warning))
            }

            if (state.matching) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
                ) {
                    Text(
                        text = stringResource(
                            R.string.import_matching_progress,
                            state.resolvedCount,
                            state.rows.size,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkMuted,
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = colors.accent,
                    trackColor = colors.surfaceHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(ResonanceRadii.pill)),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(
                            R.string.import_match_summary,
                            state.matchedCount,
                            state.unmatchedCount,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkMuted,
                    )
                    if (state.unmatchedCount > 0) {
                        TextButton(onClick = onRetryUnmatched) {
                            Text(
                                text = stringResource(R.string.import_retry_unmatched),
                                color = colors.accent,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
            }
        }

        Spacer(modifier = Modifier.height(ResonanceSpacing.sm))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                horizontal = ResonanceSpacing.gutter,
                vertical = ResonanceSpacing.sm,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(items = state.rows, key = { it.index }) { row ->
                val matched = row.matchedTrack
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ResonanceRadii.sm))
                        .clickable {
                            if (matched != null) onToggleRow(row.index) else onOpenManualSearch(row)
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                ) {
                    if (matched != null) {
                        Checkbox(
                            checked = row.selected,
                            onCheckedChange = { onToggleRow(row.index) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = colors.accent,
                                checkmarkColor = colors.onAccent,
                            ),
                        )
                        Artwork(
                            url = matched.cover,
                            contentDescription = null,
                            shape = RoundedCornerShape(ResonanceRadii.sm),
                            targetSize = 44.dp,
                            modifier = Modifier.size(44.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = matched.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = matched.artistNames,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!row.resolved) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = colors.inkSubtle,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Icon(
                                    painter = ResonanceIcons.alert,
                                    contentDescription = null,
                                    tint = colors.inkSubtle,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.seed.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.inkSubtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (!row.resolved) {
                                    row.seed.artist
                                } else {
                                    stringResource(R.string.import_not_found_hint)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!row.resolved) colors.inkSubtle else colors.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (matched != null) {
                        IconButton(onClick = { onOpenManualSearch(row) }) {
                            Icon(
                                painter = ResonanceIcons.search,
                                contentDescription = stringResource(R.string.import_pick_match_title),
                                tint = colors.inkSubtle,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                SonoraDivider()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.canvas)
                .padding(horizontal = ResonanceSpacing.gutter, vertical = ResonanceSpacing.md),
        ) {
            val saveLabel = when {
                state.selectedCount > 0 && saveLocally && state.unmatchedCount > 0 -> {
                    stringResource(
                        R.string.import_save_playlist_with_unmatched,
                        state.selectedCount,
                        state.unmatchedCount,
                    )
                }
                state.selectedCount == 0 && saveLocally && state.unmatchedCount > 0 -> {
                    stringResource(R.string.import_save_unmatched_only, state.unmatchedCount)
                }
                else -> stringResource(R.string.import_save_playlist, state.selectedCount)
            }
            Button(
                onClick = onSavePlaylist,
                enabled = canSave,
                shape = RoundedCornerShape(ResonanceRadii.lg),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(
                    text = saveLabel,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SavingPlaylistContent(state: PlaylistImportUiState) {
    val colors = Resonance.colors
    val progress = if (state.savingTotal > 0) {
        state.savingAdded.toFloat() / state.savingTotal.toFloat()
    } else {
        0f
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ResonanceSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = colors.accent,
            strokeWidth = 3.dp,
            modifier = Modifier.size(36.dp),
        )
        Spacer(modifier = Modifier.height(ResonanceSpacing.lg))
        Text(
            text = stringResource(
                R.string.import_saving_progress,
                state.savingAdded,
                state.savingTotal,
            ),
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(ResonanceSpacing.md))
        LinearProgressIndicator(
            progress = { progress },
            color = colors.accent,
            trackColor = colors.surfaceHigh,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(ResonanceRadii.pill)),
        )
    }
}

@Composable
private fun NoticeBanner(text: String) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ResonanceRadii.md))
            .background(colors.accentSoft)
            .padding(horizontal = ResonanceSpacing.md, vertical = ResonanceSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
    ) {
        Icon(
            painter = ResonanceIcons.info,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
    }
}
