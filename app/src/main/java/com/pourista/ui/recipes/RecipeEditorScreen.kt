package com.pourista.ui.recipes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pourista.R
import com.pourista.core.formatClock
import com.pourista.core.formatGrams
import com.pourista.core.formatRatio
import com.pourista.data.model.StepKind
import com.pourista.grind.GrinderCatalog
import com.pourista.ui.brew.GrindSheetContent
import com.pourista.ui.components.SeriesChart
import com.pourista.ui.icon
import com.pourista.ui.labelRes
import com.pourista.ui.listSidePadding
import com.pourista.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeEditorScreen(
    viewModel: RecipeEditorViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    classic: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val operationFailed by viewModel.operationFailed.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val snackbar = remember { SnackbarHostState() }
    var showGrind by rememberSaveable { mutableStateOf(false) }
    var expandedStep by rememberSaveable { mutableStateOf<Long?>(null) }
    var equipmentExpanded by rememberSaveable { mutableStateOf(false) }
    var notesExpanded by rememberSaveable { mutableStateOf(false) }
    var automationExpanded by rememberSaveable { mutableStateOf(false) }
    var previewExpanded by rememberSaveable { mutableStateOf(false) }
    var showLeave by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val enabled = !busy && !state.loading
    val errorMessage = stringResource(R.string.refresh_editor_operation_failed)
    val requestClose = {
        if (!busy) {
            focus.clearFocus()
            if (viewModel.hasUnsavedChanges) showLeave = true else onClose()
        }
    }
    val saveLabel = stringResource(if (state.editingAuthorCopy) R.string.recipe_save_copy else R.string.action_save)
    val save = {
        focus.clearFocus()
        viewModel.save { onClose() }
    }
    BackHandler { requestClose() }
    LaunchedEffect(operationFailed) {
        if (operationFailed) {
            snackbar.showSnackbar(errorMessage)
            viewModel.clearOperationError()
        }
    }
    val rows = state.stepRows()
    val addStep: (() -> Unit) -> Unit = { action ->
        val before = viewModel.state.value.steps.map { it.key }.toSet()
        action()
        expandedStep = viewModel.state.value.steps.firstOrNull { it.key !in before }?.key
    }
    val stepItem: @Composable (StepRow) -> Unit = { row ->
        StepEditorCard(
            row = row,
            expanded = expandedStep == row.step.key,
            onToggle = {
                focus.clearFocus()
                expandedStep = if (expandedStep == row.step.key) null else row.step.key
            },
            enabled = enabled,
            canMoveUp = viewModel.canMoveStep(row.step.key, -1),
            canMoveDown = viewModel.canMoveStep(row.step.key, 1),
            onChange = { transform -> viewModel.updateStep(row.step.key, transform) },
            onDurationEntered = { viewModel.onDurationEntered(row.step.key) },
            onMoveUp = { viewModel.moveStep(row.step.key, -1) },
            onMoveDown = { viewModel.moveStep(row.step.key, 1) },
            onRemove = {
                focus.clearFocus()
                viewModel.removeStep(row.step.key)
                expandedStep = null
            },
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = AppTheme.topBarColors(),
                modifier = AppTheme.topBarModifier(),
                title = {
                    Text(stringResource(if (state.id > 0 || state.editingAuthorCopy) R.string.recipe_edit_title else R.string.recipe_new))
                },
                navigationIcon = {
                    IconButton(onClick = requestClose, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (classic) {
                        if (state.id > 0) {
                            IconButton(onClick = { showDelete = true }, enabled = enabled) {
                                Icon(Icons.Rounded.Delete, stringResource(R.string.action_delete))
                            }
                        }
                        if (state.editingAuthorCopy) {
                            TextButton(onClick = save, enabled = enabled && state.canSave) {
                                Text(saveLabel)
                            }
                        } else {
                            IconButton(onClick = save, enabled = enabled && state.canSave) {
                                Icon(Icons.Rounded.Check, saveLabel)
                            }
                        }
                    } else if (state.id > 0) {
                        Box {
                            IconButton(onClick = { showMenu = true }, enabled = enabled) {
                                Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_delete)) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                    onClick = { showMenu = false; showDelete = true },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!classic) Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.navigationBarsPadding().imePadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "${formatClock(state.totalSec)} · ${formatGrams(state.stepsWater, 0)} ${stringResource(R.string.unit_gram)}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.recipe_ratio_value, formatRatio(state.doseValue, state.waterValue)),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(onClick = save, enabled = enabled && state.canSave, shape = EditorShape) {
                            if (busy) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                            }
                            Spacer(Modifier.size(8.dp))
                            Text(saveLabel)
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (classic) {
            ClassicRecipeEditor(
                state = state, viewModel = viewModel, enabled = enabled,
                onGrind = { showGrind = true },
                modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            )
        } else {
            val side = listSidePadding(20.dp)
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                contentPadding = PaddingValues(
                    start = side, end = side,
                    top = 8.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "basics") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorField(state.name, viewModel::setName, stringResource(R.string.recipe_name), enabled = enabled)
                        EditorField(state.brewer, viewModel::setBrewer, stringResource(R.string.recipe_brewer), enabled = enabled)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField(state.dose, viewModel::setDose, stringResource(R.string.refresh_editor_coffee), Modifier.weight(1f), enabled)
                            NumberField(state.water, viewModel::setWater, stringResource(R.string.refresh_editor_water), Modifier.weight(1f), enabled)
                            NumberField(state.temp, viewModel::setTemp, stringResource(R.string.recipe_temp_field), Modifier.weight(1f), enabled)
                        }
                    }
                }
                item(key = "steps-heading") {
                    Column(Modifier.padding(top = 14.dp, bottom = 2.dp)) {
                        Text(stringResource(R.string.refresh_editor_plan), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.refresh_editor_plan_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        if (state.waterMismatch) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.recipe_water_mismatch, formatGrams(state.stepsWater, 0)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = viewModel::distributeWater, enabled = enabled) {
                                    Text(stringResource(R.string.recipe_distribute))
                                }
                            }
                        }
                    }
                }
                if (!state.steps.hasBloom) {
                    item(key = "add-bloom") {
                        AddStepButton(stringResource(R.string.step_bloom), enabled) { addStep(viewModel::addBloom) }
                    }
                }
                val drawdown = rows.lastOrNull()?.takeIf { it.step.kind == StepKind.DRAWDOWN }
                val regular = if (drawdown == null) rows else rows.dropLast(1)
                items(regular, key = { it.step.key }) { stepItem(it) }
                item(key = "add-step") {
                    AddStepButton(stringResource(R.string.step_add), enabled) { addStep(viewModel::addStep) }
                }
                if (drawdown != null) {
                    item(key = drawdown.step.key) { stepItem(drawdown) }
                } else {
                    item(key = "add-drawdown") {
                        AddStepButton(stringResource(R.string.step_drawdown), enabled) { addStep(viewModel::addDrawdown) }
                    }
                }
                item(key = "equipment") {
                    EditorDisclosure(
                        title = stringResource(R.string.recipe_section_grind),
                        summary = listOf(state.grinder, state.grind, state.filter).filter { it.isNotBlank() }.joinToString(" · ")
                            .ifBlank { stringResource(R.string.refresh_editor_optional) },
                        expanded = equipmentExpanded,
                        onToggle = { equipmentExpanded = !equipmentExpanded },
                    ) {
                        EditorField(state.grinder, viewModel::setGrinder, stringResource(R.string.recipe_grinder), enabled = enabled)
                        EditorField(state.grind, viewModel::setGrind, stringResource(R.string.recipe_grind), enabled = enabled)
                        EditorField(state.filter, viewModel::setFilter, stringResource(R.string.recipe_filter), enabled = enabled)
                        TextButton(onClick = { showGrind = true }, enabled = enabled) {
                            Text(stringResource(R.string.grind_title))
                        }
                    }
                }
                item(key = "notes") {
                    EditorDisclosure(
                        title = stringResource(R.string.recipe_section_extra),
                        summary = listOf(state.bean, state.roaster, state.notes).filter { it.isNotBlank() }.joinToString(" · ")
                            .ifBlank { stringResource(R.string.refresh_editor_optional) },
                        expanded = notesExpanded,
                        onToggle = { notesExpanded = !notesExpanded },
                    ) {
                        EditorField(state.bean, viewModel::setBean, stringResource(R.string.recipe_bean), enabled = enabled)
                        EditorField(state.roaster, viewModel::setRoaster, stringResource(R.string.recipe_roaster), enabled = enabled)
                        EditorField(state.notes, viewModel::setNotes, stringResource(R.string.recipe_notes), enabled = enabled, multiline = true)
                    }
                }
                item(key = "automation") {
                    EditorDisclosure(
                        title = stringResource(R.string.refresh_editor_automation),
                        summary = stringResource(R.string.refresh_editor_automation_hint),
                        expanded = automationExpanded,
                        onToggle = { automationExpanded = !automationExpanded },
                    ) {
                        EditorSwitch(
                            stringResource(R.string.recipe_auto_start),
                            stringResource(R.string.recipe_auto_start_hint),
                            state.autoStart, viewModel::setAutoStart, enabled,
                        )
                        EditorSwitch(
                            stringResource(R.string.recipe_aeropress_mode),
                            stringResource(R.string.recipe_aeropress_mode_hint),
                            state.aeropressMode, viewModel::setAeropressMode, enabled,
                        )
                    }
                }
                item(key = "preview") {
                    EditorDisclosure(
                        title = stringResource(R.string.recipe_preview),
                        summary = stringResource(R.string.recipe_steps_total, formatClock(state.totalSec), formatGrams(state.stepsWater, 0)),
                        expanded = previewExpanded,
                        onToggle = { previewExpanded = !previewExpanded },
                    ) {
                        val preview = remember(state.steps) { state.previewSeries() }
                        if (preview.size > 1) SeriesChart(values = preview)
                    }
                }
            }
        }
    }

    if (showGrind) {
        GrindConverterSheet(
            settings = settings,
            known = GrinderCatalog.find(LocalContext.current, state.grinder),
            recipeGrind = state.grind,
            onRemember = viewModel::rememberGrindPair,
            onApply = { grinder, setting ->
                viewModel.setGrinder(grinder)
                viewModel.setGrind(setting)
                showGrind = false
            },
            onDismiss = { showGrind = false },
        )
    }
    if (showLeave) {
        AlertDialog(
            onDismissRequest = { if (!busy) showLeave = false },
            title = { Text(stringResource(R.string.refresh_editor_leave_title)) },
            text = { Text(stringResource(R.string.refresh_editor_leave_message)) },
            confirmButton = {
                TextButton(onClick = { showLeave = false; save() }, enabled = enabled && state.canSave) {
                    Text(saveLabel)
                }
            },
            dismissButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { showLeave = false }, enabled = !busy) {
                        Text(stringResource(R.string.refresh_editor_keep_editing))
                    }
                    TextButton(onClick = { showLeave = false; onClose() }, enabled = !busy) {
                        Text(stringResource(R.string.refresh_editor_discard))
                    }
                }
            },
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { if (!busy) showDelete = false },
            title = { Text(stringResource(R.string.refresh_editor_delete_title)) },
            text = { Text(stringResource(R.string.refresh_editor_delete_message, state.name)) },
            confirmButton = {
                TextButton(onClick = { showDelete = false; viewModel.delete(onClose) }, enabled = !busy) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }, enabled = !busy) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private val EditorShape = RoundedCornerShape(14.dp)

