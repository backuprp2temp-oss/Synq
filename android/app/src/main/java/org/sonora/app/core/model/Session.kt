package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** The capability descriptor version this Android app understands. */
const val SUPPORTED_CAPABILITY_VERSION: Int = 1

/** The exact provider and account slot that own provider-native ids. */
@Serializable
data class ProviderScope(
    /** The provider family, such as `youtube`. */
    val provider: String,
    /** The local account slot within that provider. */
    val account: String,
    /** The provider-native profile selected inside that account slot. */
    val profile: String,
) {
    /**
     * The scope as one name.
     *
     * The name says which provider, account and profile own an id, so a list kept for one
     * account is never shown beside another's.
     */
    val key: String
        get() = "$provider:$account:$profile"
}

/** The listener profile reported by the active provider. */
@Serializable
data class ProviderProfile(
    /** The provider-native account id. */
    val id: String = "",
    /** The listener's display name. */
    @SerialName("display_name")
    val displayName: String = "",
    /** The listener's avatar URL when the provider reports one. */
    val avatar: String? = null,
)

/** The shape of the active provider's library. */
@Serializable
enum class LibraryShape {
    @SerialName("saved")
    SAVED,

    @SerialName("catalog_fixed")
    CATALOG_FIXED,

    @SerialName("catalog_editable")
    CATALOG_EDITABLE,
}

/** One stable capability offered by the active provider session. */
@Serializable
data class ProviderCapability(
    /** The stable capability identifier used by the Android UI. */
    val key: String,
    /** The capability's value as sent by the native provider boundary. */
    val value: JsonElement,
) {
    /** The validated typed value carried by this capability. */
    val typedValue: CapabilityValue
        get() = CapabilityValue.decode(key, value)
}

/** The typed values a stable provider capability can carry. */
sealed interface CapabilityValue {
    /** The capability's presence is the whole answer. */
    data object Unit : CapabilityValue

    /** The collection kinds that can seed a provider-built station. */
    data class CollectionRadio(val seeds: List<String>) : CapabilityValue

    /** The stream levels a provider serves, best first. */
    data class Qualities(val offers: List<QualityOffer>) : CapabilityValue

    /** The initial interval between starting downloads, in milliseconds. */
    data class DownloadGap(val milliseconds: Long) : CapabilityValue

    /** The end of a list holding the songs added last. */
    data class SongArrival(val order: ArrivalOrder) : CapabilityValue

    /** The end of a playlist holding the songs added last. */
    data class PlaylistArrival(val order: ArrivalOrder) : CapabilityValue

    /** The public service identity used when reporting a listen. */
    data class PublicService(val domain: String, val ids: ServiceId) : CapabilityValue

    /** The kind of account page a provider offers. */
    data class AccountPages(val kind: AccountPageKind) : CapabilityValue

    /** The shape shared by a provider's artist banners. */
    data class BannerShape(val width: Int, val height: Int) : CapabilityValue

    /** A capability added by a newer provider, preserved without interpreting it. */
    data class Unknown(val type: String, val value: JsonElement) : CapabilityValue

    companion object {
        /** Decodes one value and checks that it belongs to the capability key. */
        fun decode(key: String, value: JsonElement): CapabilityValue {
            val objectValue = value as? JsonObject
                ?: error("the $key capability value is not an object")
            val type = (objectValue["type"] as? JsonPrimitive)?.contentOrNull
                ?: error("the $key capability value has no type")
            val expected = expectedType(key)
            if (expected == null) return Unknown(type, value)
            require(type == expected) {
                "the $key capability has the $type value, not $expected"
            }
            return when (expected) {
                "unit" -> Unit
                "collection_radio" -> CollectionRadio(objectValue.strings("seeds"))
                "qualities" -> Qualities(objectValue.offers())
                "download_gap" -> DownloadGap(objectValue.long("milliseconds"))
                "song_arrival" -> SongArrival(objectValue.arrival("order"))
                "playlist_arrival" -> PlaylistArrival(objectValue.arrival("order"))
                "public_service" -> PublicService(
                    domain = objectValue.string("domain"),
                    ids = serviceIdFrom(objectValue.string("ids")),
                )
                "account_pages" -> AccountPages(
                    kind = accountPageKindFrom(objectValue.string("kind")),
                )
                "banner_shape" -> BannerShape(
                    width = objectValue.int("width"),
                    height = objectValue.int("height"),
                )
                else -> error("the $key capability has an unsupported value type")
            }
        }

        /** The wire value type expected by a known capability key. */
        private fun expectedType(key: String): String? = when (key) {
            "collection_radio" -> "collection_radio"
            "qualities" -> "qualities"
            "download_gap" -> "download_gap"
            "song_arrival" -> "song_arrival"
            "playlist_arrival" -> "playlist_arrival"
            "public_service" -> "public_service"
            "account_pages" -> "account_pages"
            "banner_shape" -> "banner_shape"
            in UNIT_KEYS -> "unit"
            else -> null
        }
    }
}

