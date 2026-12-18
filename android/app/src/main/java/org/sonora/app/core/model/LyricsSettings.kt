package org.sonora.app.core.model

/**
 * A source the app can ask for lyrics.
 *
 * The [id] of a source is the name the native core knows it by, so a sheet is never credited
 * to a name the app made up.
 */
enum class LyricsSource(val id: String) {
    /** The watch panel of the song itself. */
    YOUTUBE_MUSIC("YouTube Music"),

    /** The Unison lyrics service. */
    UNISON("Unison"),

    /** The lrc.red lyrics service, which serves the sheets of Apple Music. */
    APPLE_MUSIC("Apple Music"),

    /** The LRCLIB lyrics service. */
    LRCLIB("LrcLib"),

    /** The Kugou lyrics service. */
    KUGOU("Kugou"),

    /** The NetEase lyrics service. */
    NETEASE("NetEase"),
    ;

    companion object {
        /** The sources a fresh install asks, in the order the desktop app prefers them. */
        val DEFAULT_ORDER: List<LyricsSource> = listOf(
            UNISON,
            APPLE_MUSIC,
            YOUTUBE_MUSIC,
            LRCLIB,
            KUGOU,
            NETEASE,
        )

        /**
         * The sources a fresh install asks, which is every source but the last two.
         *
         * Kugou and NetEase start switched off, the way they do on the desktop. They keep
         * their place in the order, so turning one on does not move it.
         */
        val DEFAULT_ENABLED: Set<LyricsSource> = DEFAULT_ORDER.take(4).toSet()
    }
}

/**
 * A writing system whose lyrics can be given a romanization.
 *
 * The [id] of a writing system is the name the native core knows it by.
 */
enum class WritingSystem(val id: String) {
    /** Japanese, written in kana or kanji. */
    JAPANESE("japanese"),

    /** Chinese, written in hanzi. */
    CHINESE("chinese"),

    /** Korean, written in hangul. */
    KOREAN("korean"),

    /** Cyrillic, as Russian and Ukrainian are written. */
    CYRILLIC("cyrillic"),

    /** Greek. */
    GREEK("greek"),

    /** Arabic. */
    ARABIC("arabic"),

    /** Every other writing system. */
    OTHER("other"),
    ;

    companion object {
        /** The writing systems a fresh install romanizes. */
        val DEFAULT: Set<WritingSystem> = setOf(JAPANESE, CHINESE, KOREAN)

        /** Returns the writing system named by [id], or null when the name is unknown. */
        fun fromId(id: String): WritingSystem? = entries.firstOrNull { system ->
            system.id == id
        }
    }
}

/**
 * The lyrics settings the listener chose.
 *
 * The settings belong to the listener rather than to the native core, so the app sends them
 * with every lookup.
 */
data class LyricsPreferences(
    /** Whether lyrics are looked up at all. */
    val enabled: Boolean = true,
    /** Whether a sheet timed word by word wins over one timed line by line. */
    val wordSyncedFirst: Boolean = true,
    /** Whether the sheets are given a romanization. */
    val romanized: Boolean = false,
    /** The writing systems whose lyrics are given a romanization. */
    val scripts: Set<WritingSystem> = WritingSystem.DEFAULT,
    /** Every source, in the order the listener prefers them. */
    val order: List<LyricsSource> = LyricsSource.DEFAULT_ORDER,
    /** The sources the listener wants asked. */
    val enabledSources: Set<LyricsSource> = LyricsSource.DEFAULT_ENABLED,
) {
    /** The settings as the native core takes them. */
    val request: LyricsRequest
        get() = LyricsRequest(
            enabled = enabled,
            wordSyncedFirst = wordSyncedFirst,
            romanized = romanized,
            scripts = scripts.map { system -> system.id },
            sources = order.filter { source -> source in enabledSources }.map { source -> source.id },
        )

    /** The settings with one source moved one place up or down the list. */
    fun moved(source: LyricsSource, gap: Int): LyricsPreferences {
        val index = order.indexOf(source)
        val target = index + gap
        if (index < 0 || target < 0 || target >= order.size) return this
        val moved = order.toMutableList()
        moved.removeAt(index)
        moved.add(target, source)
        return copy(order = moved)
    }

    companion object {
        /**
         * The order the sources are asked in.
         *
         * The order the listener saved comes first, the way it was saved. A source added since
         * that order was saved lands where a fresh install has it, right after the source
         * before it, so a listener who never touched the order sees the new source where it
         * belongs rather than at the end.
         */
        fun orderOf(stored: List<LyricsSource>): List<LyricsSource> {
            val order = mutableListOf<LyricsSource>()
            for (source in stored) {
                if (source !in order) order.add(source)
            }
            for ((index, source) in LyricsSource.DEFAULT_ORDER.withIndex()) {
                if (source in order) continue
                val before = LyricsSource.DEFAULT_ORDER.take(index)
                    .asReversed()
                    .firstOrNull { earlier -> earlier in order }
                order.add(before?.let { order.indexOf(it) + 1 } ?: order.size, source)
            }
            return order
        }
    }
}
