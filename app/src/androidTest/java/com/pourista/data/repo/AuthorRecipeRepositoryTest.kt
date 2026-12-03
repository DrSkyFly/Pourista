package com.pourista.data.repo

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pourista.data.db.AppDatabase
import com.pourista.data.model.Recipe
import com.pourista.data.model.RecipeStep
import com.pourista.data.model.StepKind
import com.pourista.data.model.personalCopy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthorRecipeRepositoryTest {
    @Test
    fun authorTranslationKeepsOriginalIdAndLeavesPersonalCopiesAlone() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = RecipeRepository(db.recipeDao())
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
