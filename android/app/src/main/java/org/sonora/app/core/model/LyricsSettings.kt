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
    ;

    companion object {
        /** The sources a fresh install asks, in the order the desktop app prefers them. */
        val DEFAULT_ORDER: List<LyricsSource> = listOf(UNISON, APPLE_MUSIC, YOUTUBE_MUSIC, LRCLIB)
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
    val enabledSources: Set<LyricsSource> = LyricsSource.DEFAULT_ORDER.toSet(),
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
         * The sources the app knows come first, in the order it prefers them, and a source a
         * newer app named keeps the place it was given.
         */
        fun orderOf(stored: List<LyricsSource>): List<LyricsSource> =
            LyricsSource.DEFAULT_ORDER.filter { source -> source in stored } +
                stored.filter { source -> source !in LyricsSource.DEFAULT_ORDER }
    }
}
