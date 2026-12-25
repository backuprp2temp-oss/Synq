package org.sonora.app.ui.playlists

import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.sonora.app.core.model.Track

/** Maximum number of tracks Spotify's public embed HTML includes for anonymous visitors. */
internal const val SPOTIFY_EMBED_TRACK_LIMIT = 100

private const val DEFAULT_PLAYLIST_NAME = "Imported playlist"

private val jsonParser = Json { ignoreUnknownKeys = true }

private val SPOTIFY_URL_REGEX = Regex(
    """(?:https?://)?open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?(?:embed/)?playlist/([A-Za-z0-9]+)""",
    RegexOption.IGNORE_CASE,
)
private val SPOTIFY_URI_REGEX = Regex("""spotify:playlist:([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
private val NEXT_DATA_REGEX = Regex(
    """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)
private val LEADING_INDEX_REGEX = Regex("""^\s*(?:\d+[.)]\s*|[-*•]\s+)""")
private val EXTINF_REGEX = Regex("""^#EXTINF:\s*(-?\d+)\s*,\s*(.+)$""", RegexOption.IGNORE_CASE)
private val SEPARATORS = listOf(" — ", " – ", " - ", " | ", "\t")
private val TOKEN_SPLIT_REGEX = Regex("""[^a-z0-9]+""")
private val BRACKET_NOISE_REGEX = Regex(
    """\s*[\(\[]\s*(?:(?:feat\.?|ft\.?|featuring)\s+[^)\]]+|from\s+["'“][^"'”]+["'”]|from\s+[^)\]]+|official\s+[^)\]]*|bonus\s+track|remaster(?:ed)?(?:\s+\d{4})?|original\s+motion\s+picture\s+soundtrack|audio|video|lyric(?:s|\s+video)?|deluxe\s+edition|explicit|clean|version)\s*[\)\]]""",
    RegexOption.IGNORE_CASE,
)
private val DASH_NOISE_REGEX = Regex(
    """\s*[-–—]\s*(?:remaster(?:ed)?(?:\s+\d{4})?|radio\s+edit|single\s+version|album\s+version|bonus\s+track|from\s+.+|official\s+.+)\s*$""",
    RegexOption.IGNORE_CASE,
)
private val FEAT_SUFFIX_REGEX = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.+$""", RegexOption.IGNORE_CASE)
private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|;|/|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bx\b)\s*""", RegexOption.IGNORE_CASE)
private val WHITESPACE_REGEX = Regex("""\s+""")

/** One un-matched track read from a Spotify embed link, CSV, M3U, or pasted list. */
data class ImportedTrackSeed(
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val isrc: String? = null,
    val durationMillis: Long? = null,
) {
    /** Compact search phrase handed to the active provider's search engine. */
    fun searchQuery(): String = listOf(title, artist)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .trim()
}

/** Result of parsing an external playlist source before matching against YouTube Music. */
data class ParsedPlaylist(
    val name: String,
    val tracks: List<ImportedTrackSeed>,
    val sourceLabel: String,
    /** True when the Spotify embed HTML returned its 100-song cap and may have more tracks. */
    val truncatedAtEmbedLimit: Boolean = false,
)

/** Extracts a Spotify playlist id from a web URL, embed URL, intl URL, or `spotify:` URI. */
internal fun parseSpotifyPlaylistId(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    SPOTIFY_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    SPOTIFY_URI_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    return null
}

/**
 * Parses Spotify's public embed page HTML without using any API key or OAuth token.
 *
 * Returns null if the page does not contain recognizable embed playlist metadata.
 */
