package org.sonora.app.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import org.sonora.app.BuildConfig
import org.sonora.app.R
import org.sonora.app.core.AndroidOperation
import org.sonora.app.core.AndroidOperations
import org.sonora.app.core.AppLocale
import org.sonora.app.core.AppSettings
import org.sonora.app.core.AppSettingsState
import org.sonora.app.core.AppTheme
import org.sonora.app.core.AppUpdateState
import org.sonora.app.core.AppUpdater
import org.sonora.app.core.CoreState
import org.sonora.app.core.CoreStatus
import org.sonora.app.core.InstallLaunchResult
import org.sonora.app.core.model.CapabilityEncoding
import org.sonora.app.core.model.CapabilityValue
import org.sonora.app.core.model.LyricsPreferences
import org.sonora.app.core.model.LyricsSource
import org.sonora.app.core.model.QualityOffer
import org.sonora.app.core.model.ScrobbleService
import org.sonora.app.core.model.SessionSnapshot
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.WritingSystem
import org.sonora.app.core.model.YouTubeAccount
import org.sonora.app.ui.components.ResonanceEyebrow
import org.sonora.app.ui.components.ResonanceGroup
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors
import org.sonora.app.ui.components.sonoraSheetContainerColor
import org.sonora.app.ui.components.sonoraSheetScrimColor
import org.sonora.app.ui.downloads.downloadSizeLabel
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceMotionTokens
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.TabularNumberStyle

