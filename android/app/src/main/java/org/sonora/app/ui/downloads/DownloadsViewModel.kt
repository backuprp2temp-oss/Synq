package org.sonora.app.ui.downloads

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.DownloadEvent
import org.sonora.app.core.model.DownloadEntry
import org.sonora.app.core.model.RunningDownload
import org.sonora.app.core.model.Track

/** The state of the page of downloads. */
data class DownloadsUiState(
    /** The downloads on their way. */
    val running: List<RunningDownload> = emptyList(),
    /** The songs the listener downloaded. */
    val downloaded: List<DownloadEntry> = emptyList(),
    /** How much room the downloaded songs take. */
    val usedBytes: Long = 0L,
)

/**
 * The page of downloads, and the actions the rest of the app asks of it.
 *
 * The line of downloads belongs to the app rather than to this page, so a download the
 * listener asked for on one page keeps going when they leave it.
 */
class DownloadsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SonoraApplication
    private val coreClient = app.coreClient
    private val manager = app.downloads
    private val store = app.downloadStore
    private val mutableMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** The state of the page. */
    val state: StateFlow<DownloadsUiState> = combine(
        manager.running,
        store.downloads,
    ) { running, downloaded ->
        DownloadsUiState(
            running = running,
            downloaded = downloaded,
            usedBytes = downloaded.sumOf { entry -> entry.sizeBytes },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadsUiState())

    /** The ids of the songs the account in use has on the device. */
    val downloadedTrackIds: StateFlow<Set<String>> = combine(
        store.downloads,
        coreClient.session,
    ) { downloads, session ->
        val scope = session?.scope?.key ?: return@combine emptySet()
        downloads.filter { entry -> entry.scope == scope }
            .map { entry -> entry.trackId }
            .toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** The ids of the songs that are on their way for the account in use. */
    val runningTrackIds: StateFlow<Set<String>> = combine(
        manager.running,
        coreClient.session,
    ) { running, session ->
        val scope = session?.scope?.key ?: return@combine emptySet()
        running.filter { entry -> entry.scope == scope }
            .map { entry -> entry.trackId }
            .toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** What each download change reported to the listener. */
    val messages: SharedFlow<String> = mutableMessages.asSharedFlow()

    init {
        viewModelScope.launch {
            manager.events.collect { event ->
                mutableMessages.emit(message(event))
            }
        }
    }

    /** Downloads one song. */
    fun download(track: Track) {
        manager.download(track)
    }

    /** Downloads every song of an album or a playlist. */
    fun downloadAll(tracks: List<Track>) {
        manager.downloadAll(tracks)
    }

    /**
     * Downloads one song, stops it, or takes it away.
     *
     * The song's own state says which of the three it is, the way the desktop's download tile
     * does.
     */
    fun toggle(track: Track) {
        val id = track.id ?: return
        val session = coreClient.session.value ?: return
        val scope = session.scope.key
        val running = manager.running.value.firstOrNull { entry ->
            entry.scope == scope && entry.trackId == id
        }
        when {
            running != null -> manager.cancel(scope, id)
            else -> {
                val downloaded = store.find(scope, id)
                when {
                    downloaded == null -> manager.download(track)
                    // A file that was taken away is fetched again, since the song is not on
                    // the device any more.
                    store.fileFor(downloaded) == null -> {
                        store.remove(downloaded)
                        manager.download(track)
                    }
                    else -> manager.remove(downloaded)
                }
            }
        }
    }

    /** Stops one download that is on its way. */
    fun cancel(running: RunningDownload) {
        manager.cancel(running.scope, running.trackId)
    }

    /** Stops every download that is on its way. */
    fun cancelAll() {
        manager.cancelAll()
    }

    /** Takes one downloaded song away, with the file it was kept in. */
    fun remove(entry: DownloadEntry) {
        manager.remove(entry)
    }

    /** Takes every downloaded song away, with the files they were kept in. */
    fun removeAll() {
        manager.removeAll()
    }

    /** The word one download change is reported with. */
    private fun message(event: DownloadEvent): String {
        val context = getApplication<Application>()
        return when (event) {
            is DownloadEvent.Started -> if (event.count == 1 && event.name.isNotBlank()) {
                context.getString(R.string.downloads_started, event.name)
            } else {
                context.resources.getQuantityString(
                    R.plurals.downloads_started_many,
                    event.count,
                    event.count,
                )
            }
            is DownloadEvent.Completed -> context.getString(R.string.downloads_completed, event.name)
            is DownloadEvent.Failed -> context.getString(R.string.downloads_failed, event.name)
            DownloadEvent.Refused -> context.getString(R.string.downloads_refused)
            is DownloadEvent.RemovedAll -> context.resources.getQuantityString(
                R.plurals.downloads_removed_all,
                event.count,
                event.count,
            )
        }
    }
}
