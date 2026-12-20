package org.sonora.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.sonora.app.core.model.LyricsPreferences
import org.sonora.app.core.model.LyricsSource
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.WritingSystem

/**
 * The app's own settings, kept below the app's private directory.
 *
 * The settings live in Android's private preferences, so no other app can read them and they
 * leave with the app. Nothing here is a provider secret: a signed URL, an authorization header
 * and an account cookie never reach this store.
 */
class AppSettings(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES,
        Context.MODE_PRIVATE,
    )

    private val mutableState = MutableStateFlow(
        AppSettingsState(
            theme = AppTheme.fromId(preferences.getString(KEY_THEME, null)),
            dynamicColor = preferences.getBoolean(KEY_DYNAMIC_COLOR, false),
            streamQuality = StreamQuality.fromId(preferences.getString(KEY_STREAM_QUALITY, null)),
            lyrics = readLyrics(),
            language = preferences.getString(KEY_LANGUAGE, null),
            sponsorBlock = preferences.getBoolean(KEY_SPONSOR_BLOCK, false),
            skipAiMusic = preferences.getBoolean(KEY_SKIP_AI_MUSIC, false),
            autoplay = preferences.getBoolean(KEY_AUTOPLAY, true),
            stayAwake = preferences.getBoolean(KEY_STAY_AWAKE, true),
            normalise = preferences.getBoolean(KEY_NORMALISE, false),
            keepTracks = preferences.getBoolean(KEY_KEEP_TRACKS, true),
            cacheSizeGb = preferences.getInt(KEY_CACHE_SIZE_GB, DEFAULT_CACHE_SIZE_GB)
                .coerceIn(CACHE_SIZE_GB_RANGE),
            scrobblePercent = preferences.getInt(KEY_SCROBBLE_PERCENT, DEFAULT_SCROBBLE_PERCENT)
                .coerceIn(SCROBBLE_PERCENT_RANGE),
            scrobbleFullPlay = preferences.getBoolean(KEY_SCROBBLE_FULL_PLAY, true),
            scrobbleSkipProviders = preferences.getStringSet(KEY_SCROBBLE_SKIP_PROVIDERS, null)
                ?.toSet()
                .orEmpty(),
        ),
    )

    /** The settings as they are now. */
    val state: StateFlow<AppSettingsState> = mutableState.asStateFlow()

    /**
     * Chooses the stream level the next source is resolved at.
     *
     * The level is the one the listener asked for, not the one the provider serves: a provider
     * without that level plays the nearest one it has.
     */
    fun setStreamQuality(quality: StreamQuality?) {
        preferences.edit().apply {
            if (quality == null) remove(KEY_STREAM_QUALITY) else putString(KEY_STREAM_QUALITY, quality.id)
        }.apply()
        mutableState.value = mutableState.value.copy(streamQuality = quality)
    }

    /** Chooses the theme the app draws itself in. */
    fun setTheme(theme: AppTheme) {
        preferences.edit().putString(KEY_THEME, theme.id).apply()
        mutableState.value = mutableState.value.copy(theme = theme)
    }

    /**
     * Chooses whether the app takes its colours from the wallpaper.
     *
     * Android only offers those colours from version 12, so the app falls back to its own
     * colours on an older one.
     */
    fun setDynamicColor(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        mutableState.value = mutableState.value.copy(dynamicColor = enabled)
    }

    /** Chooses the lyrics settings the next lookup is made with. */
    fun setLyrics(lyrics: LyricsPreferences) {
        preferences.edit().apply {
            putBoolean(KEY_LYRICS_ENABLED, lyrics.enabled)
            putBoolean(KEY_LYRICS_WORD_SYNCED_FIRST, lyrics.wordSyncedFirst)
            putBoolean(KEY_LYRICS_ROMANIZED, lyrics.romanized)
            putStringSet(KEY_LYRICS_SCRIPTS, lyrics.scripts.map { system -> system.id }.toSet())
            putString(KEY_LYRICS_ORDER, lyrics.order.joinToString(",") { source -> source.id })
            putStringSet(KEY_LYRICS_SOURCES, lyrics.enabledSources.map { source -> source.id }.toSet())
        }.apply()
        mutableState.value = mutableState.value.copy(lyrics = lyrics)
    }

    /**
     * Chooses whether the sections of a song that are not music are skipped.
     *
     * The sections come from the provider, so a provider that marks none plays as it is.
     */
    fun setSponsorBlock(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_SPONSOR_BLOCK, enabled).apply()
        mutableState.value = mutableState.value.copy(sponsorBlock = enabled)
    }

    /**
     * Chooses whether the songs the provider marks as made by AI are left out of the queue.
     *
     * The marks come from the provider, so a provider that marks none plays as it is.
     */
    fun setSkipAiMusic(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_SKIP_AI_MUSIC, enabled).apply()
        mutableState.value = mutableState.value.copy(skipAiMusic = enabled)
    }

    /**
     * Chooses whether similar tracks are queued automatically when the queue runs low.
     *
     * The suggestions come from the active provider's track radio, so a provider without radio
     * plays only what the listener queued. Repeat all also pauses suggestions so the queue can
     * loop back to its start.
     */
    fun setAutoplay(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_AUTOPLAY, enabled).apply()
        mutableState.value = mutableState.value.copy(autoplay = enabled)
    }

    /**
     * Chooses whether the display stays on while the music plays.
     *
     * The music itself keeps the app alive through its foreground service, so the setting is
     * about the display: it stays on while the now playing screen is open.
     */
    fun setStayAwake(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_STAY_AWAKE, enabled).apply()
        mutableState.value = mutableState.value.copy(stayAwake = enabled)
    }

    /**
     * Chooses whether every song plays at the same loudness.
     *
     * The provider says how loud a song is, and the core says what gain that takes, so a song
     * from one service plays as loud as a song from another. A provider that says nothing about
     * its loudness plays as it is.
     */
    fun setNormalise(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_NORMALISE, enabled).apply()
        mutableState.value = mutableState.value.copy(normalise = enabled)
    }

    /**
     * Chooses whether the songs the listener plays are kept on the device.
     *
     * A song that is kept is played again without downloading it, which saves the data of a
     * song played twice. The songs are kept below the app's own directory, so no other app
     * can read them.
     */
    fun setKeepTracks(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_KEEP_TRACKS, enabled).apply()
        mutableState.value = mutableState.value.copy(keepTracks = enabled)
    }

    /**
     * Chooses how much space the songs that are kept may take.
     *
     * The limit is given in gigabytes, as the desktop gives it, and the songs played longest
     * ago make room first when the cache is full.
     */
    fun setCacheSizeGb(gigabytes: Int) {
        val size = gigabytes.coerceIn(CACHE_SIZE_GB_RANGE)
        preferences.edit().putInt(KEY_CACHE_SIZE_GB, size).apply()
        mutableState.value = mutableState.value.copy(cacheSizeGb = size)
    }

    /**
     * Chooses the language the app draws itself in.
     *
     * A null language means the language of the device.
     */
    fun setLanguage(language: String?) {
        preferences.edit().apply {
            if (language == null) remove(KEY_LANGUAGE) else putString(KEY_LANGUAGE, language)
        }.apply()
        mutableState.value = mutableState.value.copy(language = language)
    }

    /**
     * Chooses how much of a song has to play before it counts as a listen.
     *
     * The percent is held within the range every scrobbling service accepts, so the rule can
     * only be made stricter than Last.fm's own.
     */
    fun setScrobblePercent(percent: Int) {
        val share = percent.coerceIn(SCROBBLE_PERCENT_RANGE)
        preferences.edit().putInt(KEY_SCROBBLE_PERCENT, share).apply()
        mutableState.value = mutableState.value.copy(scrobblePercent = share)
    }

    /**
     * Chooses whether four minutes of listening count however long the song is.
     *
     * Every scrobbling service follows this rule, so it is on unless the listener turns it
     * off.
     */
    fun setScrobbleFullPlay(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_SCROBBLE_FULL_PLAY, enabled).apply()
        mutableState.value = mutableState.value.copy(scrobbleFullPlay = enabled)
    }

    /**
     * Chooses the providers whose plays stay out of the linked scrobbling services.
     *
     * A provider that scrobbles to Last.fm on its own would count every listen twice, so its
     * plays can be kept out of the linked services. The provider still hears about them.
     */
    fun setScrobbleSkipProviders(providers: Set<String>) {
        preferences.edit().putStringSet(KEY_SCROBBLE_SKIP_PROVIDERS, providers).apply()
        mutableState.value = mutableState.value.copy(scrobbleSkipProviders = providers)
    }

    /** Reads the lyrics settings the listener chose. */
    private fun readLyrics(): LyricsPreferences {
        val storedOrder = preferences.getString(KEY_LYRICS_ORDER, null)
            ?.split(",")
            ?.mapNotNull { id -> LyricsSource.entries.firstOrNull { source -> source.id == id } }
            ?: LyricsSource.DEFAULT_ORDER
        val order = LyricsPreferences.orderOf(storedOrder)
        val storedSources = preferences.getStringSet(KEY_LYRICS_SOURCES, null)
        val scripts = preferences.getStringSet(KEY_LYRICS_SCRIPTS, null)
            ?.mapNotNull { id -> WritingSystem.fromId(id) }
            ?.toSet()
            ?: WritingSystem.DEFAULT
        return LyricsPreferences(
            enabled = preferences.getBoolean(KEY_LYRICS_ENABLED, true),
            wordSyncedFirst = preferences.getBoolean(KEY_LYRICS_WORD_SYNCED_FIRST, true),
            romanized = preferences.getBoolean(KEY_LYRICS_ROMANIZED, false),
            scripts = scripts,
            order = order,
            enabledSources = storedSources
                ?.mapNotNull { id -> LyricsSource.entries.firstOrNull { source -> source.id == id } }
                ?.toSet()
                ?: LyricsSource.DEFAULT_ENABLED,
        )
    }

    companion object {
        /** The preferences file the settings live in. */
        const val PREFERENCES = "sonora_settings"

        /** The key the chosen language is kept under. */
        const val KEY_LANGUAGE = "language"

        /** The key the chosen stream level is kept under. */
        const val KEY_STREAM_QUALITY = "stream_quality"

        /** The key the chosen theme is kept under. */
        const val KEY_THEME = "theme"

        /** The key the wallpaper colours are kept under. */
        const val KEY_DYNAMIC_COLOR = "dynamic_color"

        /** The key that says whether lyrics are looked up at all. */
        const val KEY_LYRICS_ENABLED = "lyrics_enabled"

        /** The key that says whether word-timed sheets come first. */
        const val KEY_LYRICS_WORD_SYNCED_FIRST = "lyrics_word_synced_first"

        /** The key that says whether the sheets are romanized. */
        const val KEY_LYRICS_ROMANIZED = "lyrics_romanized"

        /** The key the romanized writing systems are kept under. */
        const val KEY_LYRICS_SCRIPTS = "lyrics_scripts"

        /** The key the order of the sources is kept under. */
        const val KEY_LYRICS_ORDER = "lyrics_order"

        /** The key the sources the listener wants asked are kept under. */
        const val KEY_LYRICS_SOURCES = "lyrics_sources"

        /** The key that says whether the sections that are not music are skipped. */
        const val KEY_SPONSOR_BLOCK = "sponsor_block"

        /** The key that says whether the songs made by AI are left out of the queue. */
        const val KEY_SKIP_AI_MUSIC = "skip_ai_music"

        /** The key that says whether similar tracks follow the queue automatically. */
        const val KEY_AUTOPLAY = "autoplay"

        /** The key that says whether the display stays on while the music plays. */
        const val KEY_STAY_AWAKE = "stay_awake"

        /** The key that says whether every song plays at the same loudness. */
        const val KEY_NORMALISE = "normalise"

        /** The key that says whether the songs that are played are kept on the device. */
        const val KEY_KEEP_TRACKS = "keep_tracks"

        /** The key that says how much space the songs that are kept may take. */
        const val KEY_CACHE_SIZE_GB = "cache_size_gb"

        /** The space the songs that are kept may take when the listener has not chosen. */
        const val DEFAULT_CACHE_SIZE_GB = 2

        /** The space the songs that are kept may take, at its smallest and its largest. */
        val CACHE_SIZE_GB_RANGE = 1..64

        /** The key the percent of a song that has to play is kept under. */
        const val KEY_SCROBBLE_PERCENT = "scrobble_percent"

        /** The key that says whether four minutes of listening count. */
        const val KEY_SCROBBLE_FULL_PLAY = "scrobble_full_play"

        /** The key the providers whose plays stay out of the scrobbling services are kept under. */
        const val KEY_SCROBBLE_SKIP_PROVIDERS = "scrobble_skip_providers"

        /** The share of a song that has to play when the listener has not chosen. */
        const val DEFAULT_SCROBBLE_PERCENT = 50

        /** The shares of a song a listener may ask to hear, as every service accepts them. */
        val SCROBBLE_PERCENT_RANGE = 50..100
    }
}

