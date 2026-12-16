package org.sonora.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.sonora.app.core.PlaybackSettings
import org.sonora.app.core.SonoraCoreClient

/** Owns the process-wide native client and starts native initialization early. */
class SonoraApplication : Application() {
    /** The shared, thread-safe boundary around the Rust core. */
    val coreClient: SonoraCoreClient by lazy { SonoraCoreClient(this) }

    /** The app's own playback settings, kept below the app's private directory. */
    val playbackSettings: PlaybackSettings by lazy { PlaybackSettings(this) }

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            coreClient.initialize()
        }
    }
}
