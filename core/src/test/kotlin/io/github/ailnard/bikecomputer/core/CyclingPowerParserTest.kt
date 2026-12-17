package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CyclingPowerParserTest {

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test
    fun powerOnly() {
        // Flags 0x0000, Leistung 0x00FA = 250 W
        val m = CyclingPowerParser.parse(bytes(0x00, 0x00, 0xFA, 0x00))!!
        assertEquals(250, m.power)
        assertNull(m.leftBalancePercent)
        assertNull(m.unknownSideBalancePercent)
        assertNull(m.crank)
        assertNull(m.wheel)
        assertFalse(m.offsetCompensation)
    }

    @Test
    fun zeroPowerIsRealValue() {
        assertEquals(0, CyclingPowerParser.parse(bytes(0x00, 0x00, 0x00, 0x00))!!.power)
    }

    @Test
    fun powerIsSigned() {
        // 0xFFFE = -2 W (manche Sensoren melden kleine negative Werte beim Rückwärtstreten)
        assertEquals(-2, CyclingPowerParser.parse(bytes(0x00, 0x00, 0xFE, 0xFF))!!.power)
    }

    @Test
    fun highPowerAboveByteRange() {
        // 0x04B0 = 1200 W
        assertEquals(1200, CyclingPowerParser.parse(bytes(0x00, 0x00, 0xB0, 0x04))!!.power)
    }

    @Test
    fun balanceWithLeftReference() {
        // Flags 0x0003: Balance vorhanden, Referenz links; 0x62 = 98 -> 49 %
        val m = CyclingPowerParser.parse(bytes(0x03, 0x00, 0xC8, 0x00, 0x62))!!
        assertEquals(200, m.power)
        assertEquals(49.0, m.leftBalancePercent!!, 1e-9)
        assertNull(m.unknownSideBalancePercent)
    }

    @Test
    fun balanceWithUnknownSide() {
        val m = CyclingPowerParser.parse(bytes(0x01, 0x00, 0xC8, 0x00, 0x65))!!
        assertNull(m.leftBalancePercent)
        assertEquals(50.5, m.unknownSideBalancePercent!!, 1e-9)
    }

    @Test
    fun typicalOneSidedCrankMeter() {
        // Flags 0x0020: Kurbeldaten. 180 W, 0x1234 Umdrehungen, Zeit 0xABCD
        val m = CyclingPowerParser.parse(bytes(0x20, 0x00, 0xB4, 0x00, 0x34, 0x12, 0xCD, 0xAB))!!
        assertEquals(180, m.power)
        assertEquals(CrankRevolutions(0x1234, 0xABCD), m.crank)
    }

    @Test
    fun wheelData() {
        // Flags 0x0010: Raddaten. Umdrehungen 0x01020304, Zeit 0x0800 (= 1 s bei 1/2048)
        val m = CyclingPowerParser.parse(bytes(0x10, 0x00, 0x64, 0x00, 0x04, 0x03, 0x02, 0x01, 0x00, 0x08))!!
        assertEquals(WheelRevolutions(0x01020304, 0x0800, 2048), m.wheel)
    }

    @Test
    fun wheelCounterAboveSignedIntRange() {
        val m = CyclingPowerParser.parse(bytes(0x10, 0x00, 0x00, 0x00, 0xFF, 0xFF, 0xFF, 0xFF, 0x00, 0x00))!!
        assertEquals(0xFFFFFFFFL, m.wheel!!.cumulative)
    }

    @Test
    fun allOptionalFieldsInOrder() {
        // Flags 0x1FFF: alle Felder, Offset-Kompensation gesetzt
        val m = CyclingPowerParser.parse(
            bytes(
                0xFF, 0x1F,             // Flags
                0x2C, 0x01,             // 300 W
                0x64,                   // Balance 50 % links
                0x40, 0x00,             // Drehmoment 64/32 = 2 Nm, Quelle Kurbel
                0x0A, 0x00, 0x00, 0x00, 0x00, 0x10, // Rad: 10 Umdrehungen, Zeit 0x1000
                0x05, 0x00, 0x00, 0x04, // Kurbel: 5 Umdrehungen, Zeit 0x0400
                0xF4, 0x01, 0x9C, 0xFF, // Kraft max 500 N, min -100 N
                0x60, 0x00, 0xE0, 0xFF, // Drehmoment max 3 Nm, min -1 Nm
                0x68, 0x41, 0x0B,       // Winkel: max 0x168 = 360, min 0x0B4 = 180
                0x0A, 0x00,             // oberer Totpunkt 10°
                0xBE, 0x00,             // unterer Totpunkt 190°
                0x07, 0x00,             // Energie 7 kJ
            ),
        )!!
        assertEquals(300, m.power)
        assertEquals(50.0, m.leftBalancePercent!!, 1e-9)
        assertEquals(2.0, m.accumulatedTorqueNm!!, 1e-9)
        assertEquals(true, m.torqueFromCrank)
        assertEquals(WheelRevolutions(10, 0x1000, 2048), m.wheel)
        assertEquals(CrankRevolutions(5, 0x0400), m.crank)
        assertEquals(500, m.maxForceN)
        assertEquals(-100, m.minForceN)
        assertEquals(3.0, m.maxTorqueNm!!, 1e-9)
        assertEquals(-1.0, m.minTorqueNm!!, 1e-9)
        assertEquals(360, m.maxAngleDeg)
        assertEquals(180, m.minAngleDeg)
        assertEquals(10, m.topDeadSpotDeg)
        assertEquals(190, m.bottomDeadSpotDeg)
        assertEquals(7, m.accumulatedEnergyKj)
        assertTrue(m.offsetCompensation)
    }

    @Test
    fun truncatedPacketsAreRejected() {
        assertNull(CyclingPowerParser.parse(bytes()))
        assertNull(CyclingPowerParser.parse(bytes(0x00, 0x00, 0xFA)))
        assertNull(CyclingPowerParser.parse(bytes(0x01, 0x00, 0xFA, 0x00)))
        assertNull(CyclingPowerParser.parse(bytes(0x20, 0x00, 0xFA, 0x00, 0x01, 0x00, 0x02)))
    }

    @Test
    fun trailingBytesAreIgnored() {
        assertEquals(250, CyclingPowerParser.parse(bytes(0x00, 0x00, 0xFA, 0x00, 0x99))!!.power)
    }
}