/** The app's own settings, as they are now. */
data class AppSettingsState(
    /** The theme the app draws itself in. */
    val theme: AppTheme = AppTheme.SYSTEM,
    /** Whether the app takes its colours from the wallpaper. */
    val dynamicColor: Boolean = false,
    /** The stream level the listener chose, or null when they have not chosen one. */
    val streamQuality: StreamQuality? = null,
    /** The lyrics settings the listener chose. */
    val lyrics: LyricsPreferences = LyricsPreferences(),
    /** Whether the sections of a song that are not music are skipped. */
    val sponsorBlock: Boolean = false,
    /** Whether the songs the provider marks as made by AI are left out of the queue. */
    val skipAiMusic: Boolean = false,
    /** Whether similar tracks are queued automatically when the queue runs low. */
    val autoplay: Boolean = true,
    /** Whether the display stays on while the music plays. */
    val stayAwake: Boolean = true,
    /** Whether every song plays at the same loudness. */
    val normalise: Boolean = false,
    /** Whether the songs that are played are kept on the device. */
    val keepTracks: Boolean = true,
    /** How much space the songs that are kept may take, in gigabytes. */
    val cacheSizeGb: Int = AppSettings.DEFAULT_CACHE_SIZE_GB,
    /** How much of a song has to play before it counts as a listen, in percent. */
    val scrobblePercent: Int = AppSettings.DEFAULT_SCROBBLE_PERCENT,
    /** Whether four minutes of listening count however long the song is. */
    val scrobbleFullPlay: Boolean = true,
    /** The providers whose plays stay out of the linked scrobbling services. */
    val scrobbleSkipProviders: Set<String> = emptySet(),
    /** The language the app draws itself in, or null when it follows the device. */
    val language: String? = null,
)

/** The themes the app draws itself in. */
enum class AppTheme(val id: String) {
    /** The theme the device's own setting asks for. */
    SYSTEM("system"),

    /** The light theme. */
    LIGHT("light"),

    /** The dark theme. */
    DARK("dark"),
    ;

    companion object {
        /** Returns the theme named by [id], or the device's own when the name is unknown. */
        fun fromId(id: String?): AppTheme = entries.firstOrNull { theme ->
            theme.id == id
        } ?: SYSTEM
    }
}
