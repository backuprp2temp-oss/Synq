package org.sonora.app.ui.smartplaylist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import org.sonora.app.R
import org.sonora.app.core.model.FIELD_KIND_BOOLEAN
import org.sonora.app.core.model.RULES_MATCH_ALL
import org.sonora.app.core.model.RULES_MATCH_ANY
import org.sonora.app.core.model.RuleCondition
import org.sonora.app.core.model.RuleOperator
import org.sonora.app.core.model.RuleVocabulary
import org.sonora.app.core.model.SHAPE_COMPARED
import org.sonora.app.core.model.SHAPE_DAYS
import org.sonora.app.core.model.SHAPE_PLAYLIST
import org.sonora.app.core.model.SHAPE_RANGE
import org.sonora.app.core.model.SHAPE_TRUTH
import org.sonora.app.core.model.conditionRange
import org.sonora.app.core.model.conditionText
import org.sonora.app.core.model.conditionTruth
import org.sonora.app.core.model.conditionValue
import org.sonora.app.ui.components.ErrorState
import org.sonora.app.ui.components.LoadingState
import org.sonora.app.ui.components.ObsidianCard
import org.sonora.app.ui.components.sonoraHeading
import org.sonora.app.ui.components.sonoraInputColors

/**
 * The editor of one smart playlist.
 *
 * The editor shows the fields and operators the provider takes, and the conditions of the
 * top group of the rules. The groups inside it are kept as the provider has them, so an
 * edit never loses part of the tree.
 */
