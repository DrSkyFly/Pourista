package com.pourista.brew

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pourista.data.db.AppDatabase
import com.pourista.data.model.Recipe
import com.pourista.data.model.RecipeStep
import com.pourista.data.model.StepKind
import com.pourista.data.repo.RecipeRepository
import com.pourista.scale.ScaleState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SelectedRecipeObserverTest {
    @Test
    fun deletingThePausedCupsRecipeKeepsItsHistorySnapshotAndClearsTheNextCup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val recipes = RecipeRepository(db)
        val engine = BrewEngine(MutableStateFlow(ScaleState()), {}, this)
        val recipe = Recipe(
            name = "Filter", brewer = "V60", doseGrams = 15f, waterGrams = 240f, waterTempC = 93,
            steps = listOf(RecipeStep(kind = StepKind.POUR, startSec = 0, durationSec = 60, targetWaterGrams = 240f)),
        )
        val loaded = CompletableDeferred<Unit>()
        val deleted = CompletableDeferred<Unit>()
        val observer = launch {
            engine.collectSelectedRecipe { id ->
                recipes.observeRecipe(id).transform { row ->
                    emit(row)
                    if (row == null) deleted.complete(Unit) else loaded.complete(Unit)
                }
            }
        }
        try {
            withTimeout(10_000) {
                val id = recipes.save(recipe)
                engine.prepareRecipe(recipes.recipeById(id)!!)
                loaded.await()
                engine.start()
                engine.pause()
                recipes.delete(id)
                deleted.await()
                assertEquals(id, engine.state.value.recipe!!.id)
                assertNotNull(engine.state.value.guidance)
                engine.start()
                val saved = async(start = CoroutineStart.UNDISPATCHED) {
                    engine.events.filterIsInstance<BrewEvent.Finished>().first()
                }
                engine.finish()
                assertEquals(id, engine.state.value.recipe!!.id)
                engine.reset()
                assertEquals(recipe.name, saved.await().state.recipe!!.name)
                assertNull(engine.state.value.recipe)
                engine.start()
                assertNull(engine.state.value.guidance)
                engine.finish()

                // A generator plan has no corresponding row to observe.
                assertTrue(engine.prepareRecipe(recipe))
                engine.reset()
                assertEquals(recipe, engine.state.value.recipe)
            }
        } finally {
            engine.reset()
            observer.cancelAndJoin()
            db.close()
        }
    }
}
