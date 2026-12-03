package com.pourista.ui.history

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pourista.R
import com.pourista.core.formatGrams
import com.pourista.core.formatRatio
import com.pourista.core.formatTimerWithTenths
import com.pourista.data.model.BrewNotes
import com.pourista.data.model.BrewRecord
import com.pourista.data.prefs.BrewShareTheme
import com.pourista.ui.components.FLOW_AXIS_STEPS
import com.pourista.ui.components.LabeledChart
import com.pourista.ui.listSidePadding
import com.pourista.ui.photo.BrewPhoto
import com.pourista.ui.photo.BrewPhotoStorage
import com.pourista.ui.photo.rememberBrewPhotoPreview
import com.pourista.ui.share.BrewImage
import com.pourista.ui.share.BrewImageColors
import com.pourista.ui.share.BrewImageContent
import com.pourista.ui.share.colors
import com.pourista.ui.share.sendBrewImage
import com.pourista.ui.share.shareBrewPhoto
import com.pourista.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrewDetailScreen(
    viewModel: BrewDetailViewModel,
    onClose: () -> Unit,
    onOpenDraft: () -> Unit = {},
    modifier: Modifier = Modifier,
    takePhoto: Boolean = false,
    classic: Boolean = false,
) {
    val record by viewModel.brew.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val writeFailed by viewModel.writeFailed.collectAsStateWithLifecycle()
    val current = record
    val hasChart = current?.hasChartData() == true
    val preview = rememberBrewPhotoPreview(current?.photoRef)
    val hasPhoto = preview.bitmap != null
    val measured = hasChart && !current.recipeChart
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val failedMessage = stringResource(R.string.refresh_history_write_failed)
    val noPoursMessage = stringResource(R.string.refresh_history_no_pours)
    val shareError = stringResource(R.string.brew_share_error)
    var sharing by remember { mutableStateOf(false) }
    var showShareOptions by rememberSaveable { mutableStateOf(false) }
    val savedShareTheme = settings.brewShareTheme ?: if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        BrewShareTheme.DARK
    } else {
        BrewShareTheme.LIGHT
    }

    var bean by rememberSaveable { mutableStateOf("") }
    var roaster by rememberSaveable { mutableStateOf("") }
    var grinder by rememberSaveable { mutableStateOf("") }
    var grind by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    var brewer by rememberSaveable { mutableStateOf("") }
    var temp by rememberSaveable { mutableStateOf("") }
    var extra by rememberSaveable { mutableStateOf("") }
    var loadedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var equipmentShown by rememberSaveable { mutableStateOf(false) }
    var askLeave by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var menuShown by remember { mutableStateOf(false) }

    // Сохранённый черновик не заменяется данными БД при пересоздании экрана.
    LaunchedEffect(current?.id) {
        if (current == null || loadedId == current.id) return@LaunchedEffect
        val notes = current.notes
        bean = notes.bean.orEmpty()
        roaster = notes.roaster.orEmpty()
        grinder = notes.grinder.orEmpty()
        grind = notes.grindSetting.orEmpty()
        filter = notes.filterName.orEmpty()
        brewer = notes.brewer.orEmpty()
        temp = notes.waterTemp.orEmpty()
        extra = notes.extra.orEmpty()
        loadedId = current.id
    }
    LaunchedEffect(writeFailed) {
        if (writeFailed) {
            viewModel.clearWriteFailure()
            snackbar.showSnackbar(failedMessage)
        }
    }

    val draft = BrewNotes(
        bean = bean.takeIf { it.isNotBlank() },
        roaster = roaster.takeIf { it.isNotBlank() },
        grinder = grinder.takeIf { it.isNotBlank() },
        grindSetting = grind.takeIf { it.isNotBlank() },
        filterName = filter.takeIf { it.isNotBlank() },
        brewer = brewer.takeIf { it.isNotBlank() },
        waterTemp = temp.takeIf { it.isNotBlank() },
        extra = extra.takeIf { it.isNotBlank() },
    )
    val edited = current != null && loadedId == current.id && current.notes.let { saved ->
        saved.bean.orEmpty() != draft.bean.orEmpty() || saved.roaster.orEmpty() != draft.roaster.orEmpty() ||
            saved.grinder.orEmpty() != draft.grinder.orEmpty() || saved.grindSetting.orEmpty() != draft.grindSetting.orEmpty() ||
            saved.filterName.orEmpty() != draft.filterName.orEmpty() || saved.brewer.orEmpty() != draft.brewer.orEmpty() ||
            saved.waterTemp.orEmpty() != draft.waterTemp.orEmpty() || saved.extra.orEmpty() != draft.extra.orEmpty()
    }
    val requestClose: () -> Unit = {
        if (!busy) {
            if (edited) askLeave = true else onClose()
        }
    }
    BackHandler(enabled = edited || busy) { requestClose() }

    val recordedName = stringResource(R.string.recipe_recorded_name)
    val recipeName = current?.recipeName?.takeIf { it.isNotBlank() }
        ?: "$recordedName ${formatDateTime(current?.brewedAt ?: 0L)}"
    val texts = BrewShareTexts(
        title = recipeName,
        subtitle = listOfNotNull(
            if (current?.recipeChart == true) stringResource(R.string.brew_recipe_chart) else null,
            formatDateTime(current?.brewedAt ?: 0L),
        ).joinToString(" · "),
        facts = stringResource(
            R.string.history_summary,
            formatGrams(current?.doseGrams ?: 0f),
            formatGrams(current?.weightGrams ?: 0f, 0),
            formatRatio(current?.doseGrams ?: 0f, current?.weightGrams ?: 0f),
        ) + " · " + formatTimerWithTenths(current?.elapsedMs ?: 0L),
        details = listOfNotNull(
            current?.notes?.bean?.takeIf { it.isNotBlank() },
            current?.notes?.roaster?.takeIf { it.isNotBlank() },
            current?.notes?.grinder?.takeIf { it.isNotBlank() },
            current?.notes?.grindSetting?.takeIf { it.isNotBlank() },
            current?.notes?.filterName?.takeIf { it.isNotBlank() },
        ).joinToString(" · ").takeIf { it.isNotBlank() },
        weightTitle = stringResource(R.string.chart_weight),
        flowTitle = stringResource(R.string.chart_flow),
        footer = stringResource(R.string.history_share_footer),
    )
    val makeRecipe: () -> Unit = {
        if (viewModel.buildRecipe(recipeName)) onOpenDraft()
        else scope.launch { snackbar.showSnackbar(noPoursMessage) }
        Unit
    }

    Scaffold(
        modifier = modifier.imePadding(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = AppTheme.topBarColors(),
                modifier = AppTheme.topBarModifier(),
                title = { Text(stringResource(if (classic) R.string.history_detail_title else R.string.refresh_history_cup)) },
                navigationIcon = {
                    IconButton(onClick = requestClose, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (classic) {
                        IconButton(onClick = { viewModel.saveNotes(draft, onClose) }, enabled = edited && !busy) {
                            Icon(Icons.Rounded.Check, stringResource(R.string.action_save))
                        }
                    }
                    IconButton(
                        onClick = { showShareOptions = true },
                        enabled = (hasPhoto || hasChart) && !preview.loading && !busy && !sharing,
                    ) {
                        Icon(Icons.Rounded.Share, stringResource(R.string.history_share))
                    }
                    if (classic) {
                        IconButton(onClick = { askDelete = true }, enabled = current != null && !busy) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.action_delete))
                        }
                    } else Box {
                        IconButton(onClick = { menuShown = true }, enabled = current != null && !busy) {
                            Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more))
                        }
                        DropdownMenu(expanded = menuShown, onDismissRequest = { menuShown = false }) {
                            if (measured) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.history_make_recipe)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                                    onClick = { menuShown = false; makeRecipe() },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menuShown = false; askDelete = true },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            AnimatedVisibility(visible = edited && !classic) {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.navigationBarsPadding()) {
                    Button(
                        onClick = { viewModel.saveNotes(draft, onClose) },
                        enabled = edited && !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = listSidePadding(), vertical = 12.dp),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(8.dp))
                        }
                        Text(stringResource(R.string.refresh_history_save_notes))
                    }
                }
            }
        },
    ) { padding ->
        if (current == null) return@Scaffold
        val mediaFirst = !classic || takePhoto
        val mediaItems: LazyListScope.() -> Unit = {
            item(key = "photo") {
                BrewPhoto(
                    preview = preview,
                    onPhotoChange = { newRef ->
                        viewModel.setPhotoRef(
                            newRef,
                            onSuccess = { old ->
                                if (old != null && old != newRef) BrewPhotoStorage.delete(context, old)
                            },
                            onFailure = { BrewPhotoStorage.delete(context, newRef) },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    takeOnOpen = takePhoto,
                )
            }
            item(key = "rating") {
                BrewRating(rating = current.rating, enabled = !busy, onRate = viewModel::setRating)
            }
        }
        LazyColumn(
            // Compose the camera launcher immediately even when a long recipe title fills the screen.
            state = rememberLazyListState(
                initialFirstVisibleItemIndex = when {
                    !takePhoto -> 0
                    classic -> 1
                    else -> 2
                }
            ),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = listSidePadding(), end = listSidePadding(),
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (classic) {
                item { ClassicBrewSummary(current, hasChart) }
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = formatDateTime(current.brewedAt),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = current.notes.bean?.takeIf { it.isNotBlank() }
                                ?: current.recipeName ?: stringResource(R.string.history_untitled),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (!current.notes.bean.isNullOrBlank() && !current.recipeName.isNullOrBlank()) {
                            Text(current.recipeName.orEmpty(), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        DetailMetric(stringResource(R.string.readout_time), formatTimerWithTenths(current.elapsedMs), Modifier.weight(1f))
                        if (current.doseGrams > 0f) {
                            DetailMetric(stringResource(R.string.readout_dose), "${formatGrams(current.doseGrams)} ${stringResource(R.string.unit_gram)}", Modifier.weight(1f))
                        }
                        if (hasChart) {
                            DetailMetric(
                                stringResource(if (current.recipeChart) R.string.brew_planned_water else R.string.readout_weight),
                                "${formatGrams(current.weightGrams, 0)} ${stringResource(R.string.unit_gram)}",
                                Modifier.weight(1f),
                            )
                        }
                    }
                    if (hasChart && current.doseGrams > 0f) {
                        Text(
                            text = stringResource(R.string.readout_ratio) + " " + formatRatio(current.doseGrams, current.weightGrams),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    } else if (!hasChart) {
                        Text(
                            stringResource(R.string.refresh_history_without_measurements),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
            if (mediaFirst) mediaItems()
            if (hasChart) {
                item {
                    HistoryDetailPanel(classic) {
                        if (current.recipeChart) {
                            Text(stringResource(R.string.brew_recipe_chart), style = MaterialTheme.typography.labelMedium)
                        }
                        LabeledChart(
                            title = stringResource(R.string.chart_weight),
                            unit = stringResource(R.string.unit_gram),
                            values = current.weightSeries, height = if (classic) 200.dp else 170.dp,
                        )
                    }
                }
                if (current.hasFlowChartData()) {
                    item {
                        HistoryDetailPanel(classic) {
                            LabeledChart(
                                title = stringResource(R.string.chart_flow),
                                unit = stringResource(R.string.unit_gram_per_second),
                                values = current.flowSeries, lineColor = AppTheme.accents.water,
                                height = if (classic) 130.dp else 120.dp, axisSteps = FLOW_AXIS_STEPS,
                            )
                            Text(
                                stringResource(R.string.chart_flow_average, formatGrams(current.flowRateAvg)),
                                style = if (classic) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
            if (measured) {
                item {
                    val label: @Composable RowScope.() -> Unit = {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.history_make_recipe))
                    }
                    if (classic) {
                        Button(onClick = makeRecipe, enabled = !busy, modifier = Modifier.fillMaxWidth(), content = label)
                    } else {
                        TextButton(onClick = makeRecipe, enabled = !busy, content = label)
                    }
                }
            }
            if (!mediaFirst) mediaItems()
            if (classic) {
                item {
                    HistoryDetailPanel(classic = true) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.history_notes),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            NotesField(bean, { bean = it }, R.string.recipe_bean, !busy, classic = true)
                            NotesField(roaster, { roaster = it }, R.string.recipe_roaster, !busy, classic = true)
                            NotesField(brewer, { brewer = it }, R.string.recipe_brewer, !busy, classic = true)
                            NotesField(grinder, { grinder = it }, R.string.recipe_grinder, !busy, classic = true)
                            NotesField(grind, { grind = it }, R.string.recipe_grind, !busy, classic = true)
                            NotesField(filter, { filter = it }, R.string.recipe_filter, !busy, classic = true)
                            NotesField(temp, { temp = it }, R.string.recipe_temp, !busy, classic = true)
                            NotesField(extra, { extra = it }, R.string.history_extra_note, !busy, multiline = true, classic = true)
                        }
                    }
                }
            } else {
                item {
                    NotesField(
                        value = extra, onValueChange = { extra = it },
                        labelRes = R.string.refresh_history_tasting_note,
                        enabled = !busy, multiline = true,
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NotesField(bean, { bean = it }, R.string.recipe_bean, !busy)
                        NotesField(grind, { grind = it }, R.string.recipe_grind, !busy)
                    }
                }
                item {
                    DetailDisclosure(
                        title = stringResource(R.string.refresh_history_coffee_setup),
                        expanded = equipmentShown,
                        onToggle = { equipmentShown = !equipmentShown },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NotesField(roaster, { roaster = it }, R.string.recipe_roaster, !busy)
                            NotesField(brewer, { brewer = it }, R.string.recipe_brewer, !busy)
                            NotesField(grinder, { grinder = it }, R.string.recipe_grinder, !busy)
                            NotesField(filter, { filter = it }, R.string.recipe_filter, !busy)
                            NotesField(temp, { temp = it }, R.string.recipe_temp, !busy)
                        }
                    }
                }
            }
        }
    }

    if (showShareOptions && current != null && !preview.loading) {
        var selectedTheme by rememberSaveable { mutableStateOf<BrewShareTheme?>(null) }
        BrewShareOptions(
            hasPhoto = hasPhoto,
            hasChart = hasChart,
            theme = selectedTheme ?: savedShareTheme,
            onThemeChange = {
                selectedTheme = it
                viewModel.setBrewShareTheme(it)
            },
            onDismiss = { showShareOptions = false },
            onSelect = { format ->
                showShareOptions = false
                if (!sharing) {
                    sharing = true
                    val brewToShare = if (edited) current.copy(notes = draft) else current
                    val colors = (selectedTheme ?: savedShareTheme).colors(context, settings.palette, settings.interfaceMode.isClassic)
                    scope.launch {
                        val sent = try {
                            when (format) {
                                BrewShareFormat.CHARTS -> shareBrewCharts(context, current, colors, texts)
                                BrewShareFormat.PHOTO, BrewShareFormat.PHOTO_AND_CHARTS -> shareBrewPhoto(
                                    context,
                                    brewToShare,
                                    includeCharts = format == BrewShareFormat.PHOTO_AND_CHARTS,
                                    colors = colors,
                                )
                            }
                        } finally {
                            sharing = false
                        }
                        if (!sent) snackbar.showSnackbar(shareError)
                    }
                }
            },
        )
    }
    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text(stringResource(R.string.refresh_history_unsaved_title)) },
            text = { Text(stringResource(R.string.refresh_history_unsaved_body)) },
            confirmButton = {
                TextButton(onClick = { askLeave = false; viewModel.saveNotes(draft, onClose) }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { askLeave = false; onClose() }) {
                    Text(stringResource(R.string.refresh_history_discard))
                }
            },
        )
    }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(stringResource(R.string.refresh_history_delete_title)) },
            text = { Text(stringResource(R.string.refresh_history_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    viewModel.delete {
                        current?.photoRef?.let { BrewPhotoStorage.delete(context, it) }
                        onClose()
                    }
                }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private enum class BrewShareFormat(val label: Int, val icon: ImageVector) {
    PHOTO(R.string.brew_share_photo_caption, Icons.Rounded.Photo),
    CHARTS(R.string.brew_share_charts_only, Icons.Rounded.BarChart),
    PHOTO_AND_CHARTS(R.string.brew_share_photo_charts, Icons.Rounded.Layers),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrewShareOptions(
    hasPhoto: Boolean,
    hasChart: Boolean,
    theme: BrewShareTheme,
    onThemeChange: (BrewShareTheme) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (BrewShareFormat) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                stringResource(R.string.history_share),
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    BrewShareTheme.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = theme == option,
                            onClick = { onThemeChange(option) },
                            shape = SegmentedButtonDefaults.itemShape(index, BrewShareTheme.entries.size),
                        ) {
                            val label = when (option) {
                                BrewShareTheme.LIGHT -> R.string.theme_light
                                BrewShareTheme.DARK -> R.string.theme_dark
                            }
                            Text(stringResource(label))
                        }
                    }
                }
            }
            for (format in BrewShareFormat.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(format.label)) },
                    leadingIcon = { Icon(format.icon, contentDescription = null) },
                    enabled = when (format) {
                        BrewShareFormat.PHOTO -> hasPhoto
                        BrewShareFormat.CHARTS -> hasChart
                        BrewShareFormat.PHOTO_AND_CHARTS -> hasPhoto && hasChart
                    },
                    onClick = { onSelect(format) },
                    contentPadding = PaddingValues(horizontal = 24.dp),
                )
            }
            if (!hasPhoto || !hasChart) {
                Text(
                    stringResource(if (!hasPhoto) R.string.brew_share_no_photo else R.string.brew_share_no_charts),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BrewRating(rating: Int?, enabled: Boolean, onRate: (Int?) -> Unit) {
    Column {
        Text(stringResource(R.string.brew_rating), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.selectableGroup()) {
                for (stars in 1..5) {
                    val filled = stars <= (rating ?: 0)
                    Box(
                        modifier = Modifier.size(48.dp).selectable(
                            selected = stars == rating,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onRate(stars) },
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (filled) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = stringResource(R.string.brew_rating_stars, stars),
                            tint = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (rating != null) {
                IconButton(onClick = { onRate(null) }, enabled = enabled) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.brew_clear_rating), Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun DetailMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DetailDisclosure(title: String, expanded: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        TextButton(onClick = onToggle, contentPadding = PaddingValues(vertical = 12.dp), modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        AnimatedVisibility(visible = expanded) {
            Box(Modifier.padding(top = 4.dp, bottom = 8.dp)) { content() }
        }
    }
}

@Composable
private fun NotesField(
    value: String,
    onValueChange: (String) -> Unit,
    labelRes: Int,
    enabled: Boolean,
    multiline: Boolean = false,
    classic: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(labelRes)) },
        placeholder = if (multiline && !classic) ({ Text(stringResource(R.string.refresh_history_tasting_hint)) }) else null,
        enabled = enabled,
        singleLine = !multiline,
        minLines = if (multiline && !classic) 3 else 1,
        maxLines = if (multiline) 8 else 1,
        shape = if (classic) OutlinedTextFieldDefaults.shape else RoundedCornerShape(14.dp),
        colors = if (classic) OutlinedTextFieldDefaults.colors() else OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            disabledBorderColor = Color.Transparent,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The texts of the picture: collected from resources on the screen, the drawing gets them ready. */
private data class BrewShareTexts(
    val title: String,
    val subtitle: String,
    val facts: String,
    val details: String?,
    val weightTitle: String,
    val flowTitle: String,
    val footer: String,
)

/** Draws the picture of a brew, puts it in the cache and hands it to the system "share". */
private suspend fun shareBrewCharts(
    context: Context,
    record: BrewRecord,
    colors: BrewImageColors,
    texts: BrewShareTexts,
): Boolean {
    return try {
        val content = BrewImageContent(
            title = texts.title,
            subtitle = texts.subtitle,
            facts = texts.facts,
            details = texts.details,
            weightSeries = record.weightSeries,
            flowSeries = if (record.hasFlowChartData()) record.flowSeries else emptyList(),
            weightTitle = texts.weightTitle,
            flowTitle = texts.flowTitle,
            footer = texts.footer,
        )
        val file = withContext(Dispatchers.IO) {
            val bitmap = BrewImage.render(context, content, colors)
            try {
                BrewImage.save(context, bitmap)
            } finally {
                bitmap.recycle()
            }
        } ?: return false
        sendBrewImage(context, file)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}
