package org.sonora.app.core.model

import kotlinx.serialization.Serializable

/** A listener's public profile page and the playlists they share. */
@Serializable
data class UserDetail(
    val id: String = "",
    val name: String = "",
    val avatar: String? = null,
    val followers: Long? = null,
    val following: Long? = null,
    val playlists: List<Playlist> = emptyList(),
)

/** Recent releases from followed artists since [since] (ISO date `YYYY-MM-DD`). */
@Serializable
data class NewReleases(
    val since: String = "",
    val albums: List<Album> = emptyList(),
)

/** What a shared or deep link points at within a provider. */
@Serializable
data class ResolvedLink(
    val provider: String = "",
    val kind: String = "",
    val id: String? = null,
)