/** Modern hub-and-sub-page Settings experience built on Resonance tokens. */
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
    @Suppress("UNUSED_PARAMETER") onSignInPasswordAccount: (String, String, String, String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSignInCookieAccount: (String, String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSignOutAccount: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onUseStoredAccount: (String) -> Unit,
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
    updateState: AppUpdateState = AppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallPermissionNeeded: (Boolean) -> Unit = {},
    onScrobbleProviderChange: (String, Boolean) -> Unit = { _, _ -> },
    onThemeChange: (AppTheme) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onLanguageChange: (String?) -> Unit,
    openManualImportRequest: Int = 0,
    modifier: Modifier = Modifier,
) {
    var showManualImport by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var openedPage by remember { mutableStateOf<SettingsCard?>(null) }

    LaunchedEffect(openManualImportRequest) {
        if (openManualImportRequest > 0) {
            openedPage = SettingsCard.ACCOUNT
            showManualImport = true
        }
    }

    LaunchedEffect(accountState.accounts) {
        if (accountState.accounts.isNotEmpty()) showManualImport = false
    }

    BackHandler(enabled = openedPage != null) {
        openedPage = null
    }

    val named = SETTINGS.map { entry -> NamedSetting(entry, stringResource(entry.title)) }
    val filter = SettingsFilter(query, named)
    val offers = sessionQualities(session)
    val levels = offers.mapNotNull { offer -> StreamQuality.fromId(offer.quality) }
    val currentQuality = levels.takeIf { it.isNotEmpty() }
        ?.let { StreamQuality.within(settings.streamQuality ?: StreamQuality.HI_RES, it) }

    AnimatedContent(
        targetState = openedPage,
        transitionSpec = {
            if (targetState != null) {
                (fadeIn(tween(ResonanceMotionTokens.MENU_MS, easing = ResonanceMotionTokens.easeOut)) +
                    slideInHorizontally(
                        tween(ResonanceMotionTokens.ENTER_MS, easing = ResonanceMotionTokens.easeOut),
                    ) { it / 12 }) togetherWith
                    (fadeOut(tween(ResonanceMotionTokens.FEEDBACK_MS, easing = ResonanceMotionTokens.easeOut)) +
                        slideOutHorizontally(
                            tween(ResonanceMotionTokens.EXIT_MS, easing = ResonanceMotionTokens.easeOut),
                        ) { -it / 20 })
            } else {
                (fadeIn(tween(ResonanceMotionTokens.MENU_MS, easing = ResonanceMotionTokens.easeOut)) +
                    slideInHorizontally(
                        tween(ResonanceMotionTokens.ENTER_MS, easing = ResonanceMotionTokens.easeOut),
                    ) { -it / 20 }) togetherWith
                    (fadeOut(tween(ResonanceMotionTokens.FEEDBACK_MS, easing = ResonanceMotionTokens.easeOut)) +
                        slideOutHorizontally(
                            tween(ResonanceMotionTokens.EXIT_MS, easing = ResonanceMotionTokens.easeOut),
                        ) { it / 12 })
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "settings_page",
    ) { page ->
        if (page == null) {
            SettingsHub(
                nativeStatus = nativeStatus,
                session = session,
                localState = localState,
                localPermissionRequired = localPermissionRequired,
                localPermissionAllowed = localPermissionAllowed,
                notificationsRequired = notificationsRequired,
                notificationsAllowed = notificationsAllowed,
                settings = settings,
                currentQuality = currentQuality,
                hasQualityChoices = offers.isNotEmpty(),
                downloadsUsedBytes = downloadsUsedBytes,
                scrobbleState = scrobbleState,
                updateState = updateState,
                query = query,
                onQueryChange = { query = it },
                filter = filter,
                onOpenPage = { target -> openedPage = target },
                onOpenSetting = { entry ->
                    when (entry.title) {
                        R.string.settings_audio_quality,
                        R.string.settings_stream_quality,
                        -> if (offers.isNotEmpty()) showQualitySheet = true else openedPage = entry.card
                        else -> openedPage = entry.card
                    }
                },
                onOpenQualitySheet = { showQualitySheet = true },
                onOpenDownloads = onOpenDownloads,
                onOpenSessions = onOpenSessions,
                onOpenRemoteDevices = onOpenRemoteDevices,
                onSignInWithBrowser = onSignInWithBrowser,
            )
        } else {
            SettingsSubPage(
                page = page,
                nativeStatus = nativeStatus,
                session = session,
                accountState = accountState,
                notificationsRequired = notificationsRequired,
                notificationsAllowed = notificationsAllowed,
                settings = settings,
                localState = localState,
                localPermissionRequired = localPermissionRequired,
                localPermissionAllowed = localPermissionAllowed,
                downloadsUsedBytes = downloadsUsedBytes,
                scrobbleState = scrobbleState,
                updateState = updateState,
                onBack = { openedPage = null },
                onRequestNotifications = onRequestNotifications,
                onSignInWithBrowser = onSignInWithBrowser,
                onShowManualImport = {
                    onPendingCookieChange("")
                    showManualImport = true
                },
                onSwitchAccount = onLoadStoredAccounts,
                onSignOut = onSignOut,
                onScanLocalLibrary = onScanLocalLibrary,
                onRequestLocalPermission = onRequestLocalPermission,
                onOpenDownloads = onOpenDownloads,
                onRemoveDownloads = onRemoveDownloads,
                onSponsorBlockChange = onSponsorBlockChange,
                onSkipAiMusicChange = onSkipAiMusicChange,
                onAutoplayChange = onAutoplayChange,
                onStayAwakeChange = onStayAwakeChange,
                onNormaliseChange = onNormaliseChange,
                onKeepTracksChange = onKeepTracksChange,
                onCacheSizeChange = onCacheSizeChange,
                onLyricsChange = onLyricsChange,
                onScrobbleConnect = onScrobbleConnect,
                onScrobbleDisconnect = onScrobbleDisconnect,
                onScrobbleCancel = onScrobbleCancel,
                onScrobbleEnabledChange = onScrobbleEnabledChange,
                onScrobblePercentChange = onScrobblePercentChange,
                onScrobbleFullPlayChange = onScrobbleFullPlayChange,
                onScrobbleProviderChange = onScrobbleProviderChange,
                onThemeChange = onThemeChange,
                onDynamicColorChange = onDynamicColorChange,
                onLanguageChange = onLanguageChange,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onInstallPermissionNeeded = onInstallPermissionNeeded,
            )
        }
    }

    if (showQualitySheet && offers.isNotEmpty()) {
        AudioQualitySheet(
            offers = offers,
            current = currentQuality,
            onSelect = { level ->
                onStreamQualityChange(level)
                showQualitySheet = false
            },
            onDismiss = { showQualitySheet = false },
        )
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
private fun SettingsHub(
    nativeStatus: CoreStatus,
    session: SessionSnapshot?,
    localState: LocalUiState,
    localPermissionRequired: Boolean,
    localPermissionAllowed: Boolean,
    notificationsRequired: Boolean,
    notificationsAllowed: Boolean,
    settings: AppSettingsState,
    currentQuality: StreamQuality?,
    hasQualityChoices: Boolean,
    downloadsUsedBytes: Long,
    scrobbleState: ScrobbleUiState,
    updateState: AppUpdateState,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: SettingsFilter,
    onOpenPage: (SettingsCard) -> Unit,
    onOpenSetting: (SettingEntry) -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenRemoteDevices: () -> Unit,
    onSignInWithBrowser: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val appLocale = configuration.locales[0]
    val scrobbleConnectedCount = scrobbleState.services.count { it.linked }
    val updateVersion = when (updateState) {
        is AppUpdateState.Available -> updateState.release.version
        is AppUpdateState.ReadyToInstall -> updateState.release.version
        else -> null
    }
    val nativeSummary = when (nativeStatus.state) {
        CoreState.NotStarted,
        CoreState.Initializing -> stringResource(R.string.settings_native_loading)
        CoreState.Ready -> if (nativeStatus.failure != null) {
            stringResource(R.string.settings_native_failed, nativeStatus.failure.message)
        } else {
            stringResource(R.string.settings_native_ready)
        }
        is CoreState.Failed -> stringResource(R.string.settings_native_failed, nativeStatus.state.message)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = ResonanceSpacing.gutter,
            end = ResonanceSpacing.gutter,
            top = ResonanceSpacing.lg,
            bottom = ResonanceSpacing.section,
        ),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xl),
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.displaySmall,
                color = Resonance.colors.ink,
                modifier = Modifier.sonoraHeading(),
            )
        }

        item {
            SettingsSearchField(
                query = query,
                onQueryChange = onQueryChange,
            )
        }

        if (filter.searching) {
            item {
                SettingsResults(
                    matches = filter.matches,
                    onOpen = onOpenPage,
                    onOpenEntry = onOpenSetting,
                )
            }
            return@LazyColumn
        }

        item {
            ProfileBanner(
                session = session,
                onOpenAccount = { onOpenPage(SettingsCard.ACCOUNT) },
                onSignIn = onSignInWithBrowser,
            )
        }

        item {
            SettingsSection(title = stringResource(R.string.settings_section_playback)) {
                if (hasQualityChoices && currentQuality != null) {
                    HubRow(
                        icon = ResonanceIcons.audioLines,
                        title = stringResource(R.string.settings_audio_quality),
                        value = qualityLabel(currentQuality),
                        onClick = onOpenQualitySheet,
                    )
                    HubDivider()
                }
                HubRow(
                    icon = ResonanceIcons.sliders,
                    title = stringResource(R.string.settings_playback),
                    subtitle = stringResource(R.string.settings_playback_summary),
                    onClick = { onOpenPage(SettingsCard.PLAYBACK) },
                )
                HubDivider()
                HubRow(
                    icon = ResonanceIcons.lyrics,
                    title = stringResource(R.string.settings_lyrics),
                    value = stringResource(
                        if (settings.lyrics.enabled) {
                            R.string.settings_summary_on
                        } else {
                            R.string.settings_summary_off
                        },
                    ),
                    onClick = { onOpenPage(SettingsCard.LYRICS) },
                )
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.settings_section_storage)) {
                HubRow(
                    icon = ResonanceIcons.download,
                    title = stringResource(R.string.settings_downloads),
                    value = if (downloadsUsedBytes > 0L) {
                        downloadSizeLabel(downloadsUsedBytes)
                    } else {
                        stringResource(R.string.settings_downloads_empty)
                    },
                    onClick = onOpenDownloads,
                )
                HubDivider()
                val localSummary = when {
                    localPermissionRequired && !localPermissionAllowed ->
                        stringResource(R.string.settings_local_files_permission_needed)
                    localState.library.songs > 0 ->
                        pluralStringResource(
                            R.plurals.settings_local_files_songs,
                            localState.library.songs,
                            localState.library.songs,
                        )
                    else -> stringResource(R.string.settings_local_files_none)
                }
                HubRow(
                    icon = ResonanceIcons.folder,
                    title = stringResource(R.string.settings_local_files),
                    value = localSummary,
                    onClick = { onOpenPage(SettingsCard.LOCAL_FILES) },
                )
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.settings_section_connected)) {
                HubRow(
                    icon = ResonanceIcons.headphones,
                    title = stringResource(R.string.sessions_title),
                    subtitle = stringResource(R.string.settings_sessions_subtitle),
                    onClick = onOpenSessions,
                )
                HubDivider()
                HubRow(
                    icon = ResonanceIcons.speaker,
                    title = stringResource(R.string.remote_devices_title),
                    onClick = onOpenRemoteDevices,
                )
                HubDivider()
                HubRow(
                    icon = ResonanceIcons.radio,
                    title = stringResource(R.string.settings_scrobbling),
                    value = if (scrobbleConnectedCount > 0) {
                        stringResource(
                            R.string.settings_scrobbling_connected_count,
                            scrobbleConnectedCount,
                        )
                    } else {
                        stringResource(R.string.settings_scrobbling_off)
                    },
                    onClick = { onOpenPage(SettingsCard.SCROBBLING) },
                )
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.settings_section_app)) {
                HubRow(
                    icon = ResonanceIcons.palette,
                    title = stringResource(R.string.settings_appearance),
                    value = stringResource(themeLabel(settings.theme)),
                    onClick = { onOpenPage(SettingsCard.APPEARANCE) },
                )
                HubDivider()
                val languageSummary = settings.language?.let { AppLocale.nameOf(it, appLocale) }
                    ?: stringResource(R.string.settings_language_system)
                HubRow(
                    icon = ResonanceIcons.message,
                    title = stringResource(R.string.settings_language),
                    value = languageSummary,
                    onClick = { onOpenPage(SettingsCard.LANGUAGE) },
                )
                HubDivider()
                val notifSummary = when {
                    !notificationsRequired -> stringResource(R.string.settings_notifications_managed)
                    notificationsAllowed -> stringResource(R.string.settings_notifications_allowed)
                    else -> stringResource(R.string.settings_notifications_denied)
                }
                HubRow(
                    icon = ResonanceIcons.bell,
                    title = stringResource(R.string.settings_notifications),
                    value = notifSummary,
                    onClick = { onOpenPage(SettingsCard.NOTIFICATIONS) },
                )
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.settings_section_about)) {
                HubRow(
                    icon = ResonanceIcons.info,
                    title = stringResource(R.string.settings_version),
                    value = if (updateVersion != null) {
                        stringResource(R.string.settings_summary_update_available, updateVersion)
                    } else {
                        BuildConfig.VERSION_NAME
                    },
                    highlightValue = updateVersion != null,
                    showBadgeDot = updateVersion != null,
                    onClick = { onOpenPage(SettingsCard.ABOUT) },
                )
                HubDivider()
                HubRow(
                    icon = ResonanceIcons.alert,
                    title = stringResource(R.string.settings_diagnostics),
                    value = nativeSummary,
                    onClick = { onOpenPage(SettingsCard.STATUS) },
                )
            }
        }
    }
}

