package com.pourista.ui.brew

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.pourista.brew.BrewState
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pourista.R
import com.pourista.brew.BrewPhase
import com.pourista.brew.CooldownState
import com.pourista.brew.Guidance
import com.pourista.brew.Pace
import com.pourista.brew.StepPhase
import com.pourista.core.formatClock
import com.pourista.core.formatGrams
import com.pourista.core.formatRatio
import com.pourista.core.formatTimerWithTenths
import com.pourista.data.model.Recipe
import com.pourista.data.prefs.InterfaceMode
import com.pourista.scale.ConnectionStatus
import com.pourista.scale.ScaleRepository
import com.pourista.ui.isWideLayout
import com.pourista.ui.listSidePadding
import com.pourista.ui.labelRes
import com.pourista.ui.components.FLOW_AXIS_STEPS
import com.pourista.ui.components.LabeledChart
import com.pourista.ui.components.PourGauge
import com.pourista.ui.components.RecipeStepsList
import com.pourista.ui.components.StatTile
import com.pourista.ui.components.StepsToggleInline
import com.pourista.ui.components.StepBadge
import com.pourista.ui.components.StepRing
import com.pourista.ui.components.StepTimeline
import com.pourista.ui.theme.AppTheme
import com.pourista.ui.theme.ClassicCompactReadoutStyle
import com.pourista.ui.theme.ClassicMetricValueStyle
import com.pourista.ui.theme.ClassicWeightReadoutStyle
import com.pourista.ui.theme.CompactReadoutStyle
import com.pourista.ui.theme.MetricValueStyle
import com.pourista.ui.theme.WeightReadoutStyle
import kotlinx.coroutines.flow.StateFlow

