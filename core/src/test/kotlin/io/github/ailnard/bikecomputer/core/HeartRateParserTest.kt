package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeartRateParserTest {

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test
    fun uint8WithoutExtras() {
        val m = HeartRateParser.parse(bytes(0x00, 72))!!
        assertEquals(72, m.bpm)
        assertNull(m.contact)
        assertNull(m.energyKj)
        assertEquals(emptyList<Double>(), m.rrMs)
    }

    @Test
    fun uint8AboveSignedRange() {
        // 0xC8 = 200: darf nicht als negatives Byte gelesen werden.
        assertEquals(200, HeartRateParser.parse(bytes(0x00, 0xC8))!!.bpm)
    }

    @Test
    fun uint16LittleEndian() {
        // Flags 0x01: Puls als uint16, 0x012C = 300 (Grenzfall, technisch erlaubt)
        assertEquals(300, HeartRateParser.parse(bytes(0x01, 0x2C, 0x01))!!.bpm)
    }

    @Test
    fun contactDetected() {
        val m = HeartRateParser.parse(bytes(0x06, 95))!!
        assertEquals(true, m.contact)
        assertEquals(95, m.bpm)
    }

    @Test
    fun noContactGivesNullNotZero() {
        val m = HeartRateParser.parse(bytes(0x04, 80))!!
        assertEquals(false, m.contact)
        assertNull(m.bpm)
    }

    @Test
    fun zeroIsMissing() {
        assertNull(HeartRateParser.parse(bytes(0x00, 0))!!.bpm)
    }

    @Test
    fun energyAndRrIntervals() {
        // Flags 0x18: Energie + RR. Puls 140, Energie 0x0102 = 258 kJ, RR 1024 (=1000 ms) und 512 (=500 ms)
        val m = HeartRateParser.parse(bytes(0x18, 140, 0x02, 0x01, 0x00, 0x04, 0x00, 0x02))!!
        assertEquals(140, m.bpm)
        assertEquals(258, m.energyKj)
        assertEquals(listOf(1000.0, 500.0), m.rrMs)
    }

    @Test
    fun typicalStrapPacketWithContactAndRr() {
        // Wie ein üblicher Brustgurt: Flags 0x16 (Kontakt erkannt, RR), Puls 64, RR 0x03C0 = 960 -> 937,5 ms
        val m = HeartRateParser.parse(bytes(0x16, 64, 0xC0, 0x03))!!
        assertEquals(64, m.bpm)
        assertEquals(true, m.contact)
        assertEquals(listOf(937.5), m.rrMs)
    }

    @Test
    fun oddTrailingByteIsIgnored() {
        val m = HeartRateParser.parse(bytes(0x10, 70, 0x00, 0x04, 0x99))!!
        assertEquals(listOf(1000.0), m.rrMs)
    }

    @Test
    fun truncatedPacketsAreRejected() {
        assertNull(HeartRateParser.parse(bytes()))
        assertNull(HeartRateParser.parse(bytes(0x00)))
        assertNull(HeartRateParser.parse(bytes(0x01, 0x48)))
        assertNull(HeartRateParser.parse(bytes(0x08, 70, 0x01)))
    }
}
