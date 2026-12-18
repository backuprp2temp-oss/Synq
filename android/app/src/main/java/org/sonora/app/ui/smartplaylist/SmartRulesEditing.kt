package org.sonora.app.ui.smartplaylist

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import org.sonora.app.core.model.FIELD_KIND_BOOLEAN
import org.sonora.app.core.model.FIELD_KIND_NUMBER
import org.sonora.app.core.model.RULES_MATCH_ALL
import org.sonora.app.core.model.RULES_MATCH_ANY
import org.sonora.app.core.model.RuleCondition
import org.sonora.app.core.model.RuleOperator
import org.sonora.app.core.model.RuleVocabulary
import org.sonora.app.core.model.SHAPE_DAYS
import org.sonora.app.core.model.SHAPE_RANGE
import org.sonora.app.core.model.SHAPE_TRUTH
import org.sonora.app.core.model.SmartRules
import org.sonora.app.core.model.readCondition
import org.sonora.app.core.model.writeCondition

/**
 * The editor's own state of a ruleset.
 *
 * The editor holds the rules as the listener has them, and writes them the way the provider
 * reads them only when the listener saves.
 */
data class SmartRulesEdit(
    /** `all` or `any`: whether every condition has to hold or one of them does. */
    val mode: String = RULES_MATCH_ALL,
    /** The conditions of the top group, in the order the listener put them in. */
    val conditions: List<RuleCondition> = emptyList(),
    /** The field the matches sort by. */
    val sort: String = "",
    /** `asc` or `desc`, or nothing for the provider's own direction. */
    val order: String = "",
    /** The most tracks the playlist holds, or nothing for every match. */
    val limit: String = "",
) {
    /** Whether the rules match every condition. */
    val matchesAll: Boolean
        get() = mode != RULES_MATCH_ANY
}

/** Reads a ruleset as the editor holds it. */
fun smartRulesEdit(rules: SmartRules?): SmartRulesEdit {
    if (rules == null) return SmartRulesEdit()
    return SmartRulesEdit(
        mode = rules.mode,
        conditions = rules.conditions.mapNotNull { readCondition(it) },
        sort = rules.sort.orEmpty(),
        order = rules.order.orEmpty(),
        limit = rules.limit?.toString().orEmpty(),
    )
}

/** Writes the editor's ruleset the way the provider reads it. */
fun SmartRulesEdit.toRules(): SmartRules = SmartRules(
    mode = mode,
    conditions = conditions.map { writeCondition(it) },
    sort = sort.trim().ifBlank { null },
    order = order.trim().ifBlank { null },
    limit = limit.trim().toIntOrNull(),
)

/**
 * The operators a rule on one field may use.
 *
 * A field the provider does not list takes the operators of a field outside the list, which
 * is the whole set for a provider that takes any tag.
 */
fun operatorsFor(vocabulary: RuleVocabulary, field: String): List<RuleOperator> =
    vocabulary.operators[field] ?: vocabulary.defaultOperators

/**
 * A condition the editor starts from when the listener adds one.
 *
 * The condition takes the first field of the provider and the first operator that field
 * takes, so the rule the listener writes is one the provider already accepts.
 */
fun freshCondition(vocabulary: RuleVocabulary): RuleCondition {
    val field = vocabulary.fields.firstOrNull().orEmpty()
    val operator = operatorsFor(vocabulary, field).firstOrNull() ?: RuleOperator()
    return RuleCondition(
        operator = operator.wireName,
        field = field,
        value = freshValue(operator, field, vocabulary),
    )
}

/**
 * The value a fresh condition starts from.
 *
 * The value takes the shape the operator takes, so a rule the listener saves is one the
 * provider can read.
 */
fun freshValue(
    operator: RuleOperator,
    field: String,
    vocabulary: RuleVocabulary,
): JsonElement? = when (operator.shape) {
    SHAPE_RANGE -> buildJsonArray {
        add(JsonPrimitive(0))
        add(JsonPrimitive(100))
    }
    SHAPE_DAYS -> JsonPrimitive(30)
    SHAPE_TRUTH -> JsonPrimitive(true)
    else -> when (vocabulary.fieldKinds[field]) {
        FIELD_KIND_BOOLEAN -> JsonPrimitive(true)
        FIELD_KIND_NUMBER -> JsonPrimitive(0)
        else -> JsonPrimitive("")
    }
}

/**
 * The condition as it reads when it tests another field.
 *
 * A field the provider does not list takes the operators of a field outside the list. The
 * condition keeps its operator when the new field still takes it, and the value goes with
 * it, so a listener who only changes the field does not lose what they typed.
 */
fun RuleCondition.onField(
    vocabulary: RuleVocabulary,
    field: String,
): RuleCondition {
    val offered = operatorsFor(vocabulary, field)
    val chosen = offered.firstOrNull { it.wireName == operator }
    if (chosen != null) return copy(field = field)
    val fallback = offered.firstOrNull() ?: return copy(field = field)
    return copy(
        field = field,
        operator = fallback.wireName,
        value = freshValue(fallback, field, vocabulary),
    )
}
