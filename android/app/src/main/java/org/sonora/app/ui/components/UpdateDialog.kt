package org.sonora.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.core.AppUpdateState
import org.sonora.app.core.AppUpdater
import org.sonora.app.core.InstallLaunchResult
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSpacing

/** Extracts concise human-readable changelog bullets from a GitHub release Markdown body. */
internal fun summarizeReleaseNotes(body: String, maxLines: Int = 5): List<String> {
    if (body.isBlank()) return emptyList()
    return body.lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("- ") }
        .map { line ->
            line.removePrefix("- ")
                .replace(Regex("""\s*\(\[`[0-9a-f]+`]\([^)]+\)\)"""), "")
                .replace(Regex("""\*\*([^*]+)\*\*"""), "$1")
                .trim()
        }
        .filter { it.isNotBlank() && !it.startsWith("Android 8.0") && !it.startsWith("Sources:") && !it.startsWith("Signing:") }
        .take(maxLines)
        .toList()
}

/**
 * Startup prompt shown when a newer Android release is available on GitHub.
 *
 * Lets the listener download, verify, and install the update straight from launch with live
 * progress — without having to dig into Settings.
 */
@Composable
fun UpdateAvailableDialog(
    state: AppUpdateState,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
    onInstallPermissionNeeded: (Boolean) -> Unit,
    onOpenRelease: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = Resonance.colors
    val release = when (state) {
        is AppUpdateState.Available -> state.release
        is AppUpdateState.Downloading -> state.release
        is AppUpdateState.ReadyToInstall -> state.release
        is AppUpdateState.Error -> null
        else -> return
    }
    val highlights = remember(release?.body) {
        summarizeReleaseNotes(release?.body.orEmpty())
    }

    AlertDialog(
        onDismissRequest = {
            if (state !is AppUpdateState.Downloading) onDismiss()
        },
        containerColor = colors.surface,
        titleContentColor = colors.ink,
        textContentColor = colors.inkMuted,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(ResonanceRadii.group),
        title = {
            Text(
                text = if (release != null) {
                    stringResource(R.string.update_dialog_title, release.version)
                } else {
                    stringResource(R.string.settings_check_updates)
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                when (state) {
                    is AppUpdateState.Available -> {
                        if (highlights.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.update_dialog_whats_new),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                            )
                            highlights.forEach { bullet ->
                                Text(
                                    text = "• $bullet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkMuted,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.settings_update_available, state.release.version),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkMuted,
                            )
                        }
                    }
                    is AppUpdateState.Downloading -> {
                        val percent = (state.progress * 100f).toInt().coerceIn(0, 100)
                        Text(
                            text = stringResource(R.string.settings_update_downloading, percent),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkMuted,
                        )
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is AppUpdateState.ReadyToInstall -> {
                        Text(
                            text = stringResource(
                                if (state.permissionNeeded) {
                                    R.string.settings_update_permission_needed
                                } else {
                                    R.string.settings_update_ready
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkMuted,
                        )
                    }
                    is AppUpdateState.Error -> {
                        Text(
                            text = stringResource(R.string.settings_update_failed, state.message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is AppUpdateState.Available -> {
                    Button(
                        onClick = onDownload,
                        shape = RoundedCornerShape(ResonanceRadii.sm),
                    ) {
                        Text(stringResource(R.string.update_dialog_now))
                    }
                }
                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        onClick = {
                            when (val result = AppUpdater.launchInstaller(context, state.file)) {
                                is InstallLaunchResult.Started -> onInstallPermissionNeeded(false)
                                is InstallLaunchResult.NeedsPermission -> {
                                    onInstallPermissionNeeded(true)
                                    runCatching { context.startActivity(result.settingsIntent) }
                                }
                                is InstallLaunchResult.Failed -> Unit
                            }
                        },
                        shape = RoundedCornerShape(ResonanceRadii.sm),
                    ) {
                        Text(stringResource(R.string.settings_update_install))
                    }
                }
                is AppUpdateState.Error -> {
                    if (!state.releaseUrl.isNullOrBlank()) {
                        TextButton(onClick = { onOpenRelease(state.releaseUrl) }) {
                            Text(stringResource(R.string.settings_update_open_release))
                        }
                    }
                }
                else -> Unit
            }
        },
        dismissButton = {
            if (state !is AppUpdateState.Downloading) {
                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                ) {
                    Text(
                        stringResource(R.string.update_dialog_later),
                        color = colors.inkMuted,
                    )
                }
            }
        },
    )
}
