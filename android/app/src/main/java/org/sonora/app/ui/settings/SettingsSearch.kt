package org.sonora.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.sonora.app.R
import org.sonora.app.ui.components.sonoraHeading

/**
 * The cards the settings tree is made of.
 *
 * The search names the card a setting lives in, the way the desktop's search names the page
 * a setting sits on.
 */
enum class SettingsCard(val title: Int) {
    /** The account the app plays with. */
    ACCOUNT(R.string.settings_account),

    /** The providers the app can sign in to. */
    PROVIDERS(R.string.settings_providers),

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

/**
 * One setting the search can find.
 *
 * The title is the name the setting shows, and the card is the one it lives in.
 */
data class SettingEntry(val title: Int, val card: SettingsCard)

/**
 * A setting with the name it shows.
 *
 * The name is a string of the app's own language, so the search matches what the listener
 * reads rather than what the catalogue says.
 */
data class NamedSetting(val entry: SettingEntry, val title: String)

/**
 * Every setting the search can find.
 *
 * The list lives in one place, so a setting that joins the tree joins the search with it.
 */
val SETTINGS: List<SettingEntry> = listOf(
    SettingEntry(R.string.settings_account, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_status, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_switch, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_sign_in, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_sign_out, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_account_paste_cookie, SettingsCard.ACCOUNT),
    SettingEntry(R.string.settings_providers, SettingsCard.PROVIDERS),
    SettingEntry(R.string.settings_provider_sign_in_browser, SettingsCard.PROVIDERS),
    SettingEntry(R.string.settings_provider_import_cookies, SettingsCard.PROVIDERS),
    SettingEntry(R.string.settings_server_sign_in, SettingsCard.PROVIDERS),
    SettingEntry(R.string.settings_provider_use_stored, SettingsCard.PROVIDERS),
    SettingEntry(R.string.settings_source, SettingsCard.STATUS),
    SettingEntry(R.string.settings_native_status, SettingsCard.STATUS),
    SettingEntry(R.string.settings_playback, SettingsCard.PLAYBACK),
    SettingEntry(R.string.settings_stream_quality, SettingsCard.PLAYBACK),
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
    SettingEntry(R.string.settings_scrobbling, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_lastfm, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_librefm, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_listenbrainz, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_maloja, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_tealfm, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_threshold, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_scrobbling_full_play, SettingsCard.SCROBBLING),
    SettingEntry(R.string.settings_lyrics_sources, SettingsCard.LYRICS),
    SettingEntry(R.string.settings_appearance, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_theme_system, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_theme_light, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_theme_dark, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_dynamic_color, SettingsCard.APPEARANCE),
    SettingEntry(R.string.settings_language, SettingsCard.LANGUAGE),
    SettingEntry(R.string.settings_language_system, SettingsCard.LANGUAGE),
    SettingEntry(R.string.settings_about, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_version, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_source_repository, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_licenses, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_release_notes, SettingsCard.ABOUT),
    SettingEntry(R.string.settings_notifications, SettingsCard.NOTIFICATIONS),
    SettingEntry(R.string.settings_enable_notifications, SettingsCard.NOTIFICATIONS),
    SettingEntry(R.string.settings_limitations, SettingsCard.LIMITATIONS),
)

/**
 * What a search keeps of the settings tree.
 *
 * An empty query keeps every setting. A query keeps the settings whose name holds it, in
 * the order the tree shows them.
 */
class SettingsFilter(
    /** The words the listener typed. */
    private val query: String,
    /** Every setting with the name it shows. */
    private val settings: List<NamedSetting>,
) {
    /** Whether the filter is looking for something. */
    val searching: Boolean = query.isNotBlank()

    private val needle = query.trim().lowercase()

    /** The settings that answer the query, in the order the tree shows them. */
    val matches: List<NamedSetting> =
        if (searching) {
            settings.filter { setting -> needle in setting.title.lowercase() }
        } else {
            emptyList()
        }
}

/**
 * The field the listener types the name of a setting into.
 *
 * The field is always there, so the settings can be looked for from anywhere in the tree.
 */
@Composable
fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        placeholder = {
            Text(
                text = stringResource(R.string.settings_search),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedBorderColor = MaterialTheme.colorScheme.outline,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedLeadingIconColor = MaterialTheme.colorScheme.onSurface,
            unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = stringResource(R.string.search_clear),
                    )
                }
            }
        },
        singleLine = true,
    )
}

/**
 * The settings that answer a search, each naming the card it lives in.
 *
 * A result opens the card, so the listener lands on the setting rather than on the list of
 * settings that might hold it.
 */
@Composable
fun SettingsResults(
    matches: List<NamedSetting>,
    onOpen: (SettingsCard) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (matches.isEmpty()) {
        Text(
            text = stringResource(R.string.settings_search_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(16.dp),
        )
        return
    }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
                shape = shape,
            )
            .padding(vertical = 8.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_search_results),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .sonoraHeading(),
        )
        matches.forEachIndexed { index, setting ->
            val card = stringResource(setting.entry.card.title)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(setting.entry.card) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = setting.title,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = card,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (index < matches.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                )
            }
        }
    }
}

/**
 * The heading of the card a search opened, with a way back to the results.
 */
@Composable
fun SettingsCardHeader(
    card: SettingsCard,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
            )
        }
        Text(
            text = stringResource(card.title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.sonoraHeading(),
        )
    }
}
