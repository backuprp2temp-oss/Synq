package org.sonora.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.Track

/** The sheet that puts one song into one of the listener's playlists. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    track: Track,
    playlists: List<Playlist>,
    onAddToPlaylist: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sonoraSheetContainerColor(),
        scrimColor = sonoraSheetScrimColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.playlist_picker_title, track.name),
                style = MaterialTheme.typography.titleLarge,
            )
            if (playlists.isEmpty()) {
                Text(
                    text = stringResource(R.string.playlist_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    itemsIndexed(
                        playlists,
                        key = { index, playlist -> "${index}:${playlist.id ?: playlist.name}" },
                    ) { _, playlist ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            },
                            supportingContent = {
                                if (playlist.owner.isNotBlank()) {
                                    Text(
                                        text = playlist.owner,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            },
                            leadingContent = {
                                Artwork(
                                    url = playlist.artworkUrl,
                                    contentDescription = stringResource(
                                        R.string.common_artwork,
                                        playlist.name,
                                    ),
                                    modifier = Modifier.size(48.dp),
                                    shape = RoundedCornerShape(10.dp),
                                )
                            },
                            modifier = Modifier.clickable { onAddToPlaylist(playlist) },
                        )
                    }
                }
            }
            SonoraDivider()
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text(stringResource(R.string.playlist_new_name)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = sonoraInputColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    onCreatePlaylist(newName)
                    newName = ""
                },
                enabled = newName.isNotBlank(),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.playlist_create))
            }
        }
    }
}
