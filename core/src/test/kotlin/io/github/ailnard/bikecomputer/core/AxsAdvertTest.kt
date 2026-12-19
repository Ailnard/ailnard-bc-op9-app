package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beispielpakete aus r0adkll/cassette docs/protocol.md (Red AXS, Abschnitt 3). */
class AxsAdvertTest {
    private fun hex(s: String) = s.split(" ").filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

    /** Eine AD-Struktur: Länge, Typ, Daten. */
    private fun ad(type: Int, data: String): ByteArray = hex(data).let { byteArrayOf((it.size + 1).toByte(), type.toByte()) + it }

    private val rdBattery = ad(0xFF, "33 09 00 00 01 02 00 04 05 cb 1e 03 80 51")
    private val rdFrame = ad(0xFF, "33 09 01 01 09 0d 03 9f fc 91 3c 32 04 81 01")
    private val rdFirmware = ad(0xFF, "33 09 02 04 0a 02 37 08 67 39 39 66 66 66 34 02")

    @Test
    fun rearDerailleurWithTwoManufacturerStructures() {
        val a = AxsAdvertParser.parse(rdBattery + rdFrame + ByteArray(10))!!
        assertEquals(AxsBattery(7883, AxsBatteryStatus.OK, 81), a.battery)
        assertEquals(0x3c91fc9fL, a.serial)
        assertEquals(AxsRole.REAR_DERAILLEUR, a.role)
    }

    @Test
    fun serialLessBatteryFrame() {
        val a = AxsAdvertParser.parse(rdBattery + rdFirmware)!!
        assertNull(a.serial)
        assertNull(a.role)
        assertEquals(81, a.battery?.percent)
    }

    @Test
    fun statusFrameInServiceData() {
        val a = AxsAdvertParser.parse(ad(0x16, "51 fe 0d 03 6e 7a c1 53 2a 04 81"))!!
        assertEquals(1405188718L, a.serial)
        assertEquals(AxsRole.REAR_DERAILLEUR, a.role)
        assertNull(a.battery)
    }

    @Test
    fun shifterBeaconHasModelButNoBattery() {
        val raw = hex("02 01 06") + hex("03 02 51 fe") + ad(0x16, "51 fe 4c f2 fe 7a 43 ec 03 02 07 03")
        val a = AxsAdvertParser.parse(raw)!!
        assertEquals(1132134130L, a.serial)
        assertEquals(AxsRole.SHIFTER_RIGHT, a.role)
        assertNull(a.battery)
        assertEquals(AxsRole.SHIFTER_LEFT, AxsAdvertParser.roleOfModel(1005))
    }

    @Test
    fun coinCellWithoutPercent() {
        val b = AxsAdvertParser.parse(ad(0xFF, "33 09 00 04 05 78 0b 00 80 ff"))!!.battery!!
        assertEquals(2936, b.millivolts)
        assertNull(b.percent)
        assertNull(b.reportedStatus)
        assertFalse(b.isPack)
        assertEquals(AxsBatteryStatus.OK, b.status)
        assertEquals(AxsBatteryStatus.LOW, b.copy(millivolts = 2300).status)
        assertEquals(AxsBatteryStatus.CRITICAL, b.copy(millivolts = 2200).status)
    }

    @Test
    fun statusFromPercentWhenNotReported() {
        val b = AxsBattery(7500, null, 21)
        assertEquals(AxsBatteryStatus.OK, b.status)
        assertEquals(AxsBatteryStatus.LOW, b.copy(percent = 20).status)
        assertEquals(AxsBatteryStatus.CRITICAL, b.copy(percent = 5).status)
        assertNull(b.copy(percent = null).status)
        // Mit Prozent zählen die Prozent: Simons Schaltwerk meldete bei 65 % „niedrig“.
        assertEquals(AxsBatteryStatus.OK, AxsBattery(7790, AxsBatteryStatus.LOW, 65).status)
        // Ohne Prozent gilt der gemeldete Zustand, auch bei einer Knopfzelle mit guter Spannung.
        assertEquals(AxsBatteryStatus.LOW, AxsBattery(2900, AxsBatteryStatus.LOW, null).status)
    }

    @Test
    fun otherAdvertsAndBrokenDataAreIgnored() {
        assertNull(AxsAdvertParser.parse(hex("02 01 06 03 03 0d 18")))   // Pulsgurt
        assertNull(AxsAdvertParser.parse(ad(0xFF, "4c 00 02 15")))       // andere Firma
        assertNull(AxsAdvertParser.parse(ByteArray(0)))
        // Abgeschnittene Struktur und abgeschnittener Akku-Eintrag
        assertNull(AxsAdvertParser.parse(rdBattery.copyOf(8)))
        assertNull(AxsAdvertParser.parse(ad(0xFF, "33 09 00 04 05 cb 1e")))
        // Dienstrahmen ohne Seriennummer ist ungültig
        assertNull(AxsAdvertParser.parse(ad(0x16, "51 fe 08 2a 04")))
    }

    @Test
    fun bookMatchesSerialLessFramesByAddress() {
        val book = AxsBatteryBook()
        val addr = "C0:11:22:33:44:55"
        val full = AxsAdvertParser.parse(rdBattery + rdFrame)!!
        assertTrue(book.onAdvert(addr, full, 1_000).changed)
        val low = AxsAdvert(null, null, AxsBattery(7479, AxsBatteryStatus.LOW, 19))
        val u = book.onAdvert(addr, low, 2_000)
        assertEquals(AxsRole.REAR_DERAILLEUR, u.newlyLow?.role)
        assertEquals(0x3c91fc9fL, book.components.single().serial)
        assertEquals(2_000L, book.components.single().batteryTimeMs)
        // Gleicher Stand: keine Änderung, keine zweite Warnung
        val again = book.onAdvert(addr, low, 3_000)
        assertFalse(again.changed)
        assertNull(again.newlyLow)
    }

    @Test
    fun fieldPrefersRearDerailleurElseWorst() {
        val book = AxsBatteryBook()
        assertNull(book.fieldReading())
        book.onAdvert("A", AxsAdvert(1, AxsRole.SHIFTER_LEFT, AxsBattery(2900, AxsBatteryStatus.OK, null)), 1)
        book.onAdvert("B", AxsAdvert(2, AxsRole.SHIFTER_RIGHT, AxsBattery(2300, null, null)), 1)
        assertEquals("B", book.fieldReading()?.address)
        book.onAdvert("C", AxsAdvert(3, AxsRole.REAR_DERAILLEUR, AxsBattery(7883, AxsBatteryStatus.OK, 81)), 1)
        assertEquals("C", book.fieldReading()?.address)
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val list = listOf(
            AxsComponent("C", AxsRole.REAR_DERAILLEUR, 3, AxsBattery(7883, AxsBatteryStatus.OK, 81), 1234),
            AxsComponent("B", null, null, AxsBattery(2300, null, null), 99),
            AxsComponent("A"),
        )
        assertEquals(list, AxsBatteryBook.decode(AxsBatteryBook.encode(list)))
        assertEquals(emptyList<AxsComponent>(), AxsBatteryBook.decode("kaputt"))
    }
}
