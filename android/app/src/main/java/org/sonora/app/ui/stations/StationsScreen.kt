package org.sonora.app.ui.stations

import android.content.Intent
import androidx.compose.foundation.shape.RoundedCornerShape
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.Station
import org.sonora.app.core.model.StationDraft
import org.sonora.app.ui.components.CatalogRow
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.RowPosition
import org.sonora.app.ui.components.sonoraHeading

/** The internet radio stations the listener can tune in to. */
@Composable
fun StationsScreen(
    state: StationsUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onPlay: (Station) -> Unit,
    onEdit: (Station) -> Unit,
    onRemove: (Station) -> Unit,
    onAdd: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var removing by remember { mutableStateOf<Station?>(null) }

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
                text = stringResource(R.string.stations_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
            IconButton(onClick = onImport) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = stringResource(R.string.stations_import),
                )
            }
            IconButton(onClick = onAdd) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.station_new),
                )
            }
        }
        when {
            state.loading && state.stations.isEmpty() -> LoadingState()
            state.error != null && state.stations.isEmpty() -> ErrorState(
                message = state.error,
                onRetry = onRetry,
            )
            state.stations.isEmpty() -> EmptyState(message = stringResource(R.string.stations_empty))
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = state.stations,
                    key = { index, station -> "${index}:${station.key}" },
                ) { index, station ->
                    CatalogRow(
                        name = station.name,
                        detail = station.caption.orEmpty(),
                        cover = station.cover,
                        tag = "station:${station.key}",
                        position = RowPosition(index, state.stations.size),
                        onClick = { onPlay(station) },
                        actions = { dismiss ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.station_edit)) },
                                onClick = {
                                    dismiss()
                                    onEdit(station)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.station_remove)) },
                                onClick = {
                                    dismiss()
                                    removing = station
                                },
                            )
                            val homepage = station.homepage
                            if (!homepage.isNullOrBlank()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.station_website)) },
                                    onClick = {
                                        dismiss()
                                        openWebsite(context, homepage)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.station_copy_address)) },
                                onClick = {
                                    dismiss()
                                    clipboard.setText(AnnotatedString(station.address))
                                },
                            )
                        },
                    )
                }
            }
        }
    }

    removing?.let { station ->
        AlertDialog(
            onDismissRequest = { removing = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.station_delete_title)) },
            text = { Text(stringResource(R.string.station_delete_confirm, station.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        removing = null
                        onRemove(station)
                    },
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

/**
 * The dialog that asks for the station the listener wants to add or change.
 *
 * The address has to be a web address, since that is the only kind a station can play from,
 * and the name is what the row shows.
 */
@Composable
fun StationEditorDialog(
    title: String,
    initial: StationDraft,
    onConfirm: (StationDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(initial) { mutableStateOf(initial.name) }
    var address by rememberSaveable(initial) { mutableStateOf(initial.address) }
    var homepage by rememberSaveable(initial) { mutableStateOf(initial.homepage.orEmpty()) }
    var cover by rememberSaveable(initial) { mutableStateOf(initial.cover.orEmpty()) }
    var named by rememberSaveable { mutableStateOf(false) }
    var addressed by rememberSaveable { mutableStateOf(false) }

    val nameMissing = stringResource(R.string.station_name_missing)
    val addressWrong = stringResource(R.string.station_address_wrong)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        named = true
                    },
                    label = { Text(stringResource(R.string.station_name)) },
                    placeholder = { Text(stringResource(R.string.station_name_placeholder)) },
                    isError = named && name.isBlank(),
                    supportingText = if (named && name.isBlank()) {
                        { Text(nameMissing) }
                    } else {
                        null
                    },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        addressed = true
                    },
                    label = { Text(stringResource(R.string.station_address)) },
                    placeholder = { Text(stringResource(R.string.station_address_placeholder)) },
                    isError = addressed && !streams(address),
                    supportingText = if (addressed && !streams(address)) {
                        { Text(addressWrong) }
                    } else {
                        null
                    },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = homepage,
                    onValueChange = { homepage = it },
                    label = { Text(stringResource(R.string.station_homepage)) },
                    placeholder = { Text(stringResource(R.string.station_homepage_placeholder)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = cover,
                    onValueChange = { cover = it },
                    label = { Text(stringResource(R.string.station_cover)) },
                    placeholder = { Text(stringResource(R.string.station_cover_placeholder)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        StationDraft(
                            name = name.trim(),
                            address = address.trim(),
                            homepage = homepage.trim().ifBlank { null },
                            cover = cover.trim().ifBlank { null },
                        ),
                    )
                },
                enabled = name.isNotBlank() && streams(address),
            ) {
                Text(stringResource(R.string.station_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

/** Whether an address is one a station can play from. */
internal fun streams(address: String): Boolean {
    val address = address.trim()
    return address.startsWith("http://") || address.startsWith("https://")
}

/** Opens a station's own website in whatever browser the device has. */
private fun openWebsite(context: android.content.Context, homepage: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(homepage))
    runCatching { context.startActivity(intent) }
}