@Composable
private fun ProfileBanner(
    session: SessionSnapshot?,
    onOpenAccount: () -> Unit,
    onSignIn: () -> Unit,
) {
    val colors = Resonance.colors
    val signedIn = session?.authenticated == true
    ResonanceGroup(
        modifier = Modifier.clickable(onClick = onOpenAccount),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (signedIn) colors.accentSoft else colors.surfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = ResonanceIcons.user,
                    contentDescription = null,
                    tint = if (signedIn) colors.accent else colors.inkMuted,
                    modifier = Modifier.size(ResonanceSizes.iconLg),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (signedIn) {
                        session?.profile?.displayName.orEmpty()
                    } else {
                        stringResource(R.string.settings_account_guest)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.settings_source_value),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
            }
            if (signedIn) {
                Icon(
                    painter = ResonanceIcons.chevronRight,
                    contentDescription = stringResource(R.string.settings_account_manage),
                    tint = colors.inkSubtle,
                    modifier = Modifier.size(ResonanceSizes.iconMd),
                )
            } else {
                FilledTonalButton(
                    onClick = onSignIn,
                    shape = RoundedCornerShape(ResonanceRadii.pill),
                    contentPadding = PaddingValues(
                        horizontal = ResonanceSpacing.lg,
                        vertical = ResonanceSpacing.xs,
                    ),
                ) {
                    Text(stringResource(R.string.settings_account_sign_in_short))
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
        ResonanceEyebrow(
            text = title,
            modifier = Modifier.padding(horizontal = ResonanceSpacing.xs),
        )
        ResonanceGroup(content = content)
    }
}

@Composable
private fun HubRow(
    icon: Painter,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    value: String? = null,
    highlightValue: Boolean = false,
    showBadgeDot: Boolean = false,
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(ResonanceSizes.iconLg),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showBadgeDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
            )
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlightValue) colors.accent else colors.inkSubtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = ResonanceSpacing.xs),
            )
        }
        Icon(
            painter = ResonanceIcons.chevronRight,
            contentDescription = null,
            tint = colors.inkSubtle,
            modifier = Modifier.size(ResonanceSizes.iconMd),
        )
    }
}

@Composable
private fun HubDivider() {
    SonoraDivider(modifier = Modifier.padding(start = 52.dp, end = ResonanceSpacing.lg))
}

