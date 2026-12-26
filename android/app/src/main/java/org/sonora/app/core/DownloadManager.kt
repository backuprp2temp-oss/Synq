package org.sonora.app.core

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.sonora.app.core.model.DownloadEntry
import org.sonora.app.core.model.DownloadStatus
import org.sonora.app.core.model.RunningDownload
import org.sonora.app.core.model.StreamQuality
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind
import org.sonora.app.core.model.Track
import org.sonora.app.playback.PoTokenHelper

/** What one download change reported to the listener. */
sealed interface DownloadEvent {
    /** Downloads were asked for. */
    data class Started(val count: Int, val name: String = "") : DownloadEvent

    /** One song was downloaded. */
    data class Completed(val name: String) : DownloadEvent

    /** One song could not be downloaded. */
    data class Failed(val name: String) : DownloadEvent

    /** A song cannot be downloaded, because the provider does not let it be. */
    data object Refused : DownloadEvent

    /** Every downloaded song was taken away. */
    data class RemovedAll(val count: Int) : DownloadEvent
}

/**
 * The songs the listener asked to keep on the device.
 *
 * The manager owns the line of downloads: two songs are fetched at a time, so the line stays
 * busy without starving a song that is playing, and a provider that asks the app to slow
 * down is obeyed before the next song is asked for.
 *
 * Only a song the provider streams over plain HTTP is downloaded. A file of the listener's
 * own music is already on the device, a body that arrives encrypted cannot be kept without
 * the key that opens it, and a stream that arrives as a playlist of pieces is not one file.
 */
