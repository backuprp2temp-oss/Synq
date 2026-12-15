package org.sonora.app.core

import android.content.Context

/**
 * The JNI surface implemented by the Rust `sonora_android` library.
 *
 * The native library is intentionally not a Gradle dependency: release builds place the ABI
 * specific library under `src/main/jniLibs/<abi>/libsonora_android.so`. Keeping this class free of
 * Android dependencies also makes the exact JNI method names easy to audit against Rust.
 */
object SonoraCore {
    private val libraryLoadFailure: Throwable? = runCatching {
        System.loadLibrary("sonora_android")
    }.exceptionOrNull()

    /** Whether the native library was loaded successfully. */
    @JvmStatic
    fun nativeAvailable(): Boolean = libraryLoadFailure == null

    /** Initializes the Rust core with the app's private directories and Android context. */
    @JvmStatic
    external fun nativeInitialize(cacheDir: String, dataDir: String, context: Context): String

    /** Finds the YouTube profiles available in one browser cookie session. */
    @JvmStatic
    external fun nativeDiscoverYouTubeAccounts(cookieHeader: String): String

    /** Validates one selected YouTube profile without changing the active provider session. */
    @JvmStatic
    external fun nativePrepareYouTubeSession(cookieHeader: String, accountId: String): String

    /** Makes the prepared YouTube profile active after Android persists its credential. */
    @JvmStatic
    external fun nativeCommitYouTubeSession(accountId: String): String

    /** Drops a prepared YouTube session without changing the active provider session. */
    @JvmStatic
    external fun nativeDiscardPreparedYouTubeSession(): String

    /** Returns the active provider session for Android's reconciliation path. */
    @JvmStatic
    external fun nativeCurrentSession(): String

    /** Signs out of YouTube and returns to the guest session. */
    @JvmStatic
    external fun nativeSignOutYouTube(): String

    /** Searches the selected provider's catalog. */
    @JvmStatic
    external fun nativeSearch(query: String): String

    /** Loads the selected provider's home feed. */
    @JvmStatic
    external fun nativeHome(): String

    /** Loads the selected provider's saved library. */
    @JvmStatic
    external fun nativeLibrary(): String

    /** Loads the selected provider's browse categories. */
    @JvmStatic
    external fun nativeGenres(): String

    /** Loads one browse category and its shelves. */
    @JvmStatic
    external fun nativeGenre(id: String): String

    /** Loads a playlist and its tracks. */
    @JvmStatic
    external fun nativePlaylist(id: String): String

    /** Loads an album and its tracks. */
    @JvmStatic
    external fun nativeAlbum(id: String): String

    /** Loads an artist, their top tracks, and selected releases. */
    @JvmStatic
    external fun nativeArtist(id: String): String

    /** Resolves the playable stream URL and native HTTP headers for a track. */
    @JvmStatic
    external fun nativeStreamSource(trackId: String): String

    /** Takes the next proof-of-origin binding requested by native playback code. */
    @JvmStatic
    external fun nativeTakePoTokenRequest(): String?

    /** Gives a proof-of-origin token to native playback code. */
    @JvmStatic
    external fun nativeGivePoToken(binding: String, token: String)

    /** Reports that native playback code could not obtain a proof-of-origin token. */
    @JvmStatic
    external fun nativePoTokenFailed()

    /** Whether native playback code already holds a token for a binding. */
    @JvmStatic
    external fun nativeHasPoToken(binding: String): Boolean

    internal fun requireNativeLibrary() {
        libraryLoadFailure?.let { failure ->
            throw SonoraCoreException(
                "libsonora_android.so is not packaged: ${failure.message.orEmpty()}",
                failure,
            )
        }
    }
}
