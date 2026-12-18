package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OffRouteMonitorTest {

    @Test
    fun warnsAfter5sAbove40mAndClearsBelow30m() {
        val m = OffRouteMonitor()
        assertNull(m.update(10.0, 0))
        assertNull(m.update(45.0, 1_000))
        assertNull(m.update(60.0, 5_999))
        assertEquals(OffRouteMonitor.Event.WARN, m.update(60.0, 6_000))
        assertTrue(m.warning)
        assertNull(m.update(80.0, 7_000))
        assertNull(m.update(35.0, 8_000)) // unter 40, aber noch nicht unter 30
        assertEquals(OffRouteMonitor.Event.CLEAR, m.update(20.0, 9_000))
        assertFalse(m.warning)
    }

    @Test
    fun shortExcursionDoesNotWarn() {
        val m = OffRouteMonitor()
        for (t in 0L..4_000L step 1_000) assertNull(m.update(50.0, t))
        assertNull(m.update(39.0, 5_000))
        for (t in 6_000L..10_000L step 1_000) assertNull(m.update(50.0, t)) // Zählung beginnt neu
        assertEquals(OffRouteMonitor.Event.WARN, m.update(50.0, 11_000))
    }

    @Test
    fun missingPositionRestartsCountButKeepsWarning() {
        val m = OffRouteMonitor()
        m.update(50.0, 0)
        m.update(null, 3_000)
        assertNull(m.update(50.0, 6_000))
        assertEquals(OffRouteMonitor.Event.WARN, m.update(50.0, 11_000))
        assertNull(m.update(null, 12_000))
        assertTrue(m.warning)
    }

    @Test
    fun exactly40mIsStillOnRoute() {
        val m = OffRouteMonitor()
        for (t in 0L..20_000L step 1_000) assertNull(m.update(40.0, t))
    }
}
