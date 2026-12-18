package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TargetBandTest {

    @Test
    fun bandIsFivePercentButAtLeastTenWatts() {
        assertEquals(TargetBand(300, 285, 315), TargetBand.around(300))
        assertEquals(TargetBand(120, 110, 130), TargetBand.around(120)) // 5 % wären nur 6 W
        assertEquals(TargetBand(5, 0, 15), TargetBand.around(5))
    }

    @Test
    fun verdictWithBoundsInclusive() {
        val b = TargetBand.around(300)
        assertEquals(TargetBand.Verdict.LOW, b.verdict(284.9))
        assertEquals(TargetBand.Verdict.IN, b.verdict(285.0))
        assertEquals(TargetBand.Verdict.IN, b.verdict(315.0))
        assertEquals(TargetBand.Verdict.HIGH, b.verdict(315.1))
        assertNull(b.verdict(null))
    }

    @Test
    fun remainingTimeFormat() {
        assertEquals("0:00", TargetBand.formatRemaining(0.0))
        assertEquals("0:01", TargetBand.formatRemaining(0.2))
        assertEquals("4:00", TargetBand.formatRemaining(240.0))
        assertEquals("1:00:05", TargetBand.formatRemaining(3605.0))
        assertEquals("0:00", TargetBand.formatRemaining(-3.0))
    }
}
