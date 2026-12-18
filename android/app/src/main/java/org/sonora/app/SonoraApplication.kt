package org.sonora.app

import android.app.Application
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.sonora.app.core.AppSettings
import org.sonora.app.core.CoverStore
import org.sonora.app.core.DownloadManager
import org.sonora.app.core.DownloadStore
import org.sonora.app.core.LocalLibraryReader
import org.sonora.app.core.PinStore
import org.sonora.app.core.SonoraCoreClient
import org.sonora.app.core.StationStore
import org.sonora.app.playback.PlaybackCache

/** Owns the process-wide native client and starts native initialization early. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class SonoraApplication : Application() {
    /** The shared, thread-safe boundary around the Rust core. */
    val coreClient: SonoraCoreClient by lazy { SonoraCoreClient(this) }

    /** The app's own settings, kept below the app's private directory. */
    val appSettings: AppSettings by lazy { AppSettings(this) }

    /** The listener's own list of pinned rows. */
    val pinStore: PinStore by lazy { PinStore(this) }

    /** The internet radio stations the app keeps of its own. */
    val stationStore: StationStore by lazy { StationStore(this) }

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

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            coreClient.initialize()
            // The files on the device are read once the native core is ready, so the library
            // holds them beside the provider's own rows from the first read.
            localLibrary.scan()
        }
        // The songs that are kept follow the setting as the listener changes it. The cache
        // reads and writes its files, so the work happens away from the thread that draws.
        applicationScope.launch(Dispatchers.IO) {
            appSettings.state.collect { settings ->
                playbackCache.apply(settings)
            }
        }
    }
}
