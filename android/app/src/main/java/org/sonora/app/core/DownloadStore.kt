package org.sonora.app.core

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.sonora.app.core.model.DownloadEntry

/**
 * The songs the listener downloaded, and the files they are kept in.
 *
 * The files live below the app's own directory, where no other app can read them and they
 * leave with the app. The index lives in Android's private preferences beside them, so a song
 * is found again without asking the provider.
 *
 * A download belongs to the account it came from, so a file of one account is never played
 * for another: the scope of the provider, the account and the profile is part of the name
 * every file is kept under.
 */
class DownloadStore(context: Context) {
    private val application = context.applicationContext
    private val preferences = application.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    private val mutableDownloads = MutableStateFlow(read())

    /** The songs the listener downloaded, in the order they were asked for. */
    val downloads: StateFlow<List<DownloadEntry>> = mutableDownloads.asStateFlow()

    init {
        // A body that was still arriving when the app was taken away is of no use to anyone,
        // so it is taken away with it.
        cleanPartials()
    }

    /**
     * The download of one song, when the account in use has it.
     *
     * The scope is part of the answer, since two accounts may hold the same provider id.
     */
    @Synchronized
    fun find(scope: String, trackId: String): DownloadEntry? =
        mutableDownloads.value.firstOrNull { entry ->
            entry.scope == scope && entry.trackId == trackId
        }

    /** Keeps one song that was downloaded. */
    @Synchronized
    fun add(entry: DownloadEntry) {
        val downloads = mutableDownloads.value
        val kept = downloads.filterNot { kept ->
            kept.scope == entry.scope && kept.trackId == entry.trackId
        } + entry
        write(kept)
    }

    /**
     * Takes one song away, with the file it was kept in.
     *
     * The file is taken away first, so a song that is gone from the index is gone from the
     * device as well, whatever the file system says afterwards.
     */
    @Synchronized
    fun remove(entry: DownloadEntry) {
        fileFor(entry)?.delete()
        val kept = mutableDownloads.value.filterNot { it == entry }
        write(kept)
        removeFolderWhenEmpty(entry.scope, kept)
    }

    /** Takes every downloaded song away, with the files they were kept in. */
    @Synchronized
    fun clear() {
        for (entry in mutableDownloads.value) {
            fileFor(entry)?.delete()
        }
        for (scope in mutableDownloads.value.map { entry -> entry.scope }.distinct()) {
            folder(scope).deleteRecursively()
        }
        write(emptyList())
    }

    /** How much room the downloaded songs take. */
    @Synchronized
    fun usedBytes(): Long = mutableDownloads.value.sumOf { entry -> entry.sizeBytes }

    /**
     * The file one song is kept in, when it is still there.
     *
     * A file that was taken away by the platform or by the listener leaves the song out of
     * the answer, so the app downloads it again rather than play a file that is not there.
     */
    fun fileFor(entry: DownloadEntry): File? {
        val file = File(folder(entry.scope), entry.fileName)
        return if (file.isFile) file else null
    }

    /** Reads the index the app kept. */
    private fun read(): List<DownloadEntry> {
        val raw = preferences.getString(KEY_DOWNLOADS, null) ?: return emptyList()
        return try {
            CoreJson.json.decodeFromString(StoredDownloads.serializer(), raw).downloads
        } catch (error: Exception) {
            emptyList()
        }
    }

    /** Keeps the index of the app. */
    private fun write(downloads: List<DownloadEntry>) {
        val raw = CoreJson.json.encodeToString(
            StoredDownloads.serializer(),
            StoredDownloads(downloads = downloads),
        )
        preferences.edit().putString(KEY_DOWNLOADS, raw).apply()
        mutableDownloads.value = downloads
    }

    /** The folder one account's downloads are kept in. */
    private fun folder(scope: String): File = File(root(), scopeFolder(scope))

    /** The folder every download is kept in, below the app's own directory. */
    private fun root(): File = File(application.filesDir, FOLDER)

    /**
     * Takes the folder of an account away when its last song is gone.
     *
     * An account that has no songs left has no folder either, so the device keeps nothing of
     * an account that was taken away.
     */
    private fun removeFolderWhenEmpty(scope: String, kept: List<DownloadEntry>) {
        if (kept.any { entry -> entry.scope == scope }) return
        folder(scope).deleteRecursively()
    }

    /** Takes the bodies that were still arriving away, since they were never finished. */
    private fun cleanPartials() {
        val root = root()
        if (!root.isDirectory) return
        root.walkTopDown()
            .filter { file -> file.isFile && file.name.endsWith(PART_SUFFIX) }
            .forEach { file -> file.delete() }
    }

    companion object {
        /** The preferences file the index lives in. */
        const val PREFERENCES = "sonora_downloads"

        /** The key the index is kept under. */
        const val KEY_DOWNLOADS = "downloads"

        /** The folder the downloads are kept in, below the app's own directory. */
        const val FOLDER = "downloads"

        /** The name a body is written under while it is still arriving. */
        const val PART_SUFFIX = ".part"
    }
}

/** The songs the listener downloaded. */
@Serializable
private data class StoredDownloads(
    val downloads: List<DownloadEntry> = emptyList(),
)

/**
 * The folder one account's downloads are kept in.
 *
 * The name of the account is written down as a digest of itself, so the folder does not say
 * which provider or profile the songs inside it came from.
 */
internal fun scopeFolder(scope: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(scope.toByteArray())
    return digest.joinToString("") { byte -> "%02x".format(byte) }
}