@Composable
private fun SettingsSubPage(
    page: SettingsCard,
    nativeStatus: CoreStatus,
    session: SessionSnapshot?,
    accountState: AccountUiState,
    notificationsRequired: Boolean,
    notificationsAllowed: Boolean,
    settings: AppSettingsState,
    localState: LocalUiState,
    localPermissionRequired: Boolean,
    localPermissionAllowed: Boolean,
    downloadsUsedBytes: Long,
    scrobbleState: ScrobbleUiState,
    updateState: AppUpdateState,
    onBack: () -> Unit,
    onRequestNotifications: () -> Unit,
    onSignInWithBrowser: () -> Unit,
    onShowManualImport: () -> Unit,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit,
    onScanLocalLibrary: () -> Unit,
    onRequestLocalPermission: () -> Unit,
    onOpenDownloads: () -> Unit,
    onRemoveDownloads: () -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
    onSkipAiMusicChange: (Boolean) -> Unit,
    onAutoplayChange: (Boolean) -> Unit,
    onStayAwakeChange: (Boolean) -> Unit,
    onNormaliseChange: (Boolean) -> Unit,
    onKeepTracksChange: (Boolean) -> Unit,
    onCacheSizeChange: (Int) -> Unit,
    onLyricsChange: (LyricsPreferences) -> Unit,
    onScrobbleConnect: (ScrobbleService, String, String) -> Unit,
    onScrobbleDisconnect: (String) -> Unit,
    onScrobbleCancel: () -> Unit,
    onScrobbleEnabledChange: (String, Boolean) -> Unit,
    onScrobblePercentChange: (Int) -> Unit,
    onScrobbleFullPlayChange: (Boolean) -> Unit,
    onScrobbleProviderChange: (String, Boolean) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onLanguageChange: (String?) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallPermissionNeeded: (Boolean) -> Unit,
) {
    val headerOverride = when (page) {
        SettingsCard.STATUS, SettingsCard.LIMITATIONS -> stringResource(R.string.settings_diagnostics)
        else -> null
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = ResonanceSpacing.gutter,
            end = ResonanceSpacing.gutter,
            top = ResonanceSpacing.md,
            bottom = ResonanceSpacing.section,
        ),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg),
    ) {
        item {
            SettingsCardHeader(
                card = page,
                titleOverride = headerOverride,
                onBack = onBack,
            )
        }
        item {
            when (page) {
                SettingsCard.ACCOUNT -> AccountSection(
                    session = session,
                    accountState = accountState,
                    onSignInWithBrowser = onSignInWithBrowser,
                    onShowManualImport = onShowManualImport,
                    onSwitchAccount = onSwitchAccount,
                    onSignOut = onSignOut,
                )
                SettingsCard.PLAYBACK -> PlaybackSection(
                    session = session,
                    sponsorBlock = settings.sponsorBlock,
                    skipAiMusic = settings.skipAiMusic,
                    autoplay = settings.autoplay,
                    stayAwake = settings.stayAwake,
                    normalise = settings.normalise,
                    keepTracks = settings.keepTracks,
                    cacheSizeGb = settings.cacheSizeGb,
                    onSponsorBlockChange = onSponsorBlockChange,
                    onSkipAiMusicChange = onSkipAiMusicChange,
                    onAutoplayChange = onAutoplayChange,
                    onStayAwakeChange = onStayAwakeChange,
                    onNormaliseChange = onNormaliseChange,
                    onKeepTracksChange = onKeepTracksChange,
                    onCacheSizeChange = onCacheSizeChange,
                )
                SettingsCard.LYRICS -> LyricsSection(
                    lyrics = settings.lyrics,
                    onLyricsChange = onLyricsChange,
                )
                SettingsCard.LOCAL_FILES -> LocalFilesSection(
                    state = localState,
                    permissionRequired = localPermissionRequired,
                    permissionAllowed = localPermissionAllowed,
                    onScan = onScanLocalLibrary,
                    onRequestPermission = onRequestLocalPermission,
                )
                SettingsCard.DOWNLOADS -> DownloadsSection(
                    usedBytes = downloadsUsedBytes,
                    onOpen = onOpenDownloads,
                    onRemoveAll = onRemoveDownloads,
                )
                SettingsCard.SCROBBLING -> ScrobbleCard(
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
                SettingsCard.APPEARANCE -> AppearanceSection(
                    theme = settings.theme,
                    dynamicColor = settings.dynamicColor,
                    onThemeChange = onThemeChange,
                    onDynamicColorChange = onDynamicColorChange,
                )
                SettingsCard.LANGUAGE -> LanguageSection(
                    language = settings.language,
                    onLanguageChange = onLanguageChange,
                )
                SettingsCard.NOTIFICATIONS -> NotificationsSection(
                    required = notificationsRequired,
                    allowed = notificationsAllowed,
                    onRequest = onRequestNotifications,
                )
                SettingsCard.ABOUT -> AboutSection(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onDownloadUpdate = onDownloadUpdate,
                    onInstallPermissionNeeded = onInstallPermissionNeeded,
                )
                SettingsCard.STATUS, SettingsCard.LIMITATIONS -> DiagnosticsSection(
                    nativeStatus = nativeStatus,
                )
            }
        }
    }
}

@Composable
private fun AccountSection(
    session: SessionSnapshot?,
    accountState: AccountUiState,
    onSignInWithBrowser: () -> Unit,
    onShowManualImport: () -> Unit,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit,
) {
    val colors = Resonance.colors
    val signedIn = session?.authenticated == true
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg)) {
        ResonanceGroup {
            DetailValueRow(
                label = stringResource(R.string.settings_account_status),
                value = if (signedIn) {
                    session?.profile?.displayName.orEmpty()
                } else {
                    stringResource(R.string.settings_account_guest)
                },
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            DetailValueRow(
                label = stringResource(R.string.settings_source),
                value = stringResource(R.string.settings_source_value),
            )
        }

        if (accountState.busy) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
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
                color = colors.error,
                modifier = Modifier.padding(horizontal = ResonanceSpacing.xs),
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
                color = colors.accent,
                modifier = Modifier.padding(horizontal = ResonanceSpacing.xs),
            )
        }

        ResonanceGroup {
            if (signedIn) {
                ActionRow(
                    icon = ResonanceIcons.userCircle,
                    title = stringResource(R.string.settings_account_switch),
                    enabled = !accountState.busy,
                    onClick = onSwitchAccount,
                )
                SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                ActionRow(
                    icon = ResonanceIcons.logOut,
                    title = stringResource(R.string.settings_account_sign_out),
                    destructive = true,
                    enabled = !accountState.busy,
                    onClick = onSignOut,
                )
            } else {
                ActionRow(
                    icon = ResonanceIcons.external,
                    title = stringResource(R.string.settings_account_sign_in),
                    accent = true,
                    enabled = !accountState.busy,
                    onClick = onSignInWithBrowser,
                )
                SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                ActionRow(
                    icon = ResonanceIcons.paste,
                    title = stringResource(R.string.settings_account_paste_cookie),
                    enabled = !accountState.busy,
                    onClick = onShowManualImport,
                )
            }
        }
    }
}

