@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.sonora.app.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonNames

/** The kinds of cards a YouTube Music home shelf can contain. */
enum class HomeItemKind {
    Track,
    Album,
    Artist,
    Playlist,
    Genre,
}

/** One card in a guest home shelf, normalized across Rust enum and flat JSON forms. */
@Serializable(with = HomeItemSerializer::class)
data class HomeItem(
    val kind: HomeItemKind,
    val id: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val cover: String? = null,
    val track: Track? = null,
    val album: Album? = null,
    val artist: Artist? = null,
    val playlist: Playlist? = null,
)

/** One titled shelf in the guest home feed. */
@Serializable
data class HomeSection(
    val title: String = "",
    val items: List<HomeItem> = emptyList(),
    val tracks: List<Track> = emptyList(),
    /** The page that shows more of this shelf, when the provider has one. */
    val more: SectionLink? = null,
) {
    /** All playable tracks represented by this shelf. */
    val allTracks: List<Track>
        get() = tracks + items.mapNotNull { it.track }
}

/**
 * The page a shelf's heading opens.
 *
 * The kind says which page it is: the new releases, the provider's editors' picks, or a shelf
 * of the provider's own, named by its id.
 */
@Serializable
data class SectionLink(
    val kind: String = "",
    val id: String? = null,
) {
    /** Whether the link names a shelf of the provider's own. */
    val isShelf: Boolean
        get() = kind.equals("shelf", ignoreCase = true) && !id.isNullOrBlank()

    /** Whether the link opens the new releases of the followed artists. */
    val isReleases: Boolean
        get() = kind.equals("releases", ignoreCase = true)

    /** Whether the link opens the page of what the provider's editors picked. */
    val isPicks: Boolean
        get() = kind.equals("picks", ignoreCase = true)
}

/** The guest home feed returned by the native bridge. */
@Serializable
data class HomeFeed(
    @JsonNames("listen_again")
    val listenAgain: List<HomeItem> = emptyList(),
    @JsonNames("quick_picks")
    val quickPicks: List<Track> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
)

/** Reads Rust's externally tagged `GenreItem` as well as simple `{kind,item}` cards. */
internal object HomeItemSerializer : KSerializer<HomeItem> {
    override val descriptor: SerialDescriptor =
        kotlinx.serialization.descriptors.buildClassSerialDescriptor("HomeItem")

    override fun deserialize(decoder: Decoder): HomeItem {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("HomeItem can only be decoded from JSON")
        val element = jsonDecoder.decodeJsonElement()
        val json = jsonDecoder.json
        val objectValue = element as? JsonObject ?: return HomeItem(HomeItemKind.Genre)

        val wrapped = wrappedPayload(objectValue)
        if (wrapped != null) {
            val (kind, payload) = wrapped
            return decodeKind(kind, payload, json)
        }

        val declared = (objectValue["kind"] as? JsonPrimitive)?.contentOrNull
        if (declared != null) {
            val kind = kindFrom(declared) ?: HomeItemKind.Genre
            val payload = objectValue[kindKey(kind)] ?: objectValue["item"] ?: objectValue
            return decodeKind(kind, payload, json)
        }

        return infer(objectValue, json)
    }

    override fun serialize(encoder: Encoder, value: HomeItem) {
        throw UnsupportedOperationException("HomeItem is read from the native bridge")
    }

    private fun wrappedPayload(value: JsonObject): Pair<HomeItemKind, JsonElement>? {
        for (kind in HomeItemKind.entries) {
            val key = kindKey(kind)
            val match = value.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
            if (match != null) return kind to match.value
        }
        return null
    }

    private fun decodeKind(
        kind: HomeItemKind,
        payload: JsonElement,
        json: kotlinx.serialization.json.Json,
    ): HomeItem = when (kind) {
        HomeItemKind.Track -> {
            val track = json.decodeFromJsonElement(Track.serializer(), payload)
            HomeItem(
                kind = kind,
                id = track.id,
                title = track.name,
                subtitle = track.artistNames,
                cover = track.cover,
                track = track,
            )
        }
        HomeItemKind.Album -> {
            val album = json.decodeFromJsonElement(Album.serializer(), payload)
            HomeItem(
                kind = kind,
                id = album.id,
                title = album.name,
                subtitle = album.artistNames,
                cover = album.coverLarge ?: album.cover,
                album = album,
            )
        }
        HomeItemKind.Artist -> {
            val artist = json.decodeFromJsonElement(Artist.serializer(), payload)
            HomeItem(
                kind = kind,
                id = artist.id,
                title = artist.name,
                cover = artist.artworkUrl,
                artist = artist,
            )
        }
        HomeItemKind.Playlist -> {
            val playlist = json.decodeFromJsonElement(Playlist.serializer(), payload)
            HomeItem(
                kind = kind,
                id = playlist.id,
                title = playlist.name,
                subtitle = playlist.owner,
                cover = playlist.artworkUrl,
                playlist = playlist,
            )
        }
        HomeItemKind.Genre -> {
            val objectValue = payload as? JsonObject
            HomeItem(
                kind = kind,
                id = objectValue?.get("id")?.let { (it as? JsonPrimitive)?.contentOrNull },
                title = (
                    objectValue?.get("title") ?: objectValue?.get("name")
                )?.let { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
                cover = objectValue?.get("cover")?.let { (it as? JsonPrimitive)?.contentOrNull },
            )
        }
    }

    private fun infer(
        value: JsonObject,
        json: kotlinx.serialization.json.Json,
    ): HomeItem {
        if (value["track"] != null) {
            return decodeKind(HomeItemKind.Track, value.getValue("track"), json)
        }
        if (value["album"] != null) {
            return decodeKind(HomeItemKind.Album, value.getValue("album"), json)
        }
        if (value["artist"] != null) {
            return decodeKind(HomeItemKind.Artist, value.getValue("artist"), json)
        }
        if (value["playlist"] != null) {
            return decodeKind(HomeItemKind.Playlist, value.getValue("playlist"), json)
        }
        if (value.containsKey("playable") || value.containsKey("artist_refs")) {
            return decodeKind(HomeItemKind.Track, value, json)
        }
        if (value.containsKey("owner")) {
            return decodeKind(HomeItemKind.Playlist, value, json)
        }
        if (value.containsKey("year") || value.containsKey("track_count")) {
            return decodeKind(HomeItemKind.Album, value, json)
        }
        return decodeKind(HomeItemKind.Artist, value, json)
    }

    private fun kindFrom(value: String): HomeItemKind? = when (value.lowercase()) {
        "track", "song" -> HomeItemKind.Track
        "album", "release" -> HomeItemKind.Album
        "artist" -> HomeItemKind.Artist
        "playlist" -> HomeItemKind.Playlist
        "genre" -> HomeItemKind.Genre
        else -> null
    }

    private fun kindKey(kind: HomeItemKind): String = when (kind) {
        HomeItemKind.Track -> "track"
        HomeItemKind.Album -> "album"
        HomeItemKind.Artist -> "artist"
        HomeItemKind.Playlist -> "playlist"
        HomeItemKind.Genre -> "genre"
    }
}
