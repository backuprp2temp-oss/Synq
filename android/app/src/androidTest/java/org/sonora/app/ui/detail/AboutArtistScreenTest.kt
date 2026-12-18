package org.sonora.app.ui.detail

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.core.model.ArtistDetail
import org.sonora.app.core.model.Track

/**
 * Pins the dialogs of an artist page.
 *
 * The biography and the songs the listener favorited by the artist open in dialogs of their
 * own, so the test draws them and reads what they say.
 */
@RunWith(AndroidJUnit4::class)
class AboutArtistScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun the_about_card_opens_the_biography() {
        var opened = false

        compose.setContent {
            MaterialTheme {
                AboutArtistCard(
                    artist = ArtistDetail(
                        id = "artist-1",
                        name = "An Artist",
                        biography = "He plays Jazz in Bristol.",
                    ),
                    onOpen = { opened = true },
                )
            }
        }

        compose.onNodeWithText("About the artist").assertIsDisplayed()
        compose.onNodeWithText("An Artist").assertIsDisplayed()
        compose.onNodeWithText("He plays Jazz in Bristol.").assertIsDisplayed()

        compose.onNodeWithText("An Artist").performClick()

        assertEquals(true, opened)
    }

    @Test
    fun the_biography_dialog_shows_the_whole_of_it() {
        compose.setContent {
            MaterialTheme {
                AboutArtistDialog(
                    name = "An Artist",
                    biography = "He plays Jazz in Bristol.",
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithText("About the artist").assertIsDisplayed()
        compose.onNodeWithText("He plays Jazz in Bristol.").assertIsDisplayed()
    }

    @Test
    fun the_favorites_dialog_lists_the_songs() {
        var played: String? = null

        compose.setContent {
            MaterialTheme {
                ArtistFavoritesDialog(
                    songs = listOf(
                        Track(id = "track-1", name = "A Song", artists = listOf("An Artist")),
                    ),
                    onPlay = { song -> played = song.id },
                    onRemove = null,
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithText("Your favorite songs").assertIsDisplayed()
        compose.onNodeWithText("A Song").assertIsDisplayed()

        compose.onNodeWithText("A Song").performClick()

        assertEquals("track-1", played)
    }
}
