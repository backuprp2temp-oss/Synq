package org.sonora.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.CoreState

/** Source, native status, notification permission, and the current MVP boundaries. */
@Composable
fun SettingsScreen(
    nativeState: CoreState,
    notificationsRequired: Boolean,
    notificationsAllowed: Boolean,
    onRequestNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                            CoreState.Ready -> stringResource(R.string.settings_native_ready)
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
