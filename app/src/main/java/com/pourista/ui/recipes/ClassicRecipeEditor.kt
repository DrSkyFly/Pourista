package com.pourista.ui.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pourista.R
import com.pourista.core.formatClock
import com.pourista.core.formatGrams
import com.pourista.core.formatRatio
import com.pourista.data.model.StepKind
import com.pourista.ui.components.SeriesChart
import com.pourista.ui.components.StepBadge
import com.pourista.ui.icon
import com.pourista.ui.labelRes
import com.pourista.ui.listSidePadding

/** Classic editor keeps the fields, step controls and recipe preview open together. */
@Composable
internal fun ClassicRecipeEditor(
    state: EditorState,
    viewModel: RecipeEditorViewModel,
    enabled: Boolean,
    onGrind: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = state.stepRows()
    val drawdown = rows.lastOrNull()?.takeIf { it.step.kind == StepKind.DRAWDOWN }
    val stepCard: @Composable (StepRow) -> Unit = { row ->
        ClassicStepCard(
            step = row.step,
            startSec = row.startSec,
            cumulative = row.cumulative,
            enabled = enabled,
            canMoveUp = viewModel.canMoveStep(row.step.key, -1),
            canMoveDown = viewModel.canMoveStep(row.step.key, 1),
            onChange = { viewModel.updateStep(row.step.key, it) },
            onDurationEntered = { viewModel.onDurationEntered(row.step.key) },
            onMoveUp = { viewModel.moveStep(row.step.key, -1) },
            onMoveDown = { viewModel.moveStep(row.step.key, 1) },
            onRemove = { viewModel.removeStep(row.step.key) },
        )
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = listSidePadding(), vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "main") {
            SectionCard(R.string.recipe_section_main) {
                ClassicTextField(state.name, viewModel::setName, R.string.recipe_name, enabled)
                ClassicTextField(state.brewer, viewModel::setBrewer, R.string.recipe_brewer, enabled)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClassicNumberField(state.dose, viewModel::setDose, stringResource(R.string.recipe_dose), Modifier.weight(1f), enabled)
                    ClassicNumberField(state.water, viewModel::setWater, stringResource(R.string.recipe_water), Modifier.weight(1f), enabled)
                    ClassicNumberField(state.temp, viewModel::setTemp, stringResource(R.string.recipe_temp_field), Modifier.weight(1f), enabled)
                }
                Text(stringResource(R.string.recipe_ratio_value, formatRatio(state.doseValue, state.waterValue)),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                EditorSwitch(stringResource(R.string.recipe_auto_start), stringResource(R.string.recipe_auto_start_hint),
                    state.autoStart, viewModel::setAutoStart, enabled)
                EditorSwitch(stringResource(R.string.recipe_aeropress_mode), stringResource(R.string.recipe_aeropress_mode_hint),
                    state.aeropressMode, viewModel::setAeropressMode, enabled)
            }
        }
        item(key = "equipment") {
            SectionCard(R.string.recipe_section_grind) {
                ClassicTextField(state.grinder, viewModel::setGrinder, R.string.recipe_grinder, enabled)
                ClassicTextField(state.grind, viewModel::setGrind, R.string.recipe_grind, enabled, hint = R.string.recipe_grind_hint)
                ClassicTextField(state.filter, viewModel::setFilter, R.string.recipe_filter, enabled, hint = R.string.recipe_filter_hint)
                TextButton(onClick = onGrind, enabled = enabled, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.grind_title))
                }
            }
        }
        item(key = "steps") {
            SectionCard(R.string.recipe_section_steps) {
                if (state.waterMismatch) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.recipe_water_mismatch, formatGrams(state.stepsWater, 0)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::distributeWater, enabled = enabled) {
                            Text(stringResource(R.string.recipe_distribute))
                        }
                    }
                }
                Text(stringResource(R.string.recipe_steps_total, formatClock(state.totalSec), formatGrams(state.stepsWater, 0)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!state.steps.hasBloom) {
            item(key = "bloom") { ClassicAddStep(R.string.step_bloom, enabled, viewModel::addBloom) }
        }
        items(if (drawdown == null) rows else rows.dropLast(1), key = { it.step.key }) { stepCard(it) }
        item(key = "add") { ClassicAddStep(R.string.step_add, enabled, viewModel::addStep) }
        if (drawdown != null) {
            item(key = drawdown.step.key) { stepCard(drawdown) }
        } else {
            item(key = "drawdown") { ClassicAddStep(R.string.step_drawdown, enabled, viewModel::addDrawdown) }
        }
        item(key = "preview") {
            val preview = remember(state.steps) { state.previewSeries() }
            if (preview.size > 1) {
                SectionCard(R.string.recipe_preview) {
                    SeriesChart(values = preview)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatClock(0), style = MaterialTheme.typography.labelSmall)
                        Text(formatClock(state.totalSec), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item(key = "extra") {
            SectionCard(R.string.recipe_section_extra) {
                ClassicTextField(state.bean, viewModel::setBean, R.string.recipe_bean, enabled)
                ClassicTextField(state.roaster, viewModel::setRoaster, R.string.recipe_roaster, enabled)
                ClassicTextField(state.notes, viewModel::setNotes, R.string.recipe_notes, enabled, multiline = true)
            }
        }
    }
}

@Composable
private fun SectionCard(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun ClassicTextField(
    value: String, onChange: (String) -> Unit, label: Int, enabled: Boolean,
    hint: Int? = null, multiline: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, enabled = enabled,
        label = { Text(stringResource(label)) },
        supportingText = if (hint != null) ({ Text(stringResource(hint)) }) else null,
        singleLine = !multiline, minLines = if (multiline) 2 else 1,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ClassicAddStep(label: Int, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.Add, null)
        Spacer(Modifier.size(6.dp))
        Text(stringResource(label))
    }
}

@Composable
private fun ClassicStepCard(
    step: EditableStep,
    startSec: Int,
    cumulative: Float,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onChange: ((EditableStep) -> EditableStep) -> Unit,
    onDurationEntered: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    var kindMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepBadge(kind = step.kind, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(8.dp))
                // The bloom and the drawdown have no kind to change: their place is fixed, and
                // turning them into an ordinary step simply means deleting them.
                if (step.kind.isPinned) {
                    Text(
                        text = stringResource(step.kind.labelRes()),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                } else {
                    Box {
                        // The arrow to the left of the name: without it the row looks like a label,
                        // and there is no sign the kind of step can be changed.
                        TextButton(
                            enabled = enabled,
                            onClick = { kindMenu = true },
                            contentPadding = PaddingValues(start = 4.dp, end = 12.dp),
                        ) {
                            Icon(Icons.Rounded.ArrowDropDown, null)
                            Spacer(Modifier.size(4.dp))
                            Text(stringResource(step.kind.labelRes()))
                        }
                        DropdownMenu(expanded = kindMenu, onDismissRequest = { kindMenu = false }) {
                            StepKind.selectable.forEach { kind ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(kind.labelRes())) },
                                    leadingIcon = { Icon(kind.icon(), null) },
                                    onClick = {
                                        kindMenu = false
                                        onChange { it.copy(kind = kind) }
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatClock(startSec),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!step.kind.isPinned) {
                    IconButton(onClick = onMoveUp, enabled = enabled && canMoveUp) {
                        Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.action_move_up))
                    }
                    IconButton(onClick = onMoveDown, enabled = enabled && canMoveDown) {
                        Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.action_move_down))
                    }
                }
                IconButton(onClick = onRemove, enabled = enabled) {
                    Icon(Icons.Rounded.Delete, stringResource(R.string.action_delete))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // The pour is fitted to the length at the end of the input rather than at every digit
                // typed: the length gets corrected several times in a row as well.
                ClassicNumberField(
                    enabled = enabled,
                    value = step.duration,
                    onValueChange = { value -> onChange { it.copy(duration = value) } },
                    label = stringResource(R.string.step_duration),
                    onEntered = onDurationEntered,
                    modifier = Modifier.weight(1f),
                )
                if (step.kind.isPour) {
                    ClassicNumberField(
                        enabled = enabled,
                        value = step.water,
                        onValueChange = { value -> onChange { it.withWater(value) } },
                        label = stringResource(R.string.step_add_water),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (step.kind.isPour) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Recipes are written both through the rate and through the pour time. We take
                    // both: the other field is recalculated on the fly, and what goes into the recipe
                    // is the rate either way.
                    ClassicNumberField(
                        enabled = enabled,
                        value = step.flow,
                        onValueChange = { value -> onChange { it.withFlow(value) } },
                        label = stringResource(R.string.step_flow_rate),
                        modifier = Modifier.weight(1f),
                    )
                    ClassicNumberField(
                        enabled = enabled,
                        value = step.pourSec,
                        onValueChange = { value -> onChange { it.withPourSeconds(value) } },
                        label = stringResource(R.string.step_pour_seconds),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (step.pourTooLong) {
                    Text(
                        text = stringResource(
                            R.string.step_pour_too_long,
                            step.pourSeconds,
                            step.durationSec,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            Text(
                text = stringResource(
                    R.string.step_cumulative,
                    formatGrams(cumulative, 0),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )

            OutlinedTextField(
                enabled = enabled,
                value = step.title,
                onValueChange = { value -> onChange { it.copy(title = value) } },
                label = { Text(stringResource(R.string.step_title)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
            Spacer(Modifier.size(8.dp))
            ClassicTextField(
                step.note, { value -> onChange { it.copy(note = value) } },
                R.string.refresh_editor_step_note, enabled, multiline = true,
            )
        }
    }
}

@Composable
private fun ClassicNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    /** The input is over: the field was left, or "Done" was pressed. */
    onEntered: (() -> Unit)? = null,
) {
    val focus = LocalFocusManager.current
    // Leaving a field one was never in does not count as input: otherwise the very first drawing of
    // the step list would recalculate everything by itself.
    var wasFocused by remember { mutableStateOf(false) }
    OutlinedTextField(
        enabled = enabled,
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = if (onEntered != null) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = modifier.onFocusChanged { focusState ->
            if (focusState.isFocused) {
                wasFocused = true
            } else if (wasFocused) {
                wasFocused = false
                onEntered?.invoke()
            }
        },
    )
}
