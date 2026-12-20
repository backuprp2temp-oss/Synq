package org.sonora.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.util.Locale
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import org.sonora.app.BuildConfig
import org.sonora.app.R
import org.sonora.app.core.AppLocale
import org.sonora.app.core.AppSettings
import org.sonora.app.core.AppSettingsState
import org.sonora.app.core.AppTheme
import org.sonora.app.core.AndroidOperation
import org.sonora.app.core.AndroidOperations
import org.sonora.app.core.CoreState
import org.sonora.app.core.CoreStatus
import org.sonora.app.core.StoredAccount
import org.sonora.app.core.model.CapabilityEncoding
import org.sonora.app.core.model.CapabilityValue
import org.sonora.app.core.model.LyricsPreferences
import org.sonora.app.core.model.LyricsSource
import org.sonora.app.core.model.ProviderDescriptor
import org.sonora.app.core.model.Providers
import org.sonora.app.core.model.QualityOffer
import org.sonora.app.core.model.ScrobbleService
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.YouTubeAccount
import org.sonora.app.core.model.WritingSystem
import org.sonora.app.ui.components.ObsidianCard
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.downloads.downloadSizeLabel

/** Account, native status, notification permission, and the current Android boundaries. */
@Composable
fun SettingsScreen(
    nativeStatus: CoreStatus,
    session: SessionSnapshot?,
    accountState: AccountUiState,
    pendingCookie: String,
    notificationsRequired: Boolean,
    notificationsAllowed: Boolean,
    settings: AppSettingsState,
    onRequestNotifications: () -> Unit,
    onSignInWithBrowser: () -> Unit,
    onPendingCookieChange: (String) -> Unit,
    onFindProfiles: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onDismissProfiles: () -> Unit,
    onLoadStoredAccounts: () -> Unit,
    onSignOut: () -> Unit,
    onSignInPasswordAccount: (String, String, String, String) -> Unit,
    onSignInCookieAccount: (String, String) -> Unit,
    onSignOutAccount: (String) -> Unit,
    onUseStoredAccount: (String) -> Unit,
    plexState: PlexSignInState = PlexSignInState.Idle,
    tidalState: TidalSignInState = TidalSignInState.Idle,
    onSignInBrowser: (String) -> Unit = {},
    onChoosePlexServer: (String) -> Unit = {},
    onChoosePlexSection: (String) -> Unit = {},
    onCancelPlexSignIn: () -> Unit = {},
    onCancelTidalSignIn: () -> Unit = {},
    localState: LocalUiState = LocalUiState(),
    localPermissionRequired: Boolean = false,
    localPermissionAllowed: Boolean = false,
    onScanLocalLibrary: () -> Unit = {},
    onRequestLocalPermission: () -> Unit = {},
    onStreamQualityChange: (StreamQuality) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
    onSkipAiMusicChange: (Boolean) -> Unit,
    onAutoplayChange: (Boolean) -> Unit = {},
    onStayAwakeChange: (Boolean) -> Unit,
    onNormaliseChange: (Boolean) -> Unit,
    onKeepTracksChange: (Boolean) -> Unit,
    onCacheSizeChange: (Int) -> Unit,
    downloadsUsedBytes: Long = 0L,
    onOpenDownloads: () -> Unit = {},
    onRemoveDownloads: () -> Unit = {},
    onOpenSessions: () -> Unit = {},
    onOpenRemoteDevices: () -> Unit = {},
    onLyricsChange: (LyricsPreferences) -> Unit,
    scrobbleState: ScrobbleUiState = ScrobbleUiState(),
    onScrobbleConnect: (ScrobbleService, String, String) -> Unit = { _, _, _ -> },
    onScrobbleDisconnect: (String) -> Unit = {},
    onScrobbleCancel: () -> Unit = {},
    onScrobbleEnabledChange: (String, Boolean) -> Unit = { _, _ -> },
    onScrobblePercentChange: (Int) -> Unit = {},
    onScrobbleFullPlayChange: (Boolean) -> Unit = {},
    onScrobbleProviderChange: (String, Boolean) -> Unit = { _, _ -> },
    onThemeChange: (AppTheme) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onLanguageChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showManualImport by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var opened by remember { mutableStateOf<SettingsCard?>(null) }
    val nativeState = nativeStatus.state

    LaunchedEffect(accountState.accounts) {
        if (accountState.accounts.isNotEmpty()) showManualImport = false
    }

    val named = SETTINGS.map { entry -> NamedSetting(entry, stringResource(entry.title)) }
    val filter = SettingsFilter(query, named)
    val openedCard = opened
    val cards: List<Pair<SettingsCard, @Composable () -> Unit>> = listOf(
        SettingsCard.ACCOUNT to {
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
        },
        SettingsCard.PROVIDERS to {
            ProvidersCard(
                providers = accountState.providers,
                session = session,
                storedAccounts = accountState.storedAccounts,
                busy = accountState.busy,
                error = accountState.providerError,
                notice = accountState.providerNotice,
                onSignInPasswordAccount = onSignInPasswordAccount,
                onSignInCookieAccount = onSignInCookieAccount,
                onSignOutAccount = onSignOutAccount,
                onUseStoredAccount = onUseStoredAccount,
                onSignInBrowser = onSignInBrowser,
            )
        },
        SettingsCard.STATUS to {
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingRow(
                        title = stringResource(R.string.settings_source),
                        value = stringResource(R.string.settings_source_value),
                    )
                    SonoraDivider()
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
        },
        SettingsCard.PLAYBACK to {
            PlaybackCard(
                session = session,
                quality = settings.streamQuality,
                sponsorBlock = settings.sponsorBlock,
                skipAiMusic = settings.skipAiMusic,
                autoplay = settings.autoplay,
                stayAwake = settings.stayAwake,
                normalise = settings.normalise,
                keepTracks = settings.keepTracks,
                cacheSizeGb = settings.cacheSizeGb,
                onQualityChange = onStreamQualityChange,
                onSponsorBlockChange = onSponsorBlockChange,
                onSkipAiMusicChange = onSkipAiMusicChange,
                onAutoplayChange = onAutoplayChange,
                onStayAwakeChange = onStayAwakeChange,
                onNormaliseChange = onNormaliseChange,
                onKeepTracksChange = onKeepTracksChange,
                onCacheSizeChange = onCacheSizeChange,
            )
        },
        SettingsCard.LOCAL_FILES to {
            LocalFilesCard(
                state = localState,
                permissionRequired = localPermissionRequired,
                permissionAllowed = localPermissionAllowed,
                onScan = onScanLocalLibrary,
                onRequestPermission = onRequestLocalPermission,
            )
        },
        SettingsCard.DOWNLOADS to {
            DownloadsCard(
                usedBytes = downloadsUsedBytes,
                onOpen = onOpenDownloads,
                onRemoveAll = onRemoveDownloads,
            )
        },
        SettingsCard.LYRICS to {
            LyricsCard(
                lyrics = settings.lyrics,
                onLyricsChange = onLyricsChange,
            )
        },
        SettingsCard.SCROBBLING to {
            ScrobbleCard(
                state = scrobbleState,
                percent = settings.scrobblePercent,
                fullPlay = settings.scrobbleFullPlay,
                providerName = session?.scope?.provider?.let { provider ->
                    accountState.providers.providers
                        .firstOrNull { descriptor -> descriptor.id == provider }
                        ?.name
                },
                providerScrobbles = session?.scope?.provider?.let { provider ->
                    provider !in settings.scrobbleSkipProviders
                } ?: true,
                onConnect = onScrobbleConnect,
                onDisconnect = onScrobbleDisconnect,
                onCancel = onScrobbleCancel,
                onEnabledChange = onScrobbleEnabledChange,
                onPercentChange = onScrobblePercentChange,
                onFullPlayChange = onScrobbleFullPlayChange,
                onProviderChange = { enabled ->
                    session?.scope?.provider?.let { provider ->
                        onScrobbleProviderChange(provider, enabled)
                    }
                },
            )
        },
        SettingsCard.APPEARANCE to {
            AppearanceCard(
                theme = settings.theme,
                dynamicColor = settings.dynamicColor,
                onThemeChange = onThemeChange,
                onDynamicColorChange = onDynamicColorChange,
            )
        },
        SettingsCard.LANGUAGE to {
            LanguageCard(
                language = settings.language,
                onLanguageChange = onLanguageChange,
            )
        },
        SettingsCard.ABOUT to {
            AboutCard()
        },
        SettingsCard.NOTIFICATIONS to {
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_notifications),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.sonoraHeading(),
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
        },
        SettingsCard.LIMITATIONS to {
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_limitations),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.sonoraHeading(),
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
        },
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 20.dp,
            vertical = 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.sonoraHeading(),
            )
        }
        item {
            SettingsSearchField(
                query = query,
                onQueryChange = {
                    query = it
                    opened = null
                },
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                org.sonora.app.ui.components.ResonanceGroup(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenSessions),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = org.sonora.app.ui.components.ResonanceIcons.headphones,
                            contentDescription = null,
                            tint = org.sonora.app.ui.theme.Resonance.colors.accent,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = stringResource(R.string.sessions_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = org.sonora.app.ui.theme.Resonance.colors.ink,
                            maxLines = 1,
                        )
                    }
                }
                org.sonora.app.ui.components.ResonanceGroup(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenRemoteDevices),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = org.sonora.app.ui.components.ResonanceIcons.speaker,
                            contentDescription = null,
                            tint = org.sonora.app.ui.theme.Resonance.colors.accent,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = stringResource(R.string.remote_devices_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = org.sonora.app.ui.theme.Resonance.colors.ink,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        when {
            !filter.searching -> cards.forEach { (_, content) -> item { content() } }
            openedCard == null -> item {
                SettingsResults(
                    matches = filter.matches,
                    onOpen = { card -> opened = card },
                )
            }
            else -> {
                item {
                    SettingsCardHeader(
                        card = openedCard,
                        onBack = { opened = null },
                    )
                }
                cards
                    .filter { (card, _) -> card == openedCard }
                    .forEach { (_, content) -> item { content() } }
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

    PlexSignInDialog(
        state = plexState,
        onChooseServer = onChoosePlexServer,
        onChooseSection = onChoosePlexSection,
        onDismiss = onCancelPlexSignIn,
    )

    TidalSignInDialog(
        state = tidalState,
        onDismiss = onCancelTidalSignIn,
    )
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
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_account),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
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
                            AccountNotice.ProviderSignedIn -> R.string.settings_provider_signed_in
                            AccountNotice.ProviderSignedOut -> R.string.settings_provider_signed_out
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
 * The provider families the app can sign in to, and the account it keeps for each.
 *
 * The native runtime owns the list of providers, while the app owns the encrypted credential
 * of each provider account, so the card shows what the runtime reports next to what the
 * device kept.
 */
@Composable
private fun ProvidersCard(
    providers: Providers,
    session: SessionSnapshot?,
    storedAccounts: Map<String, StoredAccount>,
    busy: Boolean,
    error: AccountError?,
    notice: AccountNotice?,
    onSignInPasswordAccount: (String, String, String, String) -> Unit,
    onSignInCookieAccount: (String, String) -> Unit,
    onSignOutAccount: (String) -> Unit,
    onUseStoredAccount: (String) -> Unit,
    onSignInBrowser: (String) -> Unit,
) {
    var signingIn by remember { mutableStateOf<String?>(null) }
    var importingCookies by remember { mutableStateOf<String?>(null) }

    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_providers),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            providers.providers.forEach { provider ->
                val stored = storedAccounts[provider.id]
                val actions = providerActions(provider, stored, session?.scope?.provider)
                ProviderRow(
                    provider = provider,
                    active = session?.scope?.provider == provider.id,
                    detail = providerDetailLine(provider, stored),
                )
                if (actions.useStored) {
                    Button(
                        onClick = { onUseStoredAccount(provider.id) },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.settings_provider_use_stored))
                    }
                }
                if (actions.signOut) {
                    OutlinedButton(
                        onClick = { onSignOutAccount(provider.id) },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.settings_account_sign_out))
                    }
                }
                if (actions.connect) {
                    Button(
                        onClick = { signingIn = provider.id },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.settings_server_sign_in))
                    }
                }
                if (actions.connectBrowser) {
                    Button(
                        onClick = { onSignInBrowser(provider.id) },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.settings_provider_sign_in_browser))
                    }
                }
                if (actions.importCookies) {
                    Button(
                        onClick = { importingCookies = provider.id },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.settings_provider_import_cookies))
                    }
                }
            }
            error?.let { failure ->
                Text(
                    text = stringResource(providerErrorLabel(failure)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            notice?.let { action ->
                Text(
                    text = stringResource(
                        when (action) {
                            AccountNotice.ProviderSignedIn -> R.string.settings_provider_signed_in
                            AccountNotice.ProviderSignedOut -> R.string.settings_provider_signed_out
                            else -> R.string.settings_provider_signed_in
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    signingIn?.let { provider ->
        ServerSignInDialog(
            busy = busy,
            onDismiss = { signingIn = null },
            onSignIn = { server, username, password ->
                signingIn = null
                onSignInPasswordAccount(provider, server, username, password)
            },
        )
    }

    importingCookies?.let { provider ->
        ProviderCookieDialog(
            busy = busy,
            onDismiss = { importingCookies = null },
            onSignIn = { cookieHeader ->
                importingCookies = null
                onSignInCookieAccount(provider, cookieHeader)
            },
        )
    }
}

/** One provider family, with the account the device keeps for it. */
@Composable
private fun ProviderRow(
    provider: ProviderDescriptor,
    active: Boolean,
    detail: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = provider.name,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (active) {
            Text(
                text = stringResource(R.string.settings_providers_active),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** The line under one provider's name: where its account lives, or that it has none. */
@Composable
private fun providerDetailLine(
    provider: ProviderDescriptor,
    stored: StoredAccount?,
): String = when (val detail = providerDetail(provider, stored)) {
    is ProviderDetail.Stored -> if (detail.server.isBlank()) {
        stringResource(R.string.settings_providers_stored_account_name, detail.username)
    } else {
        stringResource(
            R.string.settings_providers_stored_account,
            detail.username,
            detail.server,
        )
    }
    ProviderDetail.Guest -> stringResource(R.string.settings_providers_guest_account)
    ProviderDetail.NotSignedIn -> stringResource(R.string.settings_providers_not_signed_in)
}

/** The message one provider account failure is shown with. */
private fun providerErrorLabel(error: AccountError): Int = when (error) {
    AccountError.NETWORK -> R.string.settings_provider_error_network
    AccountError.REJECTED -> R.string.settings_provider_error_rejected
    AccountError.STORAGE -> R.string.settings_provider_error_storage
    AccountError.UNKNOWN -> R.string.settings_provider_error_unknown
}

/** The dialog that asks for the address, the name and the password of a server account. */
@Composable
private fun ServerSignInDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onSignIn: (String, String, String) -> Unit,
) {
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.settings_server_sign_in_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_server_sign_in_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = server,
                    onValueChange = { server = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text(stringResource(R.string.settings_server_address)) },
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text(stringResource(R.string.settings_server_username)) },
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.settings_server_password)) },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSignIn(server.trim(), username.trim(), password) },
                enabled = server.isNotBlank() && username.isNotBlank() &&
                    password.isNotBlank() && !busy,
            ) {
                Text(stringResource(R.string.settings_server_sign_in))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

/**
 * The dialog that asks for the cookies of a browser session.
 *
 * The listener signs in at the provider's own site and pastes the `Cookie` header of that
 * session, which the provider validates before the account is kept.
 */
@Composable
private fun ProviderCookieDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onSignIn: (String) -> Unit,
) {
    var cookieHeader by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.settings_provider_import_cookies)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_provider_import_cookies_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = cookieHeader,
                    onValueChange = { cookieHeader = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.settings_account_cookie_label)) },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSignIn(cookieHeader.trim()) },
                enabled = cookieHeader.isNotBlank() && !busy,
            ) {
                Text(stringResource(R.string.settings_provider_sign_in))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

/**
 * The dialog that walks the listener through a Plex sign-in.
 *
 * The listener approves the code in a browser, so the dialog opens the approval page and waits
 * until the account is claimed. An account with several servers or several music libraries asks
 * which one to use before the account is kept.
 */
@Composable
private fun PlexSignInDialog(
    state: PlexSignInState,
    onChooseServer: (String) -> Unit,
    onChooseSection: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    when (state) {
        PlexSignInState.Idle -> Unit
        is PlexSignInState.Waiting -> {
            LaunchedEffect(state.url) {
                if (state.url.isNotEmpty()) openLink(context, state.url)
            }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                shape = RoundedCornerShape(20.dp),
                title = { Text(stringResource(R.string.settings_plex_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.settings_plex_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.settings_plex_code, state.code),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { if (state.url.isNotEmpty()) openLink(context, state.url) },
                    ) {
                        Text(stringResource(R.string.settings_plex_open_again))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.common_cancel))
                    }
                },
            )
        }
        is PlexSignInState.ChooseServer -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                shape = RoundedCornerShape(20.dp),
                title = { Text(stringResource(R.string.settings_plex_choose_server)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.servers.forEach { server ->
                            Column {
                                TextButton(onClick = { onChooseServer(server.id) }) {
                                    Text(server.name)
                                }
                                server.detail?.let { detail ->
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 12.dp),
                                    )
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
        is PlexSignInState.ChooseSection -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                shape = RoundedCornerShape(20.dp),
                title = { Text(stringResource(R.string.settings_plex_choose_section)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.sections.forEach { section ->
                            TextButton(onClick = { onChooseSection(section.key) }) {
                                Text(section.title)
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
    }
}

/**
 * The dialog that walks the listener through a Tidal sign-in.
 *
 * The listener approves the code in a browser, so the dialog opens the approval page and waits
 * until the account is claimed.
 */
@Composable
private fun TidalSignInDialog(
    state: TidalSignInState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    when (state) {
        TidalSignInState.Idle -> Unit
        is TidalSignInState.Waiting -> {
            LaunchedEffect(state.url) {
                if (state.url.isNotEmpty() && !state.opened) openLink(context, state.url)
            }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                shape = RoundedCornerShape(20.dp),
                title = { Text(stringResource(R.string.settings_tidal_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.settings_tidal_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.settings_tidal_code, state.code),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { if (state.url.isNotEmpty()) openLink(context, state.url) },
                    ) {
                        Text(stringResource(R.string.settings_tidal_open_again))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.common_cancel))
                    }
                },
            )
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
    sponsorBlock: Boolean,
    skipAiMusic: Boolean,
    autoplay: Boolean,
    stayAwake: Boolean,
    normalise: Boolean,
    keepTracks: Boolean,
    cacheSizeGb: Int,
    onQualityChange: (StreamQuality) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
    onSkipAiMusicChange: (Boolean) -> Unit,
    onAutoplayChange: (Boolean) -> Unit = {},
    onStayAwakeChange: (Boolean) -> Unit,
    onNormaliseChange: (Boolean) -> Unit,
    onKeepTracksChange: (Boolean) -> Unit,
    onCacheSizeChange: (Int) -> Unit,
) {
    val offers = sessionQualities(session)
    val skipsSections = sessionSkipsSections(session)
    val marksAiMusic = sessionMarksAiMusic(session)
    val supportsRadio = sessionSupportsRadio(session)

    val levels = offers.mapNotNull { offer -> StreamQuality.fromId(offer.quality) }
    val current = levels.takeIf { levels.isNotEmpty() }
        ?.let { levels -> StreamQuality.within(quality ?: StreamQuality.HI_RES, levels) }

    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_playback),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            if (levels.isNotEmpty()) {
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
            if (skipsSections) {
                ToggleRow(
                    title = stringResource(R.string.settings_sponsor_block),
                    detail = stringResource(R.string.settings_sponsor_block_body),
                    checked = sponsorBlock,
                    onCheckedChange = onSponsorBlockChange,
                )
            }
            if (marksAiMusic) {
                ToggleRow(
                    title = stringResource(R.string.settings_skip_ai_music),
                    detail = stringResource(R.string.settings_skip_ai_music_body),
                    checked = skipAiMusic,
                    onCheckedChange = onSkipAiMusicChange,
                )
            }
            if (supportsRadio) {
                ToggleRow(
                    title = stringResource(R.string.settings_autoplay),
                    detail = stringResource(R.string.settings_autoplay_body),
                    checked = autoplay,
                    onCheckedChange = onAutoplayChange,
                )
            }
            ToggleRow(
                title = stringResource(R.string.settings_stay_awake),
                detail = stringResource(R.string.settings_stay_awake_body),
                checked = stayAwake,
                onCheckedChange = onStayAwakeChange,
            )
            ToggleRow(
                title = stringResource(R.string.settings_normalisation),
                detail = stringResource(R.string.settings_normalisation_body),
                checked = normalise,
                onCheckedChange = onNormaliseChange,
            )
            ToggleRow(
                title = stringResource(R.string.settings_keep_tracks),
                detail = stringResource(R.string.settings_keep_tracks_body),
                checked = keepTracks,
                onCheckedChange = onKeepTracksChange,
            )
            if (keepTracks) {
                CacheSizeRow(
                    gigabytes = cacheSizeGb,
                    onChange = onCacheSizeChange,
                )
            }
        }
    }
}

/**
 * How much space the songs that are kept may take.
 *
 * The size is shown beside the slider, the way the desktop shows it, and the songs played
 * longest ago make room first when the cache is full.
 */
@Composable
private fun CacheSizeRow(
    gigabytes: Int,
    onChange: (Int) -> Unit,
) {
    val range = AppSettings.CACHE_SIZE_GB_RANGE
    val label = stringResource(R.string.settings_cache_size)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.settings_cache_size_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.unit_gb, gigabytes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = gigabytes.toFloat(),
            onValueChange = { value -> onChange(value.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.count() - 2,
            modifier = Modifier.semantics {
                contentDescription = label
            },
        )
    }
}

/** Whether the active provider marks the sections of its songs that are not music. */
private fun sessionSkipsSections(session: SessionSnapshot?): Boolean =
    session?.providerCapabilities?.any { it.key == "skip_segments" } == true

/** Whether the active provider marks the songs it says were made by AI. */
private fun sessionMarksAiMusic(session: SessionSnapshot?): Boolean =
    session?.providerCapabilities?.any { it.key == "ai_marks" } == true

/** Whether the active provider can supply similar tracks for autoplay. */
private fun sessionSupportsRadio(session: SessionSnapshot?): Boolean =
    session != null && AndroidOperations.supports(session, AndroidOperation.RADIO)

/**
 * The songs on the device, and the permission they are read under.
 *
 * The files the device holds sit beside the provider's own rows in the library, so the
 * listener chooses here whether they are read at all.
 */
@Composable
private fun LocalFilesCard(
    state: LocalUiState,
    permissionRequired: Boolean,
    permissionAllowed: Boolean,
    onScan: () -> Unit,
    onRequestPermission: () -> Unit,
) {
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_local_files),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            Text(
                text = when {
                    permissionRequired && !permissionAllowed -> {
                        stringResource(R.string.settings_local_files_permission)
                    }
                    state.library.songs > 0 -> {
                        stringResource(
                            R.string.settings_local_files_count,
                            pluralStringResource(
                                R.plurals.settings_local_files_songs,
                                state.library.songs,
                                state.library.songs,
                            ),
                            pluralStringResource(
                                R.plurals.settings_local_files_releases,
                                state.library.albums,
                                state.library.albums,
                            ),
                            pluralStringResource(
                                R.plurals.settings_local_files_artists,
                                state.library.artists,
                                state.library.artists,
                            ),
                        )
                    }
                    else -> stringResource(R.string.settings_local_files_empty)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { failure ->
                Text(
                    text = failure,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (permissionRequired && !permissionAllowed) {
                Button(onClick = onRequestPermission) {
                    Text(stringResource(R.string.settings_local_files_allow))
                }
            } else {
                OutlinedButton(onClick = onScan, enabled = !state.busy) {
                    if (state.busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    } else {
                        Text(stringResource(R.string.settings_local_files_scan))
                    }
                }
            }
        }
    }
}

/**
 * The songs the listener downloaded, and what they take.
 *
 * The songs stay on the device until they are taken away, so the card says how much room
 * they take and offers to open them or to take them away.
 */
@Composable
private fun DownloadsCard(
    usedBytes: Long,
    onOpen: () -> Unit,
    onRemoveAll: () -> Unit,
) {
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_downloads),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            SettingRow(
                title = stringResource(R.string.settings_downloads_body),
                value = downloadSizeLabel(usedBytes),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpen) {
                    Text(stringResource(R.string.settings_downloads_open))
                }
                OutlinedButton(onClick = onRemoveAll, enabled = usedBytes > 0) {
                    Text(stringResource(R.string.settings_downloads_remove))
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

/** The lyrics settings: whether lyrics are looked up, and where they come from. */
@Composable
private fun LyricsCard(
    lyrics: LyricsPreferences,
    onLyricsChange: (LyricsPreferences) -> Unit,
) {
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_lyrics),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            ToggleRow(
                title = stringResource(R.string.settings_lyrics_enabled),
                detail = stringResource(R.string.settings_lyrics_enabled_body),
                checked = lyrics.enabled,
                onCheckedChange = { enabled -> onLyricsChange(lyrics.copy(enabled = enabled)) },
            )
            ToggleRow(
                title = stringResource(R.string.settings_lyrics_word_synced_first),
                detail = stringResource(R.string.settings_lyrics_word_synced_first_body),
                checked = lyrics.wordSyncedFirst,
                onCheckedChange = { first ->
                    onLyricsChange(lyrics.copy(wordSyncedFirst = first))
                },
            )
            ToggleRow(
                title = stringResource(R.string.settings_lyrics_romanized),
                detail = stringResource(R.string.settings_lyrics_romanized_body),
                checked = lyrics.romanized,
                onCheckedChange = { romanized ->
                    onLyricsChange(lyrics.copy(romanized = romanized))
                },
            )
            if (lyrics.romanized) {
                Text(
                    text = stringResource(R.string.settings_lyrics_writing_systems),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                WritingSystem.entries.forEach { system ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = system in lyrics.scripts,
                                onValueChange = { chosen ->
                                    val scripts = if (chosen) {
                                        lyrics.scripts + system
                                    } else {
                                        lyrics.scripts - system
                                    }
                                    onLyricsChange(lyrics.copy(scripts = scripts))
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = system in lyrics.scripts,
                            onCheckedChange = null,
                        )
                        Text(
                            text = stringResource(writingSystemLabel(system)),
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.settings_lyrics_sources),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            lyrics.order.forEach { source ->
                LyricsSourceRow(
                    source = source,
                    enabled = source in lyrics.enabledSources,
                    onEnabledChange = { chosen ->
                        val sources = if (chosen) {
                            lyrics.enabledSources + source
                        } else {
                            lyrics.enabledSources - source
                        }
                        onLyricsChange(lyrics.copy(enabledSources = sources))
                    },
                    onMoveUp = {
                        onLyricsChange(lyrics.moved(source, -1))
                    },
                    onMoveDown = {
                        onLyricsChange(lyrics.moved(source, 1))
                    },
                )
            }
        }
    }
}

/** One lyrics source, with the switch that asks it and the buttons that move it. */
@Composable
private fun LyricsSourceRow(
    source: LyricsSource,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = enabled,
                onValueChange = onEnabledChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = enabled,
            onCheckedChange = null,
        )
        Text(
            text = stringResource(lyricsSourceLabel(source)),
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        IconButton(onClick = onMoveUp) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(
                    R.string.settings_lyrics_source_move_up,
                    stringResource(lyricsSourceLabel(source)),
                ),
            )
        }
        IconButton(onClick = onMoveDown) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(
                    R.string.settings_lyrics_source_move_down,
                    stringResource(lyricsSourceLabel(source)),
                ),
            )
        }
    }
}