class DownloadManager(
    context: Context,
    private val coreClient: SonoraCoreClient,
    private val store: DownloadStore,
    private val appSettings: AppSettings,
    private val scope: CoroutineScope,
) {
    private val application = context.applicationContext

    /** Keeps two downloads at a time, so one slow song does not hold the whole line. */
    private val gate = Semaphore(AT_ONCE)

    private val mutableRunning = MutableStateFlow<List<RunningDownload>>(emptyList())
    private val mutableEvents = MutableSharedFlow<DownloadEvent>(extraBufferCapacity = 8)
    private val jobs = ConcurrentHashMap<String, Job>()

    /** When the provider asked the app to slow down, until this moment. */
    @Volatile
    private var pausedUntil: Long = 0L

    /** The downloads on their way. */
    val running: StateFlow<List<RunningDownload>> = mutableRunning.asStateFlow()

    /** The songs the listener downloaded. */
    val downloads: StateFlow<List<DownloadEntry>> = store.downloads

    /** What each download change reported to the listener. */
    val events: SharedFlow<DownloadEvent> = mutableEvents.asSharedFlow()

    /**
     * Downloads one song.
     *
     * The song is named in the list of downloads at once, so the page says what is coming
     * even before the provider has answered.
     */
    fun download(track: Track) {
        if (enqueue(track)) {
            scope.launch { mutableEvents.emit(DownloadEvent.Started(1, track.name)) }
        }
    }

    /** Downloads several songs, which join the line one after the other. */
    fun downloadAll(tracks: List<Track>) {
        val started = tracks.count { track -> enqueue(track) }
        if (started > 0) {
            scope.launch { mutableEvents.emit(DownloadEvent.Started(started)) }
        }
    }

    /**
     * Puts one song in the line, and answers whether it joined.
     *
     * A song that is already on the device, or already on its way, does not join twice.
     */
    private fun enqueue(track: Track): Boolean {
        val id = track.id
        if (id.isNullOrBlank()) return false
        // A file of the listener's own music is already on the device.
        if (track.local) return false
        val session = coreClient.withCurrentSession { it } ?: return false
        val scopeKey = session.scope.key
        if (store.find(scopeKey, id) != null) return false
        val key = jobKey(scopeKey, id)
        val placeholder = RunningDownload(
            trackId = id,
            scope = scopeKey,
            name = track.name,
            artist = track.artistNames,
            cover = track.cover,
            status = DownloadStatus.WAITING,
        )
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            fetch(track, scopeKey)
        }
        if (jobs.putIfAbsent(key, job) != null) {
            job.cancel()
            return false
        }
        mutableRunning.update { current ->
            if (current.any { it.scope == scopeKey && it.trackId == id }) {
                current
            } else {
                current + placeholder
            }
        }
        job.invokeOnCompletion {
            jobs.remove(key, job)
            mutableRunning.update { current ->
                current.filterNot { running ->
                    running.scope == scopeKey && running.trackId == id
                }
            }
        }
        job.start()
        return true
    }

    /**
     * Stops one download that is on its way.
     *
     * A song that was already fetched is left alone, since it is on the device by then.
     */
    fun cancel(scopeKey: String, trackId: String) {
        jobs.remove(jobKey(scopeKey, trackId))?.cancel()
        mutableRunning.update { current ->
            current.filterNot { running ->
                running.scope == scopeKey && running.trackId == trackId
            }
        }
    }

    /** Takes one downloaded song away, with the file it was kept in. */
    fun remove(entry: DownloadEntry) {
        cancel(entry.scope, entry.trackId)
        store.remove(entry)
    }

    /** Takes every downloaded song away, with the files they were kept in. */
    fun removeAll() {
        val count = store.downloads.value.size
        cancelAll()
        store.clear()
        scope.launch { mutableEvents.emit(DownloadEvent.RemovedAll(count)) }
    }

    /** Stops every download that is on its way, leaving the songs already on the device. */
    fun cancelAll() {
        val snapshot = jobs.values.toList()
        jobs.clear()
        snapshot.forEach { job -> job.cancel() }
        mutableRunning.value = emptyList()
    }

    /**
     * Fetches one song and keeps it.
     *
     * The body is asked for with the headers the provider gave, so a song that needs an
     * authorization header is fetched the way the provider means it to be.
     */
    private suspend fun fetch(track: Track, scopeKey: String) = withContext(Dispatchers.IO) {
        val id = track.id ?: return@withContext
        var partial: File? = null
        try {
            gate.withPermit {
                waitWhenPaused()
                val source = resolveSource(id)
                if (source.kind != StreamSourceKind.HTTP) {
                    mutableEvents.emit(DownloadEvent.Refused)
                    return@withPermit
                }
                val file = fileFor(track, scopeKey, source.mimeType, source.url)
                // The body is written beside the file it will be, and only takes its place when
                // all of it has arrived, so a song that is stopped halfway leaves nothing behind.
                partial = File(file.parentFile, file.name + DownloadStore.PART_SUFFIX)
                val bytes = fetchTo(source.url, source.headers, source.userAgent, partial) { received, total ->
                    updateProgress(scopeKey, id, received, total)
                }
                file.delete()
                if (!partial.renameTo(file)) {
                    throw IOException("The song cannot be kept in ${file.name}")
                }
                partial = null
                store.add(
                    DownloadEntry(
                        trackId = id,
                        scope = scopeKey,
                        name = track.name,
                        artist = track.artistNames,
                        album = track.album,
                        cover = track.cover,
                        durationMs = track.durationMillis,
                        fileName = file.name,
                        sizeBytes = bytes,
                        mimeType = source.mimeType,
                        loudness = source.loudness,
                    ),
                )
                mutableEvents.emit(DownloadEvent.Completed(track.name))
            }
        } catch (cancelled: CancellationException) {
            partial?.delete()
            throw cancelled
        } catch (error: Exception) {
            partial?.delete()
            Log.w("downloads", "Cannot download ${track.name}", error)
            mutableEvents.emit(DownloadEvent.Failed(track.name))
        }
    }

    /**
     * The source of one song, with the proof of origin the provider may ask for.
     *
     * The helper is started before the address is asked for and ended after it is answered,
     * the way the player does it.
     */
    private suspend fun resolveSource(trackId: String): StreamSource {
        PoTokenHelper.start(application)
        return try {
            coreClient.streamSource(trackId, quality())
        } finally {
            PoTokenHelper.stop()
        }
    }

    /**
     * Writes the body to the file, and answers how much of it arrived.
     *
     * A provider that asks the app to slow down is remembered, so the next song waits too.
     */
    private fun fetchTo(
        url: String,
        headers: Map<String, String>,
        userAgent: String?,
        file: File,
        progress: (Long, Long) -> Unit,
    ): Long {
        val parsed = URL(url)
        if (parsed.protocol != "http" && parsed.protocol != "https") {
            throw IOException("Unsupported download URL scheme: ${parsed.protocol}")
        }
        val connection = (parsed.openConnection() as? HttpURLConnection)
            ?: throw IOException("Expected an HTTP connection for the download")
        connection.apply {
            connectTimeout = CONNECT_TIMEOUT_MILLIS
            readTimeout = READ_TIMEOUT_MILLIS
            instanceFollowRedirects = true
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
            userAgent?.let { agent -> setRequestProperty("User-Agent", agent) }
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                if (code == TOO_MANY_REQUESTS || code == SERVICE_UNAVAILABLE) {
                    pause()
                }
                throw IOException("The provider answered $code for the song")
            }
            val total = connection.contentLengthLong
            var received = 0L
            var lastReportAt = 0L
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        received += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportAt >= PROGRESS_INTERVAL_MILLIS) {
                            lastReportAt = now
                            progress(received, total)
                        }
                    }
                }
            }
            progress(received, if (total > 0) total else received)
            return received
        } finally {
            connection.disconnect()
        }
    }

    /** The file one song is kept in. */
    private fun fileFor(track: Track, scopeKey: String, mimeType: String?, url: String): File {
        val folder = File(File(application.filesDir, DownloadStore.FOLDER), scopeFolder(scopeKey))
        folder.mkdirs()
        val id = track.id.orEmpty()
        return File(folder, downloadFileName(track.name, mimeType, url, id))
    }

    /** Says how much of a download has arrived. */
    private fun updateProgress(scopeKey: String, trackId: String, received: Long, total: Long) {
        mutableRunning.update { current ->
            current.map { running ->
                if (running.scope == scopeKey && running.trackId == trackId) {
                    running.copy(
                        receivedBytes = received,
                        totalBytes = total,
                        status = DownloadStatus.RUNNING,
                    )
                } else {
                    running
                }
            }
        }
    }

    /** Waits while the provider has asked the app to slow down. */
    private suspend fun waitWhenPaused() {
        val until = pausedUntil
        val wait = until - System.currentTimeMillis()
        if (wait > 0) delay(wait)
    }

    /** Asks the app to slow down for a while. */
    private fun pause() {
        val until = System.currentTimeMillis() + PAUSE_MILLIS
        if (until > pausedUntil) pausedUntil = until
    }

    /** The stream level the downloads are fetched at. */
    private fun quality(): StreamQuality =
        appSettings.state.value.streamQuality ?: StreamQuality.HI_RES

    companion object {
        /** How many songs are fetched at the same time. */
        const val AT_ONCE = 2

        /** How long the app waits for the provider to answer, in milliseconds. */
        const val CONNECT_TIMEOUT_MILLIS = 30_000

        /** How long the app waits for the body, in milliseconds. */
        const val READ_TIMEOUT_MILLIS = 60_000

        /** How long the app slows down after the provider refused, in milliseconds. */
        const val PAUSE_MILLIS = 15_000L

        /** How much of the body is read at a time. */
        const val BUFFER = 64 * 1024

        /** Minimum time between download progress updates pushed to the UI. */
        const val PROGRESS_INTERVAL_MILLIS = 400L

        /** The answer that says the provider asked for fewer songs at a time. */
        const val TOO_MANY_REQUESTS = 429

        /** The answer that says the provider is busy for now. */
        const val SERVICE_UNAVAILABLE = 503
    }
}

