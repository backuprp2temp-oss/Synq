package org.sonora.app.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.core.model.ScrobbleLinkKind
import org.sonora.app.core.model.ScrobbleService

/**
 * Pins the card that links the scrobbling services.
 *
 * The card offers one row per service and asks for what a service needs before it can be
 * linked, so the test draws the card with a service of every kind and reads what it says.
 */
@RunWith(AndroidJUnit4::class)
class ScrobbleCardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun the_card_shows_every_service_and_where_its_link_stands() {
        compose.setContent {
            MaterialTheme {
                ScrobbleCard(
                    state = linked(),
                    percent = 50,
                    fullPlay = true,
                    providerName = "YouTube Music",
                    providerScrobbles = true,
                    onConnect = { _, _, _ -> },
                    onDisconnect = {},
                    onCancel = {},
                    onEnabledChange = { _, _ -> },
                    onPercentChange = {},
                    onFullPlayChange = {},
                    onProviderChange = {},
                )
            }
        }

        compose.onNodeWithText("Last.fm").assertIsDisplayed()
        compose.onNodeWithText("Scrobbling as A Listener").assertIsDisplayed()
        compose.onNodeWithText("ListenBrainz").assertIsDisplayed()
        compose.onNodeWithText("Not connected").assertIsDisplayed()
        compose.onNodeWithText("Scrobble YouTube Music plays").assertIsDisplayed()
    }

    @Test
    fun a_service_that_needs_a_key_asks_for_it() {
        var connected = false

        compose.setContent {
            MaterialTheme {
                ScrobbleCard(
                    state = unlinked(),
                    percent = 50,
                    fullPlay = true,
                    providerName = null,
                    providerScrobbles = true,
                    onConnect = { _, _, _ -> connected = true },
                    onDisconnect = {},
                    onCancel = {},
                    onEnabledChange = { _, _ -> },
                    onPercentChange = {},
                    onFullPlayChange = {},
                    onProviderChange = {},
                )
            }
        }

        compose.onAllNodesWithText("Connect")[0].performClick()
        compose.waitForIdle()

        compose.onNodeWithText("API key").assertIsDisplayed()
        compose.onNodeWithText("API secret").assertIsDisplayed()
        assertEquals(false, connected)
    }

    @Test
    fun a_service_that_takes_a_token_asks_for_it() {
        compose.setContent {
            MaterialTheme {
                ScrobbleCard(
                    state = unlinked(),
                    percent = 50,
                    fullPlay = true,
                    providerName = null,
                    providerScrobbles = true,
                    onConnect = { _, _, _ -> },
                    onDisconnect = {},
                    onCancel = {},
                    onEnabledChange = { _, _ -> },
                    onPercentChange = {},
                    onFullPlayChange = {},
                    onProviderChange = {},
                )
            }
        }

        compose.onNodeWithText("ListenBrainz").assertIsDisplayed()
        compose.onAllNodesWithText("Connect")[1].performClick()
        compose.waitForIdle()

        compose.onNodeWithText("User token").assertIsDisplayed()
        compose.onNodeWithText("Server address (optional)").assertIsDisplayed()
    }

    @Test
    fun the_rule_of_a_listen_shows_what_the_listener_asked_for() {
        compose.setContent {
            MaterialTheme {
                ScrobbleCard(
                    state = linked(),
                    percent = 75,
                    fullPlay = true,
                    providerName = null,
                    providerScrobbles = true,
                    onConnect = { _, _, _ -> },
                    onDisconnect = {},
                    onCancel = {},
                    onEnabledChange = { _, _ -> },
                    onPercentChange = {},
                    onFullPlayChange = {},
                    onProviderChange = {},
                )
            }
        }

        compose.onNodeWithText("75%").assertIsDisplayed()
    }

    @Test
    fun a_linked_service_is_disconnected_when_the_listener_asks_for_it() {
        var disconnected: String? = null

        compose.setContent {
            MaterialTheme {
                ScrobbleCard(
                    state = linked(),
                    percent = 50,
                    fullPlay = true,
                    providerName = null,
                    providerScrobbles = true,
                    onConnect = { _, _, _ -> },
                    onDisconnect = { disconnected = it },
                    onCancel = {},
                    onEnabledChange = { _, _ -> },
                    onPercentChange = {},
                    onFullPlayChange = {},
                    onProviderChange = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Disconnect").performClick()
        compose.waitForIdle()

        assertEquals("lastfm", disconnected)
    }

    @Test
    fun a_link_that_waits_for_the_listener_can_be_given_up_on() {
        var cancelled = false

        compose.setContent {
            MaterialTheme {
                ScrobbleCard(
                    state = waiting(),
                    percent = 50,
                    fullPlay = true,
                    providerName = null,
                    providerScrobbles = true,
                    onConnect = { _, _, _ -> },
                    onDisconnect = {},
                    onCancel = { cancelled = true },
                    onEnabledChange = { _, _ -> },
                    onPercentChange = {},
                    onFullPlayChange = {},
                    onProviderChange = {},
                )
            }
        }

        compose.onNodeWithText("Waiting for your browser…").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()

        assertEquals(true, cancelled)
    }

    /** A card where Last.fm is linked and ListenBrainz is not. */
    private fun linked(): ScrobbleUiState = ScrobbleUiState(
        services = listOf(
            ScrobbleService(
                id = "lastfm",
                link = ScrobbleLinkKind.KEYS,
                signup = "https://www.last.fm/api/account/create",
                linked = true,
                account = "A Listener",
                enabled = true,
                refused = false,
            ),
            ScrobbleService(
                id = "listenbrainz",
                link = ScrobbleLinkKind.TOKEN,
                signup = "https://listenbrainz.org/settings/",
                linked = false,
                account = null,
                enabled = true,
                refused = false,
            ),
        ),
    )

    /** A card where nothing is linked yet. */
    private fun unlinked(): ScrobbleUiState = ScrobbleUiState(
        services = listOf(
            ScrobbleService(
                id = "lastfm",
                link = ScrobbleLinkKind.KEYS,
                signup = "https://www.last.fm/api/account/create",
                linked = false,
                account = null,
                enabled = true,
                refused = false,
            ),
            ScrobbleService(
                id = "listenbrainz",
                link = ScrobbleLinkKind.TOKEN,
                signup = "https://listenbrainz.org/settings/",
                linked = false,
                account = null,
                enabled = true,
                refused = false,
            ),
        ),
    )

    /** A card where the browser link of Libre.fm is still waiting for the listener. */
    private fun waiting(): ScrobbleUiState = ScrobbleUiState(
        services = listOf(
            ScrobbleService(
                id = "librefm",
                link = ScrobbleLinkKind.BROWSER,
                signup = null,
                linked = false,
                account = null,
                enabled = true,
                refused = false,
            ),
        ),
        waiting = "librefm",
        waitingUrl = null,
    )
}