@Composable
private fun PlaybackSection(
    session: SessionSnapshot?,
    sponsorBlock: Boolean,
    skipAiMusic: Boolean,
    autoplay: Boolean,
    stayAwake: Boolean,
    normalise: Boolean,
    keepTracks: Boolean,
    cacheSizeGb: Int,
    onSponsorBlockChange: (Boolean) -> Unit,
    onSkipAiMusicChange: (Boolean) -> Unit,
    onAutoplayChange: (Boolean) -> Unit,
    onStayAwakeChange: (Boolean) -> Unit,
    onNormaliseChange: (Boolean) -> Unit,
    onKeepTracksChange: (Boolean) -> Unit,
    onCacheSizeChange: (Int) -> Unit,
) {
    val skipsSections = sessionSkipsSections(session)
    val marksAiMusic = sessionMarksAiMusic(session)
    val supportsRadio = sessionSupportsRadio(session)

    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xl)) {
        ResonanceGroup {
            if (supportsRadio) {
                ToggleRow(
                    title = stringResource(R.string.settings_autoplay),
                    detail = stringResource(R.string.settings_autoplay_body),
                    checked = autoplay,
                    onCheckedChange = onAutoplayChange,
                )
                SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            }
            if (skipsSections) {
                ToggleRow(
                    title = stringResource(R.string.settings_sponsor_block),
                    detail = stringResource(R.string.settings_sponsor_block_body),
                    checked = sponsorBlock,
                    onCheckedChange = onSponsorBlockChange,
                )
                SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            }
            if (marksAiMusic) {
                ToggleRow(
                    title = stringResource(R.string.settings_skip_ai_music),
                    detail = stringResource(R.string.settings_skip_ai_music_body),
                    checked = skipAiMusic,
                    onCheckedChange = onSkipAiMusicChange,
                )
                SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            }
            ToggleRow(
                title = stringResource(R.string.settings_normalisation),
                detail = stringResource(R.string.settings_normalisation_body),
                checked = normalise,
                onCheckedChange = onNormaliseChange,
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            ToggleRow(
                title = stringResource(R.string.settings_stay_awake),
                detail = stringResource(R.string.settings_stay_awake_body),
                checked = stayAwake,
                onCheckedChange = onStayAwakeChange,
            )
        }

        ResonanceGroup {
            ToggleRow(
                title = stringResource(R.string.settings_keep_tracks),
                detail = stringResource(R.string.settings_keep_tracks_body),
                checked = keepTracks,
                onCheckedChange = onKeepTracksChange,
            )
            if (keepTracks) {
                SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                CacheSizeRow(gigabytes = cacheSizeGb, onChange = onCacheSizeChange)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioQualitySheet(
    offers: List<QualityOffer>,
    current: StreamQuality?,
    onSelect: (StreamQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Resonance.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = sonoraSheetContainerColor(),
        scrimColor = sonoraSheetScrimColor(),
        shape = RoundedCornerShape(topStart = ResonanceRadii.group, topEnd = ResonanceRadii.group),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ResonanceSpacing.gutter)
                .padding(bottom = ResonanceSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.settings_audio_quality),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
                modifier = Modifier.sonoraHeading(),
            )
            ResonanceGroup {
                offers.forEachIndexed { index, offer ->
                    val level = StreamQuality.fromId(offer.quality) ?: return@forEachIndexed
                    SelectionRow(
                        title = qualityLabel(level),
                        subtitle = encodingLabel(offer),
                        selected = level == current,
                        onClick = { onSelect(level) },
                    )
                    if (index < offers.lastIndex) {
                        SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsSection(
    lyrics: LyricsPreferences,
    onLyricsChange: (LyricsPreferences) -> Unit,
) {
    val colors = Resonance.colors
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xl)) {
        ResonanceGroup {
            ToggleRow(
                title = stringResource(R.string.settings_lyrics_enabled),
                detail = stringResource(R.string.settings_lyrics_enabled_body),
                checked = lyrics.enabled,
                onCheckedChange = { enabled -> onLyricsChange(lyrics.copy(enabled = enabled)) },
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            ToggleRow(
                title = stringResource(R.string.settings_lyrics_word_synced_first),
                detail = stringResource(R.string.settings_lyrics_word_synced_first_body),
                checked = lyrics.wordSyncedFirst,
                onCheckedChange = { first -> onLyricsChange(lyrics.copy(wordSyncedFirst = first)) },
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            ToggleRow(
                title = stringResource(R.string.settings_lyrics_romanized),
                detail = stringResource(R.string.settings_lyrics_romanized_body),
                checked = lyrics.romanized,
                onCheckedChange = { romanized -> onLyricsChange(lyrics.copy(romanized = romanized)) },
            )
        }

        if (lyrics.romanized) {
            SettingsSection(title = stringResource(R.string.settings_lyrics_writing_systems)) {
                WritingSystem.entries.forEachIndexed { index, system ->
                    val enabled = system in lyrics.scripts
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = enabled,
                                role = Role.Checkbox,
                                onValueChange = { chosen ->
                                    val scripts = if (chosen) {
                                        lyrics.scripts + system
                                    } else {
                                        lyrics.scripts - system
                                    }
                                    onLyricsChange(lyrics.copy(scripts = scripts))
                                },
                            )
                            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(writingSystemLabel(system)),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        if (enabled) {
                            Icon(
                                painter = ResonanceIcons.check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(ResonanceSizes.iconMd),
                            )
                        }
                    }
                    if (index < WritingSystem.entries.lastIndex) {
                        SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                    }
                }
            }
        }

        SettingsSection(title = stringResource(R.string.settings_lyrics_sources)) {
            lyrics.order.forEachIndexed { index, source ->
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
                    onMoveUp = { onLyricsChange(lyrics.moved(source, -1)) },
                    onMoveDown = { onLyricsChange(lyrics.moved(source, 1)) },
                )
                if (index < lyrics.order.lastIndex) {
                    SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                }
            }
        }
    }
}

@Composable
private fun LyricsSourceRow(
    source: LyricsSource,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val colors = Resonance.colors
    val label = stringResource(lyricsSourceLabel(source))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = ResonanceSpacing.lg,
                end = ResonanceSpacing.xs,
                top = ResonanceSpacing.xs,
                bottom = ResonanceSpacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Switch(
            checked = enabled,
            onCheckedChange = onEnabledChange,
        )
        Text(
            text = label,
            modifier = Modifier
                .padding(start = ResonanceSpacing.md)
                .weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) colors.ink else colors.inkMuted,
        )
        IconButton(onClick = onMoveUp, modifier = Modifier.size(ResonanceSizes.touchTarget)) {
            Icon(
                painter = ResonanceIcons.chevronUp,
                contentDescription = stringResource(R.string.settings_lyrics_source_move_up, label),
                tint = colors.inkMuted,
                modifier = Modifier.size(ResonanceSizes.iconMd),
            )
        }
        IconButton(onClick = onMoveDown, modifier = Modifier.size(ResonanceSizes.touchTarget)) {
            Icon(
                painter = ResonanceIcons.chevronDown,
                contentDescription = stringResource(R.string.settings_lyrics_source_move_down, label),
                tint = colors.inkMuted,
                modifier = Modifier.size(ResonanceSizes.iconMd),
            )
        }
    }
}

@Composable
private fun LocalFilesSection(
    state: LocalUiState,
    permissionRequired: Boolean,
    permissionAllowed: Boolean,
    onScan: () -> Unit,
    onRequestPermission: () -> Unit,
) {
    val colors = Resonance.colors
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg)) {
        ResonanceGroup {
            Column(
                modifier = Modifier.padding(ResonanceSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
            ) {
                Text(
                    text = when {
                        permissionRequired && !permissionAllowed ->
                            stringResource(R.string.settings_local_files_permission)
                        state.library.songs > 0 -> stringResource(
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
                        else -> stringResource(R.string.settings_local_files_empty)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                )
                state.error?.let { failure ->
                    Text(
                        text = failure,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }
            }
        }
        if (permissionRequired && !permissionAllowed) {
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(ResonanceRadii.sm),
            ) {
                Text(stringResource(R.string.settings_local_files_allow))
            }
        } else {
            FilledTonalButton(
                onClick = onScan,
                enabled = !state.busy,
                shape = RoundedCornerShape(ResonanceRadii.sm),
            ) {
                if (state.busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.settings_local_files_scan))
                }
            }
        }
    }
}

@Composable
private fun DownloadsSection(
    usedBytes: Long,
    onOpen: () -> Unit,
    onRemoveAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg)) {
        ResonanceGroup {
            DetailValueRow(
                label = stringResource(R.string.settings_downloads_body),
                value = downloadSizeLabel(usedBytes),
            )
        }
        ResonanceGroup {
            ActionRow(
                icon = ResonanceIcons.download,
                title = stringResource(R.string.settings_downloads_open),
                onClick = onOpen,
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            ActionRow(
                icon = ResonanceIcons.trash,
                title = stringResource(R.string.settings_downloads_remove),
                destructive = true,
                enabled = usedBytes > 0,
                onClick = onRemoveAll,
            )
        }
    }
}

