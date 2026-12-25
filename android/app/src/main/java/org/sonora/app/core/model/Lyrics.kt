@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** The sheets every lyrics source answered with, best first. */
@Serializable
data class LyricsSheet(
    val hits: List<LyricsHit> = emptyList(),
) {
    /** The sheet the app shows first, which is the best one any source answered with. */
    val best: LyricsHit?
        get() = hits.firstOrNull()
}

/**
 * The lyrics settings the listener chose, carried in with the question.
 *
 * The settings belong to the listener rather than to the native core, so the app sends them
 * with every lookup.
 */
@Serializable
data class LyricsRequest(
    /** Whether lyrics are looked up at all. */
    val enabled: Boolean = true,
    /** Whether a sheet timed word by word wins over one timed line by line. */
    @SerialName("word_synced_first")
    val wordSyncedFirst: Boolean = true,
    /** Whether the sheets are given a romanization. */
    val romanized: Boolean = false,
    /** The writing systems whose lyrics are given a romanization. */
    val scripts: List<String> = emptyList(),
    /** The sources to ask, in the order the listener prefers them. */
    val sources: List<String> = emptyList(),
)

/** One sheet of lyrics, with the source it came from. */
@Serializable
data class LyricsHit(
    /** The name of the source that answered. */
    val source: String = "",
    /** The service the sheet has to be credited with, when its source asks for one. */
    val credit: LyricsCredit? = null,
    /** The page and submitter a community source asks to be credited with for this one sheet. */
    val attribution: LyricsAttribution? = null,
    /** The writers the source names for the song. */
    val writers: List<String> = emptyList(),
    /** The title the source matched the sheet under. */
    val title: String = "",
    /** The artist the source matched the sheet under. */
    val artist: String = "",
    /** Whether the source says the song has no words. */
    val instrumental: Boolean = false,
    /** Whether the sheet is timed line by line. */
    val synced: Boolean = false,
    /** The words of a sheet that is not timed. */
    val text: String = "",
    /** The timed lines of a sheet that is. */
    val lines: List<LyricsLine> = emptyList(),
) {
    /** Whether the sheet holds anything to show. */
    val hasContent: Boolean
        get() = if (synced) lines.any { it.text.isNotBlank() } else text.isNotBlank()

    /** The lines of a timed sheet, or one line for each line of a plain one. */
    val displayLines: List<LyricsLine>
        get() = if (synced) {
            lines
        } else {
            text.lines().map { LyricsLine(text = it) }
        }
}

/** The service a source's sheets come through, which has to be named with a link back. */
@Serializable
data class LyricsCredit(
    val name: String = "",
    val url: String = "",
)

/** The page and submitter a community source asks every app to credit. */
@Serializable
data class LyricsAttribution(
    val page: String = "",
    val submitter: LyricsSubmitter? = null,
)

/** The person who submitted a sheet, with their profile at the source. */
@Serializable
data class LyricsSubmitter(
    val name: String = "",
    val page: String = "",
)

/** One timed line of a sheet. */
@Serializable
data class LyricsLine(
    /** When the line is sung, in milliseconds from the start of the song. */
    @JsonNames("start_ms")
    val startMs: Long = 0L,
    /** When the line ends, when the source says so. */
    @JsonNames("end_ms")
    val endMs: Long? = null,
    val text: String = "",
    /** The same line written in another script, when the sheet was romanized. */
    val romanized: RomanizedText? = null,
    /** The words of the line, each with its own timing, when the sheet is worded. */
    val words: List<LyricsWord> = emptyList(),
)

/** One word of a worded line, with the moment it is sung. */
@Serializable
data class LyricsWord(
    @JsonNames("start_ms")
    val startMs: Long = 0L,
    @JsonNames("end_ms")
    val endMs: Long = 0L,
    val text: String = "",
)

/** A line written in another script, and which script it is. */
@Serializable
data class RomanizedText(
    val text: String = "",
    @JsonNames("writing_system")
    val writingSystem: String = "",
)
