package org.sonora.app.playback

import java.util.concurrent.ConcurrentHashMap
import org.sonora.app.core.model.StreamSource

/**
 * Holds resolved native sources for the Media3 service.
 *
 * The app and its MediaSessionService run in the same process. Resolving a source before adding
 * its MediaItem lets the service attach the native headers to the exact HTTP request without
 * putting credentials or provider headers in a MediaItem extra.
 */
internal object NativeSourceRegistry {
    private val sources = ConcurrentHashMap<String, StreamSource>()

    /** Records a resolved source under its URL. */
    fun register(source: StreamSource) {
        sources[source.url] = source
    }

    /** Returns the native headers for a URL, or an empty map when it is unknown. */
    fun headersFor(url: String): Map<String, String> {
        val source = sources[url] ?: return emptyMap()
        val headers = LinkedHashMap(source.headers)
        source.userAgent?.takeIf { it.isNotBlank() }?.let { headers.putIfAbsent("User-Agent", it) }
        return headers
    }

    /** Removes a source once its timeline entry is gone. */
    fun forget(url: String) {
        sources.remove(url)
    }
}
