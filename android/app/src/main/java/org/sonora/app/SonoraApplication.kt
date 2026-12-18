package org.sonora.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.sonora.app.core.AppSettings
import org.sonora.app.core.LocalLibraryReader
import org.sonora.app.core.PinStore
import org.sonora.app.core.SonoraCoreClient
import org.sonora.app.core.StationStore

/** Owns the process-wide native client and starts native initialization early. */
class SonoraApplication : Application() {
    /** The shared, thread-safe boundary around the Rust core. */
    val coreClient: SonoraCoreClient by lazy { SonoraCoreClient(this) }

    /** The app's own settings, kept below the app's private directory. */
    val appSettings: AppSettings by lazy { AppSettings(this) }

    /** The listener's own list of pinned rows. */
    val pinStore: PinStore by lazy { PinStore(this) }

    /** The internet radio stations the app keeps of its own. */
    val stationStore: StationStore by lazy { StationStore(this) }

    /** The listener's own music, read from the platform's media index. */
    val localLibrary: LocalLibraryReader by lazy { LocalLibraryReader(this, coreClient) }

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            coreClient.initialize()
            // The files on the device are read once the native core is ready, so the library
            // holds them beside the provider's own rows from the first read.
            localLibrary.scan()
        }
    }
}
