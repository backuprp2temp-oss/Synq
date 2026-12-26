package org.sonora.app.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * The gain the player applies to the sound it renders.
 *
 * The listener can ask for every song to play at the same loudness. The provider says how loud a
 * song is and the core says what gain that takes, so this only has to multiply the samples.
 */
@OptIn(UnstableApi::class)
internal class GainAudioProcessor : BaseAudioProcessor() {
    /** The gain the samples are multiplied with. */
    @Volatile
    private var gain: Float = 1f

    /** Sets the gain the sound plays at. */
    fun setGain(value: Float) {
        gain = if (value.isFinite() && value >= 0f) value else 1f
    }

    /** The gain the sound plays at. */
    fun gain(): Float = gain

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            // A shape this processor cannot scale plays as it is.
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return AudioProcessor.AudioFormat(
            inputAudioFormat.sampleRate,
            inputAudioFormat.channelCount,
            inputAudioFormat.encoding,
        )
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val position = inputBuffer.position()
        val limit = inputBuffer.limit()
        val frames = (limit - position) / 2
        if (frames == 0) {
            // A body that holds no whole sample is taken as it is, so the player never waits
            // for bytes that will not come.
            inputBuffer.position(limit)
            return
        }
        val output = replaceOutputBuffer(frames * 2)
        val factor = gain
        if (factor == 1f) {
            // Bulk-copy unity gain samples instead of running per-sample float math.
            val oldLimit = inputBuffer.limit()
            inputBuffer.limit(position + frames * 2)
            output.put(inputBuffer)
            inputBuffer.limit(oldLimit)
            inputBuffer.position(limit)
            output.flip()
            return
        }
        var index = position
        repeat(frames) {
            // The sound arrives in little-endian samples, and leaves the same way.
            val sample = (inputBuffer.get(index + 1).toInt() shl 8) or
                (inputBuffer.get(index).toInt() and 0xFF)
            val scaled = (sample * factor).toInt().coerceIn(-32768, 32767)
            output.put((scaled and 0xFF).toByte())
            output.put(((scaled shr 8) and 0xFF).toByte())
            index += 2
        }
        inputBuffer.position(limit)
        output.flip()
    }
}