internal fun parseSpotifyEmbedHtml(html: String): ParsedPlaylist? {
    val payload = NEXT_DATA_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim() ?: return null
    val root = runCatching { jsonParser.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return null
    val entity = root
        .obj("props")
        ?.obj("pageProps")
        ?.obj("state")
        ?.obj("data")
        ?.obj("entity")
        ?: return null

    val name = entity.str("name") ?: entity.str("title") ?: DEFAULT_PLAYLIST_NAME
    val rawTracks = entity.arr("trackList") ?: return null
    val tracks = rawTracks.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val title = obj.str("title")?.trim().orEmpty()
        if (title.isEmpty()) return@mapNotNull null
        val subtitle = obj.str("subtitle")?.replace('\u00A0', ' ')?.trim().orEmpty()
        val duration = obj.long("duration")?.takeIf { it > 0L }
        ImportedTrackSeed(
            title = title,
            artist = subtitle,
            durationMillis = duration,
        )
    }
    if (tracks.isEmpty()) return null
    return ParsedPlaylist(
        name = name.trim().ifEmpty { DEFAULT_PLAYLIST_NAME },
        tracks = tracks,
        sourceLabel = "Spotify",
        truncatedAtEmbedLimit = tracks.size >= SPOTIFY_EMBED_TRACK_LIMIT,
    )
}

/** Parses a CSV export from Exportify, TuneMyMusic, Soundiiz, Apple Music, or similar tools. */
internal fun parseCsvPlaylist(
    content: String,
    fallbackName: String = DEFAULT_PLAYLIST_NAME,
): ParsedPlaylist {
    val cleaned = content.removePrefix("\uFEFF")
    val rows = parseCsvRows(cleaned).filter { row -> row.any { it.isNotBlank() } }
    if (rows.isEmpty()) {
        return ParsedPlaylist(fallbackName, emptyList(), sourceLabel = "CSV")
    }

    val header = rows.first().map { it.trim().lowercase() }
    val titleIdx = findColumn(
        header,
        listOf("track name", "song title", "song name", "title", "track", "song", "name"),
    )
    val artistIdx = findColumn(
        header,
        listOf(
            "artist name(s)",
            "artist names",
            "artist name",
            "artists",
            "artist",
            "performer",
            "creator",
        ),
    )
    val albumIdx = findColumn(header, listOf("album name", "album title", "album"))
    val isrcIdx = findColumn(header, listOf("isrc", "track isrc"))
    val durationMsIdx = findColumn(header, listOf("duration (ms)", "duration ms", "duration_ms", "length (ms)"))
    val durationSecIdx = findColumn(header, listOf("duration (s)", "duration sec", "duration_s", "duration"))

    val hasHeader = titleIdx != -1 || artistIdx != -1
    val dataRows = if (hasHeader) rows.drop(1) else rows
    val effectiveTitleIdx = if (titleIdx != -1) titleIdx else 0
    val effectiveArtistIdx = if (artistIdx != -1) artistIdx else 1

    val tracks = dataRows.mapNotNull { row ->
        val title = row.getOrNull(effectiveTitleIdx)?.trim().orEmpty()
        if (title.isEmpty()) return@mapNotNull null
        val artist = row.getOrNull(effectiveArtistIdx)
            ?.replace(';', ',')
            ?.trim()
            .orEmpty()
        val album = if (albumIdx != -1) row.getOrNull(albumIdx)?.trim()?.ifEmpty { null } else null
        val isrc = if (isrcIdx != -1) row.getOrNull(isrcIdx)?.trim()?.ifEmpty { null } else null
        val durationMillis = when {
            durationMsIdx != -1 -> row.getOrNull(durationMsIdx)?.trim()?.toLongOrNull()
            durationSecIdx != -1 -> parseDurationMillis(row.getOrNull(durationSecIdx)?.trim())
            else -> null
        }
        ImportedTrackSeed(
            title = title,
            artist = artist,
            album = album,
            isrc = isrc,
            durationMillis = durationMillis?.takeIf { it > 0L },
        )
    }

    return ParsedPlaylist(
        name = fallbackName.trim().ifEmpty { DEFAULT_PLAYLIST_NAME },
        tracks = tracks,
        sourceLabel = "CSV",
    )
}

