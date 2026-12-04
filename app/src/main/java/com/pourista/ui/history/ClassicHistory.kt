package com.pourista.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pourista.R
import com.pourista.core.formatGrams
import com.pourista.core.formatRatio
import com.pourista.core.formatTimerWithTenths
import com.pourista.data.model.BrewRecord
import com.pourista.ui.components.SeriesChart
import com.pourista.ui.components.StatTile

@Composable
internal fun ClassicHistoryCard(record: BrewRecord, onOpen: () -> Unit, onMakeRecipe: () -> Unit) {
    val hasChart = record.hasChartData()
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        record.recipeName?.takeIf { it.isNotBlank() }
                            ?: record.notes.brewer?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.history_untitled),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        formatDateTime(record.brewedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hasChart && !record.recipeChart) {
                    IconButton(onClick = onMakeRecipe) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.history_make_recipe))
                    }
                }
                Text(
                    formatTimerWithTenths(record.elapsedMs),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            val summary = when {
                record.weightGrams > 0f -> stringResource(
                    R.string.history_summary, formatGrams(record.doseGrams), formatGrams(record.weightGrams, 0),
                    formatRatio(record.doseGrams, record.weightGrams),
                )
                record.doseGrams > 0f -> stringResource(R.string.history_dose_only, formatGrams(record.doseGrams))
                else -> null
            }
            if (summary != null || record.rating != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (summary != null) Text(summary, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    record.rating?.let { HistoryRatingLabel(it) }
                }
            }
            val grind = listOfNotNull(
                record.notes.grinder?.takeIf { it.isNotBlank() },
                record.notes.grindSetting?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.recipe_grind_value, it) },
            ).joinToString(" · ")
            if (grind.isNotEmpty()) {
                Text(grind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (hasChart) {
                if (record.recipeChart) {
                    Text(stringResource(R.string.brew_recipe_chart), style = MaterialTheme.typography.labelMedium)
                }
                SeriesChart(values = record.weightSeries, modifier = Modifier.padding(top = 12.dp), height = 56.dp, showAxis = false)
            }
        }
    }
}

@Composable
internal fun ClassicBrewSummary(record: BrewRecord, hasChart: Boolean) {
    HistoryDetailPanel(classic = true) {
        Text(
            record.recipeName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.history_untitled),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            formatDateTime(record.brewedAt), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        val gram = stringResource(R.string.unit_gram)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (record.doseGrams > 0f) {
                StatTile(stringResource(R.string.readout_dose), formatGrams(record.doseGrams), Modifier.weight(1f), unit = gram)
            }
            if (hasChart || record.weightGrams > 0f) {
                StatTile(
                    stringResource(if (record.recipeChart) R.string.brew_planned_water else R.string.readout_weight),
                    formatGrams(record.weightGrams, 0), Modifier.weight(1f), unit = gram,
                )
                if (record.doseGrams > 0f && record.weightGrams > 0f) {
                    StatTile(stringResource(R.string.readout_ratio), formatRatio(record.doseGrams, record.weightGrams), Modifier.weight(1f))
                }
            }
            StatTile(stringResource(R.string.readout_time), formatTimerWithTenths(record.elapsedMs), Modifier.weight(1f))
        }
        if (!hasChart && record.weightGrams <= 0f) {
            Text(
                stringResource(R.string.refresh_history_without_measurements),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
internal fun HistoryDetailPanel(classic: Boolean, content: @Composable () -> Unit) {
    if (classic) {
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { content() } }
    } else {
        Column { content() }
    }
}