@Composable
private fun AppearanceSection(
    theme: AppTheme,
    dynamicColor: Boolean,
    onThemeChange: (AppTheme) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    val colors = Resonance.colors
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg)) {
        // Segmented theme selector replaces 3 stacked radio buttons.
        ResonanceGroup(shape = RoundedCornerShape(ResonanceRadii.md)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ResonanceSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
            ) {
                AppTheme.entries.forEach { option ->
                    val selected = option == theme
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(ResonanceRadii.sm))
                            .background(if (selected) colors.surfaceHighest else colors.surface)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onThemeChange(option) },
                            )
                            .padding(vertical = ResonanceSpacing.md),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(themeLabel(option)),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.accent else colors.inkMuted,
                        )
                    }
                }
            }
        }

        ResonanceGroup {
            ToggleRow(
                title = stringResource(R.string.settings_dynamic_color),
                detail = stringResource(R.string.settings_dynamic_color_body),
                checked = dynamicColor,
                enabled = dynamicColorAvailable(),
                onCheckedChange = onDynamicColorChange,
            )
        }
    }
}

@Composable
private fun LanguageSection(
    language: String?,
    onLanguageChange: (String?) -> Unit,
) {
    val colors = Resonance.colors
    val languages = stringArrayResource(R.array.languages)
    val configuration = LocalConfiguration.current
    val appLocale = configuration.locales[0]
    var langQuery by remember { mutableStateOf("") }
    val systemLabel = stringResource(R.string.settings_language_system)
    val needle = langQuery.trim().lowercase()
    val filtered = languages.filter { tag ->
        if (needle.isEmpty()) {
            true
        } else {
            val label = if (tag == AppLocale.SYSTEM) systemLabel else AppLocale.nameOf(tag, appLocale)
            needle in label.lowercase() || needle in tag.lowercase()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md)) {
        SettingsSearchField(
            query = langQuery,
            onQueryChange = { langQuery = it },
            placeholder = stringResource(R.string.settings_language_search),
        )
        ResonanceGroup {
            filtered.forEachIndexed { index, tag ->
                val label = if (tag == AppLocale.SYSTEM) {
                    systemLabel
                } else {
                    AppLocale.nameOf(tag, appLocale)
                }
                SelectionRow(
                    title = label,
                    selected = tag == (language ?: AppLocale.SYSTEM),
                    onClick = { onLanguageChange(if (tag == AppLocale.SYSTEM) null else tag) },
                )
                if (index < filtered.lastIndex) {
                    SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                }
            }
            if (filtered.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_search_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(ResonanceSpacing.lg),
                )
            }
        }
    }
}

