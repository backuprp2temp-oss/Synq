package org.sonora.app.playback

import android.content.Context
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import java.security.MessageDigest
import org.sonora.app.core.AppSettingsState
import org.sonora.app.core.model.STATION_PREFIX
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

/**
 * The songs the listener played, kept on the device.
 *
 * The cache lives below the app's own directory, so no other app can read it and it leaves
 * with the app. Only the songs that are played are kept, and the ones played longest ago
 * make room first when the cache is full.
 *
 * The cache is kept for as long as the app lives, so a song that is playing is never left
 * reading a folder that was taken away under it.
 */
@UnstableApi
internal class PlaybackCache(private val context: Context) {
    /** Keeps the cache's own work in one piece, so two changes cannot cross. */
    private val lock = Any()

    @Volatile
    private var cache: SimpleCache? = null

    @Volatile
    private var evictor: MutableCacheEvictor? = null

    @Volatile
    private var keeping = false

    /**
     * Applies what the listener chose about the songs that are kept.
     *
     * The limit is given to the cache as it is, so a listener who makes the cache larger does
     * not have to start the app again for it to take effect. Turning the cache off stops the
     * app keeping what is played and takes away what it kept.
     */
    fun apply(settings: AppSettingsState) = apply(settings.keepTracks, settings.cacheSizeGb * GIGABYTE)

    /**
     * Applies what the listener chose about the songs that are kept.
     *
     * The limit is given to the cache as it is, so a listener who makes the cache larger does
     * not have to start the app again for it to take effect. Turning the cache off stops the
     * app keeping what is played and takes away what it kept.
     */
    fun apply(keep: Boolean, sizeBytes: Long) = synchronized(lock) {
        if (!keep) {
            keeping = false
            clear()
            return@synchronized
        }
        keeping = true
        val evictor = evictor
            ?: MutableCacheEvictor(sizeBytes).also { this.evictor = it }
        evictor.setLimit(sizeBytes)
        if (cache == null) {
            cache = open(evictor)?.also { evictor.attach(it) }
        }
    }

    /**
     * The reader that keeps what it reads, or null when nothing is kept.
     *
     * Only a song the provider streams over plain HTTP is kept: a file of the listener's own
     * music is already on the device, and a body that arrives encrypted cannot be kept without
     * the key that opens it. A radio station is not kept either, since it sends its audio as
     * it plays it rather than a song that is over.
     */
    fun factory(upstream: DataSource.Factory, source: StreamSource): DataSource.Factory? {
        val cache = cache ?: return null
        if (!keeping || !isKept(source)) return null
        val key = playbackCacheKey(source)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheWriteDataSinkFactory(
                CacheDataSink.Factory()
                    .setCache(cache)
                    .setFragmentSize(C.LENGTH_UNSET.toLong()),
            )
            // The key names the song rather than the address it was fetched from, so a song is
            // found again even though the provider signs every address afresh.
            .setCacheKeyFactory(CacheKeyFactory { _: DataSpec -> key })
            // A song that cannot be read from the cache is played from the network instead.
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /**
     * Takes away the songs the cache kept.
     *
     * The cache is asked to forget every song it holds, so its own record stays true of what
     * is on the device. A song that is playing is held by the player, so it is taken away the
     * moment the player lets it go.
     */
    private fun clear() {
        val cache = cache
        if (cache == null) {
            // The cache is not open, so the folder may be taken as it is.
            folder().listFiles()?.forEach { file -> file.deleteRecursively() }
            return
        }
        for (key in cache.keys.toList()) {
            for (span in cache.getCachedSpans(key).toList()) {
                runCatching { cache.removeSpan(span) }
            }
        }
    }

    /** Opens the cache, or answers nothing when the folder cannot be taken. */
    private fun open(evictor: MutableCacheEvictor): SimpleCache? = try {
        SimpleCache(folder(), evictor, StandaloneDatabaseProvider(context))
    } catch (error: Exception) {
        // A cache that cannot be opened only means the songs are downloaded again.
        Log.w("playback", "cannot open the cache of played tracks", error)
        null
    }

    /** The folder the cache lives in, below the app's own directory. */
    private fun folder(): File = File(context.filesDir, FOLDER)

    companion object {
        /** The folder the cache lives in, below the app's own directory. */
        const val FOLDER = "played"

        /** How many bytes a gigabyte of the cache of played tracks holds. */
        const val GIGABYTE = 1024L * 1024L * 1024L
    }
}

/**
 * Whether a source is kept on the device.
 *
 * A song the provider streams over plain HTTP is kept. A file of the listener's own music is
 * already on the device, a body that arrives encrypted cannot be kept without the key that
 * opens it, and a radio station sends its audio as it plays it rather than a song that is over.
 */
internal fun isKept(source: StreamSource): Boolean =
    source.kind == StreamSourceKind.HTTP && !source.trackId.startsWith(STATION_PREFIX)

/**
 * The key one song is kept under.
 *
 * The key names the account, the song and the shape of the stream, and nothing else: a signed
 * address changes every time and must never be written down, while the song itself is the
 * same whenever it is played again.
 */
internal fun playbackCacheKey(source: StreamSource): String {
    val name = listOf(
        source.scope.provider,
        source.scope.account,
        source.scope.profile,
        source.trackId,
        source.kind.wireName,
        source.mimeType.orEmpty(),
        source.bitrate.toString(),
    ).joinToString(":")
    // The name is written down as a file name, so it is shortened to a digest of itself.
    val digest = MessageDigest.getInstance("SHA-256").digest(name.toByteArray())
    val chars = CharArray(digest.size * 2)
    for (i in digest.indices) {
        val value = digest[i].toInt() and 0xFF
        chars[i * 2] = HEX_DIGITS[value ushr 4]
        chars[i * 2 + 1] = HEX_DIGITS[value and 0x0F]
    }
    return String(chars)
}

private const val HEX_DIGITS = "0123456789abcdef"

/**
 * The cache's evictor, whose limit may change while the cache lives.
 *
 * The evictor the platform brings takes its limit when it is made, so a listener who makes
 * the cache larger would have to start the app again for it to take effect. This one keeps
 * the limit apart and makes room as soon as it changes.
 */
@UnstableApi
internal class MutableCacheEvictor(@Volatile private var limit: Long) : CacheEvictor {
    private val spans = mutableListOf<CacheSpan>()

