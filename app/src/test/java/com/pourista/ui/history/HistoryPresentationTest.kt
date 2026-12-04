package com.pourista.ui.history

import com.pourista.data.model.BrewNotes
import com.pourista.data.model.BrewRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryPresentationTest {
    private val brew = BrewRecord(
        id = 1, brewedAt = 0L, doseGrams = 15f, weightGrams = 250f, elapsedMs = 150_000L,
        weightSeries = listOf(0f, 250f), flowSeries = emptyList(), flowRateAvg = 0f,
        recipeId = null, recipeName = "V60", notes = BrewNotes(),
    )

    @Test
    fun weightChartCanBeSharedWithoutFlow() {
        assertTrue(brew.hasChartData())
        assertFalse(brew.hasFlowChartData())
    }

    @Test
    fun sparseSamplesUseTimerAndOldRecordsWithoutTimeUseSampleCount() {
        val sparse = brew.copy(elapsedMs = 180_000, weightSeries = listOf(0f, 20f, 100f, 200f, 250f))
        assertEquals(180, sparse.chartDurationSec)
        assertEquals(4, sparse.copy(elapsedMs = 0).chartDurationSec)
    }

    @Test
    fun modeledWaitHasAChartAndUnmeasuredLegacyTimerDoesNot() {
        val zeros = brew.copy(weightSeries = listOf(0f, 0f))
        assertFalse(zeros.hasChartData())
        assertTrue(zeros.copy(recipeChart = true).hasChartData())
    }

    @Test
    fun incompleteAndNonFiniteSeriesAreNotShareable() {
        assertFalse(brew.copy(weightSeries = listOf(250f)).hasChartData())
        assertFalse(brew.copy(weightSeries = listOf(250f, Float.NaN)).hasChartData())
        assertFalse(brew.copy(flowSeries = listOf(4f, Float.POSITIVE_INFINITY)).hasFlowChartData())
    }
}
