package org.sonora.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The gain the player applies to the sound it renders. */
class GainAudioProcessorTest {
    @Test
    fun `a sound that is not changed comes out as it went in`() {
        val processor = processor()

        val output = processor.run(1000, -1000)

        assertEquals(1000, output.getShort(0).toInt())
        assertEquals(-1000, output.getShort(2).toInt())
    }

    @Test
    fun `a loud sound is turned down`() {
        val processor = processor()
        processor.setGain(0.5f)

        val output = processor.run(2000, -2000)

        assertEquals(1000, output.getShort(0).toInt())
        assertEquals(-1000, output.getShort(2).toInt())
    }

    @Test
    fun `a quiet sound is raised as far as the samples allow`() {
        val processor = processor()
        processor.setGain(4f)

        val output = processor.run(10_000, -10_000)

        assertEquals(32_767, output.getShort(0).toInt())
        assertEquals(-32_768, output.getShort(2).toInt())
    }

    @Test
    fun `a sound in a shape the processor cannot scale is left alone`() {
        val processor = GainAudioProcessor()
        val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_FLOAT)

        assertEquals(AudioProcessor.AudioFormat.NOT_SET, processor.configure(format))
        assertFalse(processor.isActive)
    }

    @Test
    fun `the gain the processor holds is the one it was given`() {
        val processor = processor()

        assertEquals(1f, processor.gain(), 0.0001f)

        processor.setGain(1.25f)

        assertEquals(1.25f, processor.gain(), 0.0001f)
    }

    @Test
    fun `non-finite or negative gain values fall back to unity`() {
        val processor = processor()

        processor.setGain(Float.NaN)
        assertEquals(1f, processor.gain(), 0.0001f)

        processor.setGain(Float.POSITIVE_INFINITY)
        assertEquals(1f, processor.gain(), 0.0001f)

        processor.setGain(-2f)
        assertEquals(1f, processor.gain(), 0.0001f)
    }

    @Test
    fun `a body that holds no whole sample is taken as it is`() {
        val processor = processor()
        val input = ByteBuffer.allocateDirect(1).order(ByteOrder.nativeOrder())
        input.put(0x7F)
        input.flip()

        processor.queueInput(input)

        assertEquals(0, input.remaining())
    }

    /** A processor that is ready to scale sixteen-bit sound. */
    private fun processor(): GainAudioProcessor {
        val processor = GainAudioProcessor()
        val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        val configured = processor.configure(format)
        assertTrue(configured != AudioProcessor.AudioFormat.NOT_SET)
        return processor
    }

    /** Runs two samples through the processor and answers the sound it made. */
    private fun GainAudioProcessor.run(first: Int, second: Int): ByteBuffer {
        val input = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        input.putShort(first.toShort()).putShort(second.toShort())
        input.flip()
        queueInput(input)
        return getOutput()
    }
}
