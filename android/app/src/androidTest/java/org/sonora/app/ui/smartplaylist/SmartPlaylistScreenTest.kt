package org.sonora.app.ui.smartplaylist

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.sonora.app.core.model.RuleCondition
import org.sonora.app.core.model.RuleOperator
import org.sonora.app.core.model.RuleVocabulary
import org.sonora.app.core.model.SHAPE_COMPARED

/**
 * Pins the page that writes the rules of a smart playlist.
 *
 * The page offers the fields and the operators the provider takes, so the test draws the page
 * with a provider's own vocabulary and reads what it says, and a rule that names the wrong
 * field is caught here.
 */
@RunWith(AndroidJUnit4::class)
class SmartPlaylistScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun the_editor_shows_the_fields_and_the_operators_the_provider_takes() {
        compose.setContent {
            MaterialTheme {
                SmartPlaylistScreen(
                    state = state(),
                    onBack = {},
                    onSave = {},
                    onNameChange = {},
                    onModeChange = {},
                    onAddCondition = {},
                    onRemoveCondition = {},
                    onChangeCondition = { _, _ -> },
                    onSortChange = {},
                    onOrderChange = {},
                    onLimitChange = {},
                )
            }
        }

        compose.onNodeWithText("Long Drive").assertIsDisplayed()
        compose.onNodeWithText("title").assertIsDisplayed()
        compose.onNodeWithText("contains").assertIsDisplayed()
    }

    @Test
    fun another_operator_gives_the_rule_the_value_it_takes() {
        var changed: RuleCondition? = null

        compose.setContent {
            MaterialTheme {
                SmartPlaylistScreen(
                    state = state(),
                    onBack = {},
                    onSave = {},
                    onNameChange = {},
                    onModeChange = {},
                    onAddCondition = {},
                    onRemoveCondition = {},
                    onChangeCondition = { _, condition -> changed = condition },
                    onSortChange = {},
                    onOrderChange = {},
                    onLimitChange = {},
                )
            }
        }

        compose.onNodeWithText("contains").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("is").performClick()
        compose.waitForIdle()

        assertEquals("is", changed?.operator)
        assertEquals("title", changed?.field)
    }

    private fun state(): SmartPlaylistUiState = SmartPlaylistUiState(
        vocabulary = RuleVocabulary(
            fields = listOf("title", "year"),
            operators = mapOf(
                "title" to listOf(
                    RuleOperator("contains", SHAPE_COMPARED),
                    RuleOperator("is", SHAPE_COMPARED),
                ),
                "year" to listOf(RuleOperator("gt", SHAPE_COMPARED)),
            ),
            fieldKinds = mapOf("title" to "text", "year" to "number"),
        ),
        name = "Long Drive",
        rules = SmartRulesEdit(
            conditions = listOf(
                RuleCondition("contains", "title", JsonPrimitive("love")),
            ),
        ),
    )
}
