package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerControlTest {
    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test
    fun offsetCommandIsOpcode0x0C() {
        assertArrayEquals(bytes(0x0C), PowerControl.startOffsetCompensation)
    }

    @Test
    fun successWithOffset() {
        // 0x20 Antwort, 0x0C Anfrage, 0x01 Erfolg, Nullpunkt 0xFFF6 = -10
        assertEquals(OffsetResult(true, 1, -10), PowerControl.parseOffsetResponse(bytes(0x20, 0x0C, 0x01, 0xF6, 0xFF)))
    }

    @Test
    fun successWithoutOffset() {
        assertEquals(OffsetResult(true, 1, null), PowerControl.parseOffsetResponse(bytes(0x20, 0x0C, 0x01)))
    }

    @Test
    fun failureCodes() {
        val r = PowerControl.parseOffsetResponse(bytes(0x20, 0x0C, 0x04, 0x01, 0x02))!!
        assertFalse(r.success)
        assertEquals(4, r.code)
        assertNull(r.offset)
        assertEquals(2, PowerControl.parseOffsetResponse(bytes(0x20, 0x0C, 0x02))!!.code)
    }

    @Test
    fun otherResponsesAreIgnored() {
        assertNull(PowerControl.parseOffsetResponse(bytes(0x20, 0x01, 0x01)))
        assertNull(PowerControl.parseOffsetResponse(bytes(0x0C, 0x0C, 0x01)))
        assertNull(PowerControl.parseOffsetResponse(bytes(0x20, 0x0C)))
    }

    @Test
    fun featureBit3() {
        assertTrue(PowerControl.supportsOffsetCompensation(bytes(0x08, 0x00, 0x00, 0x00)))
        assertTrue(PowerControl.supportsOffsetCompensation(bytes(0x0F, 0x01, 0x00, 0x00)))
        assertFalse(PowerControl.supportsOffsetCompensation(bytes(0x07, 0x00, 0x00, 0x00)))
        assertFalse(PowerControl.supportsOffsetCompensation(bytes(0x08)))
    }

    @Test
    fun batteryLevel() {
        assertEquals(87, PowerControl.parseBattery(bytes(87)))
        assertEquals(0, PowerControl.parseBattery(bytes(0)))
        assertNull(PowerControl.parseBattery(bytes(0xFF)))
        assertNull(PowerControl.parseBattery(bytes()))
    }
}
