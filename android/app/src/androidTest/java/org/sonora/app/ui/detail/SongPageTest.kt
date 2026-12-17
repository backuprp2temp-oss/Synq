package org.sonora.app.ui.detail

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.core.model.Track
import org.sonora.app.core.model.TrackDetail
import org.sonora.app.ui.navigation.DetailKind

/**
 * Pins the counts a song page states about itself.
 *
 * A provider that counts plays says how many there were, and a provider that does not says
 * nothing at all. The test draws both pages and reads what they say, so a count that is
 * missing or that names the wrong number is caught here.
 */
@RunWith(AndroidJUnit4::class)
class SongPageTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun a_song_page_states_how_many_times_the_provider_counted_it() {
        compose.setContent {
            MaterialTheme {
                DetailScreen(
                    state = DetailUiState(
                        kind = DetailKind.Song,
                        id = "track-7",
                        loading = false,
                        song = TrackDetail(
                            track = Track(
                                id = "track-7",
                                name = "A Song",
                                artists = listOf("An Artist"),
                            ),
                            playCount = 4321,
                        ),
                    ),
                    onBack = {},
                    onRetry = {},
                    onPlayTrack = {},
                    onQueueTrack = {},
                    onPlayNextTrack = {},
                    onPlayLastTrack = {},
                    onOpenAlbum = {},
                    onOpenArtist = {},
                )
            }
        }

        compose.onNodeWithText("4.3K plays").assertIsDisplayed()
    }

    @Test
    fun a_song_page_of_a_provider_without_counts_says_nothing_of_plays() {
        compose.setContent {
            MaterialTheme {
                DetailScreen(
                    state = DetailUiState(
                        kind = DetailKind.Song,
                        id = "track-7",
                        loading = false,
                        song = TrackDetail(
                            track = Track(
                                id = "track-7",
                                name = "A Song",
                                artists = listOf("An Artist"),
                            ),
                        ),
                    ),
                    onBack = {},
                    onRetry = {},
                    onPlayTrack = {},
                    onQueueTrack = {},
                    onPlayNextTrack = {},
                    onPlayLastTrack = {},
                    onOpenAlbum = {},
                    onOpenArtist = {},
                )
            }
        }

        compose.onNodeWithText("A Song").assertIsDisplayed()
        compose.onNodeWithText("4.3K plays").assertDoesNotExist()
    }
}