/** A setting with a switch, a name, and the line under it. */
@Composable
private fun ToggleRow(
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

/** The name of a lyrics source. */
@Composable
private fun lyricsSourceLabel(source: LyricsSource): Int = when (source) {
    LyricsSource.YOUTUBE_MUSIC -> R.string.settings_lyrics_source_youtube
    LyricsSource.UNISON -> R.string.settings_lyrics_source_unison
    LyricsSource.APPLE_MUSIC -> R.string.settings_lyrics_source_lrc_red
    LyricsSource.LRCLIB -> R.string.settings_lyrics_source_lrclib
    LyricsSource.KUGOU -> R.string.settings_lyrics_source_kugou
    LyricsSource.NETEASE -> R.string.settings_lyrics_source_netease
}

/** The name of a writing system. */
@Composable
private fun writingSystemLabel(system: WritingSystem): Int = when (system) {
    WritingSystem.JAPANESE -> R.string.settings_writing_system_japanese
    WritingSystem.CHINESE -> R.string.settings_writing_system_chinese
    WritingSystem.KOREAN -> R.string.settings_writing_system_korean
    WritingSystem.CYRILLIC -> R.string.settings_writing_system_cyrillic
    WritingSystem.GREEK -> R.string.settings_writing_system_greek
    WritingSystem.ARABIC -> R.string.settings_writing_system_arabic
    WritingSystem.OTHER -> R.string.settings_writing_system_other
}

/** The language the app draws itself in. */
@Composable
private fun LanguageCard(
    language: String?,
    onLanguageChange: (String?) -> Unit,
) {
    val languages = stringArrayResource(R.array.languages)
    val configuration = LocalConfiguration.current
    val appLocale = configuration.locales[0]
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            languages.forEach { tag ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = tag == (language ?: AppLocale.SYSTEM),
                            onClick = {
                                onLanguageChange(if (tag == AppLocale.SYSTEM) null else tag)
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = tag == (language ?: AppLocale.SYSTEM),
                        onClick = null,
                    )
                    Text(
                        text = if (tag == AppLocale.SYSTEM) {
                            stringResource(R.string.settings_language_system)
                        } else {
                            AppLocale.nameOf(tag, appLocale)
                        },
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

/** The theme the app draws itself in, and the colours it takes from the wallpaper. */
@Composable
private fun AppearanceCard(
    theme: AppTheme,
    dynamicColor: Boolean,
    onThemeChange: (AppTheme) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_appearance),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            AppTheme.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = option == theme,
                            onClick = { onThemeChange(option) },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = option == theme,
                        onClick = null,
                    )
                    Text(
                        text = stringResource(themeLabel(option)),
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            SonoraDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_dynamic_color),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.settings_dynamic_color_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = dynamicColor,
                    onCheckedChange = onDynamicColorChange,
                    enabled = dynamicColorAvailable(),
                )
            }
        }
    }
}