/** Кнопки остаются доступны в один тап даже в узкой шапке. */
@Composable
private fun Modifier.narrowAction(): Modifier =
    if (AppTheme.isClassic) size(width = 40.dp, height = 48.dp) else size(44.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrewScreen(
    viewModel: BrewViewModel,
    onEditRecipe: (Long) -> Unit,
    onOpenDraft: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenFinishedPhoto: (Long) -> Unit,
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val brew by viewModel.brew.collectAsStateWithLifecycle()
    val scale by viewModel.scale.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val openingPhoto by viewModel.openingPhoto.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val openPhotoError = stringResource(R.string.brew_photo_open_error)
    var showRecipePicker by remember { mutableStateOf(false) }
    var showFortySix by remember { mutableStateOf(false) }
    var showGrind by remember { mutableStateOf(false) }
    var showCooldown by remember { mutableStateOf(false) }
    var showDoseDialog by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }

    // An expanded recipe is wanted before the start — to check against the pour plan. With the
    // start it collapses: from there the weight and the step guidance are what matter.
    var recipeExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(brew.phase) {
        if (brew.phase == BrewPhase.RUNNING) {
            recipeExpanded = false
            showRecipePicker = false
            showFortySix = false
            showDoseDialog = false
        }
    }

    // Whether to show the weight as the main figure. We follow the live connection: the scale is
    // turned off and the screen becomes about time. The single concession: mid-pour we do not
    // switch the mode back, so the layout does not jump from an accidental disconnect.
    val brewing = brew.phase == BrewPhase.RUNNING || brew.phase == BrewPhase.PAUSED
    val finished = brew.phase == BrewPhase.FINISHED
    var weightMode by remember { mutableStateOf(scale.isConnected) }
    LaunchedEffect(scale.isConnected, brewing) {
        if (scale.isConnected) weightMode = true else if (!brewing) weightMode = false
    }

    val showLiveWeight = weightMode && !brew.recipeChart
    val classic = settings.interfaceMode.isClassic
    val editDose: (() -> Unit)? = if (finished) null else ({ showDoseDialog = true })
    val compact = when (settings.interfaceMode) {
        InterfaceMode.NEW -> (brewing || finished) && (showLiveWeight || brew.recipeChart)
        InterfaceMode.CLASSIC -> false
        InterfaceMode.CLASSIC_COMPACT -> true
    }

    val savedMessage = stringResource(R.string.brew_saved)
    val draftReady by viewModel.draftReady.collectAsStateWithLifecycle()

    // The recording is over — open the editor with the ready numbers at once.
    LaunchedEffect(draftReady) {
        if (draftReady) {
            viewModel.clearDraftReady()
            onOpenDraft()
        }
    }

    LaunchedEffect(saved) {
        if (!saved) return@LaunchedEffect
        snackbarHostState.showSnackbar(savedMessage)
        viewModel.clearSaved()
    }

    val view = LocalView.current
    val keepScreenOn = settings.keepScreenOn && brew.phase == BrewPhase.RUNNING
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val blePermissions = remember { ScaleRepository.requiredPermissions() }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.isNotEmpty() && granted.values.all { it }) viewModel.connect()
    }
    val onConnectClick = {
        if (viewModel.hasScalePermissions()) {
            viewModel.toggleConnection()
        } else {
            permissionLauncher.launch(blePermissions)
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = AppTheme.topBarColors(),
                modifier = AppTheme.topBarModifier(),
                // Under the name — which scale we work with. It used to be told by the colour of
                // the icon alone, and nobody ever saw the name of the scale.
                title = {
                    Column {
                        Text(stringResource(R.string.tab_brew), fontSize = if (classic) TextUnit.Unspecified else 18.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // Without a scale the second line and the icon only get in the way: there
                        // is no point reporting a search for something the person does not have.
                        if (settings.useScale) {
                            Text(
                                text = when {
                                    scale.isConnected -> scale.deviceName
                                        ?: stringResource(R.string.scale_state_off)

                                    scale.isBusy -> stringResource(R.string.scale_state_searching)

                                    scale.status == ConnectionStatus.BLUETOOTH_OFF ->
                                        stringResource(R.string.scale_state_bluetooth_off)

                                    else -> stringResource(R.string.scale_state_off)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    val soundState = stringResource(if (settings.soundCues) R.string.brew_sound_on else R.string.brew_sound_off)
                    IconButton(
                        onClick = viewModel::toggleSoundCues,
                        modifier = Modifier.narrowAction().semantics { stateDescription = soundState },
                    ) {
                        Icon(if (settings.soundCues) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = soundState,
                            tint = if (settings.soundCues) MaterialTheme.colorScheme.onSurface else AppTheme.accents.alarm)
                    }
                    if (settings.useScale) {
                        ConnectionAction(
                            status = scale.status,
                            battery = scale.batteryPercent,
                            onClick = onConnectClick,
                        )
                    }
                    CooldownAction(
                        states = viewModel.cooldown,
                        onClick = { showCooldown = true },
                    )
                    IconButton(
                        onClick = { showGrind = true },
                        modifier = Modifier.narrowAction(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_hand_grinder),
                            contentDescription = stringResource(R.string.grind_title),
                        )
                    }
                    IconButton(
                        onClick = { if (brewing) confirmReset = true else viewModel.reset() },
                        modifier = Modifier.narrowAction(),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, stringResource(R.string.action_reset))
                    }
                },
            )
        },
        bottomBar = {
            // A backing of its own is required: without it the scrollable content shows through
            // the control panel.
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    BrewControls(
                        phase = brew.phase,
                        connected = scale.isConnected,
                        useScale = settings.useScale,
                        onReset = viewModel::reset,
                        autoStart = brew.autoStartArmed,
                        onToggleAutoStart = viewModel::toggleAutoStart,
                        onTare = viewModel::tare,
                        onDose = {
                            if (scale.isConnected && brew.weightGrams > 0f) viewModel.captureDose()
                            else showDoseDialog = true
                        },
                        onToggleTimer = viewModel::toggleTimer,
                        onFinish = viewModel::finish,
                    )
                    bottomBar()
                }
            }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Для горизонтального телефона нужна своя компоновка; порог боковой навигации другой.
            val wide = if (classic) isWideLayout() else maxWidth >= 600.dp && maxWidth > maxHeight
            val chartSpace = maxHeight - padding.calculateTopPadding() - padding.calculateBottomPadding()
            val cardSpacing = if (classic) 12.dp else 8.dp
            // During a pour the recipe tile goes away: it is too late to pick a recipe, and its figures
            // are repeated by the step guidance. The readings are pinned at the top instead, so that the
            // weight, the target and the timer stay in sight while the steps and charts scroll below.
            val pourGuides = brew.recipe?.steps
                ?.filter { it.kind.isPour }
                ?.map { it.targetWaterGrams }
                .orEmpty()
            val activeGuidance = brew.guidance
            val paceColor = paceAccent(activeGuidance, started = brewing)
            // In the compact mode the pour gauge leaves the guidance card for the readings: it measures
            // the water, and under the weight it is read without moving the eye.
            val gauge: (@Composable () -> Unit)? =
                if (compact && showLiveWeight && activeGuidance != null) {
                    {
                        PourGauge(
                            current = brew.weightGrams,
                            targetNow = activeGuidance.targetNowGrams,
                            total = brew.recipe?.finalTargetGrams ?: activeGuidance.targetEndGrams,
                            marks = pourGuides,
                            accent = paceColor,
                            height = 16.dp,
                        )
                    }
                } else {
                    null
                }
            val readout: @Composable (Modifier) -> Unit = { cardModifier ->
                ReadoutCard(
                    modifier = cardModifier,
                    weightGrams = brew.weightGrams,
                    doseGrams = brew.doseGrams,
                    flowRate = brew.flowRate,
                    elapsedMs = brew.elapsedMs,
                    targetGrams = brew.guidance?.targetEndGrams?.takeIf { brewing },
                    remainingGrams = brew.guidance
                        ?.takeIf { brewing && it.stepPhase == StepPhase.POURING }
                        ?.remainingGrams,
                    unitLabel = stringResource(R.string.unit_gram),
                    weightMode = showLiveWeight,
                    compact = compact,
                    gauge = gauge,
                    onDoseClick = editDose,
                )
            }

            // The cards are the same, laid out differently: in portrait in a column, sideways in two
            // columns, because there is no height there and the width is going spare.
            val recipeTile: @Composable () -> Unit = {
                if (brew.recording) {
                    RecordingCard(
                        pours = brew.recordedPours,
                        onCancel = viewModel::cancelRecording,
                    )
                } else {
                    RecipeSummaryCard(
                        recipe = brew.recipe,
                        actualDose = brew.doseGrams,
                        onDoseClick = editDose,
                        keepWater = settings.keepRecipeWater,
                        onKeepWater = if (finished) null else viewModel::toggleKeepRecipeWater,
                        scaled = brew.recipeScaled,
                        expanded = recipeExpanded,
                        onToggleExpanded = { recipeExpanded = !recipeExpanded },
                        onPick = { showRecipePicker = true },
                        onFortySix = { showFortySix = true },
                        onRecord = viewModel::startRecording,
                        onClear = { viewModel.selectRecipe(null) },
                        onEdit = onEditRecipe,
                    )
                }
            }
            val guidanceCard: @Composable (Modifier) -> Unit = { cardModifier ->
                brew.guidance?.let { guidance ->
                    GuidanceCard(
                        modifier = cardModifier,
                        guidance = guidance,
                        currentGrams = brew.weightGrams,
                        recipe = brew.recipe,
                        phase = brew.phase,
                        measuring = scale.isConnected && !brew.recipeChart,
                        compact = compact,
                    )
                }
            }
            val hasCharts = brew.weightSeries.size > 1 && (brew.recipeChart || brew.weightSeries.any { it != 0f })
            // The axis is stretched to the target of the next step, otherwise its line would end up
            // beyond the top edge of the chart.
            val chartFocusMax = brew.guidance?.let { g ->
                g.nextStep?.targetWaterGrams ?: g.targetEndGrams
            }
            val chartSource: @Composable () -> Unit = {
                if (brew.recipeChart) {
                    Text(stringResource(R.string.brew_recipe_chart), style = MaterialTheme.typography.labelMedium)
                }
            }
            val charts: @Composable () -> Unit = {
                chartSource()
                ChartsCard(
                    weights = brew.weightSeries,
                    flows = brew.flowSeries,
                    guides = pourGuides,
                    focusMax = chartFocusMax,
                    targetFlowRate = brew.guidance?.targetFlowRate,
                    flowAvg = brew.flowRateAvg,
                    availableHeight = if (finished) Dp.Infinity else chartSpace,
                )
            }

            val takePhoto: @Composable () -> Unit = {
                FilledTonalButton(
                    onClick = {
                        viewModel.openFinishedPhoto(onOpenFinishedPhoto) {
                            scope.launch { snackbarHostState.showSnackbar(openPhotoError) }
                        }
                    },
                    enabled = !openingPhoto,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.brew_take_photo))
                }
            }
            val historyLink: @Composable () -> Unit = {
                TextButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.refresh_brew_open_history))
                }
            }
            if (finished && !classic) {
                LazyColumn(
                    Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { FinishedSummary(brew) }
                    item { takePhoto() }
                    if (hasCharts) item { charts() }
                    item { historyLink() }
                }
                return@BoxWithConstraints
            }

            if (wide) {
                // The scrolling is shared: the columns move together, otherwise the rows in them drift
                // apart and checking one against the other by eye becomes impossible.
                val guidance = brew.guidance
                val split = guidance != null
                val side = if (split) 16.dp else listSidePadding()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = side,
                            end = side,
                            top = padding.calculateTopPadding() + 8.dp,
                            bottom = padding.calculateBottomPadding() + 24.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // The recipe goes on top across the full width: it is one for both columns.
                    if (finished) takePhoto()
                    if (!brewing) recipeTile()

                    if (!split) {
                        readout(Modifier)
                        if (hasCharts) charts()
                        if (finished) historyLink()
                        return@Column
                    }

                    // Адаптивные показания используют BoxWithConstraints; их нельзя измерять
                    // через intrinsic height. Обе карточки получают ширину и свою высоту.
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        readout(Modifier.weight(1f))
                        guidanceCard(Modifier.weight(1f))
                    }

                    if (hasCharts) {
                        chartSource()
                        Row(
                            modifier = Modifier.height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            WeightChartCard(
                                weights = brew.weightSeries,
                                guides = pourGuides,
                                focusMax = chartFocusMax,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            FlowChartCard(
                                flows = brew.flowSeries,
                                targetFlowRate = brew.guidance?.targetFlowRate,
                                flowAvg = brew.flowRateAvg,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                    if (finished) historyLink()
                }
                return@BoxWithConstraints
            }

            Column(Modifier.fillMaxSize().padding(padding)) {
                if (brewing) {
                    Box(
                        Modifier.padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = cardSpacing,
                        )
                    ) { readout(Modifier) }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (brewing) 0.dp else 8.dp,
                        bottom = if (classic) 24.dp else 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(cardSpacing),
                ) {
                    if (finished) item { takePhoto() }
                    if (!brewing) {
                        item { recipeTile() }
                        item { readout(Modifier) }
                    }
                    if (brew.guidance != null) item { guidanceCard(Modifier) }
                    if (hasCharts) item { charts() }
                    if (finished) item { historyLink() }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.refresh_brew_reset_title)) },
            text = { Text(stringResource(R.string.refresh_brew_reset_message)) },
            confirmButton = { TextButton(onClick = { confirmReset = false; viewModel.reset() }) {
                Text(stringResource(R.string.action_reset), color = MaterialTheme.colorScheme.error)
            } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) {
                Text(stringResource(R.string.action_cancel))
            } },
        )
    }

    if (showRecipePicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showRecipePicker = false },
            sheetState = sheetState,
        ) {
            BrewRecipePicker(
                recipes = recipes,
                onSelect = {
                    viewModel.selectRecipe(it)
                    showRecipePicker = false
                },
            )
        }
    }

    if (showFortySix) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFortySix = false },
            sheetState = sheetState,
        ) {
            FortySixSheetContent(
                initial = settings.fortySix,
                initialLockRatio = settings.fortySixLockRatio,
                onGenerate = { params, lockRatio ->
                    viewModel.generateFortySix(params, lockRatio)
                    showFortySix = false
                },
                presets = settings.fortySixPresets,
                onSavePreset = viewModel::saveFortySixPreset,
                onDeletePreset = viewModel::deleteFortySixPreset,
            )
        }
    }

    if (showGrind) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showGrind = false },
            sheetState = sheetState,
        ) {
            GrindSheetContent(
                fromId = settings.grindFromId,
                toId = settings.grindToId,
                setting = settings.grindSetting,
                onRemember = viewModel::rememberGrindPair,
            )
        }
    }

    if (showCooldown) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCooldown = false },
            sheetState = sheetState,
        ) {
            val cooldown by viewModel.cooldown.collectAsStateWithLifecycle()
            CooldownSheetContent(
                seconds = settings.cooldownSeconds,
                autoStart = settings.cooldownAutoStart,
                state = cooldown,
                onSeconds = viewModel::setCooldownSeconds,
                onAutoStart = viewModel::setCooldownAutoStart,
                onStart = {
                    viewModel.startCooldown()
                    showCooldown = false
                },
                onSave = { showCooldown = false },
                onStop = {
                    viewModel.stopCooldown()
                    showCooldown = false
                },
            )
        }
    }

    if (showDoseDialog) {
        DoseDialog(
            initial = brew.doseGrams.takeIf { it > 0f } ?: brew.recipe?.doseGrams ?: 0f,
            onConfirm = {
                viewModel.setDose(it)
                showDoseDialog = false
            },
            onDismiss = { showDoseDialog = false },
        )
    }
}

