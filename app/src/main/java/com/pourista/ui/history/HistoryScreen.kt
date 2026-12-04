package com.pourista.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pourista.R
import com.pourista.ui.listSidePadding
import com.pourista.core.formatGrams
import com.pourista.core.formatTimerWithTenths
import com.pourista.data.model.BrewRecord
import com.pourista.ui.components.EmptyState
import com.pourista.ui.components.SearchField
import com.pourista.ui.components.SeriesChart
import kotlinx.coroutines.launch
import java.text.DateFormat
import com.pourista.ui.theme.AppTheme
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpen: (Long) -> Unit,
    onOpenDraft: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    classic: Boolean = false,
) {
    val brews by viewModel.brews.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedText = stringResource(R.string.history_deleted)
    val undoText = stringResource(R.string.action_undo)

    val recordedName = stringResource(R.string.recipe_recorded_name)
    val noPours = stringResource(R.string.refresh_history_no_pours)

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_history)) },
                colors = AppTheme.topBarColors(),
                modifier = AppTheme.topBarModifier(),
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        val side = listSidePadding()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = side,
                end = side,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SearchField(value = query, onValueChange = viewModel::setQuery)
            }

            if (brews.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.History,
                        text = stringResource(
                            if (query.isBlank()) R.string.history_empty
                            else R.string.refresh_history_no_results,
                        ),
                        actionText = if (query.isNotBlank()) stringResource(R.string.refresh_history_clear_search) else null,
                        onAction = if (query.isNotBlank()) ({ viewModel.setQuery("") }) else null,
                    )
                }
            }

            items(brews, key = { it.id }) { record ->
                SwipeToDelete(
                    onDelete = {
                        viewModel.delete(record.id) { deleted ->
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = deletedText,
                                    actionLabel = undoText,
                                )
                                if (result == SnackbarResult.ActionPerformed) viewModel.restore(deleted)
                            }
                        }
                    },
                    // A card appearing in and leaving the list is animated: without it a deleted
                    // record vanishes with a lurch and the neighbours jump.
                    modifier = Modifier.animateItem(),
                ) {
                    if (classic) {
                        ClassicHistoryCard(
                            record = record,
                            onOpen = { onOpen(record.id) },
                            onMakeRecipe = {
                                val name = record.recipeName?.takeIf { it.isNotBlank() }
                                    ?: "$recordedName ${formatDateTime(record.brewedAt)}"
                                if (viewModel.buildRecipe(record, name)) onOpenDraft()
                                else scope.launch { snackbarHostState.showSnackbar(noPours) }
                            },
                        )
                    } else {
                        BrewHistoryCard(record = record, onClick = { onOpen(record.id) })
                    }
                }
            }
        }
    }
}

/**
 * Swiping a record to the left instead of a bin in every card. There is no confirmation: instead of
 * a question there is an undo in the snackbar — that is faster both for those who swiped on purpose
 * and for those who caught it by accident.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDelete(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        onDismiss = { direction ->
            if (direction == SwipeToDismissBoxValue.EndToStart) {
                scope.launch {
                    // The lazy list retains this item's swipe state when Undo brings its id back.
                    state.snapTo(SwipeToDismissBoxValue.Settled)
                    onDelete()
                }
            }
        },
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
        content = { content() },
    )
}

@Composable
private fun BrewHistoryCard(
    record: BrewRecord,
    onClick: () -> Unit,
) {
    val bean = record.notes.bean?.takeIf { it.isNotBlank() }
    val recipe = record.recipeName?.takeIf { it.isNotBlank() }
        ?: record.notes.brewer?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.history_untitled)
    val hasChart = record.hasChartData()

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDateTime(record.brewedAt),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                record.rating?.let { rating ->
                    HistoryRatingLabel(rating)
                }
            }
            Text(
                text = bean ?: recipe,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (bean != null) {
                Text(
                    text = recipe,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val gram = stringResource(R.string.unit_gram)
                Text(
                    text = listOfNotNull(
                        record.doseGrams.takeIf { it > 0f }?.let { "${formatGrams(it)} $gram" },
                        record.weightGrams.takeIf { it > 0f }
                            ?.let { "${formatGrams(it, 0)} $gram" },
                        formatTimerWithTenths(record.elapsedMs),
                        if (record.recipeChart) stringResource(R.string.brew_recipe_chart) else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                if (hasChart) {
                    SeriesChart(
                        values = record.weightSeries,
                        modifier = Modifier.width(76.dp),
                        height = 24.dp,
                        fillColor = Color.Transparent,
                        showAxis = false,
                    )
                }
            }
            val grind = listOfNotNull(
                record.notes.grinder?.takeIf { it.isNotBlank() },
                record.notes.grindSetting?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (grind.isNotBlank()) {
                Text(
                    text = grind,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            record.notes.extra?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun HistoryRatingLabel(rating: Int) {
    val ratingDescription = stringResource(R.string.brew_rating_stars, rating)
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = ratingDescription },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text(rating.toString(), style = MaterialTheme.typography.labelLarge)
    }
}

internal fun formatDateTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
