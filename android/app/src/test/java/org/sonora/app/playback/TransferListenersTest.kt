package org.sonora.app.playback

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins that a listener the player gives before the source is open still reaches the reader. */
class TransferListenersTest {
    /** A reader that counts the listeners it was given. */
    private class Reader : DataSource {
        val listeners = mutableListOf<TransferListener>()

        override fun addTransferListener(transferListener: TransferListener) {
            listeners.add(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long = 0

        override fun getUri(): Uri = throw UnsupportedOperationException("the reader is not opened")

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = -1

        override fun close() = Unit
    }

    /** A listener that only says it was called. */
    private class Listener : TransferListener {
        override fun onTransferInitializing(dataSource: DataSource, dataSpec: DataSpec, totalBytes: Boolean) = Unit

        override fun onTransferStart(dataSource: DataSource, dataSpec: DataSpec, totalBytes: Boolean) = Unit

        override fun onBytesTransferred(
            dataSource: DataSource,
            dataSpec: DataSpec,
            totalBytes: Boolean,
            bytesTransferred: Int,
        ) = Unit

        override fun onTransferEnd(dataSource: DataSource, dataSpec: DataSpec, totalBytes: Boolean) = Unit
    }

    @Test
    fun `a listener given before the source is open reaches the reader`() {
        val listeners = TransferListeners()
        val reader = Reader()

        listeners.add(Listener())
        listeners.handTo(reader)

        assertEquals(1, reader.listeners.size)
    }

    @Test
    fun `every listener given before the source is open reaches the reader`() {
        val listeners = TransferListeners()
        val reader = Reader()

        listeners.add(Listener())
        listeners.add(Listener())
        listeners.handTo(reader)

        assertEquals(2, reader.listeners.size)
    }
}
