@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.sonora.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The group of a ruleset holds every condition, or holds any one of them. */
const val RULES_MATCH_ALL = "all"

/** The group of a ruleset holds any one of its conditions. */
const val RULES_MATCH_ANY = "any"

/**
 * A playlist the provider fills from rules.
 *
 * An ordinary playlist has no rules, and the editor turns it into a smart one when the
 * listener writes some.
 */
@Serializable
data class SmartPlaylist(
    /** The provider's own id for the playlist. */
    val id: String = "",
    val name: String = "",
    /** What the provider says about the playlist. */
    val comment: String = "",
    /** Whether anyone may see the playlist. */
    val public: Boolean = false,
    /** Who the provider says the playlist belongs to. */
    val owner: String = "",
    /** Whether the signed-in account owns the playlist, so the provider takes its edits. */
    val owned: Boolean = false,
    /** Whether the playlist syncs from an imported file, so a scan may overwrite an edit. */
    val synced: Boolean = false,
    /** How many songs the playlist holds. */
    @JsonNames("track_count")
    val trackCount: Int = 0,
    /** The rules, or nothing for an ordinary playlist. */
    val rules: SmartRules? = null,
)

/**
 * The rules of a smart playlist, as the app edits them.
 *
 * The conditions of the top group are the ones the editor shows. The groups inside it are
 * kept as the provider has them, so an edit never loses part of the tree.
 */
@Serializable
data class SmartRules(
    /** `all` or `any`: whether every condition has to hold or one of them does. */
    val mode: String = RULES_MATCH_ALL,
    /** The conditions of the top group, each as the provider reads it. */
    val conditions: List<JsonObject> = emptyList(),
    /** The field the matches sort by. */
    val sort: String? = null,
    /** `asc` or `desc`. */
    val order: String? = null,
    /** The most tracks the playlist holds. */
    val limit: Int? = null,
    /** The share of the whole library the playlist holds. */
    @JsonNames("limit_percent")
    val limitPercent: Int? = null,
    /** How many of the first matches the playlist skips. */
    val offset: Int? = null,
    /** How often the provider looks at the rules again. */
    @JsonNames("refresh_delay")
    val refreshDelay: String? = null,
) {
    /** Whether the rules match every condition. */
    val matchesAll: Boolean
        get() = mode != RULES_MATCH_ANY
}

/**
 * The fields a smart playlist's rules may test, and the operators each of them takes.
 *
 * A provider that keeps no smart playlists has no vocabulary, and the app never asks one.
 */
@Serializable
data class RuleVocabulary(
    /** The fields a rule may pick from, in the order the app lists them. */
    val fields: List<String> = emptyList(),
    /** The operators each field may use. */
    val operators: Map<String, List<RuleOperator>> = emptyMap(),
    /** The operators a rule on a field the provider does not list may use. */
    @JsonNames("default_operators")
    val defaultOperators: List<RuleOperator> = emptyList(),
    /** How each field's value reads: `text`, `number` or `boolean`. */
    @JsonNames("field_kinds")
    val fieldKinds: Map<String, String> = emptyMap(),
    /** Whether an ordinary playlist can be turned into a smart one. */
    val converts: Boolean = false,
    /** Whether a rule may name a field the provider does not list. */
    @JsonNames("custom_fields")
    val customFields: Boolean = false,
)

/** One operator of a rule, with the shape of the value it takes. */
@Serializable
data class RuleOperator(
    /** The key the provider writes for the operator. */
    @JsonNames("wire_name")
    val wireName: String = "",
    /** The shape of the value: `compared`, `range`, `days`, `playlist` or `truth`. */
    val shape: String = "",
)

/** The fields of a smart playlist a save changes. */
@Serializable
data class SmartPlaylistUpdate(
    /** The playlist's new name. */
    val name: String? = null,
    /** What the provider says about the playlist. */
    val comment: String? = null,
    /** Whether anyone may see the playlist. */
    val public: Boolean? = null,
    /** The rules, as the app edited them. */
    val rules: SmartRules? = null,
)

/**
 * One condition of a rule, as the editor holds it.
 *
 * A condition names an operator and the field the operator runs on, and carries the value
 * the operator compares against.
 */
