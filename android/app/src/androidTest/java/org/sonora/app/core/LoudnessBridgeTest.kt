package org.sonora.app.core

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.playback.GainAudioProcessor

/**
 * Pins the gain a song plays at on a real device or emulator.
 *
 * The rule is the one the desktop follows, so the native core holds it and the player only
 * multiplies the sound with it. Both halves are checked here, on the device, so the boundary
 * between them is known to carry the gain the core worked out.
 */
@RunWith(AndroidJUnit4::class)
class LoudnessBridgeTest {
    @Test
    fun aLoudSongIsTurnedDown() {
        SonoraCore.requireNativeLibrary()

        val gain = SonoraCore.nativeLoudnessGain(-8.0, 0.0, true)

        assertTrue("gain $gain", gain < 1.0 && gain > 0.5)
    }

    @Test
    fun aQuietSongIsRaisedAsFarAsItsPeakLeavesRoomFor() {
        SonoraCore.requireNativeLibrary()

        val gain = SonoraCore.nativeLoudnessGain(-26.0, 0.5, true)

        assertEquals(2.0, gain, 0.0001)
    }

    @Test
    fun everySongPlaysAsItIsWhileNormalisationIsOff() {
        SonoraCore.requireNativeLibrary()

        assertEquals(1.0, SonoraCore.nativeLoudnessGain(-8.0, 0.0, false), 0.0001)
        assertEquals(1.0, SonoraCore.nativeLoudnessGain(-26.0, 0.5, false), 0.0001)
    }

    @Test
    fun theSoundThePlayerRendersCarriesTheGain() {
        SonoraCore.requireNativeLibrary()

        val gain = SonoraCore.nativeLoudnessGain(-8.0, 0.0, true).toFloat()
        val processor = GainAudioProcessor()
        val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.setGain(gain)

        val input = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        input.putShort(10_000.toShort()).putShort((-10_000).toShort())
        input.flip()
        processor.queueInput(input)
        val output = processor.getOutput()

        val sample = output.getShort(0).toInt()
        val wanted = (10_000 * gain).toInt()
        assertTrue("sample $sample, wanted $wanted", kotlin.math.abs(sample - wanted) <= 1)
    }
}
