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

    /** Returns every provider and account the app knows about. */
    @JvmStatic
    external fun nativeProviders(): String

    /**
     * Validates one provider account without changing the active provider session.
     *
     * The provider names the family and the payload carries the credential the app keeps
     * encrypted, which is the provider's own.
     */
    @JvmStatic
    external fun nativePrepareAccountSession(provider: String, payload: String): String

    /** Starts a Tidal sign-in and answers with the code and the address it is approved at. */
    @JvmStatic
    external fun nativeStartTidalSignIn(): String

    /** Answers where the Tidal sign-in stands. */
    @JvmStatic
    external fun nativeTidalSignInStatus(): String

    /** Leaves the Tidal sign-in, which lets the code the listener never approved expire. */
    @JvmStatic
    external fun nativeDiscardTidalSignIn(): String

    /** Returns the credential one provider's session holds now. */
    @JvmStatic
    external fun nativeAccountCredential(provider: String): String

    /** Starts a Plex sign-in and answers with the pin and the address it is approved at. */
    @JvmStatic
    external fun nativeStartPlexSignIn(device: String): String
    /** Answers where the Plex sign-in stands. */
    @JvmStatic
    external fun nativePlexSignInStatus(): String

    /** Chooses the server the Plex account is read from. */
    @JvmStatic
    external fun nativeChoosePlexServer(id: String): String

    /** Chooses the music library the Plex account shows. */
    @JvmStatic
    external fun nativeChoosePlexSection(key: String): String

    /** Makes the prepared account active after Android persists its credential. */
    @JvmStatic
    external fun nativeCommitAccountSession(provider: String): String

    /** Drops a prepared account session without changing the active provider session. */
    @JvmStatic
    external fun nativeDiscardPreparedAccountSession(provider: String): String

    /** Signs out of a provider account and returns to the guest session. */
    @JvmStatic
    external fun nativeSignOutAccount(provider: String): String

    /** Searches the selected provider's catalog. */
    @JvmStatic
    external fun nativeSearch(query: String): String

    /** Reads the sections of one track that are not music, such as a sponsor read. */
    @JvmStatic
    external fun nativeSkipSegments(trackId: String): String

    /** Reads which of the given songs the provider marks as made by AI. */
    @JvmStatic
    external fun nativeAiMarkedTracks(tracks: String): String

    /** Asks the selected provider what it suggests for a typed query. */
    @JvmStatic
    external fun nativeSuggest(query: String): String

    /** Reads the hits the listener chose out of earlier searches. */
    @JvmStatic
    external fun nativeSearchHistory(): String

    /** Files a chosen search hit at the top of the search history. */
    @JvmStatic
    external fun nativeRememberSearchHit(hit: String): String

    /** Drops a search hit from the search history. */
    @JvmStatic
    external fun nativeForgetSearchHit(key: String): String

    /** Loads the selected provider's home feed. */
    @JvmStatic
    external fun nativeHome(): String

    /** Loads the selected provider's saved library. */
    @JvmStatic
    external fun nativeLibrary(): String

    /**
     * Takes the listener's own music from the platform's media index.
     *
     * The songs are shaped into Sonora tracks, releases and artists, and kept beside the
     * provider session, so the library, the search and the player all read the same rows.
     */
    @JvmStatic
    external fun nativeSetLocalLibrary(songs: String): String

    /** Loads the selected provider's browse categories. */
    @JvmStatic
    external fun nativeGenres(): String

    /** Loads one browse category and its shelves. */
    @JvmStatic
    external fun nativeGenre(id: String): String

    /** Loads one shelf of the provider's home feed in full. */
    @JvmStatic
    external fun nativeShelf(name: String): String

    /** Loads the page of what the provider's editors picked as new. */
    @JvmStatic
    external fun nativeEditorsPicks(): String

    /** Loads a playlist and its tracks. */
    @JvmStatic
    external fun nativePlaylist(id: String): String

    /** Loads an album and its tracks. */
    @JvmStatic
    external fun nativeAlbum(id: String): String

    /** Loads the releases a page lists as related, and the artists similar to the one on it. */
    @JvmStatic
    external fun nativeAlbumCatalogue(id: String, artistId: String): String

    /** Loads an artist, their top tracks, and selected releases. */
    @JvmStatic
    external fun nativeArtist(id: String): String

    /** Loads the rest of an artist page: releases, songs, appearances and playlists. */
    @JvmStatic
    external fun nativeArtistCatalogue(id: String): String

    /** Loads one song with its description, counts and credits. */
    @JvmStatic
    external fun nativeTrack(id: String): String

    /** Reads the comments listeners left on one song. */
    @JvmStatic
    external fun nativeSongComments(id: String): String

    /** Likes a comment on one song, or takes the like back. */
    @JvmStatic
    external fun nativeSetCommentLiked(trackId: String, commentId: String, liked: Boolean): String

    /** Writes a comment on one song, or answers another one. */
    @JvmStatic
    external fun nativePostComment(trackId: String, post: String): String

    /** Deletes a comment the listener wrote on one song. */
    @JvmStatic
    external fun nativeDeleteComment(trackId: String, commentId: String): String

    /**
     * Looks up a public cover for one song by name.
     *
     * The names of the song cross the boundary, since a song of the listener's own files is
     * no provider's song and the core cannot ask one about it.
     */
    @JvmStatic
    external fun nativeFindPublicCover(query: String): String

    /**
     * Uploads a picture to the cover server and answers the public address it is kept at.
     *
     * The picture is a file of the app's own, since Android reads a picked picture into the
     * app's private directory before the core sees it.
     */
    @JvmStatic
    external fun nativeUploadPublicCover(path: String, server: String): String

    /** Reads the lyrics of one song from every source that answers. */
    @JvmStatic
    external fun nativeLyrics(id: String, request: String): String

    /** Reads the radio of one song from the selected provider. */
    @JvmStatic
    external fun nativeTrackRadio(trackId: String, request: String): String

    /** Reads the radio of one collection from the selected provider. */
    @JvmStatic
    external fun nativeCollectionRadio(seed: String, id: String, request: String): String

    /** Saves or unsaves one song in the selected provider's library. */
    @JvmStatic
    external fun nativeSetTrackSaved(trackId: String, saved: Boolean): String

    /** Saves or unsaves one release in the selected provider's library. */
    @JvmStatic
    external fun nativeSetAlbumSaved(albumId: String, saved: Boolean): String

    /** Saves or unsaves one artist in the selected provider's library. */
    @JvmStatic
    external fun nativeSetArtistSaved(artistId: String, saved: Boolean): String

    /** Creates a playlist in the selected provider's library and answers its id. */
    @JvmStatic
    external fun nativeCreatePlaylist(name: String): String

    /** Renames a playlist in the selected provider's library. */
    @JvmStatic
    external fun nativeRenamePlaylist(playlistId: String, name: String): String

    /** Deletes a playlist from the selected provider's library. */
    @JvmStatic
    external fun nativeDeletePlaylist(playlistId: String): String

    /** Saves or unsaves a playlist in the selected provider's library. */
    @JvmStatic
    external fun nativeSetPlaylistSaved(playlistId: String, saved: Boolean): String

    /** Adds one song to a playlist in the selected provider's library. */
    @JvmStatic
    external fun nativeAddTrackToPlaylist(playlistId: String, trackId: String): String

    /** Removes one song from a playlist in the selected provider's library. */
    @JvmStatic
    external fun nativeRemoveTrackFromPlaylist(playlistId: String, trackId: String): String

    /** Puts a playlist's songs in the order the listener chose. */
    @JvmStatic
    external fun nativeReorderPlaylist(request: String): String

    /** Makes a playlist public or private. */
    @JvmStatic
    external fun nativeSetPlaylistPublic(playlistId: String, public: Boolean): String

    /**
     * Changes the cover of a playlist, and renames it when a name is given.
     *
     * The picture crosses the boundary as bytes, since a cover is a picture and not a word.
     * A missing picture asks the provider to put its own cover back.
     */
    @JvmStatic
    external fun nativeEditPlaylistAppearance(
        playlistId: String,
        name: String?,
        image: ByteArray?,
    ): String

    /** Reads the folders the listener files playlists into, and the playlists in them. */
    @JvmStatic
    external fun nativePlaylistOutline(): String

    /**
     * Makes an empty playlist folder, and answers its id.
     *
     * The folder goes inside the parent the app names, or at the top level when there is none.
     */
    @JvmStatic
    external fun nativeCreatePlaylistFolder(name: String, parent: String?): String

    /** Renames a playlist folder. */
    @JvmStatic
    external fun nativeRenamePlaylistFolder(folder: String, name: String): String

    /** Deletes a playlist folder. */
    @JvmStatic
    external fun nativeDeletePlaylistFolder(folder: String): String

    /**
     * Moves a playlist or a folder into a folder, or back to the top level.
     *
     * The kind says what moves, since a playlist and a folder are told apart by the provider.
     */
    @JvmStatic
    external fun nativeMoveToFolder(kind: String, entry: String, folder: String?): String

    /** Reads the internet radio stations the provider keeps. */
    @JvmStatic
    external fun nativeRadioStations(): String

    /** Adds a station to the provider's own list. */
    @JvmStatic
    external fun nativeAddRadioStation(draft: String): String

    /** Changes a station the provider keeps. */
    @JvmStatic
    external fun nativeEditRadioStation(id: String, draft: String): String

    /** Takes a station out of the provider's own list. */
    @JvmStatic
    external fun nativeRemoveRadioStation(id: String): String

    /**
     * Reads the stations of a list another player wrote.
     *
     * The list is an `.m3u` or a `.pls` file, and the parser is the one the desktop reads those
     * with, so a list written for another player lists the same stations here.
     */
    @JvmStatic
    external fun nativeStationList(text: String): String

    /** Reads one playlist's smart rules. */
    @JvmStatic
    external fun nativeSmartPlaylist(playlistId: String): String

    /** Creates a smart playlist from the rules the app wrote. */
    @JvmStatic
    external fun nativeCreateSmartPlaylist(name: String, rules: String): String

    /** Saves the fields of an owned smart playlist. */
    @JvmStatic
    external fun nativeUpdateSmartPlaylist(playlistId: String, update: String): String

    /** The fields and operators the provider's smart playlists take. */
    @JvmStatic
    external fun nativeSmartVocabulary(): String

    /** Reads the rows the provider keeps pins of its own for. */
    @JvmStatic
    external fun nativePinTargets(): String

    /**
     * Changes one pin in the provider's own list.
     *
     * The kind says what is pinned, since a playlist and an album are told apart by the
     * provider.
     */
    @JvmStatic
    external fun nativeSetPinned(kind: String, id: String, pinned: Boolean): String

    /** Reads the songs the listener played recently. */
    @JvmStatic
    external fun nativeRecentlyPlayed(): String

    /** Reads the listening history: the plays made here and the provider's own plays. */
    @JvmStatic
    external fun nativeHistory(): String

    /** Records a play made on this device. */
    @JvmStatic
    external fun nativeRecordPlay(track: String): String

    /** Removes one play from the listening history. */
    @JvmStatic
    external fun nativeRemovePlay(trackId: String, playedAt: Long): String

    /** Puts a removed play back into the listening history. */
    @JvmStatic
    external fun nativeRestorePlay(token: String): String

    /** Deletes every play of the account. */
    @JvmStatic
    external fun nativeClearHistory(): String

    /** Every scrobbling service the app offers, with the account it holds. */
    @JvmStatic
    external fun nativeScrobbleServices(): String

    /**
     * Links one scrobbling service with what the listener typed.
     *
     * The secret is the service's own, so it crosses the boundary as the text the app keeps
     * encrypted beside its own settings.
     */
    @JvmStatic
    external fun nativeConnectScrobble(service: String, secret: String): String

    /** Starts the approval a browser-based scrobbling link needs. */
    @JvmStatic
    external fun nativeBeginScrobbleLink(service: String, secret: String): String

    /** Answers where a browser-based scrobbling link stands. */
    @JvmStatic
    external fun nativeScrobbleLinkStatus(service: String): String

    /** Gives up a browser-based scrobbling link. */
    @JvmStatic
    external fun nativeCancelScrobbleLink(service: String): String

    /** Takes an account the app kept and starts serving the service with it. */
    @JvmStatic
    external fun nativeSetScrobbleAccount(service: String, account: String): String

    /** Forgets one scrobbling service's account and the listens still waiting for it. */
    @JvmStatic
    external fun nativeForgetScrobbleAccount(service: String): String

    /** Turns submissions to one scrobbling service on or off. */
    @JvmStatic
    external fun nativeSetScrobblingEnabled(service: String, enabled: Boolean): String

    /** Chooses how much of a song has to play before it counts as a listen. */
    @JvmStatic
    external fun nativeSetScrobbleThreshold(percent: Int, fullPlay: Boolean): String

    /** Applies what the player says about the song in hand. */
    @JvmStatic
    external fun nativeScrobbleEvent(event: String): String

    /** Resolves the playable stream URL and native HTTP headers for a track. */
    @JvmStatic
    external fun nativeStreamSource(trackId: String, quality: String): String

    /**
     * The gain a track of this loudness plays at.
     *
     * A peak that is not a positive number means the source did not say how loud the track peaks.
     */
    @JvmStatic
    external fun nativeLoudnessGain(lufs: Double, peak: Double, normalise: Boolean): Double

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

    /** Returns every track id the listener reposted on the active provider. */
    @JvmStatic
    external fun nativeRepostedTracks(): String

    /** Reposts a track to the listener's followers, or takes the repost back. */
    @JvmStatic
    external fun nativeSetReposted(trackId: String, reposted: Boolean): String

    /** Finds every song on the active provider matching an ISRC code. */
    @JvmStatic
    external fun nativeTracksByIsrc(isrc: String): String

    /** Reads a user's public profile and playlists from the active provider. */
    @JvmStatic
    external fun nativeUserProfile(userId: String): String

    /** Reads recent releases from followed artists on the active provider. */
    @JvmStatic
    external fun nativeNewReleases(days: Long, appearances: Boolean): String

    /** Resolves a shared or deep link to a provider destination. */
    @JvmStatic
    external fun nativeResolveLink(link: String): String

    /** Returns the active Sonora Session snapshot. */
    @JvmStatic
    external fun nativeSessionStatus(): String

    /** Opens a new Sonora Session as host. */
    @JvmStatic
    external fun nativeSessionCreate(server: String, name: String, provider: String): String

    /** Joins an existing Sonora Session by room code. */
    @JvmStatic
    external fun nativeSessionJoin(
        server: String,
        code: String,
        name: String,
        provider: String,
    ): String

    /** Leaves the active Sonora Session. */
    @JvmStatic
    external fun nativeSessionLeave(): String

    /** Removes a member from the hosted Sonora Session. */
    @JvmStatic
    external fun nativeSessionKick(memberId: String): String

    /** Publishes playback state and upcoming queue to the active Sonora Session. */
    @JvmStatic
    external fun nativeSessionPublish(stateJson: String): String

    /** Returns remote-control status and discovered devices for the active provider. */
    @JvmStatic
    external fun nativeRemoteStatus(): String

    /** Enables or disables remote-control discovery on the active provider. */
    @JvmStatic
    external fun nativeRemoteSetEnabled(enabled: Boolean): String

    /** Transfers playback to another controllable device on the active provider. */
    @JvmStatic
    external fun nativeRemoteTransfer(deviceId: String): String

    /** Sends a transport control command to another controllable device. */
    @JvmStatic
    external fun nativeRemoteControl(deviceId: String, action: String, value: Double): String

    /** Starts a provider-native Jam (e.g. Spotify Jam). */
    @JvmStatic
    external fun nativeRemoteStartJam(): String

    /** Joins a provider-native Jam by invite link. */
    @JvmStatic
    external fun nativeRemoteJoinJam(link: String): String

    /** Leaves or ends the active provider-native Jam. */
    @JvmStatic
    external fun nativeRemoteLeaveJam(): String

    /** Removes a member from a hosted provider-native Jam. */
    @JvmStatic
    external fun nativeRemoteKickJam(memberId: String): String

    internal fun requireNativeLibrary() {
        libraryLoadFailure?.let { failure ->
            throw SonoraCoreException(
                "libsonora_android.so is not packaged: ${failure.message.orEmpty()}",
                failure,
            )
        }
    }
}
