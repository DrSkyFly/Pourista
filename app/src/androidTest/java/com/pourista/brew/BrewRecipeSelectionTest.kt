package com.pourista.brew

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pourista.data.model.Recipe
import com.pourista.data.model.RecipeStep
import com.pourista.data.model.StepKind
import com.pourista.scale.ConnectionStatus
import com.pourista.scale.ScaleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrewRecipeSelectionTest {
    private val scale = MutableStateFlow(ScaleState(status = ConnectionStatus.CONNECTED))
    private var tares = 0
    private val scope = CoroutineScope(Job())
    private val engine = BrewEngine(scale, { tares++ }, scope)
    private val recipe = Recipe(
        name = "Filter", brewer = "V60", doseGrams = 15f, waterGrams = 240f, waterTempC = 93,
        steps = listOf(RecipeStep(kind = StepKind.POUR, startSec = 0, durationSec = 60, targetWaterGrams = 240f)),
    )

    @Before
    fun collectReadings() {
        scope.launch(Dispatchers.Unconfined) { engine.collectScaleWeight { true } }
    }

    @After
    fun stopTimer() = scope.cancel()

    private fun weigh(grams: Float) {
        scale.value = scale.value.copy(weightGrams = grams, hasFreshWeight = true)
    }

    @Test
    fun selectBeforeOrAfterEnteringDoseKeepsTheCoffeeOnTheScale() {
        weigh(20f)
        assertTrue(engine.prepareRecipe(recipe))
        assertEquals(20f, engine.state.value.weightGrams, 0f)
        assertEquals(0, tares)

        engine.captureDose()
        assertEquals(1, tares)
        weigh(0f)
        engine.prepareRecipe(null)
        assertFalse(engine.state.value.autoStartArmed)
        engine.prepareRecipe(recipe.copy(name = "Second"))
        assertTrue(engine.state.value.autoStartArmed)
        assertEquals(20f, engine.state.value.doseGrams, 0f)
        assertEquals(320f, engine.state.value.recipe!!.waterGrams, 0f)

        engine.setDose(18f)
        engine.setKeepRecipeWater(true)
        engine.prepareRecipe(recipe)
        assertEquals(18f, engine.state.value.doseGrams, 0f)
        assertEquals(240f, engine.state.value.recipe!!.waterGrams, 0f)
        assertEquals(1, tares)
        engine.reset()
        assertEquals(2, tares)
        assertEquals(0f, engine.state.value.doseGrams, 0f)
    }

    @Test
    fun automaticArmingFollowsTheRecipeSelectedAfterWeighing() {
        weigh(18f)
        engine.prepareRecipe(recipe)
        engine.captureDose()
        weigh(0f)
        engine.prepareRecipe(recipe.copy(autoStart = false))
        weigh(4f)
        assertEquals(BrewPhase.IDLE, engine.state.value.phase)
        assertFalse(engine.state.value.autoStartArmed)
        assertEquals(18f, engine.state.value.doseGrams, 0f)

        engine.prepareRecipe(recipe)
        assertTrue(engine.state.value.autoStartArmed)
        weigh(6f)
        assertEquals(BrewPhase.RUNNING, engine.state.value.phase)
        // Запоздалое нажатие с экрана подготовки не должно тарировать уже начатый пролив.
        engine.captureDose()
        assertEquals(18f, engine.state.value.doseGrams, 0f)
        assertEquals(1, tares)
        assertEquals(1, tares)
    }

    @Test
    fun manualArmingAndDisarmingSurviveRecipeChanges() {
        weigh(18f)
        engine.prepareRecipe(recipe)
        engine.captureDose()
        weigh(0f)
        engine.setAutoStartArmed(false)
        engine.prepareRecipe(recipe.copy(autoStart = false))
        engine.prepareRecipe(recipe)
        weigh(4f)
        assertEquals(BrewPhase.IDLE, engine.state.value.phase)
        assertFalse(engine.state.value.autoStartArmed)

        engine.setAutoStartArmed(true)
        engine.prepareRecipe(recipe.copy(autoStart = false))
        weigh(6f)
        assertEquals(BrewPhase.RUNNING, engine.state.value.phase)
    }

    @Test
    fun manuallyEnteredDoseArmsTheRecipesAutoStartWithoutTaring() {
        weigh(0f)
        engine.prepareRecipe(recipe)
        engine.setDose(18f)
        assertTrue(engine.state.value.autoStartArmed)
        assertEquals(290f, engine.state.value.recipe!!.waterGrams, 0f)
        weigh(2f)
        assertEquals(BrewPhase.RUNNING, engine.state.value.phase)
        assertFalse(engine.state.value.recipeChart)
        assertEquals(0, tares)
    }

    @Test
    fun manuallyEnteredDoseFollowsRecipeChangesAndPreservesExplicitAutoStartChoice() {
        weigh(0f)
        engine.setDose(18f)
        engine.prepareRecipe(recipe.copy(autoStart = false))
        assertFalse(engine.state.value.autoStartArmed)
        engine.prepareRecipe(recipe)
        assertTrue(engine.state.value.autoStartArmed)
        engine.setAutoStartArmed(false)
        engine.setDose(19f)
        weigh(7f)
        assertEquals(BrewPhase.IDLE, engine.state.value.phase)
        assertFalse(engine.state.value.autoStartArmed)

        engine.prepareRecipe(recipe.copy(autoStart = false))
        engine.setAutoStartArmed(true)
        engine.setDose(20f)
        weigh(9f)
        assertEquals(BrewPhase.RUNNING, engine.state.value.phase)
        assertEquals(0, tares)
    }

    @Test
    fun connectedScaleWithoutFirstPacketUsesRecipeChartThroughFinish() {
        engine.prepareRecipe(recipe)
        engine.start()
        assertTrue(engine.state.value.recipeChart)
        assertEquals(recipe.doseGrams, engine.state.value.doseGrams, 0f)
        engine.pause()
        weigh(999f)
        engine.start()
        engine.finish()
        val finished = engine.state.value
        assertTrue(finished.recipeChart)
        assertTrue(finished.weightSeries.isNotEmpty())
        assertTrue(finished.weightGrams <= recipe.waterGrams)
    }

    @Test
    fun connectedScaleWithARealZeroUsesMeasurementsAndRecordingNeverProjects() {
        engine.prepareRecipe(recipe)
        weigh(0f)
        engine.start()
        assertFalse(engine.state.value.recipeChart)
        weigh(64f)
        engine.finish()
        assertEquals(64f, engine.state.value.weightGrams, 0f)

        scale.value = ScaleState(status = ConnectionStatus.CONNECTED, connectionId = 2L)
        engine.startRecording()
        engine.start()
        assertTrue(engine.state.value.recording)
        assertFalse(engine.state.value.recipeChart)
        weigh(75f)
        assertEquals(75f, engine.state.value.weightGrams, 0f)
    }

    @Test
    fun nextCupReceivesTheSameWeightWhenScalesReconnect() {
        engine.prepareRecipe(recipe)
        weigh(0f)
        engine.start()
        weigh(240f)
        engine.finish()
        weigh(18f)
        scale.value = scale.value.copy(status = ConnectionStatus.RECONNECTING, hasFreshWeight = false)
        engine.prepareRecipe(recipe)
        scale.value = scale.value.copy(status = ConnectionStatus.CONNECTED)
        assertEquals(0f, engine.state.value.weightGrams, 0f)
        weigh(18f)
        assertEquals(18f, engine.state.value.weightGrams, 0f)
        engine.captureDose()
        assertEquals(18f, engine.state.value.doseGrams, 0f)
    }

    @Test
    fun firstFreshWeightAfterReconnectingSetsANewAutoStartBaseline() {
        weigh(0f)
        engine.setAutoStartArmed(true)
        weigh(1f)
        scale.value = scale.value.copy(status = ConnectionStatus.RECONNECTING, hasFreshWeight = false)
        scale.value = scale.value.copy(status = ConnectionStatus.CONNECTED)
        weigh(18f)
        assertEquals(BrewPhase.IDLE, engine.state.value.phase)
        assertTrue(engine.state.value.autoStartArmed)
        weigh(20f)
        assertEquals(BrewPhase.RUNNING, engine.state.value.phase)
    }

    @Test
    fun coalescedReconnectDoesNotCompareWeightsAcrossConnections() {
        weigh(0f)
        engine.setAutoStartArmed(true)
        scale.value = scale.value.copy(connectionId = scale.value.connectionId + 1L, weightGrams = 18f)
        assertEquals(18f, engine.state.value.weightGrams, 0f)
        assertEquals(BrewPhase.IDLE, engine.state.value.phase)
        weigh(20f)
        assertEquals(BrewPhase.RUNNING, engine.state.value.phase)
    }

    @Test
    fun replacingAnActiveBrewRequiresConsentAndKeepsItsEnteredDose() {
        engine.prepareRecipe(recipe)
        engine.setDose(17f)
        engine.start()
        val next = recipe.copy(name = "Second")
        assertFalse(engine.prepareRecipe(next))
        assertEquals(BrewPhase.RUNNING, engine.state.value.phase)
        engine.pause()
        weigh(77f)
        assertFalse(engine.prepareRecipe(next))
        assertTrue(engine.prepareRecipe(next, discardActive = true))
        val prepared = engine.state.value
        assertEquals(BrewPhase.IDLE, prepared.phase)
        assertEquals(0L, prepared.elapsedMs)
        assertTrue(prepared.weightSeries.isEmpty())
        assertEquals(17f, prepared.doseGrams, 0f)
        assertEquals(77f, prepared.weightGrams, 0f)
        assertEquals("Second", prepared.recipe!!.name)
        assertEquals(0, tares)
    }

    @Test
    fun afterFinishingTheNextCupSeesFreshGroundsAndHasItsOwnDose() {
        engine.prepareRecipe(recipe)
        weigh(0f)
        engine.setDose(17f)
        engine.start()
        weigh(240f)
        engine.finish()
        weigh(21f)
        assertEquals(240f, engine.state.value.weightGrams, 0f)
        assertTrue(engine.prepareRecipe(recipe))
        val prepared = engine.state.value
        assertEquals(BrewPhase.IDLE, prepared.phase)
        assertEquals(21f, prepared.weightGrams, 0f)
        assertEquals(0f, prepared.doseGrams, 0f)
        assertEquals(0, tares)
    }

    @Test
    fun projectedCoffeeDoseAndWaterDoNotCarryOverAsMeasurements() {
        scale.value = ScaleState()
        engine.prepareRecipe(recipe)
        engine.start()
        assertEquals(recipe.doseGrams, engine.state.value.doseGrams, 0f)
        assertTrue(engine.prepareRecipe(recipe.copy(doseGrams = 12f), discardActive = true))
        assertEquals(0f, engine.state.value.doseGrams, 0f)
        assertEquals(0f, engine.state.value.weightGrams, 0f)
        assertEquals(0, tares)
    }
}
