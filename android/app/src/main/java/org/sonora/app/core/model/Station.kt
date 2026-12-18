package org.sonora.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * Who keeps an internet radio station.
 *
 * The app keeps stations of its own, which play with any provider, and a provider such as a
 * music server may keep more of its own.
 */
enum class StationKeeper {
    /** The app keeps the station. */
    OWN,

    /** The provider's server keeps the station. */
    PROVIDER,
}

/**
 * An internet radio station as the app lists it.
 *
 * A station is a name and the address of a stream that never ends.
 */
@Serializable
data class Station(
    /** The app's own id for a station it keeps, or the provider's for one the provider lists. */
    val id: String = "",
    val name: String = "",
    /** Where the stream plays from. */
    val address: String = "",
    /** The station's own website. */
    val homepage: String? = null,
    /** A picture of the station's logo. */
    val cover: String? = null,
    /** Who keeps the station, which the app decides rather than the provider. */
    @Transient val keeper: StationKeeper = StationKeeper.OWN,
) {
    /**
     * The song the station plays, as the queue holds it.
     *
     * The id names the address the stream plays from, so the player knows what to tune in to.
     */
    fun track(): Track = Track(
        id = "$STATION_PREFIX$address",
        name = name,
        cover = cover,
    )

    /** A key that tells this station apart from every other listed one. */
    val key: String
        get() = "${keeper.name}:$id"

    /** What the editor of this station starts with. */
    fun draft(): StationDraft = StationDraft(
        name = name,
        address = address,
        homepage = homepage,
        cover = cover,
    )

    /** The host of the station's website, or of its stream when it names no website. */
    val caption: String?
        get() = host(homepage) ?: host(address)

    /** The host of an address, without its `www.`, which is all a row has room for. */
    private fun host(address: String?): String? {
        val address = address?.trim().orEmpty()
        if (address.isEmpty()) return null
        val rest = address.substringAfter("://", address)
        val host = rest.takeWhile { it !in "/?#:" }.trim().removePrefix("www.")
        return host.ifEmpty { null }
    }
}

/** What the listener typed for a station they add or change. */
@Serializable
data class StationDraft(
    val name: String = "",
    /** Where the stream plays from. */
    val address: String = "",
    /** The station's own website. */
    val homepage: String? = null,
    /** A picture of the station's logo. */
    val cover: String? = null,
)

/** The prefix that marks a track id as naming an internet radio station. */
const val STATION_PREFIX = "station:"
