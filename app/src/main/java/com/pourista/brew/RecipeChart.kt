package com.pourista.brew

import com.pourista.data.model.Recipe
import com.pourista.data.model.RecipeStep

/** One point per elapsed second, with the same upper bound as a measured chart. */
internal const val MAX_CHART_POINTS = 2 * 60 * 60

/** Pausing or reconnecting scales must preserve the source chosen for this cup. */
internal fun BrewState.started(scaleConnected: Boolean): BrewState {
    val fromRecipe = if (phase == BrewPhase.IDLE) {
        !scaleConnected && !recording && !recipe?.steps.isNullOrEmpty()
    } else recipeChart
    val useRecipeDose = fromRecipe && doseGrams <= 0f
    val running = copy(
        phase = BrewPhase.RUNNING,
        autoStartArmed = false,
        recipeChart = fromRecipe,
        doseGrams = if (useRecipeDose) recipe?.doseGrams ?: 0f else doseGrams,
        doseFromRecipe = useRecipeDose || doseFromRecipe,
    )
    return if (fromRecipe) running.withRecipeChartAt(elapsedMs) else running
}

private data class RecipeReading(val grams: Float, val flow: Float, val averageFlow: Float)

/** Fit the pour to its allotted slot when a scaled dose would run into the next step. */
internal fun RecipeStep.plannedPourSeconds(delta: Float): Float =
    pourSeconds(delta).coerceIn(0f, durationSec.coerceAtLeast(0).toFloat())

private fun Recipe.readingAt(elapsedSec: Float): RecipeReading {
    var grams = 0f
    var flow = 0f
    var pouringSeconds = 0f
    for (step in steps) {
        if (elapsedSec < step.startSec) break
        val delta = (step.targetWaterGrams - grams).coerceAtLeast(0f)
        val pourSeconds = step.plannedPourSeconds(delta)
        val timeInStep = elapsedSec - step.startSec
        if (pourSeconds > 0f) {
            val rate = delta / pourSeconds
            val pouring = timeInStep.coerceAtMost(pourSeconds)
            pouringSeconds += pouring
            grams = if (timeInStep >= pourSeconds) step.targetWaterGrams else grams + pouring * rate
            flow = if (timeInStep < pourSeconds) rate else 0f
        } else {
            grams += delta
            flow = 0f
        }
        if (elapsedSec < step.endSec) break
    }
    return RecipeReading(grams, flow, if (pouringSeconds > 0f) grams / pouringSeconds else 0f)
}

/** A change of dose or water mode applies the updated recipe to the whole projected cup. */
internal fun BrewState.withChartRecipe(plan: Recipe, scaled: Boolean): BrewState {
    val next = copy(recipe = plan, recipeScaled = scaled)
    if (!recipeChart || recipe?.steps == plan.steps) return next
    return next.copy(weightSeries = emptyList(), flowSeries = emptyList()).withRecipeChartAt(elapsedMs)
}

/** Sample the selected, dose-adjusted recipe through the actual time reached by this cup. */
internal fun BrewState.withRecipeChartAt(elapsed: Long): BrewState {
    val plan = recipe ?: return this
    val reading = plan.readingAt(elapsed / 1000f)
    val pointCount = (elapsed / 1000L + 1L).coerceAtMost(MAX_CHART_POINTS.toLong()).toInt()
    // Fill missed seconds when the screen was asleep. A point's index is its time on both charts.
    val missing = buildList {
        for (second in weightSeries.size until pointCount) add(plan.readingAt(second.toFloat()))
        // Preserve the last partial second for sharing, including a cup shorter than one second.
        if (phase == BrewPhase.FINISHED && elapsed % 1000L != 0L &&
            pointCount < MAX_CHART_POINTS && weightSeries.size <= pointCount
        ) {
            add(reading)
        }
    }
    return copy(
        elapsedMs = elapsed,
        weightGrams = reading.grams,
        flowRate = reading.flow,
        flowRateAvg = reading.averageFlow,
        weightSeries = if (missing.isEmpty()) weightSeries else weightSeries + missing.map { it.grams },
        flowSeries = if (missing.isEmpty()) flowSeries else flowSeries + missing.map { it.flow },
    )
}