/**
 * The cooldown timer in the header. While it is not wound it is a clock face, and the setting
 * opens from it. While it runs a countdown takes its place: the time left needs no sheet opened
 * for it, and a press leads to the same place the timer is taken off.
 */
@Composable
private fun CooldownAction(states: StateFlow<CooldownState>, onClick: () -> Unit) {
    val state by states.collectAsStateWithLifecycle()
    if (AppTheme.isClassic && state.running) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Rounded.Schedule, stringResource(R.string.cooldown_title), Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(formatClock(state.remainingSeconds), style = MaterialTheme.typography.labelLarge)
            }
        }
        return
    }
    IconButton(onClick = onClick, modifier = Modifier.narrowAction()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Schedule, stringResource(R.string.cooldown_title),
                Modifier.size(if (AppTheme.isClassic) 24.dp else 20.dp))
            if (state.running) Text(formatClock(state.remainingSeconds), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ConnectionAction(
    status: ConnectionStatus,
    battery: Int?,
    onClick: () -> Unit,
) {
    val icon = when (status) {
        ConnectionStatus.CONNECTED -> Icons.Rounded.BluetoothConnected
        ConnectionStatus.SCANNING, ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING ->
            Icons.AutoMirrored.Rounded.BluetoothSearching

        ConnectionStatus.BLUETOOTH_OFF -> Icons.Rounded.BluetoothDisabled
        ConnectionStatus.IDLE -> Icons.Rounded.Bluetooth
    }
    val connected = status == ConnectionStatus.CONNECTED

    // No connection — the icon does not merely go out but blinks red, and always does: a forgotten
    // scale has to catch the eye before the pouring starts. The app allows brewing without a scale,
    // but quietly pretending everything is fine when it was simply left switched off is none of its
    // business.
    val alarming = !connected
    val blink = rememberInfiniteTransition(label = "bluetooth")
    val alpha by blink.animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(BLINK_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bluetoothAlpha",
    )

    val classic = AppTheme.isClassic
    val bluetoothIcon: @Composable () -> Unit = {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(if (connected) R.string.brew_scale_connected else R.string.action_connect),
            tint = if (connected) AppTheme.accents.onTrack else AppTheme.accents.alarm,
            modifier = Modifier.size(if (classic) 24.dp else 22.dp).then(if (alarming) Modifier.alpha(alpha) else Modifier),
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (classic && connected && battery != null) {
            Text("$battery%", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onClick, modifier = Modifier.narrowAction()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                bluetoothIcon()
                if (!classic && connected && battery != null) {
                    Text("$battery%", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Half a blink period: noticeable, but not flickering. */
private const val BLINK_MS = 700

/** The padding of the buttons in the recipe tile: there are three in a row, and the standard one leaves no room. */
private val TileButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

@Composable
private fun RecipeSummaryCard(
    recipe: Recipe?,
    actualDose: Float,
    onDoseClick: (() -> Unit)?,
    keepWater: Boolean,
    onKeepWater: (() -> Unit)?,
    scaled: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onPick: () -> Unit,
    onFortySix: () -> Unit,
    onRecord: () -> Unit,
    onClear: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AppTheme.recipeTile),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (recipe == null) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.brew_no_recipe_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.brew_no_recipe_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                // Three buttons in one row: it is tight, so they have padding of their own, cut
                // down — otherwise "Record" wraps below the rest.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onPick,
                        contentPadding = TileButtonPadding,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.brew_pick_recipe),
                            maxLines = 1,
                        )
                    }
                    // Outlined rather than filled: the backing of the tile itself is sometimes the
                    // colour of a tonal button, and such buttons disappear on it.
                    OutlinedButton(
                        onClick = onFortySix,
                        contentPadding = TileButtonPadding,
                    ) {
                        Text(stringResource(R.string.four_six_button))
                    }
                    OutlinedButton(
                        onClick = onRecord,
                        contentPadding = TileButtonPadding,
                    ) {
                        Text(
                            text = stringResource(R.string.brew_record_recipe),
                            maxLines = 1,
                        )
                    }
                }
            }
            return@Card
        }

        val dose = actualDose.takeIf { it > 0f } ?: recipe.doseGrams
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = recipe.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = recipe.brewer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onPick) { Text(stringResource(R.string.brew_change_recipe)) }
            }
            // The dose, the water and the ratio are what the tile is looked at for before the
            // start: the same tiles as in the readings, and the figures just as large. The
            // temperature, the grind and the filter stay as labels: they are read once, while the
            // coffee is ground and the cone is folded.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatTile(
                    label = stringResource(R.string.recipe_dose),
                    value = formatGrams(dose),
                    onClick = onDoseClick,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = stringResource(R.string.recipe_water),
                    value = formatGrams(recipe.waterGrams, 0),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = stringResource(R.string.recipe_ratio),
                    value = formatRatio(dose, recipe.waterGrams),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RecipeFact(
                    label = stringResource(R.string.recipe_temp),
                    value = "${recipe.waterTempC} °C",
                    modifier = Modifier.weight(1f),
                )
                val filter = recipe.filterName?.takeIf { it.isNotBlank() }
                RecipeFact(
                    label = stringResource(R.string.recipe_grind),
                    value = recipe.grindSetting?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.value_not_set),
                    // The grind takes the full width until a filter is set: there is no point
                    // writing "not set" next to a field a recipe usually does not have.
                    modifier = Modifier.weight(if (filter == null) 2f else 1f),
                )
                if (filter != null) {
                    RecipeFact(
                        label = stringResource(R.string.recipe_filter),
                        value = filter,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // The notes on a recipe are what has to be known before the start: how many times to
            // swirl the cone, what makes this method different. Short ones are visible whole, long
            // ones collapse: a half-screen description pushes everything else down.
            val notes = recipe.notes?.takeIf { it.isNotBlank() }
            if (notes != null) {
                var notesExpanded by remember(notes) { mutableStateOf(false) }
                var notesClipped by remember(notes) { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (notesExpanded) Int.MAX_VALUE else NOTES_LINES,
                            overflow = TextOverflow.Ellipsis,
                            // Expanded there is no clipping, and the flag would have been reset
                            // together with the "Collapse" button.
                            onTextLayout = { layout ->
                                if (!notesExpanded) notesClipped = layout.hasVisualOverflow
                            },
                        )
                        if (notesClipped) {
                            Text(
                                text = stringResource(
                                    if (notesExpanded) {
                                        R.string.recipe_notes_collapse
                                    } else {
                                        R.string.recipe_notes_expand
                                    }
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(top = 2.dp, end = 8.dp)
                                    .clickable { notesExpanded = !notesExpanded },
                            )
                        }
                    }
                }
            }

            if (scaled) {
                Text(
                    text = stringResource(
                        R.string.recipe_scaled_note,
                        formatGrams(recipe.doseGrams),
                        formatGrams(recipe.waterGrams, 0),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            // The button and the checkbox have no padding of their own: the button already has a
            // 48 dp finger area, and any addition pushes them too far apart.
            if (recipe.steps.isNotEmpty()) {
                StepsToggleInline(expanded = expanded, onToggle = onToggleExpanded)
                AnimatedVisibility(visible = expanded) {
                    RecipeStepsList(
                        steps = recipe.steps,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
            FilterChip(
                selected = keepWater,
                onClick = { onKeepWater?.invoke() },
                enabled = onKeepWater != null,
                label = { Text(stringResource(R.string.brew_fixed_water)) },
                leadingIcon = if (keepWater) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else null,
            )
            Text(
                text = stringResource(
                    if (keepWater) R.string.brew_water_fixed_value else R.string.brew_water_scaled_value,
                    formatGrams(recipe.waterGrams, 0),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // There is nothing to open a generator build with: it is not in the recipe list, and
                // it is changed where it was assembled — by the button next door.
                val editable = recipe.id > 0
                if (editable) {
                    FilledTonalButton(
                        onClick = { onEdit(recipe.id) },
                        contentPadding = TileButtonPadding,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(R.string.action_open_recipe), maxLines = 1)
                    }
                }
                FilledTonalButton(
                    onClick = onFortySix,
                    contentPadding = TileButtonPadding,
                    modifier = if (editable) Modifier else Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.four_six_button))
                }
                FilledTonalButton(
                    onClick = onClear,
                    contentPadding = TileButtonPadding,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.brew_without_recipe), maxLines = 1)
                }
            }
        }
    }
}

