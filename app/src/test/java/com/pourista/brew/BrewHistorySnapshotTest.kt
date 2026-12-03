package com.pourista.brew

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrewHistorySnapshotTest {
    @Test
    fun `timer-only brew keeps duration and dose without fake measurement charts`() {
        val completed = BrewState(
            phase = BrewPhase.FINISHED,
            elapsedMs = 30_000L,
            doseGrams = 15f,
            weightSeries = List(31) { 0f },
            flowSeries = List(31) { 0f },
        )

        val history = completed.withoutZeroMeasurementSeries()

        assertEquals(30_000L, history.elapsedMs)
        assertEquals(15f, history.doseGrams, 0f)
        assertEquals(BrewPhase.FINISHED, history.phase)
        assertTrue(history.weightSeries.isEmpty())
        assertTrue(history.flowSeries.isEmpty())
        assertEquals("the live snapshot is not mutated", 31, completed.weightSeries.size)
    }

    @Test
    fun `scale connected after thirty seconds keeps the measured pour at its original time`() {
        val completed = BrewState(
            phase = BrewPhase.FINISHED,
            elapsedMs = 34_000L,
            weightGrams = 20f,
            weightSeries = List(30) { 0f } + listOf(5f, 10f, 15f, 20f, 20f),
            flowSeries = List(30) { 0f } + listOf(5f, 5f, 5f, 5f, 0f),
        )

        val history = completed.withoutZeroMeasurementSeries()

        assertEquals(35, history.weightSeries.size)
        assertEquals(0f, history.weightSeries[29], 0f)
        assertEquals("the first measured point still belongs to second 30", 5f, history.weightSeries[30], 0f)
        assertEquals(completed.weightSeries, history.weightSeries)
        assertEquals(completed.flowSeries, history.flowSeries)
    }
}
