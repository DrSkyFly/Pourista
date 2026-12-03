package com.pourista.brew

import com.pourista.data.model.Recipe
import com.pourista.data.model.RecipeStep
import com.pourista.data.model.StepKind
import com.pourista.data.model.scaledToDose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeChartTest {
    private val recipe = Recipe(
        name = "Morning", brewer = "V60", doseGrams = 10f, waterGrams = 30f, waterTempC = 92,
        steps = listOf(
            RecipeStep(kind = StepKind.BLOOM, startSec = 0, durationSec = 4, targetWaterGrams = 10f, pourFlowRate = 5f),
            RecipeStep(kind = StepKind.WAIT, startSec = 4, durationSec = 2, targetWaterGrams = 10f),
            RecipeStep(kind = StepKind.POUR, startSec = 6, durationSec = 4, targetWaterGrams = 30f, pourFlowRate = 10f),
        ),
    )

    @Test
    fun `disconnected manual start uses a recipe through reconnect and resume`() {
        val prepared = BrewState(recipe = recipe)
        val started = prepared.started(scaleConnected = false)
        assertTrue(started.recipeChart)
        assertEquals(10f, started.doseGrams, 0.001f)
        val paused = started.withRecipeChartAt(3_500L).copy(phase = BrewPhase.PAUSED)
        assertEquals(paused.weightSeries, paused.started(scaleConnected = true).weightSeries)
        assertTrue(paused.started(scaleConnected = true).recipeChart)

        val measured = prepared.started(scaleConnected = true).copy(phase = BrewPhase.PAUSED)
        assertFalse(measured.started(scaleConnected = false).recipeChart)
        assertFalse(prepared.copy(recipe = null).started(scaleConnected = false).recipeChart)
        assertFalse(prepared.copy(recording = true).started(scaleConnected = false).recipeChart)
    }

    @Test
    fun `elapsed time fills missing seconds through rests and an early finish`() {
        val brew = BrewState(recipe = recipe).started(scaleConnected = false)
        val partial = brew.withRecipeChartAt(7_500L)
        assertEquals(listOf(0f, 5f, 10f, 10f, 10f, 10f, 10f, 20f), partial.weightSeries)
        assertEquals(listOf(5f, 5f, 0f, 0f, 0f, 0f, 10f, 10f), partial.flowSeries)
        assertEquals(25f, partial.weightGrams, 0.001f)
        assertEquals(25f / 3.5f, partial.flowRateAvg, 0.001f)
        assertEquals(partial, partial.withoutZeroMeasurementSeries())

        val finished = partial.withRecipeChartAt(14_000L)
        assertEquals(15, finished.flowSeries.size)
        assertEquals(30f, finished.weightSeries.last(), 0.001f)
        assertEquals(0f, finished.flowRate, 0.001f)
    }

    @Test
    fun `finish appends the partial second exactly once including subsecond brews`() {
        val started = BrewState(recipe = recipe).started(scaleConnected = false)
        val finished = started.copy(phase = BrewPhase.FINISHED).withRecipeChartAt(350L)
        assertEquals(listOf(0f, 1.75f), finished.weightSeries)
        assertEquals(listOf(5f, 5f), finished.flowSeries)
        assertEquals(finished, finished.withRecipeChartAt(350L))

        val beforeFinish = started.withRecipeChartAt(7_400L)
        val early = beforeFinish.copy(phase = BrewPhase.FINISHED).withRecipeChartAt(7_500L)
        assertEquals(beforeFinish.weightSeries + 25f, early.weightSeries)
        assertEquals(early.weightGrams, early.weightSeries.last(), 0f)
        val capped = started.copy(phase = BrewPhase.FINISHED).withRecipeChartAt(MAX_CHART_POINTS * 2000L + 500L)
        assertEquals(MAX_CHART_POINTS, capped.weightSeries.size)
        assertEquals(MAX_CHART_POINTS, capped.flowSeries.size)
    }

    @Test
    fun `an edited dose recalculates the whole projected curve and preserves scale measurements`() {
        val started = BrewState(recipe = recipe).started(scaleConnected = false)
        val beforeChange = started.withRecipeChartAt(2_500L)
        val biggerRecipe = recipe.scaledToDose(30f)
        val changed = beforeChange.withChartRecipe(biggerRecipe, scaled = true)
        assertEquals(listOf(0f, 7.5f, 15f), changed.weightSeries)
        assertEquals(18.75f, changed.weightGrams, 0.001f)
        assertEquals(beforeChange, changed.withChartRecipe(recipe, scaled = false))

        val measured = beforeChange.copy(recipeChart = false)
        assertEquals(measured.weightSeries, measured.withChartRecipe(biggerRecipe, scaled = true).weightSeries)
    }

    @Test
    fun `projected brew follows the adjusted dose or the fixed water selected for the cup`() {
        val scaled = BrewState(recipe = recipe.scaledToDose(30f)).started(scaleConnected = false)
        val fixed = BrewState(recipe = recipe, doseGrams = 30f).started(scaleConnected = false)
        assertEquals(90f, scaled.withRecipeChartAt(10_000L).weightGrams, 0.001f)
        assertEquals(30f, fixed.doseGrams, 0.001f)
        assertEquals(30f, fixed.withRecipeChartAt(10_000L).weightGrams, 0.001f)
    }
}
