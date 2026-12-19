package org.sonora.app.ui.sessions

import android.app.Application
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import org.sonora.app.core.model.ListeningSession
import org.sonora.app.ui.components.ObsidianCard
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors

/** Manages the active Sonora Session and polls member/playback snapshots while open. */
class SessionsViewModel(application: Application) : AndroidViewModel(application) {
    private val coreClient = (application as SonoraApplication).coreClient

    private val _state = MutableStateFlow(ListeningSession())
    val state: StateFlow<ListeningSession> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            try {
                _state.value = coreClient.sessionStatus()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("sessions", "Cannot read session status", error)
            }
        }
    }

    fun pollWhileActive() {
        viewModelScope.launch {
            while (true) {
                refresh()
                delay(2_000L)
            }
        }
    }

    fun create(server: String, name: String) {
        val provider = coreClient.session.value?.scope?.provider ?: "youtube"
        viewModelScope.launch {
            try {
                _state.value = coreClient.createListeningSession(
                    server = server,
                    name = name.ifBlank { "Android listener" },
                    provider = provider,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("sessions", "Cannot create session", error)
                _state.value = _state.value.copy(lastError = error.message)
            }
        }
    }

    fun join(server: String, code: String, name: String) {
        val provider = coreClient.session.value?.scope?.provider ?: "youtube"
        viewModelScope.launch {
            try {
                _state.value = coreClient.joinListeningSession(
                    server = server,
                    code = code,
                    name = name.ifBlank { "Android listener" },
                    provider = provider,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("sessions", "Cannot join session", error)
                _state.value = _state.value.copy(lastError = error.message)
            }
        }
    }

    fun leave() {
        viewModelScope.launch {
            try {
                _state.value = coreClient.leaveListeningSession()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("sessions", "Cannot leave session", error)
            }
        }
    }

    fun kick(memberId: String) {
        viewModelScope.launch {
            try {
                coreClient.kickListeningMember(memberId)
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("sessions", "Cannot remove member", error)
            }
        }
    }
}

/** Displays Sonora Session controls, room code, members, and queue attribution. */
@Composable
fun SessionsScreen(
    state: ListeningSession,
    onBack: () -> Unit,
    onCreate: (server: String, name: String) -> Unit,
    onJoin: (server: String, code: String, name: String) -> Unit,
    onLeave: () -> Unit,
    onKick: (memberId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var server by remember(state.server) { mutableStateOf(state.server) }
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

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
                text = stringResource(R.string.sessions_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.sonoraHeading(),
            )
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.connected) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.sessions_display_name)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = sonoraInputColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    OutlinedTextField(
                        value = server,
                        onValueChange = { server = it },
                        label = { Text(stringResource(R.string.sessions_server)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = sonoraInputColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Button(
                        onClick = { onCreate(server, name) },
                        enabled = !state.connecting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.sessions_create))
                    }
                }
                item {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase() },
                        label = { Text(stringResource(R.string.sessions_code)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = sonoraInputColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    OutlinedButton(
                        onClick = { onJoin(server, code, name) },
                        enabled = !state.connecting && code.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.sessions_join))
                    }
                }
            } else {
                item {
                    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.sessions_room_code, state.code.orEmpty()),
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.sessions_members_count,
                                    state.members.size,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            state.playback?.let { shared ->
                                val byMember = state.members.firstOrNull { it.id == shared.by }?.name
                                shared.track?.let { track ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (byMember != null) {
                                            stringResource(
                                                R.string.sessions_now_playing_by,
                                                track.name,
                                                byMember,
                                            )
                                        } else {
                                            track.name
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(onClick = onLeave) {
                                Text(stringResource(R.string.sessions_leave))
                            }
                        }
                    }
                }
                itemsIndexed(
                    state.members,
                    key = { index, member -> "${index}:${member.id}" },
                ) { _, member ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(imageVector = Icons.Rounded.Person, contentDescription = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = member.name, style = MaterialTheme.typography.bodyLarge)
                            val role = buildList {
                                if (member.host) add(stringResource(R.string.sessions_host))
                                member.provider?.takeIf { it.isNotBlank() }?.let(::add)
                            }.joinToString(" · ")
                            if (role.isNotEmpty()) {
                                Text(
                                    text = role,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (member.provider != null) {
                            AssistChip(onClick = {}, label = { Text(member.provider) })
                        }
                        if (state.isHost && member.id != state.selfId) {
                            IconButton(onClick = { onKick(member.id) }) {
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
            }
            state.lastError?.takeIf { it.isNotBlank() }?.let { error ->
                item {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
