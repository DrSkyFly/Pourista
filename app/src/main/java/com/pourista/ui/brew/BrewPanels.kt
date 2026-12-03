package com.pourista.ui.brew

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pourista.R
import com.pourista.core.formatGrams
import com.pourista.core.formatRatio
import com.pourista.data.model.Recipe
import com.pourista.ui.components.SearchField
import com.pourista.ui.theme.AppTheme

@Composable
internal fun BrewRecipePicker(recipes: List<Recipe>, onSelect: (Recipe) -> Unit) {
    val classic = AppTheme.isClassic
    var query by rememberSaveable { mutableStateOf("") }
    var authorOnly by rememberSaveable { mutableStateOf(false) }
    val shown = remember(recipes, query, authorOnly) {
        val needle = query.trim()
        recipes.filter { recipe ->
            recipe.isAuthorRecipe == authorOnly &&
                (recipe.name.contains(needle, true) || recipe.brewer.contains(needle, true))
        }.sortedWith(compareByDescending<Recipe> { it.isFavorite }.thenByDescending { it.lastUsedAt ?: 0 })
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = if (classic) 16.dp else 20.dp).padding(bottom = 24.dp)) {
        Text(stringResource(R.string.brew_pick_recipe),
            style = if (classic) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = if (classic) 8.dp else 16.dp))
        SearchField(query, { query = it })
        FilterChip(
            selected = authorOnly,
            onClick = { authorOnly = !authorOnly },
            label = { Text(stringResource(R.string.recipes_author)) },
        )
        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(top = 8.dp)) {
            if (shown.isEmpty()) item { Text(stringResource(R.string.refresh_brew_nothing_found), modifier = Modifier.padding(vertical = 24.dp)) }
            items(shown, key = { it.id }) { recipe ->
                ListItem(
                    headlineContent = { Text(recipe.name, style = MaterialTheme.typography.titleMedium) },
                    supportingContent = {
                        val dose = formatGrams(recipe.doseGrams)
                        val water = formatGrams(recipe.waterGrams, 0)
                        val summary = if (classic) {
                            stringResource(R.string.recipe_summary, dose, water,
                                formatRatio(recipe.doseGrams, recipe.waterGrams))
                        } else {
                            "$dose / $water ${stringResource(R.string.unit_gram)} · ${recipe.waterTempC} °C"
                        }
                        Text(summary)
                    },
                    trailingContent = {
                        if (classic) {
                            AssistChip(onClick = { onSelect(recipe) },
                                label = { Text(stringResource(R.string.action_choose)) })
                        } else {
                            Icon(Icons.Rounded.ChevronRight, null)
                        }
                    },
                    modifier = Modifier.clickable { onSelect(recipe) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                )
            }
        }
    }
}
