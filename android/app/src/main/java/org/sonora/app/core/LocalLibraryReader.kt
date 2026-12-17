package org.sonora.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.sonora.app.core.model.LocalLibrary

/**
 * The listener's own music, read from the platform's media index.
 *
 * The songs are shaped by the native core, which keeps them beside the provider session, so
 * the library, the search and the player all read the same rows.
 */
class LocalLibraryReader(
    context: Context,
    private val coreClient: SonoraCoreClient,
) {
    private val appContext = context.applicationContext
    private val mediaStore = MediaStoreLibrary(appContext)
    private val mutableState = MutableStateFlow(LocalLibrary())

    /** The songs the device holds, as the native core keeps them. */
    val state: StateFlow<LocalLibrary> = mutableState.asStateFlow()

    /** Whether the app may read the songs on the device. */
    fun allowed(): Boolean = LocalAudioPermission.granted(appContext)

    /**
     * Reads the platform's media index and hands the songs to the native core.
     *
     * The scan is skipped when the app may not read the songs, so a missing permission is
     * not a failure: the listener grants it in Settings when they want their own music.
     */
    suspend fun scan(): LocalLibrary {
        if (!allowed()) return mutableState.value
        val songs = mediaStore.scan()
        val library = coreClient.setLocalLibrary(songs)
        mutableState.value = library
        return library
    }
}
