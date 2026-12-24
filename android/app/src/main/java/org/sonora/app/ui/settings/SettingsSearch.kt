package org.sonora.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.ui.components.ResonanceEyebrow
import org.sonora.app.ui.components.ResonanceGroup
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing

/**
 * The sections the settings tree is made of.
 *
 * Each entry maps directly to its focused sub-page in [SettingsScreen], and search jumps
 * straight into the right section.
 */
enum class SettingsCard(val title: Int) {
    /** The account the app plays with. */
    ACCOUNT(R.string.settings_account),

    /** The native bridge and the music source in use. */
    STATUS(R.string.settings_native_status),

    /** How the music plays. */
    PLAYBACK(R.string.settings_playback),

    /** The music on the device. */
    LOCAL_FILES(R.string.settings_local_files),

    /** The songs the listener downloaded. */
    DOWNLOADS(R.string.settings_downloads),

    /** How the lyrics are found and shown. */
    LYRICS(R.string.settings_lyrics),

    /** The services the listens are sent to. */
    SCROBBLING(R.string.settings_scrobbling),

    /** How the app looks. */
    APPEARANCE(R.string.settings_appearance),

    /** The language the app speaks. */
    LANGUAGE(R.string.settings_language),

    /** The app itself. */
    ABOUT(R.string.settings_about),

    /** The notifications the app asks for. */
    NOTIFICATIONS(R.string.settings_notifications),

    /** What the app cannot do yet. */
    LIMITATIONS(R.string.settings_limitations),
}

/** One setting the search can find. */
data class SettingEntry(val title: Int, val card: SettingsCard)

/** A setting paired with its resolved localized label. */
data class NamedSetting(val entry: SettingEntry, val title: String)

/** Every setting the search can find. */
val SETTINGS: List<SettingEntry> = listOf(
    SettingEntry(R.string.settings_account, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_status, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_switch, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_sign_in, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_sign_out, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_paste_cookie, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_source, SettingsCard.STATUS),
    SettingEntry(R.string.settings_native_status, SettingsCard.STATUS),
    SettingEntry(R.string.settings_diagnostics, SettingsCard.STATUS),
    SettingEntry(R.string.settings_playback, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_stream_quality, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_audio_quality, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_sponsor_block, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_skip_ai_music, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_autoplay, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_stay_awake, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_normalisation, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_keep_tracks, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_cache_size, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_local_files, SettingsCard.LOCAL_FILES),
    SettingEntry(R.string.settings_local_files_allow, SettingsCard.LOCAL_FILES),
    SettingEntry(R.string.settings_local_files_scan, SettingsCard.LOCAL_FILES),
    SettingEntry(R.string.settings_downloads, SettingsCard.DOWNLOADS),
    SettingEntry(R.string.settings_downloads_open, SettingsCard.DOWNLOADS),
    SettingEntry(R.string.settings_downloads_remove, SettingsCard.DOWNLOADS),
    SettingEntry(R.string.settings_lyrics, SettingsCard.LYRICS),
    SettingEntry(R.string.settings_lyrics_enabled, SettingsCard.LYRICS),
    SettingEntry(R.string.settings_lyrics_word_synced_first, SettingsCard.LYRICS),
    SettingEntry(R.string.settings_lyrics_romanized, SettingsCard.LYRICS),
    SettingEntry(R.string.settings_lyrics_writing_systems, SettingsCard.LYRICS),
    SettingEntry(R.string.settings_lyrics_sources, SettingsCard.LYRICS),
    SettingEntry(R.string.settings_scrobbling, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_lastfm, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_librefm, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_listenbrainz, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_maloja, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_tealfm, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_threshold, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_full_play, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_appearance, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_theme_system, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_theme_light, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_theme_dark, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_dynamic_color, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_language, SettingsCard.LANGUAGE),
    SettingEntry(R.string.settings_language_system, SettingsCard.LANGUAGE),
    SettingEntry(R.string.settings_about, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_version, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_check_updates, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_source_repository, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_licenses, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_release_notes, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_notifications, SettingsCard.NOTIFICATIONS),
    SettingEntry(R.string.settings_enable_notifications, SettingsCard.NOTIFICATIONS),
    SettingEntry(R.string.settings_limitations, SettingsCard.LIMITATIONS),
)

/** Filters the settings tree by a case-insensitive substring query. */
class SettingsFilter(
    private val query: String,
    private val settings: List<NamedSetting>,
) {
    /** Whether a search query is active. */
    val searching: Boolean = query.isNotBlank()

    private val needle = query.trim().lowercase()

    /** The settings matching [query], preserving declaration order. */
    val matches: List<NamedSetting> =
        if (searching) {
            settings.filter { setting -> needle in setting.title.lowercase() }
        } else {
            emptyList()
        }
}

/** Pill search input reused for both Settings search and the Language picker. */
@Composable
fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.settings_search),
) {
    val colors = Resonance.colors
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ResonanceRadii.pill),
        placeholder = {
            Text(
                text = placeholder,
                color = colors.inkSubtle,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        colors = sonoraInputColors(),
        leadingIcon = {
            Icon(
                painter = ResonanceIcons.search,
                contentDescription = null,
                tint = colors.inkMuted,
                modifier = Modifier.size(ResonanceSizes.iconMd),
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        painter = ResonanceIcons.close,
                        contentDescription = stringResource(R.string.search_clear),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(ResonanceSizes.iconMd),
                    )
                }
            }
        },
        singleLine = true,
    )
}

/** Grouped search results that jump directly into the matching sub-page. */
@Composable
fun SettingsResults(
    matches: List<NamedSetting>,
    onOpen: (SettingsCard) -> Unit,
    modifier: Modifier = Modifier,
    onOpenEntry: ((SettingEntry) -> Unit)? = null,
) {
    val colors = Resonance.colors
    if (matches.isEmpty()) {
        Text(
            text = stringResource(R.string.settings_search_none),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
            modifier = modifier.padding(vertical = ResonanceSpacing.lg),
        )
        return
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
    ) {
        ResonanceEyebrow(
            text = stringResource(R.string.settings_search_results),
            modifier = Modifier.padding(horizontal = ResonanceSpacing.xs),
        )
        ResonanceGroup {
            matches.forEachIndexed { index, setting ->
                val section = stringResource(setting.entry.card.title)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (onOpenEntry != null) {
                                onOpenEntry(setting.entry)
                            } else {
                                onOpen(setting.entry.card)
                            }
                        }
                        .padding(
                            horizontal = ResonanceSpacing.lg,
                            vertical = ResonanceSpacing.md,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = setting.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.ink,
                        )
                        Text(
                            text = section,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkMuted,
                        )
                    }
                    Icon(
                        painter = ResonanceIcons.chevronRight,
                        contentDescription = null,
                        tint = colors.inkSubtle,
                        modifier = Modifier.size(ResonanceSizes.iconMd),
                    )
                }
                if (index < matches.lastIndex) {
                    SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                }
            }
        }
    }
}

/** Back header displayed at the top of every Settings sub-page. */
@Composable
fun SettingsCardHeader(
    card: SettingsCard,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    titleOverride: String? = null,
) {
    val colors = Resonance.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(ResonanceSizes.touchTarget),
        ) {
            Icon(
                painter = ResonanceIcons.chevronLeft,
                contentDescription = stringResource(R.string.common_back),
                tint = colors.ink,
                modifier = Modifier.size(ResonanceSizes.iconXl),
            )
        }
        Text(
            text = titleOverride ?: stringResource(card.title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.ink,
            modifier = Modifier
                .weight(1f)
                .sonoraHeading(),
        )
    }
}
