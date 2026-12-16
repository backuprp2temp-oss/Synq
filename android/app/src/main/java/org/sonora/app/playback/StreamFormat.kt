package org.sonora.app.playback

import java.util.Locale

/** The names of the encodings a provider serves a stream as. */
object StreamFormat {
    /**
     * The name of a codec as the listener knows it.
     *
     * A provider names its codecs as the MIME type does, so `mp4a.40.5` is AAC and `opus` is
     * Opus. A codec with no name of its own keeps the one the provider gave.
     */
    fun codecName(codec: String): String {
        val name = codec.trim()
        return when {
            name.isEmpty() -> ""
            name.startsWith("mp4a", ignoreCase = true) -> "AAC"
            name.startsWith("opus", ignoreCase = true) -> "Opus"
            name.startsWith("vorbis", ignoreCase = true) -> "Vorbis"
            name.startsWith("flac", ignoreCase = true) -> "FLAC"
            name.startsWith("mp3", ignoreCase = true) ||
                name.startsWith("mpeg", ignoreCase = true) -> "MP3"
            else -> name.uppercase(Locale.getDefault())
        }
    }
}
