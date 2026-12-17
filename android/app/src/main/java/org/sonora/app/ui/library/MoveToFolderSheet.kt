package org.sonora.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R

/**
 * The sheet that puts one playlist or folder into one of the listener's folders.
 *
 * The folders are named by the path that leads to them, so two folders of the same name are
 * told apart, and the top level is one of the choices, since a folder can be taken off again.
 * A chosen folder answers its id and its name, so the listener is told where it went.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveToFolderSheet(
    folders: List<FolderPath>,
    onMove: (String?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.folder_move_to),
                style = MaterialTheme.typography.titleLarge,
            )
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                item(key = "top") {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.folder_top)) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier.clickable { onMove(null, null) },
                    )
                }
                items(folders, key = { folder -> folder.id }) { folder ->
                    ListItem(
                        headlineContent = { Text(folder.label) },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.CreateNewFolder,
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier.clickable { onMove(folder.id, folder.name) },
                    )
                }
            }
        }
    }
}
