package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CadenceCalculatorTest {

    @Test
    fun firstPacketGivesNoValue() {
        assertNull(CadenceCalculator().update(CrankRevolutions(10, 1000), 0))
    }

    @Test
    fun ninetyRpm() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(100, 0), 0)
        // 3 Umdrehungen in 2 s = 2048 Einheiten -> 90 /min
        assertEquals(90, c.update(CrankRevolutions(103, 2048), 2_000))
    }

    @Test
    fun revolutionCounterOverflow() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(0xFFFF, 1024), 0)
        // 0xFFFF -> 1 sind 2 Umdrehungen in 1 s -> 120 /min
        assertEquals(120, c.update(CrankRevolutions(1, 2048), 1_000))
    }

    @Test
    fun eventTimeOverflow() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(50, 0xFC00), 0)
        // Zeit 0xFC00 -> 0x0400 sind 0x0800 = 2 s, 2 Umdrehungen -> 60 /min
        assertEquals(60, c.update(CrankRevolutions(52, 0x0400), 2_000))
    }

    @Test
    fun bothCountersOverflowTogether() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(0xFFFE, 0xFF00), 0)
        // 0xFFFE -> 1 sind 3 Umdrehungen, Zeit 0xFF00 -> 0x0300 sind 0x0400 = 1 s -> 180 /min
        assertEquals(180, c.update(CrankRevolutions(1, 0x0300), 1_000))
    }

    @Test
    fun repeatedPacketKeepsValueUntilStandstill() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(0, 0), 0)
        assertEquals(60, c.update(CrankRevolutions(1, 1024), 1_000))
        // Sensor wiederholt das letzte Ereignis (keine neue Umdrehung)
        assertEquals(60, c.update(CrankRevolutions(1, 1024), 2_000))
        assertEquals(60, c.update(CrankRevolutions(1, 1024), 4_000))
        // Mehr als 3 s ohne Umdrehung: Stillstand, echte 0
        assertEquals(0, c.update(CrankRevolutions(1, 1024), 4_001))
    }

    @Test
    fun pedalingAgainAfterStandstill() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(0, 0), 0)
        c.update(CrankRevolutions(0, 0), 5_000)
        assertEquals(0, c.update(CrankRevolutions(0, 0), 6_000))
        assertEquals(80, c.update(CrankRevolutions(4, 3072), 9_000))
    }

    @Test
    fun implausibleJumpIsIgnored() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(10, 0), 0)
        assertEquals(60, c.update(CrankRevolutions(11, 1024), 1_000))
        // Sensor-Neustart: Zähler springt
        assertEquals(60, c.update(CrankRevolutions(5_000, 1500), 2_000))
        // Danach wird von den neuen Zählern aus weitergerechnet
        assertEquals(60, c.update(CrankRevolutions(5_001, 2524), 3_000))
    }

    @Test
    fun zeroTimeDifferenceIsIgnored() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(10, 500), 0)
        assertNull(c.update(CrankRevolutions(11, 500), 1_000))
    }

    @Test
    fun resetForgetsOldCounters() {
        val c = CadenceCalculator()
        c.update(CrankRevolutions(10, 0), 0)
        c.update(CrankRevolutions(11, 1024), 1_000)
        c.reset()
        assertNull(c.update(CrankRevolutions(500, 7000), 2_000))
    }
}