/**
 * The name one song's file is kept under.
 *
 * The name is the name of the song and a short mark of the song itself, so two songs of the
 * same name do not land in one file, and the letters a file system does not take are
 * replaced rather than kept.
 */
internal fun downloadFileName(name: String, mimeType: String?, url: String, trackId: String): String {
    val base = name.trim().ifBlank { "song" }
        .replace(UNSAFE, "_")
        .trim('_', '.', ' ')
        .take(NAME_LENGTH)
        .ifBlank { "song" }
    return "$base-${shortDigest(trackId)}.${downloadExtension(mimeType, url)}"
}

/**
 * The shape of the file one song is kept in.
 *
 * The provider says what the body is when it says, and the address of the body says it when
 * it does not.
 */
internal fun downloadExtension(mimeType: String?, url: String): String {
    val mime = mimeType?.substringBefore(';')?.trim()?.lowercase()
    val known = MIME_EXTENSIONS[mime]
    if (known != null) return known
    val path = url.substringBefore('?').substringBefore('#')
    val suffix = path.substringAfterLast('.', "")
    if (suffix.length in 2..5 && suffix.all { it.isLetterOrDigit() }) {
        return suffix.lowercase()
    }
    return DEFAULT_EXTENSION
}

/** A short mark of a song, so two songs of the same name do not share a file. */
private fun shortDigest(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
    return digest.take(4).joinToString("") { byte -> "%02x".format(byte) }
}

/** The key one download is held under while it runs. */
private fun jobKey(scope: String, trackId: String): String = "$scope:$trackId"

/** The letters a file name may not hold. */
private val UNSAFE = Regex("[^A-Za-z0-9._ -]")

/** How much of a song's name the file name holds. */
private const val NAME_LENGTH = 80

/** The shape a file is kept in when nothing says otherwise. */
private const val DEFAULT_EXTENSION = "audio"

/** The shapes the providers name their bodies with. */
private val MIME_EXTENSIONS = mapOf(
    "audio/mpeg" to "mp3",
    "audio/mp3" to "mp3",
    "audio/mp4" to "m4a",
    "audio/x-m4a" to "m4a",
    "audio/aac" to "aac",
    "audio/ogg" to "ogg",
    "audio/opus" to "opus",
    "audio/flac" to "flac",
    "audio/x-flac" to "flac",
    "audio/wav" to "wav",
    "audio/wave" to "wav",
    "audio/webm" to "webm",
)
