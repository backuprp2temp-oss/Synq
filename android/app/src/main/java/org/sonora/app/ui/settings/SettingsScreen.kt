package org.sonora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import org.sonora.app.R
import org.sonora.app.core.CoreState
import org.sonora.app.core.CoreStatus
import org.sonora.app.core.model.SessionSnapshot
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
    onRequestNotifications: () -> Unit,
    onSignInWithBrowser: () -> Unit,
    onPendingCookieChange: (String) -> Unit,
    onFindProfiles: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onDismissProfiles: () -> Unit,
    onLoadStoredAccounts: () -> Unit,
    onSignOut: () -> Unit,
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
