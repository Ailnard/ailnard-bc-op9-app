package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CscParserTest {
    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test
    fun crankOnly() {
        // Reiner Trittfrequenzsensor: Flags 0x02, 0x0102 Umdrehungen, Zeit 0x0400
        val m = CscParser.parse(bytes(0x02, 0x02, 0x01, 0x00, 0x04))!!
        assertNull(m.wheel)
        assertEquals(CrankRevolutions(0x0102, 0x0400), m.crank)
    }

    @Test
    fun wheelOnly() {
        val m = CscParser.parse(bytes(0x01, 0x10, 0x00, 0x00, 0x00, 0x00, 0x08))!!
        assertEquals(WheelRevolutions(16, 0x0800, 1024), m.wheel)
        assertNull(m.crank)
    }

    @Test
    fun wheelAndCrankInOrder() {
        val m = CscParser.parse(bytes(0x03, 0x01, 0x00, 0x00, 0x00, 0x00, 0x04, 0x05, 0x00, 0x00, 0x08))!!
        assertEquals(WheelRevolutions(1, 0x0400, 1024), m.wheel)
        assertEquals(CrankRevolutions(5, 0x0800), m.crank)
    }

    @Test
    fun truncatedPacketsAreRejected() {
        assertNull(CscParser.parse(bytes()))
        assertNull(CscParser.parse(bytes(0x02, 0x01, 0x00, 0x00)))
        assertNull(CscParser.parse(bytes(0x01, 0x01, 0x00, 0x00, 0x00, 0x00)))
    }
}