/** Parses standard M3U / M3U8 playlists using `#EXTINF` labels or filename fallbacks. */
internal fun parseM3uPlaylist(
    content: String,
    fallbackName: String = DEFAULT_PLAYLIST_NAME,
): ParsedPlaylist {
    val lines = content.removePrefix("\uFEFF").lines()
    var playlistName = fallbackName.trim().ifEmpty { DEFAULT_PLAYLIST_NAME }
    var pendingSeed: ImportedTrackSeed? = null
    val tracks = mutableListOf<ImportedTrackSeed>()

    for (rawLine in lines) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue
        when {
            line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                val parsedName = line.substringAfter(':').trim()
                if (parsedName.isNotEmpty()) playlistName = parsedName
            }
            line.startsWith("#EXTINF:", ignoreCase = true) -> {
                val match = EXTINF_REGEX.matchEntire(line)
                if (match != null) {
                    val seconds = match.groupValues[1].toLongOrNull()
                    val label = match.groupValues[2].trim()
                    val seed = parseLineToSeed(label, artistFirst = true)
                    if (seed != null) {
                        pendingSeed = seed.copy(
                            durationMillis = seconds?.takeIf { it > 0L }?.times(1000L),
                        )
                    }
                }
            }
            line.startsWith("#") -> continue
            else -> {
                val seed = pendingSeed ?: filenameToSeed(line)
                pendingSeed = null
                if (seed != null) tracks += seed
            }
        }
    }
    pendingSeed?.let { tracks += it }

    return ParsedPlaylist(
        name = playlistName,
        tracks = tracks,
        sourceLabel = "M3U",
    )
}

/** Parses pasted plain-text track lists (one song per line). */
internal fun parseTextTrackList(
    content: String,
    fallbackName: String = DEFAULT_PLAYLIST_NAME,
): ParsedPlaylist {
    val tracks = content.removePrefix("\uFEFF")
        .lines()
        .mapNotNull { line -> parseLineToSeed(line, artistFirst = false) }
    return ParsedPlaylist(
        name = fallbackName.trim().ifEmpty { DEFAULT_PLAYLIST_NAME },
        tracks = tracks,
        sourceLabel = "Text",
    )
}

/** Strips noisy edition/video/movie tags so search engines match the core song title. */
internal fun cleanTitleForSearch(title: String): String {
    var cleaned = title.trim()
    cleaned = cleaned.replace(BRACKET_NOISE_REGEX, " ")
    cleaned = cleaned.replace(DASH_NOISE_REGEX, " ")
    cleaned = cleaned.replace(FEAT_SUFFIX_REGEX, " ")
    cleaned = cleaned.replace(WHITESPACE_REGEX, " ").trim()
    return cleaned.ifEmpty { title.trim() }
}

/** Extracts the lead artist from multi-artist credits that otherwise break search. */
internal fun primaryArtist(artist: String): String {
    val first = ARTIST_SPLIT_REGEX.split(artist.trim())
        .firstOrNull { it.isNotBlank() }
        ?.trim()
    return first.orEmpty()
}

/** Builds ordered fallback search queries for [seed], cleanest first. */
internal fun searchQueriesForSeed(seed: ImportedTrackSeed): List<String> {
    val cleanTitle = cleanTitleForSearch(seed.title)
    val leadArtist = primaryArtist(seed.artist)
    return buildList {
        if (leadArtist.isNotBlank()) add("$cleanTitle $leadArtist")
        val raw = seed.searchQuery()
        if (raw.isNotBlank()) add(raw)
        if (cleanTitle.isNotBlank()) add(cleanTitle)
        if (seed.title.isNotBlank()) add(seed.title.trim())
    }.map { it.replace(WHITESPACE_REGEX, " ").trim() }
        .filter { it.isNotEmpty() }
        .distinct()
}

/** Scores how closely [candidate] matches [seed] on a 0..100 scale. */
internal fun scoreTrackMatch(seed: ImportedTrackSeed, candidate: Track): Int {
    val rawTitle = tokenOverlap(seed.title, candidate.name)
    val cleanTitle = tokenOverlap(
        cleanTitleForSearch(seed.title),
        cleanTitleForSearch(candidate.name),
    )
    val titleScore = maxOf(rawTitle, cleanTitle)
    val artistScore = if (seed.artist.isBlank()) {
        0.7
    } else {
        maxOf(
            tokenOverlap(seed.artist, candidate.artistNames),
            tokenOverlap(primaryArtist(seed.artist), candidate.artistNames),
        )
    }
    val durationBonus = seed.durationMillis?.let { target ->
        val actual = candidate.durationMillis
        if (target <= 0L || actual <= 0L) {
            0.0
        } else {
            val diff = abs(target - actual)
            when {
                diff <= 3_000L -> 15.0
                diff <= 8_000L -> 10.0
                diff <= 20_000L -> 4.0
                diff >= 90_000L -> -15.0
                else -> 0.0
            }
        }
    } ?: 0.0

    val raw = (titleScore * 55.0) + (artistScore * 30.0) + durationBonus
    return raw.toInt().coerceIn(0, 100)
}

