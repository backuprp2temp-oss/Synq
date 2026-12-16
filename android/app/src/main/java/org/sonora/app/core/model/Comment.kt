package org.sonora.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One comment a listener left on a song.
 *
 * The comment is given as the provider listed it, so the wording, the moment it was left at,
 * and the counts beside it stay the provider's own.
 */
@Serializable
data class Comment(
    /** The comment's own id, which the provider knows it by. */
    val id: String = "",
    /** Who wrote it. */
    @SerialName("author_name")
    val authorName: String = "",
    /** The page of whoever wrote it, when the provider has one. */
    @SerialName("author_id")
    val authorId: String? = null,
    /** What it says. */
    val body: String = "",
    /** The moment of the song it was left at, in milliseconds from the start of the song. */
    @SerialName("at_ms")
    val atMs: Long? = null,
    /** When it was written, in seconds since the Unix epoch. */
    val posted: Long? = null,
    /** How many listeners liked it, on a provider that counts likes on comments. */
    val likes: Long? = null,
    /** Whether the listener liked it. */
    val liked: Boolean = false,
    /** The song's own artist, when they liked it. */
    @SerialName("artist_liked_name")
    val artistLikedName: String? = null,
    /** Whether the song's own artist wrote it. */
    @SerialName("by_artist")
    val byArtist: Boolean = false,
    /** The comment it answers, for a reply listed among the comments. */
    val parent: String? = null,
    /** How many replies it has. */
    @SerialName("reply_count")
    val replyCount: Int = 0,
) {
    /** Whether the comment was left at a moment of the song. */
    val pinned: Boolean
        get() = atMs != null
}

/**
 * The comments of one song.
 *
 * [supported] says whether the provider keeps comments at all, so the app tells a provider
 * that keeps none apart from a song nobody has commented on.
 */
@Serializable
data class SongComments(
    /** The comments themselves, in the order the provider ranks them. */
    val comments: List<Comment> = emptyList(),
    /** How many comments the song has in all, when the provider counted them. */
    val total: Long? = null,
    /** Whether the provider keeps comments at all. */
    val supported: Boolean = false,
)