internal data class StepRow(val step: EditableStep, val number: Int, val startSec: Int, val cumulative: Float)

internal fun EditorState.stepRows(): List<StepRow> {
    var start = 0
    var cumulative = 0f
    return steps.mapIndexed { index, step ->
        cumulative += step.deltaGrams
        StepRow(step, index + 1, start, cumulative).also { start += step.durationSec }
    }
}

@Composable
private fun AddStepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(), shape = EditorShape) {
        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(text)
    }
}

@Composable
private fun StepEditorCard(
    row: StepRow,
    expanded: Boolean,
    onToggle: () -> Unit,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onChange: ((EditableStep) -> EditableStep) -> Unit,
    onDurationEntered: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val step = row.step
    var kindMenu by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (expanded) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (expanded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        Text(row.number.toString(), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        step.title.ifBlank { stringResource(step.kind.labelRes()) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (step.kind.isPour) {
                            stringResource(R.string.refresh_editor_pour_summary, formatGrams(step.deltaGrams, 0), step.durationSec)
                        } else {
                            stringResource(R.string.refresh_editor_wait_summary, step.durationSec)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(formatClock(row.startSec), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(20.dp))
            }
            if (expanded) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    if (!step.kind.isPinned) {
                        Box {
                            TextButton(onClick = { kindMenu = true }, enabled = enabled, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                Icon(step.kind.icon(), null, Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(stringResource(step.kind.labelRes()))
                                Icon(Icons.Rounded.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = kindMenu, onDismissRequest = { kindMenu = false }) {
                                StepKind.selectable.forEach { kind ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(kind.labelRes())) },
                                        leadingIcon = { Icon(kind.icon(), null) },
                                        onClick = { kindMenu = false; onChange { it.copy(kind = kind) } },
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(step.duration, { value -> onChange { it.copy(duration = value) } }, stringResource(R.string.refresh_editor_duration), Modifier.weight(1f), enabled, onDurationEntered)
                        if (step.kind.isPour) {
                            NumberField(step.water, { value -> onChange { it.withWater(value) } }, stringResource(R.string.refresh_editor_add_water), Modifier.weight(1f), enabled)
                        }
                    }
                    if (step.kind.isPour) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField(step.flow, { value -> onChange { it.withFlow(value) } }, stringResource(R.string.step_flow_rate), Modifier.weight(1f), enabled)
                            NumberField(step.pourSec, { value -> onChange { it.withPourSeconds(value) } }, stringResource(R.string.refresh_editor_pour_time), Modifier.weight(1f), enabled)
                        }
                        if (step.pourTooLong) {
                            Text(stringResource(R.string.step_pour_too_long, step.pourSeconds, step.durationSec), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Text(stringResource(R.string.step_cumulative, formatGrams(row.cumulative, 0)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    EditorField(step.title, { value -> onChange { it.copy(title = value) } }, stringResource(R.string.step_title), enabled = enabled)
                    EditorField(step.note, { value -> onChange { it.copy(note = value) } }, stringResource(R.string.refresh_editor_step_note), enabled = enabled, multiline = true)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (!step.kind.isPinned) {
                            IconButton(onClick = onMoveUp, enabled = enabled && canMoveUp) {
                                Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.action_move_up))
                            }
                            IconButton(onClick = onMoveDown, enabled = enabled && canMoveDown) {
                                Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.action_move_down))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onRemove, enabled = enabled) {
                            Text(stringResource(R.string.refresh_editor_remove_step), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onEntered: (() -> Unit)? = null,
) {
    val focus = LocalFocusManager.current
    var wasFocused by remember { mutableStateOf(false) }
    TextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        textStyle = MaterialTheme.typography.titleLarge,
        singleLine = true,
        shape = EditorShape,
        colors = editorFieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = modifier.onFocusChanged { state ->
            if (state.isFocused) wasFocused = true
            else if (wasFocused) { wasFocused = false; onEntered?.invoke() }
        },
    )
}

@Composable
private fun EditorField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    multiline: Boolean = false,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = !multiline,
        minLines = if (multiline) 2 else 1,
        shape = EditorShape,
        colors = editorFieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun editorFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedIndicatorColor = MaterialTheme.colorScheme.primary,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
)

@Composable
private fun EditorDisclosure(title: String, summary: String, expanded: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        if (expanded) Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun EditorSwitch(title: String, hint: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GrindConverterSheet(
    settings: com.pourista.data.prefs.AppSettings,
    known: com.pourista.grind.Grinder?,
    recipeGrind: String,
    onRemember: (String, String, String) -> Unit,
    onApply: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        GrindSheetContent(
            fromId = known?.id ?: settings.grindFromId,
            toId = settings.grindToId,
            setting = if (known != null) recipeGrind else settings.grindSetting,
            onRemember = onRemember,
            onApply = { grinder, setting -> onApply(grinder.name, setting) },
            onCancel = onDismiss,
        )
    }
}
