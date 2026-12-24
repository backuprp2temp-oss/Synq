package org.sonora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.model.ScrobbleLinkKind
import org.sonora.app.core.model.ScrobbleService
import org.sonora.app.ui.components.ResonanceEyebrow
import org.sonora.app.ui.components.ResonanceGroup
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.sonoraInputColors
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.TabularNumberStyle

private const val MIN_SCROBBLE_PERCENT = 50f
private const val MAX_SCROBBLE_PERCENT = 100f
private const val SCROBBLE_PERCENT_STEPS = 9

/** Grouped scrobbling sub-page: connected services and listen rules. */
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
    val colors = Resonance.colors
    var prompt by remember { mutableStateOf<ScrobbleService?>(null) }
    var openedUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    LaunchedEffect(state.waitingUrl) {
        val url = state.waitingUrl
        if (!url.isNullOrEmpty() && url != openedUrl) {
            openedUrl = url
            openLink(context, url)
        } else if (url.isNullOrEmpty()) {
            openedUrl = null
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg),
    ) {
        state.error?.let { error ->
            ResonanceGroup {
                Column(
                    modifier = Modifier.padding(ResonanceSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
                ) {
                    Text(
                        text = stringResource(R.string.settings_scrobbling_failed),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.error,
                    )
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                    )
                }
            }
        }

        if (state.services.isNotEmpty()) {
            ResonanceGroup {
                state.services.forEachIndexed { index, service ->
                    ScrobbleServiceRow(
                        service = service,
                        waiting = state.waiting == service.id,
                        onConnect = {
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
                    if (index < state.services.lastIndex) {
                        SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
            ResonanceEyebrow(
                text = stringResource(R.string.settings_scrobbling_threshold),
                modifier = Modifier.padding(horizontal = ResonanceSpacing.xs),
            )
            ResonanceGroup {
                Column(
                    modifier = Modifier.padding(
                        horizontal = ResonanceSpacing.lg,
                        vertical = ResonanceSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_scrobbling_threshold_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkMuted,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.settings_scrobbling_percent, percent.toString()),
                            style = TabularNumberStyle,
                            color = colors.accent,
                            modifier = Modifier.padding(start = ResonanceSpacing.sm),
                        )
                    }
                    Slider(
                        value = percent.toFloat(),
                        onValueChange = { chosen -> onPercentChange(chosen.toInt()) },
                        valueRange = MIN_SCROBBLE_PERCENT..MAX_SCROBBLE_PERCENT,
                        steps = SCROBBLE_PERCENT_STEPS,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                ScrobbleToggleRow(
                    title = stringResource(R.string.settings_scrobbling_full_play),
                    detail = stringResource(R.string.settings_scrobbling_full_play_body),
                    checked = fullPlay,
                    onCheckedChange = onFullPlayChange,
                )
                if (providerName != null) {
                    SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                    ScrobbleToggleRow(
                        title = stringResource(R.string.settings_scrobbling_provider, providerName),
                        detail = stringResource(R.string.settings_scrobbling_provider_body, providerName),
                        checked = providerScrobbles,
                        onCheckedChange = onProviderChange,
                    )
                }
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

@Composable
private fun ScrobbleServiceRow(
    service: ScrobbleService,
    waiting: Boolean,
    onConnect: () -> Unit,
    onCancel: () -> Unit,
    onDisconnect: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    val colors = Resonance.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(scrobbleServiceName(service.id)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.ink,
                )
                Text(
                    text = scrobbleServiceStatus(service, waiting),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (service.refused) colors.error else colors.inkMuted,
                )
            }
            if (service.linked) {
                Switch(checked = service.enabled, onCheckedChange = onEnabledChange)
                IconButton(
                    onClick = onDisconnect,
                    modifier = Modifier.size(ResonanceSizes.touchTarget),
                ) {
                    Icon(
                        painter = ResonanceIcons.logOut,
                        contentDescription = stringResource(R.string.settings_scrobbling_disconnect),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(ResonanceSizes.iconMd),
                    )
                }
            } else if (waiting) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.common_cancel), color = colors.inkMuted)
                }
            } else {
                TextButton(onClick = onConnect) {
                    Text(stringResource(R.string.settings_scrobbling_connect))
                }
            }
        }
        Text(
            text = stringResource(scrobbleServiceDetail(service.id)),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSubtle,
        )
    }
}

@Composable
private fun scrobbleServiceStatus(service: ScrobbleService, waiting: Boolean): String = when {
    waiting -> stringResource(R.string.settings_scrobbling_waiting)
    service.refused -> stringResource(R.string.settings_scrobbling_key_refused)
    !service.linked -> stringResource(R.string.settings_scrobbling_not_connected)
    service.account.isNullOrEmpty() -> stringResource(R.string.settings_scrobbling_on)
    else -> stringResource(R.string.settings_scrobbling_as, service.account)
}

private fun scrobbleServiceName(id: String): Int = when (id) {
    "lastfm" -> R.string.settings_scrobbling_lastfm
    "librefm" -> R.string.settings_scrobbling_librefm
    "listenbrainz" -> R.string.settings_scrobbling_listenbrainz
    "maloja" -> R.string.settings_scrobbling_maloja
    "tealfm" -> R.string.settings_scrobbling_tealfm
    else -> R.string.settings_scrobbling_lastfm
}

private fun scrobbleServiceDetail(id: String): Int = when (id) {
    "lastfm" -> R.string.settings_scrobbling_lastfm_body
    "librefm" -> R.string.settings_scrobbling_librefm_body
    "listenbrainz" -> R.string.settings_scrobbling_listenbrainz_body
    "maloja" -> R.string.settings_scrobbling_maloja_body
    "tealfm" -> R.string.settings_scrobbling_tealfm_body
    else -> R.string.settings_scrobbling_librefm_body
}

@Composable
private fun ScrobbleToggleRow(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.ink,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ScrobbleLinkDialog(
    service: ScrobbleService,
    onDismiss: () -> Unit,
    onConnect: (String, String) -> Unit,
) {
    val colors = Resonance.colors
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val context = LocalContext.current
    val title = stringResource(scrobbleServiceName(service.id))
    val firstLabel = scrobbleFirstField(service.link)
    val secondLabel = scrobbleSecondField(service.link)
    val firstMasked = service.link == ScrobbleLinkKind.TOKEN
    val secondMasked = service.link != ScrobbleLinkKind.TOKEN
    val secondNeeded = service.link != ScrobbleLinkKind.TOKEN

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.ink,
        textContentColor = colors.inkMuted,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(ResonanceRadii.group),
        title = {
            Text(
                text = stringResource(R.string.settings_scrobbling_title, title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                Text(
                    text = stringResource(scrobbleServiceDetail(service.id)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(ResonanceRadii.sm),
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
                    shape = RoundedCornerShape(ResonanceRadii.sm),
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
                shape = RoundedCornerShape(ResonanceRadii.sm),
            ) {
                Text(stringResource(R.string.settings_scrobbling_connect))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(ResonanceRadii.sm),
            ) {
                Text(stringResource(R.string.common_cancel), color = colors.inkMuted)
            }
        },
    )
}

private fun scrobbleFirstField(link: ScrobbleLinkKind): Int = when (link) {
    ScrobbleLinkKind.KEYS -> R.string.settings_scrobbling_api_key
    ScrobbleLinkKind.TOKEN -> R.string.settings_scrobbling_token
    ScrobbleLinkKind.SERVER -> R.string.settings_scrobbling_server_address
    ScrobbleLinkKind.PASSWORD -> R.string.settings_scrobbling_handle
    ScrobbleLinkKind.BROWSER -> R.string.settings_scrobbling_api_key
}

private fun scrobbleSecondField(link: ScrobbleLinkKind): Int = when (link) {
    ScrobbleLinkKind.KEYS -> R.string.settings_scrobbling_secret
    ScrobbleLinkKind.TOKEN -> R.string.settings_scrobbling_server_optional
    ScrobbleLinkKind.SERVER -> R.string.settings_scrobbling_api_key
    ScrobbleLinkKind.PASSWORD -> R.string.settings_scrobbling_app_password
    ScrobbleLinkKind.BROWSER -> R.string.settings_scrobbling_api_key
}

private fun scrobbleRequestLabel(link: ScrobbleLinkKind): Int = when (link) {
    ScrobbleLinkKind.TOKEN -> R.string.settings_scrobbling_token_request
    ScrobbleLinkKind.PASSWORD -> R.string.settings_scrobbling_password_request
    else -> R.string.settings_scrobbling_request
}
