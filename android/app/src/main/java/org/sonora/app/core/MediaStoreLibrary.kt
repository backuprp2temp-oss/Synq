package org.sonora.app.core

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.sonora.app.core.model.LocalSong

/**
 * Reads the songs on the device from the platform's media index.
 *
 * The index is the one Android keeps for every app, so the songs come from where the
 * platform already knows them. The columns it holds differ between Android versions, so a
 * query that asks for one the platform does not know is asked again without it.
 */
class MediaStoreLibrary(private val context: Context) {
    /**
     * Every song the media index lists, in the order it lists them.
     *
     * The query runs off the main thread, since the index holds every song on the device.
     */
    suspend fun scan(): List<LocalSong> = withContext(Dispatchers.IO) {
        val cursor = query(FULL_COLUMNS, MUSIC_SELECTION)
            ?: query(BASE_COLUMNS, MUSIC_SELECTION)
            ?: return@withContext emptyList()
        cursor.use { readSongs(it) }
    }

    /** Runs one query over the audio index, or answers that the platform refused it. */
    private fun query(columns: Array<String>, selection: String?): Cursor? = try {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            columns,
            selection,
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )
    } catch (failure: Exception) {
        null
    }

    /** Reads every song of one cursor. */
    private fun readSongs(cursor: Cursor): List<LocalSong> {
        val songs = mutableListOf<LocalSong>()
        val idColumn = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
        val titleColumn = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
        val artistColumn = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
        val albumColumn = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
        val durationColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
        val mimeColumn = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
        val yearColumn = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
        val trackColumn = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
        val albumIdColumn = cursor.getColumnIndex(ALBUM_ID)
        val artistIdColumn = cursor.getColumnIndex(ARTIST_ID)
        val albumArtistColumn = cursor.getColumnIndex(ALBUM_ARTIST)
        if (idColumn < 0 || titleColumn < 0) return songs

        while (cursor.moveToNext()) {
            val title = cursor.getString(titleColumn)?.trim().orEmpty()
            if (title.isEmpty()) continue
            val id = cursor.getLong(idColumn)
            val artist = cursor.getString(artistColumn)?.trim().orEmpty().orKnown()
            val albumId = cursor.longOrNull(albumIdColumn)
            val place = cursor.intOrNull(trackColumn) ?: 0
            songs.add(
                LocalSong(
                    id = id.toString(),
                    title = title,
                    artist = artist.ifBlank { UNKNOWN_ARTIST },
                    albumArtist = cursor.stringOrNull(albumArtistColumn),
                    album = cursor.getString(albumColumn)?.trim().orEmpty().orKnown(),
                    albumKey = albumId?.toString(),
                    artistKey = cursor.longOrNull(artistIdColumn)?.toString(),
                    durationMs = cursor.longOrNull(durationColumn) ?: 0L,
                    uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id,
                    ).toString(),
                    mime = cursor.stringOrNull(mimeColumn),
                    year = cursor.intOrNull(yearColumn)?.takeIf { it > 0 },
                    number = place.number(),
                    disc = place.disc(),
                    artwork = albumId?.let(::albumArt),
                ),
            )
        }
        return songs
    }

    /**
     * The number of the song on its release.
     *
     * The index keeps the place of a song on a disc in the one number it has, by adding the
     * disc to the track a thousand times over.
     */
    private fun Int.number(): Int = when {
        this >= THOUSAND -> this % THOUSAND
        else -> this
    }

    /**
     * The disc the song is on.
     *
     * A platform that keeps no disc leaves every song on the first one.
     */
    private fun Int.disc(): Int = when {
        this >= THOUSAND -> this / THOUSAND
        else -> 0
    }

    /** The cover of the release with `id`, when the platform keeps one. */
    private fun albumArt(id: Long): String = ContentUris
        .withAppendedId(Uri.parse(ALBUM_ART), id)
        .toString()

    /**
     * The name without the marker the platform writes when it knows none.
     *
     * The index writes `<unknown>` where the file itself says nothing, which is no name at
     * all rather than a name of its own.
     */
    private fun String.orKnown(): String = when {
        equals(UNKNOWN_MARKER, ignoreCase = true) -> ""
        else -> this
    }

    /** The string the platform wrote in `column`, when the column holds one. */
    private fun Cursor.stringOrNull(column: Int): String? = when {
        column < 0 -> null
        else -> getString(column)
    }

    /** The number the platform wrote in `column`, when the column holds one. */
    private fun Cursor.longOrNull(column: Int): Long? = when {
        column < 0 -> null
        else -> getLong(column)
    }

    /** The number the platform wrote in `column`, when the column holds one. */
    private fun Cursor.intOrNull(column: Int): Int? = when {
        column < 0 -> null
        else -> getInt(column)
    }

    companion object {
        /** The columns every Android version keeps in its audio index. */
        private val BASE_COLUMNS = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.IS_MUSIC,
        )

        /**
         * The columns the audio index keeps beside the ones every version has.
         *
         * The index keeps the release and the artist of a song under ids of their own, so
         * the release a song belongs to stays the same when the files spell its name
         * differently.
         */
        private val FULL_COLUMNS = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.IS_MUSIC,
            ALBUM_ID,
            ARTIST_ID,
            ALBUM_ARTIST,
        )

        /** The rows that are music, rather than a ringtone or a notification. */
        private const val MUSIC_SELECTION = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

        /** The column the index keeps the release of a song in. */
        private const val ALBUM_ID = "album_id"

        /** The column the index keeps the artist of a song in. */
        private const val ARTIST_ID = "artist_id"

        /** The column the index keeps the release artist of a song in. */
        private const val ALBUM_ARTIST = "album_artist"

        /** The address the cover of a release is read from. */
        private const val ALBUM_ART = "content://media/external/audio/albumart"

        /** The artist a song belongs to when the platform knows none. */
        private const val UNKNOWN_ARTIST = "Unknown artist"

        /** The marker the platform writes where the file itself says nothing. */
        private const val UNKNOWN_MARKER = "<unknown>"

        /** The number the index multiplies a disc by to keep it beside the track. */
        private const val THOUSAND = 1000
    }
}
