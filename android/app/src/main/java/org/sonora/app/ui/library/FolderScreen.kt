package org.sonora.app.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.OutlineEntry
import org.sonora.app.core.model.Playlist
import org.sonora.app.ui.components.CatalogRow
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.MoreActionsMenu
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.sonoraHeading

/**
 * One folder of playlists: the folders and the playlists that sit directly inside it.
 *
 * A folder has no page of its own on the provider, so everything here comes from the
 * listener's own outline and from the playlists the library already holds.
 */
@Composable
fun FolderScreen(
    folder: OutlineEntry?,
    playlists: List<Playlist>,
    onBack: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onRenameFolder: ((OutlineEntry) -> Unit)? = null,
    onDeleteFolder: ((OutlineEntry) -> Unit)? = null,
    onCreateFolder: (() -> Unit)? = null,
    onMoveToFolder: ((String, String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val name = folder?.name.orEmpty()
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
                text = name,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
            if (onCreateFolder != null) {
                FilledTonalButton(onClick = onCreateFolder) {
                    Icon(imageVector = Icons.Rounded.CreateNewFolder, contentDescription = null)
                    Text(
                        text = stringResource(R.string.folder_new),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            if (folder != null && (onRenameFolder != null || onDeleteFolder != null)) {
                MoreActionsMenu(
                    contentDescription = stringResource(R.string.common_row_options, name),
                ) { dismiss ->
                    if (onRenameFolder != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.folder_rename)) },
                            onClick = {
                                dismiss()
                                onRenameFolder(folder)
                            },
                        )
                    }
                    if (onDeleteFolder != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.folder_delete)) },
                            onClick = {
                                dismiss()
                                onDeleteFolder(folder)
                            },
                        )
                    }
                }
            }
        }
        val entries = folder?.entries.orEmpty()
        if (folder == null) {
            EmptyState(message = stringResource(R.string.folder_empty))
            return
        }
        if (entries.isEmpty()) {
            EmptyState(message = stringResource(R.string.folder_empty))
            return
        }
        val byId = playlists.associateBy { it.id }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(
                items = entries,
                key = { _, entry -> "${entry.kind}:${entry.id}" },
            ) { index, entry ->
                when {
                    entry.isFolder -> CatalogRow(
                        name = entry.name,
                        detail = folderDetail(entry),
                        cover = null,
                        tag = "folder:${entry.id}",
                        position = RowPosition(index, entries.size),
                        onClick = { onOpenFolder(entry.id) },
                        actions = if (onMoveToFolder != null) {
                            { dismiss ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.folder_move_to)) },
                                    onClick = {
                                        dismiss()
                                        onMoveToFolder("folder", entry.id)
                                    },
                                )
                            }
                        } else {
                            null
                        },
                    )
                    else -> {
                        val playlist = byId[entry.id]
                        CatalogRow(
                            name = playlist?.name ?: entry.id,
                            detail = playlist?.owner.orEmpty(),
                            cover = playlist?.artworkUrl,
                            tag = "playlist:${entry.id}",
                            position = RowPosition(index, entries.size),
                            onClick = { onOpenPlaylist(entry.id) },
                            actions = if (onMoveToFolder != null) {
                                { dismiss ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.folder_move_to)) },
                                        onClick = {
                                            dismiss()
                                            onMoveToFolder("playlist", entry.id)
                                        },
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}