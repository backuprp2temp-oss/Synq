package org.sonora.app.ui.smartplaylist

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.sonora.app.R
import org.sonora.app.core.model.FIELD_KIND_BOOLEAN
import org.sonora.app.core.model.FIELD_KIND_NUMBER
import org.sonora.app.core.model.RULES_MATCH_ANY
import org.sonora.app.core.model.RuleCondition
import org.sonora.app.core.model.RuleOperator
import org.sonora.app.core.model.RuleVocabulary
import org.sonora.app.core.model.SHAPE_COMPARED
import org.sonora.app.core.model.SHAPE_RANGE
import org.sonora.app.core.model.SHAPE_TRUTH
import org.sonora.app.core.model.SmartRules
import org.sonora.app.core.model.conditionText
import org.sonora.app.core.model.readCondition
import org.sonora.app.core.model.writeCondition

/** Pins the rules the editor of a smart playlist follows. */
class SmartRulesEditingTest {
    /** The vocabulary of a provider that takes every operator on every field. */
    private val vocabulary = RuleVocabulary(
        fields = listOf("title", "album", "year", "loved"),
        operators = mapOf(
            "title" to listOf(
                RuleOperator("contains", SHAPE_COMPARED),
                RuleOperator("is", SHAPE_COMPARED),
            ),
            "album" to listOf(
                RuleOperator("contains", SHAPE_COMPARED),
                RuleOperator("is", SHAPE_COMPARED),
            ),
            "year" to listOf(RuleOperator("gt", SHAPE_COMPARED)),
            "loved" to listOf(RuleOperator("is", SHAPE_COMPARED)),
        ),
        defaultOperators = listOf(RuleOperator("is", SHAPE_COMPARED)),
        fieldKinds = mapOf(
            "title" to "text",
            "album" to "text",
            "year" to FIELD_KIND_NUMBER,
            "loved" to FIELD_KIND_BOOLEAN,
        ),
        converts = true,
        customFields = true,
    )

    @Test
    fun aConditionIsReadTheWayTheProviderWritesIt() {
        val rule = buildJsonObject {
            put("contains", buildJsonObject { put("title", JsonPrimitive("love")) })
        }

        val condition = readCondition(rule)

        assertEquals("contains", condition?.operator)
        assertEquals("title", condition?.field)
        assertEquals("love", condition?.value?.jsonPrimitive?.content)
    }

    @Test
    fun aRuleThatIsNotAConditionIsLeftAlone() {
        val group = buildJsonObject {
            put("any", buildJsonArray { })
        }

        assertNull(readCondition(group))
    }

    @Test
    fun aConditionIsWrittenTheWayTheProviderReadsIt() {
        val condition = RuleCondition(
            operator = "contains",
            field = "title",
            value = JsonPrimitive("love"),
        )

        val rule = writeCondition(condition)

        assertEquals("love", rule["contains"]?.jsonObject?.get("title")?.jsonPrimitive?.content)
    }

    @Test
    fun aRulesetIsReadAsTheEditorHoldsIt() {
        val rules = SmartRules(
            mode = RULES_MATCH_ANY,
            conditions = listOf(
                buildJsonObject {
                    put("is", buildJsonObject { put("title", JsonPrimitive("love")) })
                },
            ),
            sort = "title",
            limit = 10,
        )

        val edit = smartRulesEdit(rules)

        assertEquals(RULES_MATCH_ANY, edit.mode)
        assertEquals(1, edit.conditions.size)
        assertEquals("title", edit.conditions.first().field)
        assertEquals("title", edit.sort)
        assertEquals("10", edit.limit)
    }

    @Test
    fun aPlaylistWithoutRulesStartsFromNothing() {
        val edit = smartRulesEdit(null)

        assertTrue(edit.conditions.isEmpty())
        assertEquals("all", edit.mode)
    }