@Composable
private fun NotificationsSection(
    required: Boolean,
    allowed: Boolean,
    onRequest: () -> Unit,
) {
    val colors = Resonance.colors
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg)) {
        ResonanceGroup {
            Text(
                text = when {
                    !required -> stringResource(R.string.settings_notifications_unavailable)
                    allowed -> stringResource(R.string.settings_notifications_allowed)
                    else -> stringResource(R.string.settings_notifications_denied)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted,
                modifier = Modifier.padding(ResonanceSpacing.lg),
            )
        }
        if (required && !allowed) {
            Button(
                onClick = onRequest,
                shape = RoundedCornerShape(ResonanceRadii.sm),
            ) {
                Text(stringResource(R.string.settings_enable_notifications))
            }
        }
    }
}

@Composable
private fun AboutSection(
    updateState: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallPermissionNeeded: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val colors = Resonance.colors
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg)) {
        ResonanceGroup {
            DetailValueRow(
                label = stringResource(R.string.settings_version),
                value = BuildConfig.VERSION_NAME,
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            Box(modifier = Modifier.padding(ResonanceSpacing.lg)) {
                UpdateSection(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onDownloadUpdate = onDownloadUpdate,
                    onInstall = { file ->
                        when (val result = AppUpdater.launchInstaller(context, file)) {
                            is InstallLaunchResult.Started -> onInstallPermissionNeeded(false)
                            is InstallLaunchResult.NeedsPermission -> {
                                onInstallPermissionNeeded(true)
                                runCatching { context.startActivity(result.settingsIntent) }
                            }
                            is InstallLaunchResult.Failed -> Unit
                        }
                    },
                    onOpenRelease = { url -> openLink(context, url) },
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_about_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
            modifier = Modifier.padding(horizontal = ResonanceSpacing.xs),
        )

        ResonanceGroup {
            ActionRow(
                icon = ResonanceIcons.external,
                title = stringResource(R.string.settings_source_repository),
                onClick = { openLink(context, REPOSITORY_URL) },
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            ActionRow(
                icon = ResonanceIcons.external,
                title = stringResource(R.string.settings_release_notes),
                onClick = { openLink(context, RELEASES_URL) },
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            ActionRow(
                icon = ResonanceIcons.info,
                title = stringResource(R.string.settings_licenses),
                onClick = { openLink(context, LICENSES_URL) },
            )
        }
    }
}

@Composable
private fun DiagnosticsSection(nativeStatus: CoreStatus) {
    val colors = Resonance.colors
    val statusText = when (nativeStatus.state) {
        CoreState.NotStarted,
        CoreState.Initializing -> stringResource(R.string.settings_native_loading)
        CoreState.Ready -> if (nativeStatus.failure != null) {
            stringResource(R.string.settings_native_failed, nativeStatus.failure.message)
        } else {
            stringResource(R.string.settings_native_ready)
        }
        is CoreState.Failed -> stringResource(R.string.settings_native_failed, nativeStatus.state.message)
    }
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.lg)) {
        ResonanceGroup {
            DetailValueRow(
                label = stringResource(R.string.settings_source),
                value = stringResource(R.string.settings_source_value),
            )
            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
            DetailValueRow(
                label = stringResource(R.string.settings_native_status),
                value = statusText,
            )
        }
        SettingsSection(title = stringResource(R.string.settings_limitations)) {
            Column(
                modifier = Modifier.padding(ResonanceSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.settings_limitations_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                )
                Text(
                    text = stringResource(R.string.settings_po_token_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSubtle,
                )
            }
        }
    }
}

@Composable
private fun CacheSizeRow(
    gigabytes: Int,
    onChange: (Int) -> Unit,
) {
    val colors = Resonance.colors
    val range = AppSettings.CACHE_SIZE_GB_RANGE
    val label = stringResource(R.string.settings_cache_size)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.ink,
                )
                Text(
                    text = stringResource(R.string.settings_cache_size_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
            Text(
                text = stringResource(R.string.unit_gb, gigabytes),
                style = TabularNumberStyle,
                color = colors.accent,
            )
        }
        Slider(
            value = gigabytes.toFloat(),
            onValueChange = { value -> onChange(value.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.count() - 2,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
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
                color = if (enabled) colors.ink else colors.inkSubtle,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun SelectionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) colors.accent else colors.ink,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
        }
        if (selected) {
            Icon(
                painter = ResonanceIcons.check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(ResonanceSizes.iconMd),
            )
        }
    }
}

@Composable
private fun ActionRow(
    icon: Painter,
    title: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    accent: Boolean = false,
    destructive: Boolean = false,
) {
    val colors = Resonance.colors
    val tint = when {
        !enabled -> colors.inkSubtle
        destructive -> colors.error
        accent -> colors.accent
        else -> colors.ink
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = if (accent || destructive || !enabled) tint else colors.inkMuted,
            modifier = Modifier.size(ResonanceSizes.iconLg),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = ResonanceIcons.chevronRight,
            contentDescription = null,
            tint = colors.inkSubtle,
            modifier = Modifier.size(ResonanceSizes.iconMd),
        )
    }
}

@Composable
private fun DetailValueRow(
    label: String,
    value: String,
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.lg, vertical = ResonanceSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UpdateSection(
    updateState: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstall: (File) -> Unit,
    onOpenRelease: (String) -> Unit,
) {
    val colors = Resonance.colors
    Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
        when (updateState) {
            AppUpdateState.Idle -> {
                FilledTonalButton(
                    onClick = onCheckForUpdates,
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                ) {
                    Text(stringResource(R.string.settings_check_updates))
                }
            }
            AppUpdateState.Checking -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.settings_checking_updates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted,
                    )
                }
            }
            AppUpdateState.UpToDate -> {
                Text(
                    text = stringResource(R.string.settings_up_to_date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                )
                TextButton(onClick = onCheckForUpdates) {
                    Text(stringResource(R.string.settings_check_updates))
                }
            }
            is AppUpdateState.Available -> {
                Text(
                    text = stringResource(
                        R.string.settings_update_available,
                        updateState.release.version,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.accent,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                    Button(
                        onClick = onDownloadUpdate,
                        shape = RoundedCornerShape(ResonanceRadii.sm),
                    ) {
                        Text(stringResource(R.string.settings_update_download))
                    }
                    if (updateState.release.htmlUrl.isNotBlank()) {
                        TextButton(onClick = { onOpenRelease(updateState.release.htmlUrl) }) {
                            Text(stringResource(R.string.settings_update_open_release))
                        }
                    }
                }
            }
            is AppUpdateState.Downloading -> {
                val percent = (updateState.progress * 100f).toInt().coerceIn(0, 100)
                Text(
                    text = stringResource(R.string.settings_update_downloading, percent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                )
                LinearProgressIndicator(
                    progress = { updateState.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is AppUpdateState.ReadyToInstall -> {
                Text(
                    text = stringResource(
                        if (updateState.permissionNeeded) {
                            R.string.settings_update_permission_needed
                        } else {
                            R.string.settings_update_ready
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                )
                Button(
                    onClick = { onInstall(updateState.file) },
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                ) {
                    Text(stringResource(R.string.settings_update_install))
                }
            }
            is AppUpdateState.Error -> {
                Text(
                    text = stringResource(R.string.settings_update_failed, updateState.message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                    TextButton(onClick = onCheckForUpdates) {
                        Text(stringResource(R.string.settings_check_updates))
                    }
                    if (!updateState.releaseUrl.isNullOrBlank()) {
                        TextButton(onClick = { onOpenRelease(updateState.releaseUrl) }) {
                            Text(stringResource(R.string.settings_update_open_release))
                        }
                    }
                }
            }
        }
    }
}

private fun sessionSkipsSections(session: SessionSnapshot?): Boolean =
    session?.providerCapabilities?.any { it.key == "skip_segments" } == true

private fun sessionMarksAiMusic(session: SessionSnapshot?): Boolean =
    session?.providerCapabilities?.any { it.key == "ai_marks" } == true

private fun sessionSupportsRadio(session: SessionSnapshot?): Boolean =
    session != null && AndroidOperations.supports(session, AndroidOperation.RADIO)

private fun sessionQualities(session: SessionSnapshot?): List<QualityOffer> {
    val capability = session?.providerCapabilities?.firstOrNull { it.key == "qualities" }
        ?: return emptyList()
    val value = capability.typedValue as? CapabilityValue.Qualities ?: return emptyList()
    return value.offers
}

@Composable
private fun qualityLabel(quality: StreamQuality): String = when (quality) {
    StreamQuality.HI_RES -> stringResource(R.string.settings_stream_quality_hi_res)
    StreamQuality.LOSSLESS -> stringResource(R.string.settings_stream_quality_lossless)
    StreamQuality.HIGH -> stringResource(R.string.settings_stream_quality_high)
    StreamQuality.NORMAL -> stringResource(R.string.settings_stream_quality_normal)
    StreamQuality.LOW -> stringResource(R.string.settings_stream_quality_low)
}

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

@Composable
private fun lossyLabel(codec: String, kbps: Int, upTo: Boolean): String = if (upTo) {
    stringResource(R.string.settings_stream_quality_lossy_up_to, codec, kbps)
} else {
    stringResource(R.string.settings_stream_quality_lossy, codec, kbps)
}

@Composable
private fun lyricsSourceLabel(source: LyricsSource): Int = when (source) {
    LyricsSource.YOUTUBE_MUSIC -> R.string.settings_lyrics_source_youtube
    LyricsSource.UNISON -> R.string.settings_lyrics_source_unison
    LyricsSource.APPLE_MUSIC -> R.string.settings_lyrics_source_lrc_red
    LyricsSource.LRCLIB -> R.string.settings_lyrics_source_lrclib
    LyricsSource.KUGOU -> R.string.settings_lyrics_source_kugou
    LyricsSource.NETEASE -> R.string.settings_lyrics_source_netease
}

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

private fun themeLabel(theme: AppTheme): Int = when (theme) {
    AppTheme.SYSTEM -> R.string.settings_theme_system
    AppTheme.LIGHT -> R.string.settings_theme_light
    AppTheme.DARK -> R.string.settings_theme_dark
}

private fun dynamicColorAvailable(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Opens a page in the browser the device has for it. */
internal fun openLink(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
}

private const val REPOSITORY_URL = "https://github.com/backuprp2temp-oss/Synq"
private const val RELEASES_URL = "https://github.com/backuprp2temp-oss/Synq/releases"
private const val LICENSES_URL = "https://github.com/backuprp2temp-oss/Synq/blob/main/docs/THIRD-PARTY.md"

@Composable
private fun ManualCookieDialog(
    cookieHeader: String,
    busy: Boolean,
    onCookieChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onDiscover: () -> Unit,
) {
    val colors = Resonance.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.ink,
        textContentColor = colors.inkMuted,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(ResonanceRadii.group),
        title = {
            Text(
                stringResource(R.string.settings_account_paste_cookie),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm)) {
                Text(
                    text = stringResource(R.string.settings_account_paste_cookie_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = cookieHeader,
                    onValueChange = onCookieChange,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    shape = RoundedCornerShape(ResonanceRadii.sm),
                    colors = sonoraInputColors(),
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.settings_account_cookie_label)) },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDiscover,
                enabled = cookieHeader.isNotBlank() && !busy,
                shape = RoundedCornerShape(ResonanceRadii.sm),
            ) {
                Text(stringResource(R.string.settings_account_find_profiles))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                shape = RoundedCornerShape(ResonanceRadii.sm),
            ) {
                Text(stringResource(R.string.common_cancel), color = colors.inkMuted)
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
    val colors = Resonance.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.ink,
        textContentColor = colors.inkMuted,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(ResonanceRadii.group),
        title = {
            Text(
                stringResource(R.string.settings_account_choose_profile),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs)) {
                accounts.forEach { account ->
                    TextButton(
                        onClick = { onSelect(account) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(account.name, color = colors.ink)
                            account.detail?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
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
