package com.pourista.data.repo

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pourista.data.db.AppDatabase
import com.pourista.data.io.BackupJson
import com.pourista.data.model.BrewNotes
import com.pourista.data.model.Recipe
import com.pourista.data.model.RecipeStep
import com.pourista.data.model.StepKind
import com.pourista.data.model.personalCopy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthorRecipeRepositoryTest {
    @Test
    fun restoreKeepsSameNamedVariantsAndMatchesEachExistingCopyOnlyOnce() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = RecipeRepository(db)
            val step = RecipeStep(kind = StepKind.POUR, startSec = 0, durationSec = 50, targetWaterGrams = 250f)
            val recipe = Recipe(name = "Pour (copy)", brewer = "V60", doseGrams = 15f,
                waterGrams = 250f, waterTempC = 91, steps = listOf(step))
            val variants = listOf(
                recipe,
                recipe.copy(waterTempC = 96),
                recipe.copy(steps = listOf(step.copy(durationSec = 80))),
                recipe,
            )
            val fromFile = BackupJson.decode(BackupJson.encode(variants, emptyList(), 1234)).recipes
            // This local recipe has an allocated step id, an unset pour rate and newer library metadata.
            val existingId = repo.saveNewOnTop(recipe)
            repo.setFavorite(existingId, true)
            assertEquals(3, repo.restoreAll(fromFile))
            assertEquals(0, repo.restoreAll(fromFile))
            val all = repo.exportAll()
            assertEquals(4, all.size)
            assertEquals(2, all.count { it.waterTempC == 91 && it.steps.single().durationSec == 50 })
            assertEquals(1, all.count { it.waterTempC == 96 })
            assertEquals(1, all.count { it.steps.single().durationSec == 80 })
            assertEquals(existingId, all.single { it.isFavorite }.id)
        } finally {
            db.close()
        }
    }

    @Test
    fun historySearchUsesBothTranslatedAndRecordedRecipeNames() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val recipes = RecipeRepository(db)
            val brews = BrewRepository(db.brewDao())
            val original = Recipe(name = "Китай Хуангуан", brewer = "V60", doseGrams = 15f,
                waterGrams = 250f, waterTempC = 93, isBuiltIn = true, authorKey = "huangguan")
            recipes.syncAuthorRecipes(listOf(original))
            val recipeId = recipes.observeRecipes().first().single().id
            val brewId = brews.saveBrew(
                brewedAt = 1234, doseGrams = 15f, weightGrams = 250f, elapsedMs = 60_000,
                weightSeries = emptyList(), flowSeries = emptyList(), flowRateAvg = 0f,
                recipeId = recipeId, recipeName = original.name, notes = BrewNotes(),
            )
            recipes.syncAuthorRecipes(listOf(original.copy(name = "China Huangguan")))
            assertEquals(brewId, brews.observeBrews("China Huangguan").first().single().id)
            assertEquals(brewId, brews.observeBrews("Китай Хуангуан").first().single().id)
            assertTrue(brews.observeBrews("%").first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun authorTranslationKeepsOriginalIdAndLeavesPersonalCopiesAlone() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = RecipeRepository(db)
            val original = Recipe(
                name = "Pour", brewer = "V60", doseGrams = 15f, waterGrams = 250f, waterTempC = 93,
                authorKey = "pour", isBuiltIn = true,
                steps = listOf(RecipeStep(kind = StepKind.POUR, startSec = 0, durationSec = 50, targetWaterGrams = 250f)),
            )
            val ownId = repo.saveNewOnTop(original.personalCopy(original.name))
            db.withTransaction { repo.syncAuthorRecipes(listOf(original)) }
            val seeded = repo.observeRecipes().first().single { it.isAuthorRecipe }
            repo.markUsed(seeded.id, now = 1234)
            val copyId = repo.save(seeded.copy(name = "My pour"))
            assertFalse(repo.recipeById(copyId)!!.isAuthorRecipe)
            assertNotEquals(seeded.id, copyId)
            repo.delete(seeded.id)
            repo.deleteUntouchedBuiltIns()

            val translated = original.copy(name = "Пролив", steps = original.steps.map { it.copy(note = "Лейте воду") })
            repeat(2) { db.withTransaction { repo.syncAuthorRecipes(listOf(translated)) } }

            val author = repo.observeRecipes().first().single { it.isAuthorRecipe }
            assertEquals(seeded.id, author.id)
            assertEquals(1234L, author.lastUsedAt)
            assertEquals("Пролив", author.name)
            assertEquals("Лейте воду", author.steps.single().note)
            assertEquals("Pour", repo.recipeById(ownId)!!.name)
            assertEquals(setOf(ownId, copyId), repo.exportAll().map { it.id }.toSet())
        } finally {
            db.close()
        }
    }
}