/** One stream level offered by a provider. */
data class QualityOffer(
    /** The stable quality name. */
    val quality: String,
    /** The encoding used for this quality. */
    val encoding: CapabilityEncoding,
    /** Whether the quality is the best the track may reach. */
    val upTo: Boolean,
)

/** The encoding used by a provider's stream level. */
sealed interface CapabilityEncoding {
    /** Lossless FLAC. */
    data class Flac(val depth: Int, val rate: Int) : CapabilityEncoding

    /** Apple Lossless. */
    data class Alac(val depth: Int) : CapabilityEncoding

    /** Uncompressed PCM. */
    data class Pcm(val depth: Int) : CapabilityEncoding

    /** AAC at a bit rate in kilobits per second. */
    data class Aac(val kbps: Int) : CapabilityEncoding

    /** Vorbis at a bit rate in kilobits per second. */
    data class Vorbis(val kbps: Int) : CapabilityEncoding

    /** MP3 at a bit rate in kilobits per second. */
    data class Mp3(val kbps: Int) : CapabilityEncoding

    /** Opus at a bit rate in kilobits per second. */
    data class Opus(val kbps: Int) : CapabilityEncoding

    /** An encoding the app has no name for. */
    data object Other : CapabilityEncoding
}

/** The order in which newly added songs or playlists are listed. */
enum class ArrivalOrder {
    /** The oldest item comes first. */
    OLDEST_FIRST,

    /** The newest item comes first. */
    NEWEST_FIRST,
}

/** The service identity used when reporting a listen. */
enum class ServiceId {
    /** A generic public page. */
    PAGE,

    /** Spotify. */
    SPOTIFY,

    /** YouTube. */
    YOUTUBE,
}

/** The kind of account page a provider offers. */
enum class AccountPageKind {
    /** The listener's own profile page. */
    PROFILES,

    /** The listener's artist page. */
    ARTISTS,
}

/** The provider session currently selected in the native runtime. */
@Serializable
data class SessionSnapshot(
    /** The provider and account that own every id in this session. */
    val scope: ProviderScope,
    /** The active listener profile. */
    val profile: ProviderProfile,
    /** Whether the account is signed in rather than anonymous. */
    val authenticated: Boolean,
    /** How the provider's library is built. */
    val shape: LibraryShape,
    /** The version of the stable capability descriptor. */
    @SerialName("capabilities_version")
    val capabilitiesVersion: Int,
    /** The provider capabilities derived from the active session's explicit registrations. */
    @SerialName("capabilities")
    val providerCapabilities: List<ProviderCapability>,
    /** The Android-local epoch that changes whenever this provider session is replaced. */
    @SerialName("session_epoch")
    val sessionEpoch: Long = 0L,
) {
    init {
        require(capabilitiesVersion == SUPPORTED_CAPABILITY_VERSION) {
            "the capability descriptor uses unsupported version $capabilitiesVersion"
        }
        require(providerCapabilities.map { it.key }.distinct().size == providerCapabilities.size) {
            "the capability descriptor repeats a capability key"
        }
        providerCapabilities.forEach { it.typedValue }
    }
}

/** The result of initializing the native provider runtime. */
@Serializable
data class InitializeSnapshot(
    /** Whether the native runtime is ready for provider calls. */
    val ready: Boolean,
    /** The session selected during initialization. */
    val session: SessionSnapshot? = null,
)

/** One YouTube profile available in a browser cookie session. */
@Serializable
data class YouTubeAccount(
    /** The stable account id used to select this profile. */
    val id: String,
    /** The profile name shown by YouTube. */
    val name: String,
    /** The profile email shown by YouTube, when it reports one. */
    val detail: String? = null,
    /** The browser session index that owns this profile. */
    val authuser: Int,
    /** The YouTube profile page id, when the account has one. */
    @SerialName("page_id")
    val pageId: String? = null,
)