/** The name of a theme. */
private fun themeLabel(theme: AppTheme): Int = when (theme) {
    AppTheme.SYSTEM -> R.string.settings_theme_system
    AppTheme.LIGHT -> R.string.settings_theme_light
    AppTheme.DARK -> R.string.settings_theme_dark
}

/** Whether the device offers the colours of its wallpaper. */
private fun dynamicColorAvailable(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** The version of the app, its source, and the licences of the code it uses. */
@Composable
private fun AboutCard() {
    val context = LocalContext.current
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_about),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.sonoraHeading(),
            )
            SettingRow(
                title = stringResource(R.string.settings_version),
                value = BuildConfig.VERSION_NAME,
            )
            SonoraDivider()
            Text(
                text = stringResource(R.string.settings_about_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { openLink(context, REPOSITORY_URL) }) {
                Text(stringResource(R.string.settings_source_repository))
            }
            TextButton(onClick = { openLink(context, RELEASES_URL) }) {
                Text(stringResource(R.string.settings_release_notes))
            }
            TextButton(onClick = { openLink(context, LICENSES_URL) }) {
                Text(stringResource(R.string.settings_licenses))
            }
        }
    }
}

/** Opens a page in the browser the device has for it. */
internal fun openLink(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
}

/** Where the app's source lives. */
private const val REPOSITORY_URL = "https://github.com/backuprp2temp-oss/sonora-android"

/** Where the notes of every build of the Android app live. */
private const val RELEASES_URL = "https://github.com/backuprp2temp-oss/sonora-android/releases"

/** Where the licences of the code the app uses are written down. */
private const val LICENSES_URL = "https://github.com/backuprp2temp-oss/sonora-android/blob/main/docs/THIRD-PARTY.md"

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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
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
