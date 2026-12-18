package org.sonora.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The public cover the listener chose for a song.
 *
 * A song of the listener's own files, or one from a server that needs an account, has a
 * cover nobody else can fetch. The listener can have one found by name in the public
 * catalogues instead, and that address is kept here, below the app's private directory, so
 * the app shows it and the system controls can fetch it too.
 *
 * Only a cover found by name is kept: an uploaded one lives at the cover server for a few
 * hours only, and an address that dies is worse than none.
 */
class CoverStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES,
        Context.MODE_PRIVATE,
    )

    private val mutableCovers = MutableStateFlow(read())

    /** The public covers the listener chose, by the id of the song. */
    val covers: StateFlow<Map<String, String>> = mutableCovers.asStateFlow()

    /**
     * The public cover of one song, when the listener chose one.
     *
     * The answer is the cover the app shows for the song, and `null` when the provider's own
     * cover is the one to show.
     */
    fun coverOf(trackId: String?): String? = trackId?.let { mutableCovers.value[it] }

    /** Keeps the public cover of one song. */
    fun setCover(trackId: String, cover: String) {
        if (cover.isBlank()) return
        mutableCovers.value = mutableCovers.value + (trackId to cover)
        preferences.edit().putString(key(trackId), cover).apply()
    }

    /**
     * Takes the public cover of one song back, so the provider's own cover is shown again.
     */
    fun clearCover(trackId: String) {
        if (!mutableCovers.value.containsKey(trackId)) return
        mutableCovers.value = mutableCovers.value - trackId
        preferences.edit().remove(key(trackId)).apply()
    }

    /** The covers the listener chose, as they are kept. */
    private fun read(): Map<String, String> = preferences.all
        .filterKeys { key -> key.startsWith(KEY_PREFIX) }
        .mapNotNull { (key, value) ->
            val cover = value as? String ?: return@mapNotNull null
            key.removePrefix(KEY_PREFIX) to cover
        }
        .toMap()

    /** The preferences key one song's cover is kept under. */
    private fun key(trackId: String): String = "$KEY_PREFIX$trackId"

    companion object {
        /** The preferences file the covers live in. */
        const val PREFERENCES = "sonora_covers"

        /** The prefix every song's cover is kept under. */
        private const val KEY_PREFIX = "cover:"
    }
}
