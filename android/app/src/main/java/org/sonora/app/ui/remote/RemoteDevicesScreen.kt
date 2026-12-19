package org.sonora.app.ui.remote

import android.app.Application
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.model.RemoteStatus
import org.sonora.app.ui.components.EmptyState
import org.sonora.app.ui.components.ObsidianCard
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors

/** Drives the active provider's remote-control device list (Jellyfin remote control, etc.). */
class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient

    private val _state = MutableStateFlow(RemoteStatus())
    val state: StateFlow<RemoteStatus> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            try {
                _state.value = coreClient.remoteStatus()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("remote", "Cannot read remote devices", error)
            }
        }
    }

    fun pollWhileOpen() {
        viewModelScope.launch {
            while (true) {
                refresh()
                delay(3_000L)
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                _state.value = coreClient.setRemoteEnabled(enabled)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("remote", "Cannot toggle remote control", error)
            }
        }
    }

    fun transfer(deviceId: String) {
        viewModelScope.launch {
            try {
                coreClient.transferRemote(deviceId)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("remote", "Cannot transfer playback to $deviceId", error)
            }
        }
    }

    fun control(deviceId: String, action: String, value: Double = Double.NaN) {
        viewModelScope.launch {
            try {
                coreClient.controlRemote(deviceId, action, value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("remote", "Cannot send remote command $action to $deviceId", error)
            }
        }
    }

    fun startJam() {
        viewModelScope.launch {
            try {
                coreClient.startRemoteJam()
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("remote", "Cannot start Jam", error)
            }
        }
    }

    fun joinJam(link: String) {
        viewModelScope.launch {
            try {
                coreClient.joinRemoteJam(link)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("remote", "Cannot join Jam", error)
            }
        }
    }

    fun leaveJam() {
        viewModelScope.launch {
            try {
                coreClient.leaveRemoteJam()
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("remote", "Cannot leave Jam", error)
            }
        }
    }

    fun kickJam(memberId: String) {
        viewModelScope.launch {
            try {
                coreClient.kickRemoteJam(memberId)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("remote", "Cannot kick Jam member", error)
            }
        }
    }
}

/** Shows controllable devices exposed by the active provider and lets the listener transfer or steer them. */
@Composable
fun RemoteDevicesScreen(
    state: RemoteStatus,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onTransfer: (String) -> Unit,
    onControl: (String, String) -> Unit,
    onStartJam: () -> Unit = {},
    onJoinJam: (String) -> Unit = {},
    onLeaveJam: () -> Unit = {},
    onKickJam: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var jamLink by remember { mutableStateOf("") }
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
                text = stringResource(R.string.remote_devices_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.sonoraHeading(),
            )
        }
        if (!state.supported) {
            EmptyState(message = stringResource(R.string.remote_devices_unsupported))
            return@Column
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.remote_devices_enable),
                style = MaterialTheme.typography.bodyLarge,
            )
            Switch(checked = state.enabled, onCheckedChange = onToggleEnabled)
        }
        if (state.jamsSupported) {
            ObsidianCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.remote_jam_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.sonoraHeading(),
                    )
                    val jam = state.jam
                    if (jam == null) {
                        Button(
                            onClick = onStartJam,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.remote_jam_start))
                        }
                        OutlinedTextField(
                            value = jamLink,
                            onValueChange = { jamLink = it },
                            label = { Text(stringResource(R.string.remote_jam_link)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = sonoraInputColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = { onJoinJam(jamLink) },
                            enabled = jamLink.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.remote_jam_join))
                        }
                    } else {
                        jam.link?.takeIf { it.isNotBlank() }?.let { invite ->
                            Text(text = invite, style = MaterialTheme.typography.bodySmall)
                        }
                        jam.members.forEach { member ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = member.name,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (jam.owner && !member.you) {
                                    IconButton(onClick = { onKickJam(member.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(
                                                R.string.sessions_kick,
                                                member.name,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onLeaveJam,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.remote_jam_leave))
                        }
                    }
                }
            }
        }
        if (state.devices.isEmpty()) {
            EmptyState(message = stringResource(R.string.remote_devices_empty))
            return@Column
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                state.devices,
                key = { index, device -> "${index}:${device.id}" },
            ) { _, device ->
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(imageVector = Icons.Rounded.Cast, contentDescription = null)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = device.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = device.kind,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(onClick = { onTransfer(device.id) }) {
                                Text(stringResource(R.string.remote_devices_transfer))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            IconButton(onClick = { onControl(device.id, "previous") }) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.now_playing_previous),
                                )
                            }
                            IconButton(onClick = { onControl(device.id, "play") }) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.now_playing_play),
                                )
                            }
                            IconButton(onClick = { onControl(device.id, "pause") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = stringResource(R.string.now_playing_pause),
                                )
                            }
                            IconButton(onClick = { onControl(device.id, "next") }) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.now_playing_next),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
