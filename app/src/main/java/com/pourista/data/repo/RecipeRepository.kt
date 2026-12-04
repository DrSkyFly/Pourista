package com.pourista.data.repo

import androidx.room.withTransaction
import com.pourista.data.db.AppDatabase
import com.pourista.data.io.RecipeJson
import com.pourista.data.model.Recipe
import com.pourista.data.model.personalCopy
import com.pourista.data.model.toDomain
import com.pourista.data.model.toEntities
import com.pourista.data.model.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RecipeRepository(private val database: AppDatabase) {

    private val dao = database.recipeDao()

    fun observeRecipes(): Flow<List<Recipe>> =
        dao.observeRecipes().map { rows -> rows.map { it.toDomain() } }

    fun observeRecipe(id: Long): Flow<Recipe?> =
        dao.observeRecipe(id).map { it?.toDomain() }

    suspend fun recipeById(id: Long): Recipe? = dao.recipeById(id)?.toDomain()

    suspend fun save(recipe: Recipe, now: Long = System.currentTimeMillis()): Long {
        if (recipe.isAuthorRecipe) return saveNewOnTop(recipe.personalCopy(recipe.name), now)
        val id = dao.upsertRecipeWithSteps(
            recipe = recipe.toEntity(now),
            steps = recipe.steps.toEntities(recipe.id),
        )
        return id
    }

    /**
     * A new recipe goes to the top of the list: it was created to be brewed, not to be
     * looked for at the tail among the built-in ones.
     */
    suspend fun saveNewOnTop(recipe: Recipe, now: Long = System.currentTimeMillis()): Long {
        val top = (dao.minSortOrder() ?: TOP_SORT_ORDER) - SORT_ORDER_GAP
        return save(recipe.copy(sortOrder = top), now)
    }

    suspend fun delete(recipeId: Long) = dao.deleteRecipeById(recipeId)

    /**
     * Writes the new order of the list. All the rows are renumbered: recipes from older
     * database versions could share a sort_order.
     */
    suspend fun reorder(ids: List<Long>) = dao.renumber(ids)

    suspend fun markUsed(recipeId: Long, now: Long = System.currentTimeMillis()) =
        dao.markUsed(recipeId, now)

    suspend fun setFavorite(recipeId: Long, favorite: Boolean) =
        dao.setFavorite(recipeId, favorite)

    suspend fun deleteUntouchedBuiltIns(): Int = dao.deleteUntouchedBuiltIns()

    /** Puts in the texts of a built-in recipe in the current app language. */
    suspend fun relocalizeBuiltIn(recipe: Recipe) =
        dao.localizeBuiltIn(recipe.name, recipe.notes, recipe.grindSetting)

    /** A copy of a recipe for editing: built-in recipes are not edited in place. */
    suspend fun duplicate(recipe: Recipe, newName: String): Long = saveNewOnTop(
        recipe.personalCopy(newName)
    )

    /**
     * Imported recipes land on top, in the order of the file. Returns their ids: a file
     * opened from outside is taken into work at once, and that needs a recipe rather than
     * a number.
     */
    suspend fun importAll(recipes: List<Recipe>): List<Long> =
        recipes.reversed().map { recipe ->
            saveNewOnTop(
                recipe.copy(
                    id = 0,
                    isBuiltIn = false,
                    authorKey = null,
                    createdAt = 0,
                    lastUsedAt = null,
                    steps = recipe.steps.map { it.copy(id = 0) },
                )
            )
        }.reversed()

    suspend fun exportAll(): List<Recipe> = dao.recipesForBackup().map { it.toDomain() }

    /** Called inside a database transaction so a language change publishes the complete collection. */
    suspend fun syncAuthorRecipes(recipes: List<Recipe>, now: Long = System.currentTimeMillis()) {
        val existing = dao.authorRecipes().associate { it.recipe.authorKey to it.toDomain() }
        for (preset in recipes) {
            val current = existing[preset.authorKey]
            val next = preset.copy(
                id = current?.id ?: 0,
                createdAt = current?.createdAt ?: now,
                updatedAt = current?.updatedAt ?: now,
                lastUsedAt = current?.lastUsedAt,
            )
            if (current?.copy(steps = current.steps.map { it.copy(id = 0) }) == next) continue
            dao.upsertRecipeWithSteps(next.toEntity(next.updatedAt), next.steps.toEntities(next.id))
        }
    }

    /** Match each stored copy at most once, including copies from backups without timestamps. */
    suspend fun restoreAll(recipes: List<Recipe>): Int = database.withTransaction {
        val stored = exportAll()
        val builtInNames = stored.filter { it.isBuiltIn }.map { it.name.lowercase() }.toMutableSet()
        val available = stored.groupingBy { it.backupContent() }.eachCount().toMutableMap()
        val missing = recipes.filter { recipe ->
            val key = recipe.backupContent()
            val count = available.getOrDefault(key, 0)
            when {
                count > 0 -> {
                    available[key] = count - 1
                    false
                }
                // Bundled originals can already be installed in a different language.
                recipe.isBuiltIn && recipe.updatedAt == recipe.createdAt -> builtInNames.add(recipe.name.lowercase())
                else -> true
            }
        }
        missing.forEach { recipe ->
            dao.upsertRecipeWithSteps(
                recipe = recipe.copy(id = 0).toEntity(recipe.updatedAt.takeIf { it > 0 }
                    ?: System.currentTimeMillis()),
                steps = recipe.steps.toEntities(0),
            )
        }
        missing.size
    }

    // Compare the values the backup can represent (including its precision and default flow).
    // Local ids, sort order and usage metadata can differ after a restore.
    private fun Recipe.backupContent(): Recipe =
        RecipeJson.decodeRecipe(RecipeJson.encodeRecipe(this)).copy(name = name.lowercase(), isBuiltIn = isBuiltIn)

    private companion object {
        const val TOP_SORT_ORDER = 10
        const val SORT_ORDER_GAP = 10
    }
}