/** The YouTube profiles available in one browser cookie session. */
@Serializable
data class YouTubeAccounts(
    /** Every profile accepted by the cookie session. */
    val accounts: List<YouTubeAccount> = emptyList(),
)

/** The signed-in YouTube session and the profile selected for it. */
@Serializable
data class YouTubeSignIn(
    /** The active native provider session. */
    val session: SessionSnapshot,
    /** The selected YouTube profile. */
    val account: YouTubeAccount,
)

private val UNIT_KEYS = setOf(
    "account_pages",
    "ai_marks",
    "artist_bios",
    "comment_likes",
    "comment_writing",
    "comments",
    "downloads",
    "editable_library",
    "editors_picks",
    "file_deletion",
    "fixed_covers",
    "folder_edits",
    "isrc_lookup",
    "keeps",
    "new_releases",
    "pins",
    "plain_downloads",
    "playlist_covers",
    "playlist_files",
    "playlist_folders",
    "playlist_order",
    "playlist_visibility",
    "playcounts",
    "radio",
    "radio_stations",
    "reposts",
    "server_shares",
    "shelf_pages",
    "skip_segments",
    "smart_playlists",
    "song_pages",
    "tag_editing",
    "track_opens_details",
    "transcodes",
    "waveforms",
)

private fun JsonObject.string(name: String): String =
    (this[name] as? JsonPrimitive)?.contentOrNull
        ?: error("the capability value has no string $name")

private fun JsonObject.int(name: String): Int =
    (this[name] as? JsonPrimitive)?.intOrNull
        ?: error("the capability value has no integer $name")

private fun JsonObject.long(name: String): Long =
    (this[name] as? JsonPrimitive)?.longOrNull
        ?: error("the capability value has no integer $name")

private fun JsonObject.strings(name: String): List<String> {
    val array = this[name] as? JsonArray
        ?: error("the capability value has no $name array")
    return array.map { element ->
        (element as? JsonPrimitive)?.contentOrNull
            ?: error("the capability value has a non-string $name")
    }
}

private fun JsonObject.arrival(name: String): ArrivalOrder = when (string(name)) {
    "oldest_first" -> ArrivalOrder.OLDEST_FIRST
    "newest_first" -> ArrivalOrder.NEWEST_FIRST
    else -> error("the capability value has an unknown $name order")
}

private fun JsonObject.offers(): List<QualityOffer> {
    val array = this["offers"] as? JsonArray
        ?: error("the capability value has no offers array")
    return array.map { element ->
        val offer = element as? JsonObject
            ?: error("the capability value has a non-object offer")
        QualityOffer(
            quality = offer.string("quality"),
            encoding = offer.encoding(),
            upTo = (offer["up_to"] as? JsonPrimitive)?.booleanOrNull
                ?: error("the capability offer has no boolean up_to"),
        )
    }
}

private fun JsonObject.encoding(): CapabilityEncoding {
    val encoding = this["encoding"] as? JsonObject
        ?: error("the capability offer has no encoding")
    return when (encoding.string("type")) {
        "flac" -> CapabilityEncoding.Flac(
            depth = encoding.int("depth"),
            rate = encoding.int("rate"),
        )
        "alac" -> CapabilityEncoding.Alac(depth = encoding.int("depth"))
        "pcm" -> CapabilityEncoding.Pcm(depth = encoding.int("depth"))
        "aac" -> CapabilityEncoding.Aac(kbps = encoding.int("kbps"))
        "vorbis" -> CapabilityEncoding.Vorbis(kbps = encoding.int("kbps"))
        "mp3" -> CapabilityEncoding.Mp3(kbps = encoding.int("kbps"))
        "opus" -> CapabilityEncoding.Opus(kbps = encoding.int("kbps"))
        "other" -> CapabilityEncoding.Other
        else -> error("the capability offer has an unknown encoding")
    }
}

private fun serviceIdFrom(value: String): ServiceId = when (value) {
    "page" -> ServiceId.PAGE
    "spotify" -> ServiceId.SPOTIFY
    "youtube" -> ServiceId.YOUTUBE
    else -> error("the capability value has an unknown service id")
}

private fun accountPageKindFrom(value: String): AccountPageKind = when (value) {
    "profiles" -> AccountPageKind.PROFILES
    "artists" -> AccountPageKind.ARTISTS
    else -> error("the capability value has an unknown account page kind")
}
