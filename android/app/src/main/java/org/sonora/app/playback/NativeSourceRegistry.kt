package org.sonora.app.playback

import android.net.Uri
import java.util.concurrent.ConcurrentHashMap
import org.sonora.app.core.model.StreamSource

/**
 * Holds resolved native sources for the Media3 service.
 *
 * The app and its MediaSessionService run in the same process. A MediaItem carries only an
 * opaque source handle; the service resolves that handle to the current URL and attaches its
 * headers to the exact HTTP request. Signed URLs and credentials therefore never become
 * durable identifiers or MediaItem extras.
 */
internal class NativeSourceRegistry : PlaybackSourceRegistry {
    private val SCHEME = "sonora-source"
    private val sources = ConcurrentHashMap<String, StreamSource>()

    /** Records one resolved source under its opaque handle. */
    override fun register(source: StreamSource) {
        sources[source.sourceId] = source
    }

    /** Builds the opaque MediaItem URI for one source handle. */
    fun sourceUri(sourceId: String): Uri = Uri.Builder()
        .scheme(SCHEME)
        .authority(sourceId)
        .build()

    /** Returns the source named by an opaque MediaItem URI. */
    fun sourceFor(uri: Uri): StreamSource? {
        if (!SCHEME.equals(uri.scheme, ignoreCase = true)) return null
        val sourceId = uri.host ?: uri.path?.trimStart('/') ?: return null
        return sources[sourceId]
    }

    /** Returns the native headers for one source, including its separate user agent. */
    fun headersFor(source: StreamSource): Map<String, String> {
        val headers = LinkedHashMap(source.headers)
        source.userAgent?.takeIf { it.isNotBlank() }?.let { headers.putIfAbsent("User-Agent", it) }
        return headers
    }

    /** Removes one source once its timeline entry is gone. */
    override fun forget(sourceId: String) {
        sources.remove(sourceId)
    }

    /** Removes every source from the live registry. */
    override fun clear() {
        sources.clear()
    }
}
