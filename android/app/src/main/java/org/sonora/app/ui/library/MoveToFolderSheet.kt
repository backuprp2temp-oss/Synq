package org.sonora.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.sonoraSheetContainerColor
import org.sonora.app.ui.components.sonoraSheetScrimColor
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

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
    val colors = Resonance.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sonoraSheetContainerColor(),
        scrimColor = sonoraSheetScrimColor(),
        shape = RoundedCornerShape(topStart = ResonanceRadii.sheet, topEnd = ResonanceRadii.sheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ResonanceSpacing.gutter)
                .padding(bottom = ResonanceSpacing.xl),
        ) {
            Text(
                text = stringResource(R.string.folder_move_to),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
                modifier = Modifier.padding(bottom = ResonanceSpacing.sm),
            )
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                item(key = "top") {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.folder_top),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink,
                            )
                        },
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(ResonanceRadii.sm))
                                    .background(colors.surfaceHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = ResonanceIcons.folder,
                                    contentDescription = null,
                                    tint = colors.inkMuted,
                                    modifier = Modifier.size(ResonanceSizes.iconMd),
                                )
                            }
                        },
                        modifier = Modifier.clickable { onMove(null, null) },
                    )
                }
                items(folders, key = { folder -> folder.id }) { folder ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text(
                                text = folder.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink,
                            )
                        },
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(ResonanceRadii.sm))
                                    .background(colors.surfaceHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = ResonanceIcons.folderPlus,
                                    contentDescription = null,
                                    tint = colors.inkMuted,
                                    modifier = Modifier.size(ResonanceSizes.iconMd),
                                )
                            }
                        },
                        modifier = Modifier.clickable { onMove(folder.id, folder.name) },
                    )
                }
            }
        }
    }
}