@Composable
fun SmartPlaylistScreen(
    state: SmartPlaylistUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit = {},
    onSave: () -> Unit,
    onNameChange: (String) -> Unit,
    onModeChange: (String) -> Unit,
    onAddCondition: () -> Unit,
    onRemoveCondition: (Int) -> Unit,
    onChangeCondition: (Int, RuleCondition) -> Unit,
    onSortChange: (String) -> Unit,
    onOrderChange: (String) -> Unit,
    onLimitChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vocabulary = state.vocabulary
    if (state.loading) {
        LoadingState(modifier)
        return
    }
    if (vocabulary == null) {
        ErrorState(
            message = state.error ?: stringResource(R.string.smart_rules_failed_title),
            onRetry = onRetry,
            modifier = modifier,
        )
        return
    }
    val creating = state.playlist == null
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                )
            }
            Text(
                text = stringResource(
                    if (creating) {
                        R.string.smart_rules_create_title
                    } else {
                        R.string.smart_rules_edit_title
                    },
                ),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .sonoraHeading(),
            )
            Button(onClick = onSave, enabled = !state.saving) {
                Text(stringResource(R.string.smart_rules_save))
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.playlist_new_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = sonoraInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.playlist?.synced == true) {
                item {
                    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.smart_rules_synced_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.smart_rules_synced_message),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.smart_rules_match_toggle),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.sonoraHeading(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.rules.mode != RULES_MATCH_ANY,
                            onClick = { onModeChange(RULES_MATCH_ALL) },
                            label = { Text(stringResource(R.string.smart_rules_match_all)) },
                        )
                        FilterChip(
                            selected = state.rules.mode == RULES_MATCH_ANY,
                            onClick = { onModeChange(RULES_MATCH_ANY) },
                            label = { Text(stringResource(R.string.smart_rules_match_any)) },
                        )
                    }
                }
            }
            if (state.rules.conditions.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.smart_rules_empty_group),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(
                items = state.rules.conditions,
                key = { index, _ -> "condition:$index" },
            ) { index, condition ->
                RuleConditionCard(
                    condition = condition,
                    vocabulary = vocabulary,
                    onChange = { changed -> onChangeCondition(index, changed) },
                    onRemove = { onRemoveCondition(index) },
                )
            }
            item {
                FilledTonalButton(onClick = onAddCondition) {
                    Text(stringResource(R.string.smart_rules_add_condition))
                }
            }
            item {
                OutlinedTextField(
                    value = state.rules.sort,
                    onValueChange = onSortChange,
                    label = { Text(stringResource(R.string.smart_rules_sort_label)) },
                    placeholder = { Text(stringResource(R.string.smart_rules_sort_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = sonoraInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.smart_rules_order_toggle),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.sonoraHeading(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.rules.order.isBlank(),
                            onClick = { onOrderChange("") },
                            label = { Text(stringResource(R.string.smart_rules_order_none)) },
                        )
                        FilterChip(
                            selected = state.rules.order == "asc",
                            onClick = { onOrderChange("asc") },
                            label = { Text(stringResource(R.string.smart_rules_order_asc)) },
                        )
                        FilterChip(
                            selected = state.rules.order == "desc",
                            onClick = { onOrderChange("desc") },
                            label = { Text(stringResource(R.string.smart_rules_order_desc)) },
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = state.rules.limit,
                    onValueChange = onLimitChange,
                    label = { Text(stringResource(R.string.smart_rules_limit_label)) },
                    placeholder = { Text(stringResource(R.string.smart_rules_limit_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = sonoraInputColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * One condition of a rule: the field it tests, the operator it runs, and the value.
 *
 * The operator decides the shape of the value, so a rule on a date takes a text and a rule
 * on a range takes two numbers.
 */
@Composable
private fun RuleConditionCard(
    condition: RuleCondition,
    vocabulary: RuleVocabulary,
    onChange: (RuleCondition) -> Unit,
    onRemove: () -> Unit,
) {
    val operators = operatorsFor(vocabulary, condition.field)
    val operator = operators.firstOrNull { it.wireName == condition.operator }
        ?: vocabulary.defaultOperators.firstOrNull { it.wireName == condition.operator }
        ?: RuleOperator(wireName = condition.operator)
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.smart_rules_field),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ChoiceMenu(
                        label = condition.field,
                        choices = vocabulary.fields,
                        onChoose = { field -> onChange(condition.onField(vocabulary, field)) },
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.smart_rules_remove_condition),
                    )
                }
            }
            if (vocabulary.customFields) {
                OutlinedTextField(
                    value = condition.field,
                    onValueChange = { field -> onChange(condition.onField(vocabulary, field)) },
                    label = { Text(stringResource(R.string.smart_rules_custom_field)) },
                    placeholder = {
                        Text(stringResource(R.string.smart_rules_custom_field_placeholder))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.smart_rules_operator),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ChoiceMenu(
                        label = operatorLabel(operator),
                        choices = operators.map { it.wireName },
                        onChoose = { wireName ->
                            val chosen = operators.firstOrNull { it.wireName == wireName }
                                ?: RuleOperator(wireName = wireName)
                            onChange(
                                condition.copy(
                                    operator = chosen.wireName,
                                    value = freshValue(chosen, condition.field, vocabulary),
                                ),
                            )
                        },
                    )
                }
            }
            ValueEditor(
                condition = condition,
                operator = operator,
                vocabulary = vocabulary,
                onChange = onChange,
            )
        }
    }
}

/**
 * The value a condition holds, edited the way its operator takes it.
 *
 * A truth value is a toggle, a range is two numbers, and everything else is one text the
 * provider reads.
 */
@Composable
private fun ValueEditor(
    condition: RuleCondition,
    operator: RuleOperator,
    vocabulary: RuleVocabulary,
    onChange: (RuleCondition) -> Unit,
) {
    val fieldKind = vocabulary.fieldKinds[condition.field].orEmpty()
    val booleanCompared = fieldKind == FIELD_KIND_BOOLEAN &&
        (operator.wireName == "is" || operator.wireName == "isNot")
    when {
        operator.shape == SHAPE_TRUTH || booleanCompared -> {
            val truth = conditionTruth(condition)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = truth,
                    onClick = { onChange(condition.copy(value = JsonPrimitive(true))) },
                    label = { Text(stringResource(R.string.smart_rules_true)) },
                )
                FilterChip(
                    selected = !truth,
                    onClick = { onChange(condition.copy(value = JsonPrimitive(false))) },
                    label = { Text(stringResource(R.string.smart_rules_false)) },
                )
            }
        }
        operator.shape == SHAPE_RANGE -> {
            val (low, high) = conditionRange(condition)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = low,
                    onValueChange = { text ->
                        onChange(
                            condition.copy(
                                value = buildJsonArray {
                                    add(JsonPrimitive(text))
                                    add(JsonPrimitive(high))
                                },
                            ),
                        )
                    },
                    label = { Text(stringResource(R.string.range_from)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                Text(stringResource(R.string.smart_rules_range_and))
                OutlinedTextField(
                    value = high,
                    onValueChange = { text ->
                        onChange(
                            condition.copy(
                                value = buildJsonArray {
                                    add(JsonPrimitive(low))
                                    add(JsonPrimitive(text))
                                },
                            ),
                        )
                    },
                    label = { Text(stringResource(R.string.range_to)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        operator.shape == SHAPE_COMPARED || operator.shape == SHAPE_DAYS ||
            operator.shape == SHAPE_PLAYLIST -> {
            OutlinedTextField(
                value = conditionText(condition),
                onValueChange = { text ->
                    onChange(
                        condition.copy(
                            value = conditionValue(text, operator.shape, fieldKind),
                        ),
                    )
                },
                label = { Text(stringResource(R.string.smart_rules_value_placeholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (fieldKind == "number" || operator.shape == SHAPE_DAYS) {
                        KeyboardType.Number
                    } else {
                        KeyboardType.Text
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * A menu that picks one of a list of names.
 *
 * The menu shows the names the provider takes, so the listener never writes a rule the
 * provider would refuse.
 */
@Composable
private fun ChoiceMenu(
    label: String,
    choices: List<String>,
    onChoose: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(label)
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice) },
                    onClick = {
                        open = false
                        onChoose(choice)
                    },
                )
            }
        }
    }
}

/** The name of one operator, as the listener reads it. */
@Composable
private fun operatorLabel(operator: RuleOperator): String {
    val resource = smartOperatorResource(operator.wireName)
    return if (resource == null) {
        operator.wireName
    } else {
        stringResource(resource)
    }
}

/** The string resource that names one operator, or nothing for one the app does not know. */
internal fun smartOperatorResource(wireName: String): Int? = when (wireName) {
    "is" -> R.string.smart_rules_operator_is
    "isNot" -> R.string.smart_rules_operator_is_not
    "gt" -> R.string.smart_rules_operator_greater_than
    "lt" -> R.string.smart_rules_operator_less_than
    "contains" -> R.string.smart_rules_operator_contains
    "notContains" -> R.string.smart_rules_operator_not_contains
    "startsWith" -> R.string.smart_rules_operator_starts_with
    "endsWith" -> R.string.smart_rules_operator_ends_with
    "inTheRange" -> R.string.smart_rules_operator_in_range
    "before" -> R.string.smart_rules_operator_before
    "after" -> R.string.smart_rules_operator_after
    "inTheLast" -> R.string.smart_rules_operator_in_last
    "notInTheLast" -> R.string.smart_rules_operator_not_in_last
    "inPlaylist" -> R.string.smart_rules_operator_in_playlist
    "notInPlaylist" -> R.string.smart_rules_operator_not_in_playlist
    "isMissing" -> R.string.smart_rules_operator_is_missing
    "isPresent" -> R.string.smart_rules_operator_is_present
    else -> null
}
