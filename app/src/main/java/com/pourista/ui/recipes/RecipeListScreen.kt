package com.pourista.ui.recipes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pourista.R
import com.pourista.core.formatClock
import com.pourista.core.formatGrams
import com.pourista.core.formatRatio
import com.pourista.data.model.Recipe
import com.pourista.ui.components.EmptyState
import com.pourista.ui.components.RecipeStepsList
import com.pourista.ui.components.StepsToggle
import com.pourista.ui.components.SearchField
import com.pourista.ui.components.rememberReorderState
import com.pourista.ui.components.reorderByLongPress
import com.pourista.ui.listSidePadding
import com.pourista.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeListScreen(
    viewModel: RecipesViewModel,
    onEdit: (Long) -> Unit,
    onCreate: () -> Unit,
    onBrew: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    classic: Boolean = false,
) {
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    val allRecipes by viewModel.allRecipes.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val copySuffix = stringResource(R.string.recipe_copy_suffix)
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var fileMenuOpen by remember { mutableStateOf(false) }
    var previewId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var replacementId by rememberSaveable { mutableStateOf<Long?>(null) }
    val canReorder = query.isBlank() && filter == RecipeFilter.ALL
    val currentRecipes by rememberUpdatedState(recipes)
    val reorderAllowed by rememberUpdatedState(canReorder)

    val requestBrew: (Recipe) -> Unit = { recipe ->
        previewId = null
        if (viewModel.brewWith(recipe)) onBrew() else replacementId = recipe.id
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var dragOrder by remember { mutableStateOf<List<Recipe>?>(null) }
    val shown = dragOrder ?: recipes
    LaunchedEffect(query, filter) { dragOrder = null }
    val reorder = rememberReorderState(
        listState = listState,
        scope = scope,
        onMove = { from, to ->
            val current = dragOrder ?: currentRecipes
            val fromIndex = from - HEADER_ITEMS
            val toIndex = to - HEADER_ITEMS
            if (reorderAllowed && fromIndex in current.indices && toIndex in current.indices) {
                dragOrder = current.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            }
        },
        onDrop = {
            if (reorderAllowed) dragOrder?.let { viewModel.reorder(it.map { recipe -> recipe.id }) }
            dragOrder = null
        },
    )
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(EXPORT_MIME)
    ) { uri -> uri?.let(viewModel::writePendingExport) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::import) }
    val messageText = message?.let { stringResource(it.textRes, it.count) }
    LaunchedEffect(message, messageText) {
        if (messageText == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(messageText)
        viewModel.clearMessage()
    }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = AppTheme.topBarColors(),
                modifier = AppTheme.topBarModifier(),
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.tab_recipes)) },
                actions = {
                    Box {
                        IconButton(onClick = { fileMenuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more))
                        }
                        DropdownMenu(fileMenuOpen, onDismissRequest = { fileMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.recipes_import_menu)) },
                                leadingIcon = { Icon(Icons.Rounded.FileDownload, null) },
                                onClick = {
                                    fileMenuOpen = false
                                    importLauncher.launch(IMPORT_MIME)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.recipes_import_clipboard)) },
                                leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) },
                                onClick = {
                                    fileMenuOpen = false
                                    viewModel.importText(clipboard.getText()?.text)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.recipes_export_all)) },
                                leadingIcon = { Icon(Icons.Rounded.FileUpload, null) },
                                enabled = allRecipes.any { !it.isAuthorRecipe },
                                onClick = {
                                    fileMenuOpen = false
                                    viewModel.prepareExportAll()
                                    exportLauncher.launch(EXPORT_ALL_FILE)
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreate,
                shape = RoundedCornerShape(16.dp),
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text(stringResource(R.string.recipe_new)) },
            )
        },
    ) { padding ->
        val side = listSidePadding()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = side,
                end = side,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (classic) 12.dp else 10.dp),
        ) {
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchField(value = query, onValueChange = viewModel::setQuery)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RecipeFilter.entries.forEach { choice ->
                            FilterChip(
                                selected = choice == filter,
                                onClick = {
                                    viewModel.setFilter(
                                        if (choice == RecipeFilter.AUTHOR && choice == filter) RecipeFilter.ALL else choice,
                                    )
                                },
                                label = { Text(stringResource(choice.labelRes)) },
                                shape = RoundedCornerShape(10.dp),
                            )
                        }
                    }
                }
            }
            if (recipes.isEmpty()) {
                item(key = "empty") {
                    val filtered = query.isNotBlank() || filter != RecipeFilter.ALL
                    val emptyText = when {
                        query.isNotBlank() -> R.string.refresh_recipes_no_matches
                        filter == RecipeFilter.AUTHOR -> R.string.recipes_no_author
                        filter == RecipeFilter.FAVORITES -> R.string.refresh_recipes_no_favorites
                        filter == RecipeFilter.RECENT -> R.string.refresh_recipes_no_recent
                        else -> R.string.recipe_empty
                    }
                    EmptyState(
                        icon = if (query.isNotBlank()) Icons.Rounded.Search else Icons.AutoMirrored.Rounded.MenuBook,
                        text = stringResource(emptyText),
                        actionText = stringResource(
                            if (filtered) R.string.refresh_recipes_show_all else R.string.recipe_new,
                        ),
                        onAction = if (filtered) viewModel::clearFilters else onCreate,
                    )
                }
            }
            itemsIndexed(shown, key = { _, recipe -> recipe.id }) { index, recipe ->
                val dragging = reorder.draggingKey == recipe.id
                RecipeCard(
                    classic = classic,
                    recipe = recipe,
                    dragging = dragging,
                    reorderModifier = if (canReorder) {
                        Modifier.reorderByLongPress(reorder, recipe.id) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    } else null,
                    modifier = Modifier
                        .then(if (dragging) Modifier else Modifier.animateItem())
                        .graphicsLayer {
                            if (dragging) {
                                translationY = reorder.draggedOffset
                                shadowElevation = DRAG_ELEVATION
                            }
                        },
                    onOpen = { previewId = recipe.id },
                    onEdit = { onEdit(recipe.id) },
                    onBrew = { requestBrew(recipe) },
                    onToggleFavorite = { viewModel.toggleFavorite(recipe) },
                    onDuplicate = {
                        viewModel.duplicate(recipe, copySuffix) { onEdit(it) }
                    },
                    onDelete = { deleteId = recipe.id },
                    onExport = {
                        viewModel.prepareExport(listOf(recipe))
                        exportLauncher.launch("${recipe.name.take(40)}.pour")
                    },
                    onMoveUp = if (canReorder && index > 0) {
                        { viewModel.moveRecipe(recipe.id, -1) }
                    } else null,
                    onMoveDown = if (canReorder && index < shown.lastIndex) {
                        { viewModel.moveRecipe(recipe.id, 1) }
                    } else null,
                )
            }
        }
    }

    allRecipes.firstOrNull { it.id == previewId }?.let { recipe ->
        ModalBottomSheet(
            onDismissRequest = { previewId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            RecipePreview(
                recipe = recipe,
                onBrew = { requestBrew(recipe) },
                onEdit = { previewId = null; onEdit(recipe.id) },
            )
        }
    }
    allRecipes.firstOrNull { it.id == deleteId }?.let { recipe ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text(stringResource(R.string.refresh_recipes_delete_title)) },
            text = { Text(stringResource(R.string.refresh_recipes_delete_message, recipe.name)) },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(recipe); deleteId = null }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteId = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    allRecipes.firstOrNull { it.id == replacementId }?.let { recipe ->
        AlertDialog(
            onDismissRequest = { replacementId = null },
            title = { Text(stringResource(R.string.refresh_recipes_replace_title)) },
            text = { Text(stringResource(R.string.refresh_recipes_replace_message, recipe.name)) },
            confirmButton = {
                TextButton(onClick = {
                    if (viewModel.brewWith(recipe, discardActive = true)) onBrew()
                    replacementId = null
                }) { Text(stringResource(R.string.refresh_recipes_replace_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { replacementId = null }) {
                    Text(stringResource(R.string.refresh_recipes_keep_brewing))
                }
            },
        )
    }
}

private val RecipeFilter.labelRes: Int
    get() = when (this) {
        RecipeFilter.ALL -> R.string.refresh_recipes_all
        RecipeFilter.AUTHOR -> R.string.recipes_author
        RecipeFilter.FAVORITES -> R.string.refresh_recipes_favorites
        RecipeFilter.RECENT -> R.string.refresh_recipes_recent
    }

@Composable
private fun RecipeCard(
    classic: Boolean,
    recipe: Recipe,
    dragging: Boolean,
    reorderModifier: Modifier?,
    modifier: Modifier,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onBrew: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = modifier.fillMaxWidth().then(reorderModifier ?: Modifier).clickable(onClick = if (classic) onEdit else onOpen),
        shape = if (classic) CardDefaults.shape else RoundedCornerShape(16.dp),
        colors = when {
            dragging -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)
            classic -> CardDefaults.cardColors()
            else -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        },
        border = if (classic) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(if (classic) Modifier.padding(16.dp) else Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        recipe.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = listOfNotNull(
                        recipe.brewer.takeIf { it.isNotBlank() },
                        recipe.beanName?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (subtitle.isNotEmpty()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!recipe.isAuthorRecipe) {
                    IconToggleButton(checked = recipe.isFavorite, onCheckedChange = { onToggleFavorite() }) {
                        Icon(
                            if (recipe.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            stringResource(
                                if (recipe.isFavorite) R.string.refresh_recipes_unfavorite
                                else R.string.action_favorite,
                            ),
                            tint = if (recipe.isFavorite) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more), Modifier.size(20.dp))
                    }
                    DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (classic) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_open_recipe)) },
                                onClick = { menuOpen = false; onOpen() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { menuOpen = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_duplicate)) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                            onClick = { menuOpen = false; onDuplicate() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_export)) },
                            leadingIcon = { Icon(Icons.Rounded.FileUpload, null) },
                            onClick = { menuOpen = false; onExport() },
                        )
                        if (onMoveUp != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.refresh_recipes_move_up)) },
                                leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                                onClick = { menuOpen = false; onMoveUp() },
                            )
                        }
                        if (onMoveDown != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.refresh_recipes_move_down)) },
                                leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                onClick = { menuOpen = false; onMoveDown() },
                            )
                        }
                        if (!recipe.isAuthorRecipe) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete)) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                onClick = { menuOpen = false; onDelete() },
                            )
                        }
                    }
                }
            }
            if (classic) {
                ClassicRecipeDetails(recipe, onEdit, onBrew)
            } else {
                Text(
                    text = stringResource(
                        R.string.refresh_recipes_facts,
                        formatGrams(recipe.doseGrams),
                        formatGrams(recipe.waterGrams, 0),
                        recipe.waterTempC,
                        formatClock(recipe.totalSec),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 8.dp, end = 8.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = recipe.grindSetting?.takeIf { it.isNotBlank() }?.let {
                            stringResource(R.string.recipe_grind_value, it)
                        } ?: formatRatio(recipe.doseGrams, recipe.waterGrams),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    TextButton(onClick = onBrew, shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(stringResource(R.string.refresh_recipes_brew))
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicRecipeDetails(recipe: Recipe, onOpen: () -> Unit, onBrew: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SuggestionChip(
            onClick = onOpen,
            label = {
                Text(
                    stringResource(
                        R.string.recipe_summary,
                        formatGrams(recipe.doseGrams),
                        formatGrams(recipe.waterGrams, 0),
                        formatRatio(recipe.doseGrams, recipe.waterGrams),
                    )
                )
            },
        )
        SuggestionChip(
            onClick = onOpen,
            label = { Text("${recipe.waterTempC} °C") },
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    R.string.recipe_steps_summary,
                    recipe.pourCount,
                    formatClock(recipe.totalSec),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val grind = recipe.grindSetting
            if (!grind.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.recipe_grind_value, grind),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Expanding right in the list: there is no need to open the editor to see whether a
        // recipe fits.
        if (recipe.steps.isNotEmpty()) {
            StepsToggle(expanded = expanded, onToggle = { expanded = !expanded })
        }
        // Brewing is the main action of the card, and it should look like a button rather
        // than an icon in a row with the star and the menu.
        FilledTonalIconButton(onClick = onBrew) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.action_brew_this),
            )
        }
    }

    AnimatedVisibility(visible = expanded) {
        Column {
            HorizontalDivider(Modifier.padding(bottom = 12.dp))
            RecipeStepsList(steps = recipe.steps)
        }
    }
}

@Composable
private fun RecipePreview(recipe: Recipe, onBrew: () -> Unit, onEdit: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp)) {
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(recipe.name, style = MaterialTheme.typography.headlineSmall)
                if (recipe.brewer.isNotBlank()) {
                    Text(recipe.brewer, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PreviewMetric(stringResource(R.string.recipe_dose), formatGrams(recipe.doseGrams), Modifier.weight(1f))
                PreviewMetric(stringResource(R.string.recipe_water), formatGrams(recipe.waterGrams, 0), Modifier.weight(1f))
                PreviewMetric(stringResource(R.string.recipe_temp_field), "${recipe.waterTempC}", Modifier.weight(1f))
            }
            Text(
                "${formatRatio(recipe.doseGrams, recipe.waterGrams)} · " + stringResource(
                    R.string.recipe_steps_summary, recipe.pourCount, formatClock(recipe.totalSec),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            listOf(
                R.string.recipe_grind to listOfNotNull(recipe.grinderName, recipe.grindSetting)
                    .filter { it.isNotBlank() }.joinToString(" · "),
                R.string.recipe_filter to recipe.filterName,
                R.string.recipe_section_extra to listOfNotNull(recipe.beanName, recipe.roaster)
                    .filter { it.isNotBlank() }.joinToString(" · "),
            ).forEach { (label, value) ->
                if (!value.isNullOrBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            recipe.notes?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            if (recipe.steps.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(stringResource(R.string.recipe_section_steps), style = MaterialTheme.typography.titleMedium)
                RecipeStepsList(steps = recipe.steps)
            }
            Spacer(Modifier.size(4.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(onClick = onEdit, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.action_edit))
            }
            Button(onClick = onBrew, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.refresh_recipes_brew))
            }
        }
    }
}

@Composable
private fun PreviewMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineMedium)
    }
}

private const val EXPORT_MIME = "application/vnd.pourista.recipe"
private val IMPORT_MIME = arrayOf(EXPORT_MIME, "application/json", "text/plain", "*/*")
private const val EXPORT_ALL_FILE = "pourista-recipes.pour"
private const val HEADER_ITEMS = 1
private const val DRAG_ELEVATION = 12f