    @Volatile
    private var cache: Cache? = null

    /** Makes the cache hold no more than the given number of bytes. */
    fun setLimit(bytes: Long) {
        if (bytes == limit) return
        limit = bytes
        evict(0)
    }

    /**
     * Takes on the songs the cache already holds.
     *
     * The cache tells its evictor about a song as it is played, but the songs an earlier run
     * left behind are only known by walking the cache, so the limit holds from the first
     * moment the app opens it.
     */
    fun attach(cache: Cache) {
        this.cache = cache
        val existing = mutableListOf<CacheSpan>()
        for (key in cache.keys) {
            existing.addAll(cache.getCachedSpans(key))
        }
        synchronized(this) {
            spans.clear()
            spans.addAll(existing)
        }
        evict(0)
    }

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() {
        // The cache tells the evictor about the songs it holds as they are added.
    }

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        this.cache = cache
        // The song is about to take this much room, so room is made for it first.
        if (length != C.LENGTH_UNSET.toLong() && length > 0L) evict(length)
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        this.cache = cache
        synchronized(this) {
            spans.add(span)
        }
        evict(0)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        synchronized(this) {
            spans.remove(span)
        }
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        synchronized(this) {
            val at = spans.indexOf(oldSpan)
            if (at >= 0) {
                spans[at] = newSpan
                return
            }
            val other = spans.indexOf(newSpan)
            if (other >= 0) spans[other] = newSpan
        }
    }

    /** Makes room for the bytes that are about to be written without holding our lock. */
    private fun evict(additional: Long) {
        val cache = cache ?: return
        val maxBytes = limit
        if (cache.cacheSpace + additional <= maxBytes) return
        val snapshot = synchronized(this) { spans.toList() }
        for (span in leastRecentlyPlayedFirst(snapshot)) {
            if (cache.cacheSpace + additional <= maxBytes) break
            // A song that is playing is held by the player, so it cannot be taken away now.
            runCatching { cache.removeSpan(span) }
        }
    }
}

/**
 * The order the songs are made room in.
 *
 * The song played longest ago goes first, and a song played at the same moment as another is
 * ordered by its name, so the order is the same every time.
 */
@UnstableApi
internal fun leastRecentlyPlayedFirst(spans: List<CacheSpan>): List<CacheSpan> =
    spans.sortedWith(compareBy({ it.lastTouchTimestamp }, { it.key }))
