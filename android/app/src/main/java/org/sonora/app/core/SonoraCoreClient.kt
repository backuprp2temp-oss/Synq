package org.sonora.app.core

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.sonora.app.core.model.AlbumDetail
import org.sonora.app.core.model.ArtistDetail
import org.sonora.app.core.model.HomeFeed
import org.sonora.app.core.model.HomeSection
import org.sonora.app.core.model.PlaylistDetail
import org.sonora.app.core.model.SearchResults
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.Track

/** The lifecycle of the native Rust core. */
sealed interface CoreState {
    data object NotStarted : CoreState
    data object Initializing : CoreState
    data object Ready : CoreState
    data class Failed(val message: String) : CoreState
}

/** A snapshot of native-core readiness for the settings screen. */
data class CoreStatus(
    val state: CoreState = CoreState.NotStarted,
    val detail: String? = null,
)

/**
 * The Kotlin boundary around the native bridge.
 *
 * Every native call runs on [ioDispatcher], and every response is decoded from the stable JSON
 * envelope before it reaches the UI.
 */
class SonoraCoreClient(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val appContext = context.applicationContext
    private val initializeMutex = Mutex()
    private val mutableStatus = MutableStateFlow(CoreStatus())

    /** The current native-core status. */
    val status: StateFlow<CoreStatus> = mutableStatus.asStateFlow()

    /** Initializes the Rust core once, using the app's private files directory. */
    suspend fun initialize(): CoreStatus = initializeMutex.withLock {
        when (val current = mutableStatus.value.state) {
            CoreState.Ready -> return@withLock mutableStatus.value
            CoreState.Initializing -> return@withLock mutableStatus.value
            is CoreState.Failed -> return@withLock mutableStatus.value
            CoreState.NotStarted -> Unit
        }

        mutableStatus.value = CoreStatus(CoreState.Initializing)
        try {
            SonoraCore.requireNativeLibrary()
            val raw = withContext(ioDispatcher) {
                SonoraCore.nativeInitialize(appContext.filesDir.absolutePath, appContext)
            }
            val value = CoreJson.envelopeValue(raw)
            val detail = when (value) {
                is JsonPrimitive -> value.contentOrNull
                is JsonObject -> value["message"]?.let { (it as? JsonPrimitive)?.contentOrNull }
                else -> null
            }
            mutableStatus.value = CoreStatus(CoreState.Ready, detail)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message ?: "The native bridge could not be initialized"
            mutableStatus.value = CoreStatus(CoreState.Failed(message))
        }
        mutableStatus.value
    }

    /** Searches the guest catalog and returns every result category. */
    suspend fun search(query: String): SearchResults = call(
        nativeCall = { SonoraCore.nativeSearch(query) },
        serializer = SearchResults.serializer(),
        fallback = { value ->
            if (value is JsonArray) {
                SearchResults(
                    tracks = CoreJson.json.decodeFromJsonElement(
                        ListSerializer(Track.serializer()),
                        value,
                    ),
                )
            } else {
                null
            }
        },
    )

    /** Loads the guest home feed. */
    suspend fun home(): HomeFeed = call(
        nativeCall = { SonoraCore.nativeHome() },
        serializer = HomeFeed.serializer(),
        fallback = { value ->
            if (value is JsonArray) {
                HomeFeed(
                    sections = CoreJson.json.decodeFromJsonElement(
                        ListSerializer(HomeSection.serializer()),
                        value,
                    ),
                )
            } else {
                null
            }
        },
    )

    /** Loads a playlist page. */
    suspend fun playlist(id: String): PlaylistDetail = call(
        nativeCall = { SonoraCore.nativePlaylist(id) },
        serializer = PlaylistDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.playlist.id == null) detail.copy(playlist = detail.playlist.copy(id = id)) else detail
    }

    /** Loads an album page. */
    suspend fun album(id: String): AlbumDetail = call(
        nativeCall = { SonoraCore.nativeAlbum(id) },
        serializer = AlbumDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.album.id == null) detail.copy(album = detail.album.copy(id = id)) else detail
    }

    /** Loads an artist page. */
    suspend fun artist(id: String): ArtistDetail = call(
        nativeCall = { SonoraCore.nativeArtist(id) },
        serializer = ArtistDetail.serializer(),
        fallback = null,
    ).let { detail ->
        if (detail.id == null) detail.copy(id = id) else detail
    }

    /** Resolves the network source and request headers for one track. */
    suspend fun streamSource(trackId: String): StreamSource = call(
        nativeCall = { SonoraCore.nativeStreamSource(trackId) },
        serializer = StreamSource.serializer(),
        fallback = null,
    )

    /** Takes a proof-of-origin binding, if native playback is waiting for one. */
    suspend fun takePoTokenRequest(): String? = withContext(ioDispatcher) {
        try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativeTakePoTokenRequest()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("Cannot read a proof-of-origin request")
        }
    }

    /** Gives a proof-of-origin token to native playback. */
    suspend fun givePoToken(binding: String, token: String) = withContext(ioDispatcher) {
        try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativeGivePoToken(binding, token)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("Cannot give a proof-of-origin token")
        }
    }

    /** Reports a failed proof-of-origin mint to native playback. */
    suspend fun reportPoTokenFailed() = withContext(ioDispatcher) {
        try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativePoTokenFailed()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("Cannot report a failed proof-of-origin token")
        }
    }

    /** Whether native playback already has a token for a binding. */
    suspend fun hasPoToken(binding: String): Boolean = withContext(ioDispatcher) {
        try {
            SonoraCore.requireNativeLibrary()
            SonoraCore.nativeHasPoToken(binding)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("Cannot check a proof-of-origin token")
        }
    }

    private suspend fun <T> call(
        nativeCall: () -> String,
        serializer: DeserializationStrategy<T>,
        fallback: ((kotlinx.serialization.json.JsonElement) -> T?)? = null,
    ): T {
        initialize()
        val state = mutableStatus.value.state
        if (state !is CoreState.Ready) {
            val detail = (state as? CoreState.Failed)?.message
                ?: "The native bridge is not ready"
            throw SonoraCoreException(detail)
        }

        return try {
            val raw = withContext(ioDispatcher) { nativeCall() }
            val value = CoreJson.envelopeValue(raw)
            fallback?.invoke(value) ?: CoreJson.json.decodeFromJsonElement(serializer, value)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            throw error.asCoreException("The native bridge call failed")
        }
    }

    private fun Exception.asCoreException(context: String): SonoraCoreException = when (this) {
        is SonoraCoreException -> this
        else -> SonoraCoreException("$context: ${message ?: this::class.java.simpleName}", this)
    }
}
