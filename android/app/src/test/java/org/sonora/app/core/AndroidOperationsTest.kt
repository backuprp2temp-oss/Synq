package org.sonora.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.core.model.LibraryShape
import org.sonora.app.core.model.ProviderCapability
import org.sonora.app.core.model.ProviderProfile
import org.sonora.app.core.model.ProviderScope
import org.sonora.app.core.model.SessionSnapshot
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Pins the separation between provider capability and Android operation support. */
class AndroidOperationsTest {
    @Test
    fun `an implemented core operation does not need an optional provider capability`() {
        val session = session(capabilities = emptyList())

        assertTrue(AndroidOperations.supports(session, AndroidOperation.BROWSE_LIBRARY))
        assertTrue(AndroidOperations.supports(session, AndroidOperation.SEARCH))
        assertTrue(AndroidOperations.supports(session, AndroidOperation.PLAYBACK))
    }

    @Test
    fun `a provider capability does not imply an unimplemented Android operation`() {
        val session = session(capabilities = listOf(capability("comments")))

        assertFalse(AndroidOperations.supports(session, AndroidOperation.COMMENTS))
    }

    @Test
    fun `an Android operation also requires every provider capability it names`() {
        val session = session(capabilities = emptyList())

        assertFalse(AndroidOperations.supports(session, AndroidOperation.RADIO))
        assertFalse(AndroidOperations.supports(session, AndroidOperation.COLLECTION_RADIO))
    }

    @Test
    fun `a provider that can start a radio offers both radio stations`() {
        val session = session(capabilities = listOf(capability("radio")))

        assertTrue(AndroidOperations.supports(session, AndroidOperation.RADIO))
        assertTrue(AndroidOperations.supports(session, AndroidOperation.COLLECTION_RADIO))
    }

    @Test
    fun `a playlist cover is only offered to a provider that keeps one`() {
        val without = session(capabilities = emptyList())
        val with = session(capabilities = listOf(capability("playlist_covers")))

        assertFalse(AndroidOperations.supports(without, AndroidOperation.PLAYLIST_COVERS))
        assertTrue(AndroidOperations.supports(with, AndroidOperation.PLAYLIST_COVERS))
    }

    @Test
    fun `folders are only offered to a provider that files playlists into them`() {
        val without = session(capabilities = emptyList())
        val with = session(capabilities = listOf(capability("playlist_folders")))

        assertFalse(AndroidOperations.supports(without, AndroidOperation.PLAYLIST_FOLDERS))
        assertTrue(AndroidOperations.supports(with, AndroidOperation.PLAYLIST_FOLDERS))
    }

    @Test
    fun `folders can only be changed by a provider that lets the listener file them`() {
        val without = session(capabilities = emptyList())
        val with = session(capabilities = listOf(capability("folder_edits")))

        assertFalse(AndroidOperations.supports(without, AndroidOperation.FOLDER_EDITS))
        assertTrue(AndroidOperations.supports(with, AndroidOperation.FOLDER_EDITS))
    }

    @Test
    fun `the provider's own pins are only followed by a provider that keeps them`() {
        val without = session(capabilities = emptyList())
        val with = session(capabilities = listOf(capability("pins")))

        assertFalse(AndroidOperations.supports(without, AndroidOperation.PROVIDER_PINS))
        assertTrue(AndroidOperations.supports(with, AndroidOperation.PROVIDER_PINS))
    }

    @Test
    fun `the provider's own stations are only read by a provider that keeps them`() {
        val without = session(capabilities = emptyList())
        val with = session(capabilities = listOf(capability("radio_stations")))

        assertFalse(AndroidOperations.supports(without, AndroidOperation.RADIO_STATIONS))
        assertTrue(AndroidOperations.supports(with, AndroidOperation.RADIO_STATIONS))
    }

    @Test
    fun `a comment is only liked by a provider that counts likes on comments`() {
        val without = session(capabilities = emptyList())
        val with = session(capabilities = listOf(capability("comment_likes")))

        assertFalse(AndroidOperations.supports(without, AndroidOperation.COMMENT_LIKES))
        assertTrue(AndroidOperations.supports(with, AndroidOperation.COMMENT_LIKES))
    }

    @Test
    fun `a comment is only written by a provider that takes comments`() {
        val without = session(capabilities = emptyList())
        val with = session(capabilities = listOf(capability("comment_writing")))

        assertFalse(AndroidOperations.supports(without, AndroidOperation.COMMENT_WRITING))
        assertTrue(AndroidOperations.supports(with, AndroidOperation.COMMENT_WRITING))
    }

    @Test
    fun `a provider that counts likes on comments but takes none still takes no comment`() {
        val session = session(capabilities = listOf(capability("comment_likes")))

        assertTrue(AndroidOperations.supports(session, AndroidOperation.COMMENT_LIKES))
        assertFalse(AndroidOperations.supports(session, AndroidOperation.COMMENT_WRITING))
    }

    private fun session(capabilities: List<ProviderCapability>): SessionSnapshot = SessionSnapshot(
        scope = ProviderScope(
            provider = "youtube",
            account = "youtube-guest",
            profile = "guest",
        ),
        profile = ProviderProfile(id = "guest", displayName = "Guest"),
        authenticated = false,
        shape = LibraryShape.SAVED,
        capabilitiesVersion = 1,
        providerCapabilities = capabilities,
    )

    private fun capability(key: String): ProviderCapability = ProviderCapability(
        key = key,
        value = JsonObject(mapOf("type" to JsonPrimitive("unit"))),
    )
}