/** The recording mode card: while a recording runs there is no point picking a recipe. */
@Composable
private fun RecordingCard(pours: Int, onCancel: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.brew_recording_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.brew_recording_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = stringResource(R.string.brew_recording_pours, pours),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            TextButton(onClick = onCancel, modifier = Modifier.padding(top = 4.dp)) {
                Text(stringResource(R.string.brew_recording_cancel))
            }
        }
    }
}

@Composable
private fun RecipeFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun readoutStyle(compact: Boolean) = when {
    AppTheme.isClassic -> if (compact) ClassicCompactReadoutStyle else ClassicWeightReadoutStyle
    compact -> CompactReadoutStyle
    else -> WeightReadoutStyle
}

@Composable
private fun metricStyle() = if (AppTheme.isClassic) ClassicMetricValueStyle else MetricValueStyle

@Composable
private fun readoutPadding(compact: Boolean) = when {
    !compact -> 16.dp
    AppTheme.isClassic -> 14.dp
    else -> 10.dp
}

/**
 * The readings. With a scale the main figure is the weight: the pour is led by it. Without a scale
 * the weight is always zero, and the time takes its place: brewing to a recipe is above all a
 * timer, and the grams a person measures with whatever they have.
 */
@Composable
private fun ReadoutCard(
    modifier: Modifier = Modifier,
    weightGrams: Float,
    doseGrams: Float,
    flowRate: Float,
    elapsedMs: Long,
    targetGrams: Float?,
    remainingGrams: Float?,
    unitLabel: String,
    /** Show the weight: the scale is connected. Otherwise the main figure is the time. */
    weightMode: Boolean,
    /** The tight version: a smaller figure and one line instead of three tiles. */
    compact: Boolean = false,
    /** The pour gauge. In the compact mode it lives here rather than in the guidance card. */
    gauge: (@Composable () -> Unit)? = null,
    onDoseClick: (() -> Unit)?,
) {
    if (!weightMode) {
        TimerReadoutCard(
            modifier = modifier,
            elapsedMs = elapsedMs,
            doseGrams = doseGrams,
            targetGrams = targetGrams,
            unitLabel = unitLabel,
            compact = compact && AppTheme.isClassic,
            onDoseClick = onDoseClick,
        )
        return
    }

    val readoutStyle = readoutStyle(compact)

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(readoutPadding(compact))) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale
                val stacked = maxWidth / fontScale < 300.dp || fontScale > 1.25f
                val primary: @Composable (Modifier) -> Unit = { primaryModifier ->
                    Column(primaryModifier) {
                        Text(
                            text = stringResource(R.string.readout_weight),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            // The figure is squeezed rather than wrapped: with a system font at one and
                            // a half times, "1000.0" would otherwise break the card.
                            BasicText(
                                text = formatGrams(weightGrams),
                                style = readoutStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(
                                    minFontSize = WeightReadoutMinSize,
                                    maxFontSize = readoutStyle.fontSize,
                                ),
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Text(
                                text = unitLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = if (compact) 8.dp else 12.dp),
                            )
                        }
                    }
                }
                // Label and figure on one line: the column then stands no taller than the weight
                // beside it, and the card loses the empty half it used to keep over the label. What
                // is left to pour is not repeated here — the gauge below and the guidance card say it.
                val secondary: @Composable () -> Unit = {
                    if (compact && !stacked) {
                        Column(horizontalAlignment = Alignment.End) {
                            if (targetGrams != null) {
                                CompactMetric(
                                    label = stringResource(R.string.readout_target),
                                    value = "${formatGrams(targetGrams, 0)}$unitLabel",
                                    valueColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                            CompactMetric(
                                label = stringResource(R.string.readout_time),
                                value = formatTimerWithTenths(elapsedMs),
                            )
                        }
                    } else {
                        Column(horizontalAlignment = if (stacked) Alignment.Start else Alignment.End) {
                            // The step target stands next to the current weight: the eye must not jump
                            // across the screen to see how much is left to pour.
                            if (targetGrams != null) {
                                Text(
                                    text = stringResource(R.string.readout_target),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${formatGrams(targetGrams, 0)}$unitLabel",
                                    style = metricStyle(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (remainingGrams != null) {
                                    Text(
                                        text = stringResource(
                                            R.string.readout_remaining,
                                            formatGrams(remainingGrams, 0),
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.size(if (compact) 6.dp else 10.dp))
                            }
                            Text(
                                text = stringResource(R.string.readout_time),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(text = formatTimerWithTenths(elapsedMs), style = metricStyle())
                        }
                    }
                }
                // Крупный шрифт не должен отдавать место основного веса правой колонке.
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        primary(Modifier.fillMaxWidth())
                        secondary()
                    }
                } else {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        primary(Modifier.weight(1f))
                        secondary()
                    }
                }
            }
            if (compact) {
                if (gauge != null) {
                    Spacer(Modifier.height(10.dp))
                    gauge()
                }
                Spacer(Modifier.height(8.dp))
                CompactStats(
                    doseGrams = doseGrams,
                    flowRate = flowRate,
                    weightGrams = weightGrams,
                    onDoseClick = onDoseClick,
                )
            } else {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatTile(
                        label = stringResource(R.string.readout_dose),
                        value = formatGrams(doseGrams),
                        unit = stringResource(R.string.unit_gram),
                        onClick = onDoseClick,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = stringResource(R.string.readout_flow),
                        value = formatGrams(flowRate),
                        unit = stringResource(R.string.unit_gram_per_second),
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = stringResource(R.string.readout_ratio),
                        value = formatRatio(doseGrams, weightGrams),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** A label and a figure on one line: that is how the compact readings stand. */
@Composable
private fun CompactMetric(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 6.dp, bottom = 4.dp),
        )
        Text(text = value, style = metricStyle(), color = valueColor)
    }
}

/**
 * Dose, flow rate and ratio in one line. Three tiles cost a line of labels and a line of figures;
 * here the units tell the figures apart, and only the dose keeps its word — it is the one that is
 * pressed to be entered by hand.
 */
@Composable
private fun CompactStats(
    doseGrams: Float,
    flowRate: Float,
    weightGrams: Float,
    onDoseClick: (() -> Unit)?,
) {
    val gram = stringResource(R.string.unit_gram)
    val text = buildString {
        append(stringResource(R.string.readout_dose))
        append(' ')
        append(formatGrams(doseGrams))
        append(gram)
        append("  ·  ")
        append(formatGrams(flowRate))
        append(stringResource(R.string.unit_gram_per_second))
        append("  ·  ")
        append(formatRatio(doseGrams, weightGrams))
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .offset(x = -6.dp)
            .clip(MaterialTheme.shapes.small)
            .then(if (onDoseClick == null) Modifier else Modifier.clickable(onClick = onDoseClick))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** The readings without a scale: the time large, the step target beside it, the entered dose below. */
@Composable
private fun TimerReadoutCard(
    modifier: Modifier = Modifier,
    elapsedMs: Long,
    doseGrams: Float,
    targetGrams: Float?,
    unitLabel: String,
    compact: Boolean,
    onDoseClick: (() -> Unit)?,
) {
    val timerStyle = readoutStyle(compact)
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(readoutPadding(compact))) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale
                val stacked = maxWidth / fontScale < 300.dp || fontScale > 1.25f
                val primary: @Composable (Modifier) -> Unit = { primaryModifier ->
                    Column(primaryModifier) {
                        Text(
                            text = stringResource(R.string.readout_time),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BasicText(
                            text = formatTimerWithTenths(elapsedMs),
                            style = timerStyle.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = WeightReadoutMinSize,
                                maxFontSize = timerStyle.fontSize,
                            ),
                        )
                    }
                }
                val secondary: @Composable () -> Unit = {
                    if (targetGrams != null) {
                        Column(horizontalAlignment = if (stacked) Alignment.Start else Alignment.End) {
                            Text(
                                text = stringResource(R.string.readout_target),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${formatGrams(targetGrams, 0)}$unitLabel",
                                style = metricStyle(),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                    }
                }
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        primary(Modifier.fillMaxWidth())
                        secondary()
                    }
                } else {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        primary(Modifier.weight(1f))
                        secondary()
                    }
                }
            }
            // The dose is entered by hand: it is measured with kitchen scales or a scoop, and the
            // app needs it to recalculate the recipe for it.
            if (compact) {
                Text(
                    text = stringResource(R.string.refresh_brew_set_dose, formatGrams(doseGrams)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .then(if (onDoseClick == null) Modifier else Modifier.clickable(onClick = onDoseClick))
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                )
            } else {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                StatTile(
                    label = stringResource(R.string.readout_dose),
                    value = formatGrams(doseGrams),
                    unit = stringResource(R.string.unit_gram),
                    onClick = onDoseClick,
                )
            }
        }
    }
}

