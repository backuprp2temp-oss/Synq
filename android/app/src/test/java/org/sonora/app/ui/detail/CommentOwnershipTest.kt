package org.sonora.app.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.Comment
import org.sonora.app.core.model.CommentParent

/** Pins how the comments the listener wrote are told apart from the ones others wrote. */
class CommentOwnershipTest {
    @Test
    fun `a comment the listener wrote is theirs`() {
        val comment = Comment(id = "comment-1", authorId = "listener-1")

        assertTrue(comment.isMine("listener-1"))
    }

    @Test
    fun `a comment another listener wrote is not theirs`() {
        val comment = Comment(id = "comment-1", authorId = "listener-2")

        assertFalse(comment.isMine("listener-1"))
    }

    @Test
    fun `a comment with no author is nobody's`() {
        val comment = Comment(id = "comment-1", authorId = null)

        assertFalse(comment.isMine("listener-1"))
    }

    @Test
    fun `a signed-out listener writes no comments of their own`() {
        val comment = Comment(id = "comment-1", authorId = "listener-1")

        assertFalse(comment.isMine(null))
        assertFalse(comment.isMine(""))
    }
}

/** Pins the parts of a comment that a reply is made of. */
class CommentParentTest {
    @Test
    fun `a reply carries the comment it answers`() {
        val comment = Comment(
            id = "comment-1",
            authorName = "A Listener",
            authorId = "listener-1",
            atMs = 42_000L,
            parent = "comment-0",
            mention = "@someone",
        )

        val parent = CommentParent.of(comment)

        assertEquals("comment-1", parent.id)
        assertEquals(42_000L, parent.atMs)
        assertEquals("comment-0", parent.parent)
        assertEquals("@someone", parent.mention)
    }
}

/** Pins where a comment the listener wrote lands among the comments of the song. */
class CommentPlacementTest {
    private val first = Comment(id = "comment-1", body = "First")
    private val second = Comment(id = "comment-2", body = "Second")

    @Test
    fun `a comment of its own goes first`() {
        val written = Comment(id = "comment-new", body = "Mine")

        val placed = placeComment(written, listOf(first, second))

        assertEquals(listOf("comment-new", "comment-1", "comment-2"), placed.map { it.id })
    }

    @Test
    fun `a reply goes under the comment it answers`() {
        val written = Comment(id = "comment-new", body = "Mine", parent = "comment-1")

        val placed = placeComment(written, listOf(first, second))

        assertEquals(listOf("comment-1", "comment-new", "comment-2"), placed.map { it.id })
    }

    @Test
    fun `a reply whose parent the song no longer lists goes first`() {
        val written = Comment(id = "comment-new", body = "Mine", parent = "comment-gone")

        val placed = placeComment(written, listOf(first, second))

        assertEquals(listOf("comment-new", "comment-1", "comment-2"), placed.map { it.id })
    }
}
