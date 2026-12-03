package com.pourista.scale

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaleDiscoveryTest {
    @Test
    fun aStalledConnectionGivesWayToFreshDiscovery() {
        val connecting = ScaleState(status = ConnectionStatus.CONNECTING)
        assertFalse(connecting.needsFreshScan(1_000))
        assertTrue(connecting.needsFreshScan(24_000))
        assertTrue(ScaleState(status = ConnectionStatus.RECONNECTING).needsFreshScan(0))
    }

    @Test
    fun aConnectionWithNoMeasurementsGetsAnotherChanceButAWorkingScaleStaysConnected() {
        val waiting = ScaleState(status = ConnectionStatus.CONNECTED)
        assertFalse(waiting.needsFreshScan(24_000))
        assertTrue(waiting.needsFreshScan(40_000))
        assertFalse(waiting.copy(hasFreshWeight = true).needsFreshScan(3_600_000))
    }
}