@Composable
private fun GuidanceCard(
    modifier: Modifier = Modifier,
    guidance: Guidance,
    currentGrams: Float,
    recipe: Recipe?,
    phase: BrewPhase,
    /** The scale is connected: only then does it make sense to talk about what is left and the pace. */
    measuring: Boolean,
    /** The tight version: the header joins the ring row and the gauge is shown by the readings. */
    compact: Boolean = false,
) {
    val accents = AppTheme.accents
    // Before the start the card is a preview of the first step. There is nothing to judge the pace
    // by there: the time is not running, and any weight on the scale would look like being ahead.
    val started = phase == BrewPhase.RUNNING || phase == BrewPhase.PAUSED
    val running = phase == BrewPhase.RUNNING
    val paceColor = paceAccent(guidance, started)
    val container by animateColorAsState(
        targetValue = when {
            !started -> MaterialTheme.colorScheme.surfaceContainer
            guidance.pace == Pace.TOO_FAST -> accents.tooFastContainer
            guidance.pace == Pace.TOO_SLOW -> accents.tooSlowContainer
            else -> accents.onTrackContainer
        },
        label = "paceContainer",
    )
    // Once the pour is over, the step must not be called "Pouring" — we are waiting.
    val stepName = if (guidance.stepPhase == StepPhase.WAITING && guidance.step.kind.isPour) {
        stringResource(R.string.step_wait)
    } else {
        stringResource(guidance.step.kind.labelRes())
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (running) container else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(Modifier.padding(readoutPadding(compact))) {
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // The circle is the same as in the list of steps: it is one and the same step,
                    // only larger — and it has to be recognised without reading.
                    StepBadge(
                        kind = guidance.step.kind,
                        size = 36.dp,
                        tint = paceColor,
                        ring = paceColor,
                    )
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = guidance.step.title?.takeIf { it.isNotBlank() } ?: stepName,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        // The recipe tile is hidden during a pour, so the recipe name lives here —
                        // the line is there anyway and adds no height.
                        val position = stringResource(
                            R.string.guidance_step_position,
                            guidance.stepIndex + 1,
                            guidance.stepCount,
                        )
                        Text(
                            text = recipe?.name?.let { "$position · $it" } ?: position,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "${formatClock(guidance.step.startSec)}–${formatClock(guidance.step.endSec)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (compact) 0.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepRing(
                    progress = guidance.stepProgress,
                    accent = paceColor,
                    diameter = when {
                        !compact -> 116.dp
                        AppTheme.isClassic -> 88.dp
                        else -> 72.dp
                    },
                    centerText = "${guidance.secondsLeftInStep}",
                    markerFraction = guidance.pourEndFraction.takeIf { it > 0f },
                    fillFraction = if (started) guidance.pourFill(currentGrams, measuring) else 0f,
                )
                Spacer(Modifier.size(if (compact) 14.dp else 16.dp))
                Column(Modifier.weight(1f)) {
                    // The header that the compact card gave up. The name of the step is not in
                    // it: that is the thing to be done now, and it belongs in the headline below,
                    // not in small letters above. What is left here is where in the recipe we
                    // stand — unless the step was given a title of its own, which nothing else
                    // would show.
                    if (compact) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StepBadge(
                                kind = guidance.step.kind,
                                size = 20.dp,
                                tint = paceColor,
                                ring = paceColor,
                            )
                            Spacer(Modifier.size(6.dp))
                            val title = guidance.step.title?.takeIf { it.isNotBlank() }
                            Text(
                                text = title ?: "${formatClock(guidance.step.startSec)}–" +
                                    formatClock(guidance.step.endSec),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${guidance.stepIndex + 1}/${guidance.stepCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (guidance.stepPhase == StepPhase.POURING) {
                        Text(
                            text = stringResource(
                                R.string.guidance_pour_to,
                                formatGrams(guidance.targetEndGrams, 0),
                            ),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        // What is left is counted from the scale readings. Without them we say not
                        // "left" but how much to add on this step.
                        Text(
                            text = if (measuring) {
                                stringResource(
                                    R.string.guidance_remaining_at_rate,
                                    formatGrams(guidance.remainingGrams, 0),
                                    formatGrams(guidance.targetFlowRate),
                                )
                            } else {
                                stringResource(
                                    R.string.guidance_add_at_rate,
                                    formatGrams(guidance.stepDeltaGrams, 0),
                                    formatGrams(guidance.targetFlowRate),
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        // The swirl, the stir, the drawdown: here the name of the step is the whole
                        // instruction, so it is the headline. The weight to keep is a figure to
                        // glance at, and it goes under it in small letters.
                        Text(text = stepName, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = stringResource(
                                R.string.guidance_hold_at,
                                formatGrams(guidance.targetEndGrams, 0),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Judging the pace rests on the scale: without it the line keeps quiet rather
                    // than cheering at random.
                    if (started && measuring) {
                        // During a pour what matters is the rate right now, and in a pause — how to
                        // pour the next one compared with the one just shown.
                        val hint = guidance.nextPourHint
                        val last = guidance.lastPourFlowRate
                        val text = when {
                            hint != null && guidance.nextPourFlowRate != null && last != null ->
                                // Our own rate as the first figure: that is what the comparison is
                                // asked against.
                                stringResource(
                                    hint.labelRes(),
                                    formatGrams(last),
                                    formatGrams(guidance.nextPourFlowRate),
                                )

                            guidance.stepPhase == StepPhase.POURING ->
                                stringResource(guidance.pace.labelRes())

                            // Outside a pour there is no pace to judge. The step says what to do by
                            // its own name, and a line adding "and do not pour" would be the same
                            // words on every swirl, pause and drawdown — a row of the card for
                            // nothing.
                            else -> null
                        }
                        if (text != null) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.titleSmall,
                                color = paceColor,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }

            guidance.step.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(note, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp))
            }

            // The scale shows what is poured against the plan — without a scale what is poured is
            // unknown, and the bar would stand at zero forever, portraying a hopeless lag. In the
            // compact mode the gauge stands by the readings instead.
            if (measuring && !compact) {
                PourGauge(
                    current = currentGrams,
                    targetNow = guidance.targetNowGrams,
                    total = recipe?.finalTargetGrams ?: guidance.targetEndGrams,
                    marks = recipe?.steps?.filter { it.kind.isPour }?.map { it.targetWaterGrams }
                        .orEmpty(),
                    accent = paceColor,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }

            StepTimeline(
                stepCount = guidance.stepCount,
                currentIndex = guidance.stepIndex,
                accent = paceColor,
                modifier = Modifier.padding(top = if (compact) 10.dp else 12.dp),
            )

            val next = guidance.nextStep
            if (next != null) {
                // There has to be time to get ready for the next step, so both the volume to add and
                // the seconds left until it are here.
                val nextDelta = guidance.nextStepDeltaGrams
                Text(
                    text = if (nextDelta != null) {
                        stringResource(
                            R.string.guidance_next_pour,
                            stringResource(next.kind.labelRes()),
                            formatGrams(nextDelta, 0),
                            formatGrams(next.targetWaterGrams, 0),
                            guidance.secondsLeftInStep,
                        )
                    } else {
                        stringResource(
                            R.string.guidance_next_plain,
                            stringResource(next.kind.labelRes()),
                            guidance.secondsLeftInStep,
                        )
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = if (compact) 8.dp else 10.dp),
                )
            }

            // Before the start the pour plan is shown by the recipe tile; during a pour it is not on
            // the screen, and checking against the recipe is sometimes needed here too.
            val steps = recipe?.steps.orEmpty()
            if (started && steps.isNotEmpty()) {
                var stepsShown by remember { mutableStateOf(false) }
                StepsToggleInline(
                    expanded = stepsShown,
                    onToggle = { stepsShown = !stepsShown },
                    modifier = Modifier.padding(top = 4.dp),
                )
                AnimatedVisibility(visible = stepsShown) {
                    RecipeStepsList(
                        steps = steps,
                        currentIndex = guidance.stepIndex,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * The colour of the pace. The guidance card is not the only one who needs it: in the compact mode
 * the pour gauge moves out to the readings and has to agree with the card it came from.
 *
 * The change goes through a transition — a pour is now ahead of the plan, now behind, and a colour
 * blinking at every wobble of the scale tugs at the eye harder than the pace itself is worth.
 */
@Composable
private fun paceAccent(guidance: Guidance?, started: Boolean): Color {
    val accents = AppTheme.accents
    val color by animateColorAsState(
        targetValue = when {
            guidance == null || !started -> MaterialTheme.colorScheme.primary
            guidance.pace == Pace.TOO_FAST -> accents.tooFast
            guidance.pace == Pace.TOO_SLOW -> accents.tooSlow
            else -> accents.onTrack
        },
        label = "paceColor",
    )
    return color
}

/**
 * How much of the pour on the current step is already done, 0..1 — that is what fills the ring.
 * With a scale we count by fact, without one by the plan: otherwise the water would sit at the bottom.
 */
private fun Guidance.pourFill(currentGrams: Float, measuring: Boolean): Float {
    if (stepDeltaGrams <= 0f) return 0f
    val startedAt = targetEndGrams - stepDeltaGrams
    val poured = if (measuring) currentGrams - startedAt else targetNowGrams - startedAt
    return (poured / stepDeltaGrams).coerceIn(0f, 1f)
}

@Composable
private fun ChartsCard(
    weights: List<Float>,
    flows: List<Float>,
    guides: List<Float>,
    focusMax: Float?,
    targetFlowRate: Float?,
    flowAvg: Float,
    availableHeight: Dp,
) {
    // On a short screen the two charts do not fit at full height, and the flow rate runs off the
    // bottom edge. We measure how much height there is at all and squeeze to it.
    Box {
        val (weightHeight, flowHeight) = chartHeights(availableHeight)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                WeightChart(
                    weights = weights,
                    guides = guides,
                    focusMax = focusMax,
                    height = weightHeight,
                )
                Spacer(Modifier.height(16.dp))
                FlowChart(
                    flows = flows,
                    targetFlowRate = targetFlowRate,
                    flowAvg = flowAvg,
                    height = flowHeight,
                )
            }
        }
    }
}

/**
 * The heights of the weight and flow charts fitted to the available screen height.
 *
 * The weight is squeezed first — it is the larger one and bears it. We do not go below equality:
 * the flow rate is secondary, and there is no point making it taller than the weight. When even
 * equal does not fit, both shrink, but no smaller than [MIN_CHART_HEIGHT] — beyond that it is a
 * strip rather than a chart.
 */
internal fun chartHeights(available: Dp): Pair<Dp, Dp> {
    val budget = available * CHART_SHARE - CHART_CHROME
    return when {
        budget >= WEIGHT_CHART_HEIGHT + FLOW_CHART_HEIGHT ->
            WEIGHT_CHART_HEIGHT to FLOW_CHART_HEIGHT

        budget >= FLOW_CHART_HEIGHT * 2 -> (budget - FLOW_CHART_HEIGHT) to FLOW_CHART_HEIGHT

        else -> {
            val half = (budget / 2).coerceAtLeast(MIN_CHART_HEIGHT)
            half to half
        }
    }
}

private val WEIGHT_CHART_HEIGHT = 140.dp
private val FLOW_CHART_HEIGHT = 72.dp
private val MIN_CHART_HEIGHT = 64.dp

/** The charts take no more than half the screen: above them are the weight and the step guidance. */
private const val CHART_SHARE = 0.5f

/** Labels, the average rate and the card padding — the room taken beside the charts themselves. */
private val CHART_CHROME = 100.dp

/** The same weight chart, but as a card of its own: sideways the charts stand in columns. */
@Composable
private fun WeightChartCard(
    weights: List<Float>,
    guides: List<Float>,
    focusMax: Float?,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            WeightChart(weights = weights, guides = guides, focusMax = focusMax)
        }
    }
}

@Composable
private fun FlowChartCard(
    flows: List<Float>,
    targetFlowRate: Float?,
    flowAvg: Float,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            FlowChart(flows = flows, targetFlowRate = targetFlowRate, flowAvg = flowAvg)
        }
    }
}

@Composable
private fun WeightChart(
    weights: List<Float>,
    guides: List<Float>,
    focusMax: Float?,
    height: Dp = WEIGHT_CHART_HEIGHT,
) {
    LabeledChart(
        title = stringResource(R.string.chart_weight),
        unit = stringResource(R.string.unit_gram),
        values = weights,
        guides = guides,
        guideColor = AppTheme.accents.onTrack,
        focusMax = focusMax,
        height = height,
    )
}

@Composable
private fun FlowChart(
    flows: List<Float>,
    targetFlowRate: Float?,
    flowAvg: Float,
    height: Dp = FLOW_CHART_HEIGHT,
) {
    // The flow rate is a secondary quantity, half the height is enough for it.
    LabeledChart(
        title = stringResource(R.string.chart_flow),
        unit = stringResource(R.string.unit_gram_per_second),
        values = flows,
        lineColor = AppTheme.accents.water,
        guides = listOfNotNull(targetFlowRate?.takeIf { it > 0f }),
        guideColor = AppTheme.accents.onTrack,
        height = height,
        axisSteps = FLOW_AXIS_STEPS,
    )
    Text(
        text = stringResource(R.string.chart_flow_average, formatGrams(flowAvg)),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun BrewControls(
    phase: BrewPhase,
    connected: Boolean,
    useScale: Boolean,
    autoStart: Boolean,
    onToggleAutoStart: () -> Unit,
    onTare: () -> Unit,
    onDose: () -> Unit,
    onToggleTimer: () -> Unit,
    onFinish: () -> Unit,
    onReset: () -> Unit,
) {
    val preparing = phase == BrewPhase.IDLE
    val active = phase == BrewPhase.RUNNING || phase == BrewPhase.PAUSED
    val classic = AppTheme.isClassic
    val buttonHeight = if (classic) 52.dp else 48.dp
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (classic) 12.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (classic) 8.dp else 4.dp)) {
        if (preparing && useScale && (connected || !classic)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onTare, enabled = connected, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_tare))
                }
                OutlinedButton(onClick = onDose, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_dose))
                }
            }
        }
        val start: @Composable (Modifier) -> Unit = { buttonModifier ->
            Button(
                onClick = if (phase == BrewPhase.FINISHED) onReset else onToggleTimer,
                modifier = buttonModifier.heightIn(min = buttonHeight),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(when (phase) {
                    BrewPhase.RUNNING -> Icons.Rounded.Pause
                    BrewPhase.FINISHED -> Icons.Rounded.RestartAlt
                    else -> Icons.Rounded.PlayArrow
                }, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(when (phase) {
                    BrewPhase.RUNNING -> R.string.action_pause
                    BrewPhase.PAUSED -> R.string.action_resume
                    BrewPhase.FINISHED -> R.string.refresh_brew_again
                    else -> R.string.action_start
                }))
            }
        }
        val showAutoStart = preparing && useScale && connected
        val secondary: @Composable (Modifier) -> Unit = { buttonModifier ->
            if (showAutoStart) {
                val armedState = stringResource(if (autoStart) R.string.brew_auto_start_on else R.string.brew_auto_start_off)
                FilterChip(
                    selected = autoStart,
                    onClick = onToggleAutoStart,
                    label = {
                        Text(stringResource(R.string.brew_auto_start_label), style = MaterialTheme.typography.labelMedium)
                    },
                    leadingIcon = {
                        Icon(if (autoStart) Icons.Rounded.Check else Icons.Rounded.WarningAmber, null,
                            Modifier.size(16.dp), tint = if (autoStart) AppTheme.accents.onTrack else AppTheme.accents.alarm)
                    },
                    modifier = buttonModifier.semantics { stateDescription = armedState },
                )
            } else if (active) {
                FilledTonalButton(onClick = onFinish, modifier = buttonModifier.heightIn(min = buttonHeight)) {
                    Icon(Icons.Rounded.Stop, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_finish))
                }
            }
        }
        if (LocalDensity.current.fontScale > 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                start(Modifier.fillMaxWidth())
                secondary(if (active) Modifier.fillMaxWidth() else Modifier)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                start(Modifier.weight(1f))
                secondary(if (active && !classic) Modifier.weight(1f) else Modifier)
            }
        }
    }
}

@Composable
private fun FinishedSummary(brew: BrewState) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(brew.recipe?.name ?: stringResource(R.string.refresh_brew_done),
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(label = stringResource(R.string.readout_time), value = formatClock(brew.elapsedSec),
                    modifier = Modifier.weight(1f))
                if (brew.weightGrams > 0f || brew.recipeChart || brew.weightSeries.any { it != 0f }) {
                    StatTile(label = stringResource(if (brew.recipeChart) R.string.brew_planned_water else R.string.readout_weight), value = formatGrams(brew.weightGrams, 0),
                        unit = stringResource(R.string.unit_gram), modifier = Modifier.weight(1f))
                }
                StatTile(label = stringResource(R.string.readout_dose), value = formatGrams(brew.doseGrams),
                    unit = stringResource(R.string.unit_gram), modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DoseDialog(initial: Float, onConfirm: (Float) -> Unit, onDismiss: () -> Unit) {
    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val text = if (initial > 0f) formatGrams(initial) else ""
        mutableStateOf(TextFieldValue(text, selection = TextRange(0, text.length)))
    }
    val value = input.text.replace(',', '.').toFloatOrNull()?.takeIf { it > 0f && it <= 1000f }
    val focusRequester = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dose_dialog_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.focusRequester(focusRequester),
                singleLine = true,
                label = { Text(stringResource(R.string.unit_gram)) },
                isError = input.text.isNotBlank() && value == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { value?.let(onConfirm) }),
                shape = RoundedCornerShape(12.dp),
            )
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
        },
        confirmButton = {
            TextButton(enabled = value != null, onClick = { value?.let(onConfirm) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** How many lines of the description show when collapsed. */
private const val NOTES_LINES = 4

/** The main figure is not squeezed below this: any smaller and it cannot be made out from the kettle. */
private val WeightReadoutMinSize = 40.sp
