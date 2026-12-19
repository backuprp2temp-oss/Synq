package org.sonora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.ScrobbleLinkKind
import org.sonora.app.core.model.ScrobbleService
import org.sonora.app.ui.components.ObsidianCard
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors

/** The share of a song that has to play before it counts as a listen, at its smallest. */
private const val MIN_SCROBBLE_PERCENT = 50f

/** The share of a song that has to play before it counts as a listen, at its largest. */
private const val MAX_SCROBBLE_PERCENT = 100f

/** How many steps the rule of a listen moves in, so every step is five percent. */
private const val SCROBBLE_PERCENT_STEPS = 9

/**
 * The scrobbling settings: one row per service, the rule of a listen, and the provider's plays.
 *
 * The accounts live in the app's own encrypted store, and the native core holds the rules of a
 * listen, so this card only says which services are linked and where a link stands.
 */
@Composable
fun ScrobbleCard(
    state: ScrobbleUiState,
    percent: Int,
    fullPlay: Boolean,
    providerName: String?,
    providerScrobbles: Boolean,
    onConnect: (ScrobbleService, String, String) -> Unit,
    onDisconnect: (String) -> Unit,
    onCancel: () -> Unit,
    onEnabledChange: (String, Boolean) -> Unit,
    onPercentChange: (Int) -> Unit,
    onFullPlayChange: (Boolean) -> Unit,
    onProviderChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var prompt by remember { mutableStateOf<ScrobbleService?>(null) }
    var openedUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    // The approval page is opened once per link, even if the screen rotates while waiting.
    LaunchedEffect(state.waitingUrl) {
        val url = state.waitingUrl
        if (!url.isNullOrEmpty() && url != openedUrl) {
            openedUrl = url
            openLink(context, url)
        } else if (url.isNullOrEmpty()) {
            openedUrl = null
        }
    }

    ObsidianCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_scrobbling),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            state.error?.let { error ->
                Text(
                    text = stringResource(R.string.settings_scrobbling_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.services.forEach { service ->
                ScrobbleServiceRow(
                    service = service,
                    waiting = state.waiting == service.id,
                    onConnect = {
                        // A service with nothing to type goes straight to the browser, while
                        // the rest ask for what they need first.
                        if (service.link == ScrobbleLinkKind.BROWSER) {
                            onConnect(service, "", "")
                        } else {
                            prompt = service
                        }
                    },
                    onCancel = onCancel,
                    onDisconnect = { onDisconnect(service.id) },
                    onEnabledChange = { enabled -> onEnabledChange(service.id, enabled) },
                )
            }
            SonoraDivider()
            Text(
                text = stringResource(R.string.settings_scrobbling_threshold),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_scrobbling_threshold_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Slider(
                    value = percent.toFloat(),
                    onValueChange = { chosen -> onPercentChange(chosen.toInt()) },
                    valueRange = MIN_SCROBBLE_PERCENT..MAX_SCROBBLE_PERCENT,
                    steps = SCROBBLE_PERCENT_STEPS,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.settings_scrobbling_percent, percent.toString()),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            ScrobbleToggleRow(
                title = stringResource(R.string.settings_scrobbling_full_play),
                detail = stringResource(R.string.settings_scrobbling_full_play_body),
                checked = fullPlay,
                onCheckedChange = onFullPlayChange,
            )
            if (providerName != null) {
                ScrobbleToggleRow(
                    title = stringResource(R.string.settings_scrobbling_provider, providerName),
                    detail = stringResource(
                        R.string.settings_scrobbling_provider_body,
                        providerName
                    ),
                    checked = providerScrobbles,
                    onCheckedChange = onProviderChange,
                )
            }
        }
    }

    prompt?.let { service ->
        ScrobbleLinkDialog(
            service = service,
            onDismiss = { prompt = null },
            onConnect = { first, second ->
                prompt = null
                onConnect(service, first, second)
            },
        )
    }
}

/**
 * One scrobbling service, with the button that links it and the switch that turns it on.
 *
 * A linked service keeps its link when it is switched off, so the listens can be turned back
 * on without linking the account again.
 */
@Composable
private fun ScrobbleServiceRow(
    service: ScrobbleService,
    waiting: Boolean,
    onConnect: () -> Unit,
    onCancel: () -> Unit,
    onDisconnect: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(scrobbleServiceName(service.id)),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = scrobbleServiceStatus(service, waiting),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (service.refused) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (service.linked) {
                Switch(checked = service.enabled, onCheckedChange = onEnabledChange)
                IconButton(onClick = onDisconnect) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = stringResource(
                            R.string.settings_scrobbling_disconnect,
                        ),
                    )
                }
            } else if (waiting) {
                // The link waits for the listener, so it can be given up on.
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.common_cancel))
                }
            } else {
                TextButton(onClick = onConnect) {
                    Text(stringResource(R.string.settings_scrobbling_connect))
                }
            }
        }
        Text(
            text = stringResource(scrobbleServiceDetail(service.id)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Where one scrobbling service stands, as the row says it. */
@Composable
private fun scrobbleServiceStatus(service: ScrobbleService, waiting: Boolean): String = when {
    waiting -> stringResource(R.string.settings_scrobbling_waiting)
    service.refused -> stringResource(R.string.settings_scrobbling_key_refused)
    !service.linked -> stringResource(R.string.settings_scrobbling_not_connected)
    service.account.isNullOrEmpty() -> stringResource(R.string.settings_scrobbling_on)
    else -> stringResource(R.string.settings_scrobbling_as, service.account)
}

/** The name of one scrobbling service. */
private fun scrobbleServiceName(id: String): Int = when (id) {
    "lastfm" -> R.string.settings_scrobbling_lastfm
    "librefm" -> R.string.settings_scrobbling_librefm
    "listenbrainz" -> R.string.settings_scrobbling_listenbrainz
    "maloja" -> R.string.settings_scrobbling_maloja
    "tealfm" -> R.string.settings_scrobbling_tealfm
    else -> R.string.settings_scrobbling_lastfm
}

/** The line under the name of one scrobbling service. */
private fun scrobbleServiceDetail(id: String): Int = when (id) {
    "lastfm" -> R.string.settings_scrobbling_lastfm_body
    "librefm" -> R.string.settings_scrobbling_librefm_body
    "listenbrainz" -> R.string.settings_scrobbling_listenbrainz_body
    "maloja" -> R.string.settings_scrobbling_maloja_body
    "tealfm" -> R.string.settings_scrobbling_tealfm_body
    else -> R.string.settings_scrobbling_librefm_body
}

/** A setting with a switch, a name, and the line under it. */
@Composable
private fun ScrobbleToggleRow(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

/**
 * The dialog that asks for what a scrobbling service needs before it can be linked.
 *
 * A service that is approved in a browser needs nothing typed out, so it has no dialog at all.
 */
@Composable
private fun ScrobbleLinkDialog(
    service: ScrobbleService,
    onDismiss: () -> Unit,
    onConnect: (String, String) -> Unit,
) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val context = LocalContext.current
    val title = stringResource(scrobbleServiceName(service.id))
    val firstLabel = scrobbleFirstField(service.link)
    val secondLabel = scrobbleSecondField(service.link)
    val firstMasked = service.link == ScrobbleLinkKind.TOKEN
    val secondMasked = service.link != ScrobbleLinkKind.TOKEN
    // The server of a ListenBrainz token is its own, and the listener may leave it out.
    val secondNeeded = service.link != ScrobbleLinkKind.TOKEN

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.settings_scrobbling_title, title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(scrobbleServiceDetail(service.id)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = sonoraInputColors(),
                    label = { Text(stringResource(firstLabel)) },
                    visualTransformation = if (firstMasked) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                )
                OutlinedTextField(
                    value = second,
                    onValueChange = { second = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = sonoraInputColors(),
                    label = { Text(stringResource(secondLabel)) },
                    visualTransformation = if (secondMasked) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                )
                service.signup?.let { signup ->
                    TextButton(onClick = { openLink(context, signup) }) {
                        Text(stringResource(scrobbleRequestLabel(service.link)))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConnect(first, second) },
                enabled = first.isNotBlank() && (!secondNeeded || second.isNotBlank()),
            ) {
                Text(stringResource(R.string.settings_scrobbling_connect))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

/** The name of the first field a scrobbling service asks for. */
private fun scrobbleFirstField(link: ScrobbleLinkKind): Int = when (link) {
    ScrobbleLinkKind.KEYS -> R.string.settings_scrobbling_api_key
    ScrobbleLinkKind.TOKEN -> R.string.settings_scrobbling_token
    ScrobbleLinkKind.SERVER -> R.string.settings_scrobbling_server_address
    ScrobbleLinkKind.PASSWORD -> R.string.settings_scrobbling_handle
    ScrobbleLinkKind.BROWSER -> R.string.settings_scrobbling_api_key
}

/** The name of the second field a scrobbling service asks for. */
private fun scrobbleSecondField(link: ScrobbleLinkKind): Int = when (link) {
    ScrobbleLinkKind.KEYS -> R.string.settings_scrobbling_secret
    ScrobbleLinkKind.TOKEN -> R.string.settings_scrobbling_server_optional
    ScrobbleLinkKind.SERVER -> R.string.settings_scrobbling_api_key
    ScrobbleLinkKind.PASSWORD -> R.string.settings_scrobbling_app_password
    ScrobbleLinkKind.BROWSER -> R.string.settings_scrobbling_api_key
}

/** The name of the page a scrobbling service's credentials are made at. */
private fun scrobbleRequestLabel(link: ScrobbleLinkKind): Int = when (link) {
    ScrobbleLinkKind.TOKEN -> R.string.settings_scrobbling_token_request
    ScrobbleLinkKind.PASSWORD -> R.string.settings_scrobbling_password_request
    else -> R.string.settings_scrobbling_request
}
