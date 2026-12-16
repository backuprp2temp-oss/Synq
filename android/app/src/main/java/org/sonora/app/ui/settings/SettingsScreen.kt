package org.sonora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.util.Locale
import org.sonora.app.R
import org.sonora.app.core.CoreState
import org.sonora.app.core.CoreStatus
import org.sonora.app.core.model.CapabilityEncoding
import org.sonora.app.core.model.CapabilityValue
import org.sonora.app.core.model.QualityOffer
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.YouTubeAccount

/** Account, native status, notification permission, and the current Android boundaries. */
@Composable
fun SettingsScreen(
    nativeStatus: CoreStatus,
    session: SessionSnapshot?,
    accountState: AccountUiState,
    pendingCookie: String,
    notificationsRequired: Boolean,
    notificationsAllowed: Boolean,
    streamQuality: StreamQuality?,
    onRequestNotifications: () -> Unit,
    onSignInWithBrowser: () -> Unit,
    onPendingCookieChange: (String) -> Unit,
    onFindProfiles: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onDismissProfiles: () -> Unit,
    onLoadStoredAccounts: () -> Unit,
    onSignOut: () -> Unit,
    onStreamQualityChange: (StreamQuality) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showManualImport by remember { mutableStateOf(false) }
    val nativeState = nativeStatus.state

    LaunchedEffect(accountState.accounts) {
        if (accountState.accounts.isNotEmpty()) showManualImport = false
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        item {
            AccountCard(
                session = session,
                accountState = accountState,
                onSignInWithBrowser = onSignInWithBrowser,
                onShowManualImport = {
                    onPendingCookieChange("")
                    showManualImport = true
                },
                onSwitchAccount = onLoadStoredAccounts,
                onSignOut = onSignOut,
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingRow(
                        title = stringResource(R.string.settings_source),
                        value = stringResource(R.string.settings_source_value),
                    )
                    HorizontalDivider()
                    SettingRow(
                        title = stringResource(R.string.settings_native_status),
                        value = when (nativeState) {
                            CoreState.NotStarted,
                            CoreState.Initializing -> stringResource(R.string.settings_native_loading)
                            CoreState.Ready -> if (nativeStatus.failure != null) {
                                stringResource(
                                    R.string.settings_native_failed,
                                    nativeStatus.failure.message,
                                )
                            } else {
                                stringResource(R.string.settings_native_ready)
                            }
                            is CoreState.Failed -> stringResource(
                                R.string.settings_native_failed,
                                nativeState.message,
                            )
                        },
                    )
                }
            }
        }
        item {
            PlaybackCard(
                session = session,
                quality = streamQuality,
                onQualityChange = onStreamQualityChange,
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_notifications),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = when {
                            !notificationsRequired -> {
                                stringResource(R.string.settings_notifications_unavailable)
                            }
                            notificationsAllowed -> {
                                stringResource(R.string.settings_notifications_allowed)
                            }
                            else -> stringResource(R.string.settings_notifications_denied)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (notificationsRequired && !notificationsAllowed) {
                        Button(onClick = onRequestNotifications) {
                            Text(stringResource(R.string.settings_enable_notifications))
                        }
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_limitations),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.settings_limitations_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.settings_po_token_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showManualImport) {
        ManualCookieDialog(
            cookieHeader = pendingCookie,
            busy = accountState.busy,
            onCookieChange = onPendingCookieChange,
            onDismiss = {
                showManualImport = false
                onPendingCookieChange("")
                onDismissProfiles()
            },
            onDiscover = onFindProfiles,
        )
    }

    if (!showManualImport && accountState.accounts.isNotEmpty()) {
        AccountPickerDialog(
            accounts = accountState.accounts,
            busy = accountState.busy,
            onDismiss = onDismissProfiles,
            onSelect = { account -> onSelectProfile(account.id) },
        )
    }
}

@Composable
private fun AccountCard(
    session: SessionSnapshot?,
    accountState: AccountUiState,
    onSignInWithBrowser: () -> Unit,
    onShowManualImport: () -> Unit,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_account),
                style = MaterialTheme.typography.titleMedium,
            )
            SettingRow(
                title = stringResource(R.string.settings_account_status),
                value = if (session?.authenticated == true) {
                    session.profile.displayName
                } else {
                    stringResource(R.string.settings_account_guest)
                },
            )
            if (accountState.busy) {
                CircularProgressIndicator(modifier = Modifier.padding(vertical = 8.dp))
            }
            accountState.error?.let { error ->
                Text(
                    text = stringResource(
                        when (error) {
                            AccountError.NETWORK -> R.string.settings_account_error_network
                            AccountError.REJECTED -> R.string.settings_account_error_rejected
                            AccountError.STORAGE -> R.string.settings_account_error_storage
                            AccountError.UNKNOWN -> R.string.settings_account_error_unknown
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            accountState.notice?.let { notice ->
                Text(
                    text = stringResource(
                        when (notice) {
                            AccountNotice.OneProfileFound -> R.string.settings_account_one_found
                            AccountNotice.ProfilesFound -> R.string.settings_account_profiles_found
                            AccountNotice.SignedIn -> R.string.settings_account_signed_in
                            AccountNotice.Switched -> R.string.settings_account_switched
                            AccountNotice.SignedOut -> R.string.settings_account_signed_out
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (session?.authenticated == true) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = onSwitchAccount,
                        enabled = !accountState.busy,
                    ) {
                        Text(stringResource(R.string.settings_account_switch))
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        enabled = !accountState.busy,
                    ) {
                        Text(stringResource(R.string.settings_account_sign_out))
                    }
                }
            } else {
                Button(
                    onClick = onSignInWithBrowser,
                    enabled = !accountState.busy,
                ) {
                    Text(stringResource(R.string.settings_account_sign_in))
                }
                TextButton(
                    onClick = onShowManualImport,
                    enabled = !accountState.busy,
                ) {
                    Text(stringResource(R.string.settings_account_paste_cookie))
                }
            }
        }
    }
}

/**
 * The stream level the listener asks for.
 *
 * The levels come from the provider's own capability, so a provider that streams every song at
 * one level shows that one level rather than a picker with nothing to choose between.
 */
@Composable
private fun PlaybackCard(
    session: SessionSnapshot?,
    quality: StreamQuality?,
    onQualityChange: (StreamQuality) -> Unit,
) {
    val offers = sessionQualities(session)
    if (offers.isEmpty()) return

    val levels = offers.mapNotNull { offer -> StreamQuality.fromId(offer.quality) }
    if (levels.isEmpty()) return
    val current = StreamQuality.within(quality ?: StreamQuality.HI_RES, levels)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_playback),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.settings_stream_quality),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            offers.forEach { offer ->
                val level = StreamQuality.fromId(offer.quality) ?: return@forEach
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = level == current,
                            onClick = { onQualityChange(level) },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = level == current,
                        onClick = null,
                    )
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text(
                            text = qualityLabel(level),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = encodingLabel(offer),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** The stream levels the active provider serves, best first. */
private fun sessionQualities(session: SessionSnapshot?): List<QualityOffer> {
    val capability = session?.providerCapabilities?.firstOrNull { it.key == "qualities" }
        ?: return emptyList()
    val value = capability.typedValue as? CapabilityValue.Qualities ?: return emptyList()
    return value.offers
}

/** The name of a stream level. */
@Composable
private fun qualityLabel(quality: StreamQuality): String = when (quality) {
    StreamQuality.HI_RES -> stringResource(R.string.settings_stream_quality_hi_res)
    StreamQuality.LOSSLESS -> stringResource(R.string.settings_stream_quality_lossless)
    StreamQuality.HIGH -> stringResource(R.string.settings_stream_quality_high)
    StreamQuality.NORMAL -> stringResource(R.string.settings_stream_quality_normal)
    StreamQuality.LOW -> stringResource(R.string.settings_stream_quality_low)
}

/** What a level streams as, such as "AAC, up to 256 kbps". */
@Composable
private fun encodingLabel(offer: QualityOffer): String = when (val encoding = offer.encoding) {
    is CapabilityEncoding.Flac -> {
        val rate = if (encoding.rate % 1000 == 0) {
            (encoding.rate / 1000).toString()
        } else {
            String.format(Locale.US, "%.1f", encoding.rate / 1000.0)
        }
        if (offer.upTo) {
            stringResource(R.string.settings_stream_quality_flac_up_to, encoding.depth, rate)
        } else {
            stringResource(R.string.settings_stream_quality_flac, encoding.depth, rate)
        }
    }
    is CapabilityEncoding.Aac -> lossyLabel("AAC", encoding.kbps, offer.upTo)
    is CapabilityEncoding.Vorbis -> lossyLabel("Ogg Vorbis", encoding.kbps, offer.upTo)
    is CapabilityEncoding.Mp3 -> lossyLabel("MP3", encoding.kbps, offer.upTo)
    is CapabilityEncoding.Opus -> lossyLabel("Opus", encoding.kbps, offer.upTo)
    is CapabilityEncoding.Alac -> stringResource(R.string.settings_stream_quality_alac)
    is CapabilityEncoding.Pcm -> stringResource(R.string.settings_stream_quality_pcm)
    CapabilityEncoding.Other -> stringResource(R.string.settings_stream_quality_other)
}

/** What a lossy level streams as, said with or without the ceiling it may reach. */
@Composable
private fun lossyLabel(codec: String, kbps: Int, upTo: Boolean): String = if (upTo) {
    stringResource(R.string.settings_stream_quality_lossy_up_to, codec, kbps)
} else {
    stringResource(R.string.settings_stream_quality_lossy, codec, kbps)
}

@Composable
private fun ManualCookieDialog(
    cookieHeader: String,
    busy: Boolean,
    onCookieChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onDiscover: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_account_paste_cookie)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_account_paste_cookie_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = cookieHeader,
                    onValueChange = onCookieChange,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.settings_account_cookie_label)) },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDiscover,
                enabled = cookieHeader.isNotBlank() && !busy,
            ) {
                Text(stringResource(R.string.settings_account_find_profiles))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
private fun AccountPickerDialog(
    accounts: List<YouTubeAccount>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSelect: (YouTubeAccount) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_account_choose_profile)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                accounts.forEach { account ->
                    TextButton(
                        onClick = { onSelect(account) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(account.name)
                            account.detail?.let { Text(it) }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
private fun SettingRow(
    title: String,
    value: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