private fun parseLineToSeed(rawLine: String, artistFirst: Boolean): ImportedTrackSeed? {
    val cleaned = rawLine.trim().replace(LEADING_INDEX_REGEX, "").trim()
    if (cleaned.isEmpty()) return null

    for (sep in SEPARATORS) {
        val index = cleaned.indexOf(sep)
        if (index > 0 && index < cleaned.length - sep.length) {
            val left = cleaned.substring(0, index).trim()
            val right = cleaned.substring(index + sep.length).trim()
            if (left.isNotEmpty() && right.isNotEmpty()) {
                return if (artistFirst) {
                    ImportedTrackSeed(title = right, artist = left)
                } else {
                    ImportedTrackSeed(title = left, artist = right)
                }
            }
        }
    }

    val byIndex = cleaned.lastIndexOf(" by ")
    if (byIndex > 0 && byIndex < cleaned.length - 4) {
        val title = cleaned.substring(0, byIndex).trim()
        val artist = cleaned.substring(byIndex + 4).trim()
        if (title.isNotEmpty() && artist.isNotEmpty()) {
            return ImportedTrackSeed(title = title, artist = artist)
        }
    }

    return ImportedTrackSeed(title = cleaned)
}

private fun filenameToSeed(path: String): ImportedTrackSeed? {
    val base = path.substringAfterLast('/').substringAfterLast('\\')
        .substringBeforeLast('.')
        .trim()
    return if (base.isEmpty()) null else parseLineToSeed(base, artistFirst = true)
}

private fun parseCsvRows(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val currentRow = mutableListOf<String>()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            inQuotes -> {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i += 1
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            }
            c == '"' -> inQuotes = true
            c == ',' -> {
                currentRow += field.toString()
                field.setLength(0)
            }
            c == '\n' -> {
                currentRow += field.toString()
                field.setLength(0)
                rows += currentRow.toList()
                currentRow.clear()
            }
            c == '\r' -> Unit
            else -> field.append(c)
        }
        i += 1
    }
    if (field.isNotEmpty() || currentRow.isNotEmpty()) {
        currentRow += field.toString()
        rows += currentRow.toList()
    }
    return rows
}

private fun findColumn(header: List<String>, candidates: List<String>): Int {
    for (candidate in candidates) {
        val exact = header.indexOfFirst { it == candidate }
        if (exact != -1) return exact
    }
    for (candidate in candidates) {
        val partial = header.indexOfFirst { it.contains(candidate) }
        if (partial != -1) return partial
    }
    return -1
}

private fun parseDurationMillis(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    val parts = raw.split(':').mapNotNull { it.toLongOrNull() }
    return when (parts.size) {
        1 -> {
            val value = parts[0]
            if (value > 10_000L) value else value * 1000L
        }
        2 -> (parts[0] * 60L + parts[1]) * 1000L
        3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
        else -> null
    }
}

private fun tokenOverlap(a: String, b: String): Double {
    val normA = a.lowercase().trim()
    val normB = b.lowercase().trim()
    if (normA.isEmpty() || normB.isEmpty()) return 0.0
    if (normA == normB) return 1.0
    if (normB.contains(normA) || normA.contains(normB)) return 0.88

    val tokensA = TOKEN_SPLIT_REGEX.split(normA).filter { it.length > 1 }.toSet()
    val tokensB = TOKEN_SPLIT_REGEX.split(normB).filter { it.length > 1 }.toSet()
    if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
    val common = tokensA.count { it in tokensB }.toDouble()
    return common / minOf(tokensA.size, tokensB.size).coerceAtLeast(1)
}

private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