    @Test
    fun theEditorWritesTheRulesTheProviderReads() {
        val edit = SmartRulesEdit(
            mode = RULES_MATCH_ANY,
            conditions = listOf(
                RuleCondition("contains", "title", JsonPrimitive("love")),
            ),
            sort = "title",
            order = "asc",
            limit = "25",
        )

        val rules = edit.toRules()

        assertEquals(RULES_MATCH_ANY, rules.mode)
        assertEquals(1, rules.conditions.size)
        assertEquals(
            "love",
            rules.conditions.first()["contains"]?.jsonObject?.get("title")?.jsonPrimitive?.content,
        )
        assertEquals("title", rules.sort)
        assertEquals("asc", rules.order)
        assertEquals(25, rules.limit)
    }

    @Test
    fun anEmptySortAndLimitAreLeftToTheProvider() {
        val rules = SmartRulesEdit(sort = "  ", order = "", limit = "not a number").toRules()

        assertNull(rules.sort)
        assertNull(rules.order)
        assertNull(rules.limit)
    }

    @Test
    fun aFreshConditionTakesTheFirstFieldAndItsFirstOperator() {
        val condition = freshCondition(vocabulary)

        assertEquals("title", condition.field)
        assertEquals("contains", condition.operator)
    }

    @Test
    fun aFieldOutsideTheListTakesTheDefaultOperators() {
        val operators = operatorsFor(vocabulary, "replaygain_track_gain")

        assertEquals(1, operators.size)
        assertEquals("is", operators.first().wireName)
    }

    @Test
    fun aFreshConditionOnATruthOperatorTakesATruthValue() {
        val truth = RuleVocabulary(
            fields = listOf("title"),
            operators = mapOf("title" to listOf(RuleOperator("isMissing", SHAPE_TRUTH))),
            fieldKinds = mapOf("title" to "text"),
        )

        val condition = freshCondition(truth)

        assertEquals(true, (condition.value as JsonPrimitive).content.toBoolean())
    }
    @Test
    fun aFreshConditionOnARangeTakesItsTwoBounds() {
        val ranged = RuleVocabulary(
            fields = listOf("year"),
            operators = mapOf("year" to listOf(RuleOperator("inTheRange", SHAPE_RANGE))),
            fieldKinds = mapOf("year" to FIELD_KIND_NUMBER),
        )

        val condition = freshCondition(ranged)
        val bounds = condition.value as kotlinx.serialization.json.JsonArray

        assertEquals(2, bounds.size)
        assertEquals("0", bounds[0].jsonPrimitive.content)
        assertEquals("100", bounds[1].jsonPrimitive.content)
    }

    @Test
    fun aConditionKeepsTheTextTheListenerGaveIt() {
        val condition = RuleCondition("contains", "title", JsonPrimitive("love"))

        assertEquals("love", conditionText(condition))
    }

    @Test
    fun aConditionKeepsItsOperatorWhenTheNewFieldStillTakesIt() {
        val condition = RuleCondition("contains", "title", JsonPrimitive("love"))

        val changed = condition.onField(vocabulary, "album")

        assertEquals("album", changed.field)
        assertEquals("contains", changed.operator)
        assertEquals("love", conditionText(changed))
    }

    @Test
    fun aConditionTakesTheOperatorOfTheNewFieldWhenItHasTo() {
        val condition = RuleCondition("contains", "title", JsonPrimitive("love"))

        val changed = condition.onField(vocabulary, "year")

        assertEquals("gt", changed.operator)
    }

    @Test
    fun anOperatorTheAppKnowsHasAName() {
        assertEquals(R.string.smart_rules_operator_contains, smartOperatorResource("contains"))
        assertEquals(R.string.smart_rules_operator_in_range, smartOperatorResource("inTheRange"))
    }

    @Test
    fun anOperatorTheAppDoesNotKnowHasNoName() {
        assertNull(smartOperatorResource("somethingElse"))
    }
}