data class RuleCondition(
    /** The key the provider writes for the operator. */
    val operator: String,
    /** The field under test. */
    val field: String,
    /** The value the operator compares against. */
    val value: JsonElement?,
)

/**
 * Reads one condition as the editor holds it.
 *
 * A rule that is a group, or one the provider spells in a way this app does not know, is
 * not a condition and answers with nothing, so the editor leaves it alone.
 */
fun readCondition(rule: JsonObject): RuleCondition? {
    val entries = rule.entries.toList()
    if (entries.size != 1) return null
    val (operator, body) = entries.first()
    val fields = body as? JsonObject ?: return null
    val fieldEntries = fields.entries.toList()
    if (fieldEntries.size != 1) return null
    val (field, value) = fieldEntries.first()
    return RuleCondition(operator = operator, field = field, value = value)
}

/** Writes one condition the way the provider reads it. */
fun writeCondition(condition: RuleCondition): JsonObject = buildJsonObject {
    put(
        condition.operator,
        buildJsonObject {
            put(condition.field, condition.value ?: JsonPrimitive(""))
        },
    )
}

/**
 * The value of a condition as the editor's text field holds it.
 *
 * A range keeps its two bounds apart, and a truth value reads as the word the app shows
 * beside its toggle.
 */
fun conditionText(condition: RuleCondition): String {
    val value = condition.value ?: return ""
    if (value is JsonArray) {
        return value.joinToString(" and ") { element -> element.jsonPrimitive.content }
    }
    return value.jsonPrimitive.content
}

/** The lower and upper bounds of a range, as the editor's two text fields hold them. */
fun conditionRange(condition: RuleCondition): Pair<String, String> {
    val value = condition.value as? JsonArray ?: return "" to ""
    val low = value.getOrNull(0)?.jsonPrimitive?.content.orEmpty()
    val high = value.getOrNull(1)?.jsonPrimitive?.content.orEmpty()
    return low to high
}

/** Whether a condition carries a truth value. */
fun conditionTruth(condition: RuleCondition): Boolean =
    (condition.value as? JsonPrimitive)?.booleanOrNull ?: false

/**
 * The value of a condition as the provider reads it.
 *
 * A number that does not parse keeps its text, so a rule the provider refuses is refused by
 * the provider rather than by the app guessing what the listener meant.
 */
fun conditionValue(
    text: String,
    shape: String,
    fieldKind: String,
    range: Pair<String, String> = "" to "",
    truth: Boolean = true,
): JsonElement = when (shape) {
    SHAPE_RANGE -> buildJsonArray {
        add(JsonPrimitive(range.first))
        add(JsonPrimitive(range.second))
    }
    SHAPE_DAYS -> text.toLongOrNull()
        ?.let { JsonPrimitive(it) }
        ?: JsonPrimitive(text)
    SHAPE_TRUTH -> JsonPrimitive(truth)
    SHAPE_PLAYLIST -> JsonPrimitive(text)
    else -> when (fieldKind) {
        FIELD_KIND_NUMBER -> text.toLongOrNull()
            ?.let { JsonPrimitive(it) }
            ?: JsonPrimitive(text)
        FIELD_KIND_BOOLEAN -> JsonPrimitive(truth)
        else -> JsonPrimitive(text)
    }
}

/** The shape of the value an operator takes: a single value to compare against. */
const val SHAPE_COMPARED = "compared"

/** The shape of the value an operator takes: a lower and an upper bound. */
const val SHAPE_RANGE = "range"

/** The shape of the value an operator takes: a count of days. */
const val SHAPE_DAYS = "days"

/** The shape of the value an operator takes: another playlist. */
const val SHAPE_PLAYLIST = "playlist"

/** The shape of the value an operator takes: a truth value. */
const val SHAPE_TRUTH = "truth"

/** The kind of a field whose value reads as text. */
const val FIELD_KIND_TEXT = "text"

/** The kind of a field whose value reads as a number. */
const val FIELD_KIND_NUMBER = "number"

/** The kind of a field whose value reads as a truth value. */
const val FIELD_KIND_BOOLEAN = "boolean"
