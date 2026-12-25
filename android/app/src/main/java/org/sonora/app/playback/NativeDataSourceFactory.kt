package org.sonora.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException
import org.sonora.app.core.model.StreamSource
import org.sonora.app.core.model.StreamSourceKind

/**
 * Opens the source the native runtime resolved for one MediaItem.
 *
 * A MediaItem carries only an opaque handle, so the reader is chosen once the handle is
 * resolved: a body that arrives encrypted is opened through the adapter that decrypts it, and
 * every other source is opened the way the platform opens it.
 */
@UnstableApi
internal class NativeDataSourceFactory(
    private val context: Context,
    private val registry: NativeSourceRegistry,
    private val httpFactory: DefaultHttpDataSource.Factory,
    private val cache: PlaybackCache,
    private val lazyResolver: ((StreamSource) -> StreamSource?)? = null,
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        NativeDataSource(context, registry, httpFactory, cache, lazyResolver)
}

/**
 * Holds the listeners the player gives a reader before the reader is open.
 *
 * The player hands its listener to the reader it was given and only then opens it, so the
 * listener waits here until a reader is open to take it.
 */
@UnstableApi
internal class TransferListeners {
    private val listeners = mutableListOf<TransferListener>()

    /** Keeps one listener. */
    fun add(listener: TransferListener) {
        listeners.add(listener)
    }

    /** Hands every listener to the reader that is open now. */
    fun handTo(reader: DataSource) {
        listeners.forEach(reader::addTransferListener)
    }
}

/**
 * The reader of one resolved source.
 *
 * The source handle names what the native runtime resolved, so the reader knows whether the body
 * arrives encrypted and which adapter opens it.
 */
@UnstableApi
internal class NativeDataSource(
    private val context: Context,
    private val registry: NativeSourceRegistry,
    private val httpFactory: DefaultHttpDataSource.Factory,
    private val cache: PlaybackCache,
    private val lazyResolver: ((StreamSource) -> StreamSource?)? = null,
) : DataSource {
    private var delegate: DataSource? = null

    /**
     * The listeners the player gave before the source was open.
     *
     * The player attaches its listener to the reader it was handed, which is this one, and only
     * then opens it. The reader that is open now takes the listeners over.
     */
    private val listeners = TransferListeners()

    /**
     * The reader of a source the platform opens itself.
     *
     * The default data source opens the files the platform keeps as well as the network streams,
     * so a song of the listener's own music plays from its media-store uri.
     */
    private val platformFactory = DefaultDataSource.Factory(context, httpFactory)

    override fun open(dataSpec: DataSpec): Long {
        var source = registry.sourceFor(dataSpec.uri)
        if (source != null && LazyStreamSource.isPlaceholder(source)) {
            val resolved = lazyResolver?.invoke(source)
                ?: throw IOException("Cannot resolve stream for ${source.trackId}")
            val bound = resolved.copy(sourceId = source.sourceId)
            registry.register(bound)
            source = bound
        }
        val url = source?.url ?: dataSpec.uri.toString()
        val headers = source?.let { registry.headersFor(it) } ?: emptyMap()
        val resolved = dataSpec.withUri(Uri.parse(url)).let { spec ->
            if (headers.isEmpty()) spec else spec.withAdditionalHeaders(headers)
        }
        val opened = when {
            source != null && source.kind == StreamSourceKind.ENCRYPTED -> encrypted(source)
            // A song the provider streams is kept on the device, so playing it again
            // downloads nothing.
            source != null -> cache.factory(platformFactory, source)?.createDataSource()
                ?: platformFactory.createDataSource()
            else -> platformFactory.createDataSource()
        }
        delegate = opened
        listeners.handTo(opened)
        return opened.open(resolved)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        reader().read(buffer, offset, length)

    override fun close() {
        delegate?.close()
        delegate = null
    }

    override fun getUri() = delegate?.uri ?: Uri.EMPTY

    override fun addTransferListener(transferListener: TransferListener) {
        // The listener belongs to this reader, so it is kept for every reader it opens and
        // handed to the one that is open now.
        listeners.add(transferListener)
        delegate?.addTransferListener(transferListener)
    }

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.responseHeaders ?: emptyMap()

    /** The reader that is open, which the body is read from. */
    private fun reader(): DataSource = delegate
        ?: throw IOException("The source is not open")

    /** The reader of a body that arrives encrypted. */
    private fun encrypted(source: StreamSource): DataSource {
        val cipher: StreamCipher = when (source.cipher) {
            BF_CBC_STRIPE -> StripeCipher(key(source))
            AES_128_CTR_VORBIS -> AesCtrVorbisCipher(key(source))
            else -> throw IOException("The source cipher ${source.cipher} is not known")
        }
        return EncryptedDataSource(httpFactory.createDataSource(), cipher)
    }

    /** The key the body is decrypted with, read from its hex. */
    private fun key(source: StreamSource): ByteArray {
        val hex = source.key ?: throw IOException("The encrypted source has no key")
        if (hex.length % 2 != 0) throw IOException("The source key is not a whole number of bytes")
        return ByteArray(hex.length / 2) { at ->
            val pair = hex.substring(at * 2, at * 2 + 2)
            pair.toIntOrNull(16)?.toByte() ?: throw IOException("The source key is not hex")
        }
    }

    companion object {
        /** The cipher Deezer encrypts its streams in. */
        const val BF_CBC_STRIPE: String = "bf_cbc_stripe"

        /** The cipher Spotify encrypts its Ogg Vorbis streams in (with a 0xa7-byte prefix). */
        const val AES_128_CTR_VORBIS: String = "aes_128_ctr_vorbis"
    }
}
