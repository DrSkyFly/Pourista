package com.pourista.ui.recipes

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pourista.AppContainer
import com.pourista.R
import com.pourista.data.io.RecipeJson
import com.pourista.data.model.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The result of an import or an export: the text for a snackbar with the recipe count. */
data class RecipesMessage(val textRes: Int, val count: Int = 0)

enum class RecipeFilter {
    ALL, AUTHOR, FAVORITES, RECENT;

    internal fun select(recipes: List<Recipe>): List<Recipe> = when (this) {
        ALL -> recipes.filterNot { it.isAuthorRecipe }
        AUTHOR -> recipes.filter { it.isAuthorRecipe }
        FAVORITES -> recipes.filter { !it.isAuthorRecipe && it.isFavorite }
        RECENT -> recipes.filter { !it.isAuthorRecipe && it.lastUsedAt != null }
            .sortedByDescending { it.lastUsedAt }
    }
}

class RecipesViewModel(private val container: AppContainer) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(RecipeFilter.ALL)
    val filter: StateFlow<RecipeFilter> = _filter.asStateFlow()

    private val _message = MutableStateFlow<RecipesMessage?>(null)
    val message: StateFlow<RecipesMessage?> = _message.asStateFlow()

    /** What goes into the file once the system returns the chosen path. */
    private var pendingExport: List<Recipe> = emptyList()
    private var pendingExportAll = false

    val allRecipes: StateFlow<List<Recipe>> = container.recipes.observeRecipes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recipes: StateFlow<List<Recipe>> =
        combine(allRecipes, _query, _filter) { all, query, filter ->
            val selected = filter.select(all)
            if (query.isBlank()) {
                selected
            } else {
                val needle = query.trim().lowercase()
                selected.filter { recipe ->
                    recipe.name.lowercase().contains(needle) ||
                        recipe.brewer.lowercase().contains(needle) ||
                        recipe.beanName?.lowercase()?.contains(needle) == true ||
                        recipe.grindSetting?.lowercase()?.contains(needle) == true ||
                        recipe.filterName?.lowercase()?.contains(needle) == true
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setFilter(value: RecipeFilter) {
        _filter.value = value
    }

    fun clearFilters() {
        _query.value = ""
        _filter.value = RecipeFilter.ALL
    }

    fun clearMessage() {
        _message.value = null
    }

    fun toggleFavorite(recipe: Recipe) {
        viewModelScope.launch {
            container.recipes.setFavorite(recipe.id, !recipe.isFavorite)
        }
    }

    /**
     * Deletes a recipe. A built-in one is also remembered as deleted, otherwise it would come back
     * with the next update of the preset set.
     */
    fun delete(recipe: Recipe) {
        viewModelScope.launch {
            if (recipe.isBuiltIn) container.settings.addDeletedPreset(recipe.name)
            container.recipes.delete(recipe.id)
        }
    }

    /** The order after a drag: we write the whole list at once. */
    fun reorder(ids: List<Long>) {
        viewModelScope.launch { container.recipes.reorder(ids) }
    }

    fun moveRecipe(recipeId: Long, offset: Int) {
        if (_query.value.isNotBlank() || _filter.value != RecipeFilter.ALL) return
        val ids = RecipeFilter.ALL.select(allRecipes.value).map { it.id }.toMutableList()
        val from = ids.indexOf(recipeId)
        val to = from + offset
        if (from !in ids.indices || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        reorder(ids)
    }

    fun duplicate(recipe: Recipe, copySuffix: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = container.recipes.duplicate(recipe, "${recipe.name} $copySuffix")
            onCreated(id)
        }
    }

    /** Текущая заварка заменяется только после явного подтверждения её сброса. */
    fun brewWith(recipe: Recipe, discardActive: Boolean = false): Boolean {
        if (!container.brewEngine.prepareRecipe(recipe, discardActive)) return false
        viewModelScope.launch {
            container.settings.setLastRecipe(recipe.id)
            container.recipes.markUsed(recipe.id)
        }
        return true
    }

    fun prepareExport(recipes: List<Recipe>) {
        pendingExport = recipes
        pendingExportAll = false
    }

    fun prepareExportAll() {
        pendingExport = emptyList()
        pendingExportAll = true
    }

    fun writePendingExport(uri: Uri) {
        val selected = pendingExport
        val exportAll = pendingExportAll
        pendingExport = emptyList()
        pendingExportAll = false
        if (!exportAll && selected.isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = if (exportAll) container.recipes.exportAll() else selected
                    container.appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(RecipeJson.encode(payload).toByteArray())
                    } ?: error("Could not open the file")
                    payload.size
                }
            }
            _message.value = if (result.isSuccess) {
                RecipesMessage(R.string.recipes_exported, result.getOrThrow())
            } else {
                RecipesMessage(R.string.recipes_export_failed)
            }
        }
    }

    fun import(uri: Uri) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    container.appContext.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().decodeToString() }
                }.getOrNull()
            }
            importText(text)
        }
    }

    /**
     * Import from pasted text: a recipe composed by a neural network is easier to copy to the
     * clipboard than to save to a file and then look for it.
     */
    fun importText(text: String?) {
        if (text.isNullOrBlank()) {
            _message.value = RecipesMessage(R.string.recipes_clipboard_empty)
            return
        }
        viewModelScope.launch {
            val parsed = runCatching { RecipeJson.decode(text) }.getOrNull()
            _message.value = if (parsed == null) {
                RecipesMessage(R.string.recipes_import_failed)
            } else {
                RecipesMessage(R.string.recipes_imported, container.recipes.importAll(parsed).size)
            }
        }
    }
}
