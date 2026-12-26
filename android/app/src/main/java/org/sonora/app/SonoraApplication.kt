package org.sonora.app

import android.app.Application
import android.util.Log
import androidx.media3.common.util.UnstableApi
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.sonora.app.core.AppSettings
import org.sonora.app.core.AppUpdateController
import org.sonora.app.core.CoverStore
import org.sonora.app.core.DownloadManager
import org.sonora.app.core.DownloadStore
import org.sonora.app.core.LocalLibraryReader
import org.sonora.app.core.LocalPlaylistStore
import org.sonora.app.core.PinStore
import org.sonora.app.core.SonoraCoreClient
import org.sonora.app.core.StationStore
import org.sonora.app.playback.PlaybackCache

/** Owns the process-wide native client and starts native initialization early. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class SonoraApplication : Application(), ImageLoaderFactory {
    /** The shared, thread-safe boundary around the Rust core. */
    val coreClient: SonoraCoreClient by lazy { SonoraCoreClient(this) }

    /** The app's own settings, kept below the app's private directory. */
    val appSettings: AppSettings by lazy { AppSettings(this) }

    /** Coordinates automatic launch update checks and manual checks in Settings. */
    val updater: AppUpdateController by lazy { AppUpdateController(this, applicationScope) }

    /** The listener's own list of pinned rows. */
    val pinStore: PinStore by lazy { PinStore(this) }

    /** The internet radio stations the app keeps of its own. */
    val stationStore: StationStore by lazy { StationStore(this) }

    /** Playlists saved locally on this device (supports guest and signed-in imports). */
    val localPlaylistStore: LocalPlaylistStore by lazy { LocalPlaylistStore(this) }

    /**
     * The public cover the listener chose for a song.
     *
     * The store belongs to the app rather than to a screen, so the cover a listener chose on
     * one page is the one every page shows afterwards.
     */
    val coverStore: CoverStore by lazy { CoverStore(this) }

    /** The listener's own music, read from the platform's media index. */
    val localLibrary: LocalLibraryReader by lazy { LocalLibraryReader(this, coreClient) }

    /** The songs the listener downloaded, and the files they are kept in. */
    val downloadStore: DownloadStore by lazy { DownloadStore(this) }

    /**
     * The line of downloads.
     *
     * The line belongs to the app rather than to a screen, so a download the listener asked
     * for keeps going when they leave the page it was asked on.
     */
    val downloads: DownloadManager by lazy {
        DownloadManager(this, coreClient, downloadStore, appSettings, applicationScope)
    }

    /**
     * The songs the listener played, kept on the device.
     *
     * The cache belongs to the app rather than to the playback service, so what the listener
     * chose about the songs that are kept takes effect even while nothing is playing.
     */
    internal val playbackCache: PlaybackCache by lazy { PlaybackCache(this) }

    /**
     * The work that outlives every screen.
     *
     * The scope belongs to the app rather than to a screen, so the work that has to finish
     * still finishes when the screen that asked for it goes away.
     */
    internal val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(cacheDir, "image_cache"))
                .maxSizeBytes(120L * 1024L * 1024L)
                .build()
        }
        .respectCacheHeaders(false)
        .crossfade(false)
        .build()

    override fun onCreate() {
        super.onCreate()
        // Initialize the native core first; secondary background tasks wait until it is ready
        // so cold-start coroutines do not contend on appSettings or initializeMutex.
        applicationScope.launch {
            try {
                coreClient.initialize()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("core", "Native initialization failed on launch", error)
            }
            // Start observing the scrobble threshold only after native init completes.
            applicationScope.launch {
                appSettings.state
                    .map { settings -> settings.scrobblePercent to settings.scrobbleFullPlay }
                    .distinctUntilChanged()
                    .collect { (percent, fullPlay) ->
                        try {
                            coreClient.setScrobbleThreshold(percent, fullPlay)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Log.w("scrobble", "The rule of a listen could not be set", error)
                        }
                    }
            }
            // Let the first frame and Home feed settle before disk cleanup and MediaStore scans.
            applicationScope.launch(Dispatchers.IO) {
                delay(400L)
                try {
                    downloadStore.cleanPartials()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("downloads", "Partial download cleanup failed", error)
                }
                try {
                    appSettings.state.collect { settings ->
                        playbackCache.apply(settings)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("playback", "Playback cache configuration failed", error)
                }
            }
            // The files on the device are read once the native core is ready, so the library
            // holds them beside the provider's own rows without competing with first frame.
            applicationScope.launch(Dispatchers.IO) {
                delay(600L)
                try {
                    localLibrary.scan()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("local", "Initial local library scan failed", error)
                }
            }
        }
    }
}
