package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.SongComments

/** Pins the wire shape of the comments the native bridge serves. */
class CommentWireTest {
    private val json = CoreJson.json

    @Test
    fun `a comment keeps who wrote it, what it says, and where it was left`() {
        val comments = json.decodeFromString<SongComments>(
            """
            {
              "comments": [
                {
                  "id": "comment-1",
                  "author_name": "A Listener",
                  "author_id": "listener-1",
                  "body": "The chorus gets me every time",
                  "at_ms": 42000,
                  "posted": 1700000000,
                  "likes": 3,
                  "liked": false,
                  "artist_liked_name": null,
                  "by_artist": false,
                  "parent": null,
                  "reply_count": 0
                }
              ],
              "total": 12,
              "supported": true
            }
            """.trimIndent(),
        )

        assertTrue(comments.supported)
        assertEquals(12L, comments.total)
        assertEquals(1, comments.comments.size)
        val comment = comments.comments.first()
        assertEquals("comment-1", comment.id)
        assertEquals("A Listener", comment.authorName)
        assertEquals("listener-1", comment.authorId)
        assertEquals("The chorus gets me every time", comment.body)
        assertEquals(42_000L, comment.atMs)
        assertEquals(1_700_000_000L, comment.posted)
        assertEquals(3L, comment.likes)
        assertTrue(comment.pinned)
    }

    @Test
    fun `a comment without a moment is not pinned to one`() {
        val comments = json.decodeFromString<SongComments>(
            """
            {
              "comments": [
                {
                  "id": "comment-1",
                  "author_name": "A Listener",
                  "author_id": null,
                  "body": "A good song",
                  "at_ms": null,
                  "posted": null,
                  "likes": null,
                  "liked": false,
                  "artist_liked_name": null,
                  "by_artist": false,
                  "parent": null,
                  "reply_count": 0
                }
              ],
              "total": null,
              "supported": true
            }
            """.trimIndent(),
        )

        val comment = comments.comments.first()
        assertNull(comment.atMs)
        assertNull(comment.posted)
        assertNull(comment.likes)
        assertNull(comment.authorId)
        assertTrue(!comment.pinned)
    }

    @Test
    fun `a provider that keeps no comments says so`() {
        val comments = json.decodeFromString<SongComments>(
            """
            {
              "comments": [],
              "total": null,
              "supported": false
            }
            """.trimIndent(),
        )

        assertTrue(comments.comments.isEmpty())
        assertTrue(!comments.supported)
    }
}
