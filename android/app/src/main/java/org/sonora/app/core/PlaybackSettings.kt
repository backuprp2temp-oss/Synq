package org.sonora.app.core

import android.content.Context
import org.sonora.app.core.model.StreamQuality

/**
 * The app's own playback settings, kept below the app's private directory.
 *
 * The settings live in Android's private preferences, so no other app can read them and they
 * leave with the app. Nothing here is a provider secret: a signed URL, an authorization header
 * and an account cookie never reach this store.
 */
class PlaybackSettings(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        NAME,
        Context.MODE_PRIVATE,
    )

    /**
     * The stream level the listener chose, or null when they have not chosen one.
     *
     * The level is the one they asked for, not the one the provider serves: a provider without
     * that level plays the nearest one it has.
     */
    var streamQuality: StreamQuality?
        get() = StreamQuality.fromId(preferences.getString(KEY_STREAM_QUALITY, null))
        set(value) {
            preferences.edit().apply {
                if (value == null) remove(KEY_STREAM_QUALITY) else putString(KEY_STREAM_QUALITY, value.id)
            }.apply()
        }

    private companion object {
        /** The preferences file the settings live in. */
        const val NAME = "sonora_playback"

        /** The key the chosen stream level is kept under. */
        const val KEY_STREAM_QUALITY = "stream_quality"
    }
}
