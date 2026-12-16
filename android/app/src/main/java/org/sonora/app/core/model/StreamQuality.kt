package org.sonora.app.core.model

/**
 * The stream level the listener asks a service for.
 *
 * The levels are the ones the shared music core names, so the same choice reaches the desktop
 * app and this one. [id] is the stable name the native bridge takes.
 */
enum class StreamQuality(val id: String) {
    /** The smallest level, for a metered connection. */
    LOW("low"),

    /** The ordinary level. */
    NORMAL("normal"),

    /** The best lossy level. */
    HIGH("high"),

    /** A lossless level. */
    LOSSLESS("lossless"),

    /** The best level of all, when a service has more than one lossless one. */
    HI_RES("hi-res"),
    ;

    companion object {
        /** The levels a service serves, best first. */
        val BEST_FIRST: List<StreamQuality> = entries.reversed()

        /** Returns the level named by [id], or null when the name is unknown. */
        fun fromId(id: String?): StreamQuality? = entries.firstOrNull { quality ->
            quality.id == id
        }

        /**
         * The level that stands in for [quality] among [offers]: the best at or below it, or the
         * lowest offered when every one of them is above it.
         */
        fun within(quality: StreamQuality, offers: List<StreamQuality>): StreamQuality {
            val below = offers.filter { offer -> offer <= quality }.maxOrNull()
            return below ?: offers.minOrNull() ?: quality
        }
    }
}
