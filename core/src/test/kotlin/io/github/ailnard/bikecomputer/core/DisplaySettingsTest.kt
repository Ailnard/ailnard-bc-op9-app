package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplaySettingsTest {

    @Test
    fun roundTrip() {
        val s = DisplaySettings(
            pages = listOf(listOf(DataField.SPEED), listOf(DataField.POWER, DataField.CADENCE)),
            ftp = 245,
            maxHeartRate = 188,
            powerBounds = listOf(55.0, 75.0, 90.0, 105.0, 120.0, 150.5),
            heartRateBounds = listOf(65.0, 75.0, 82.0, 89.0),
            sunDesign = true,
            mapNorthUp = true,
        )
        assertEquals(s, DisplaySettings.decode(s.encode()))
    }

    @Test
    fun emptyTextGivesDefaults() {
        val s = DisplaySettings.decode("")
        assertEquals(DisplaySettings.DEFAULT_PAGES, s.pages)
        assertNull(s.ftp)
        assertEquals(false, s.sunDesign)
        assertEquals(false, s.mapNorthUp) // Vorgabe: Karte in Fahrtrichtung
        assertNull(s.powerZones) // ohne FTP keine Zonen
        assertEquals(ZoneModel.POWER_BOUNDS, s.powerBounds)
    }

    @Test
    fun invalidEntriesAreIgnored() {
        val s = DisplaySettings.decode(
            """
            ftp=abc
            maxhr=999
            powerzones=90,80,70,60,50,40
            hrzones=60,70
            page=UNBEKANNT,SPEED,,CADENCE
            page=UNBEKANNT
            page=SPEED,SPEED,SPEED,SPEED,SPEED,SPEED,SPEED,SPEED,SPEED,SPEED
            Müll
            """.trimIndent()
        )
        assertNull(s.ftp)
        assertNull(s.maxHeartRate)
        assertEquals(ZoneModel.POWER_BOUNDS, s.powerBounds)
        assertEquals(ZoneModel.HEART_RATE_BOUNDS, s.heartRateBounds)
        assertEquals(listOf(DataField.SPEED, DataField.CADENCE), s.pages[0])
        assertEquals(2, s.pages.size) // leere Seite fällt weg
        assertEquals(8, s.pages[1].size) // höchstens 8 Felder
    }

    @Test
    fun zonesFollowSettings() {
        val s = DisplaySettings(ftp = 300, maxHeartRate = 200, heartRateBounds = listOf(50.0, 60.0, 70.0, 80.0))
        assertEquals(4, s.powerZones!!.zoneOf(300.0))
        assertEquals(5, s.heartRateZones!!.zoneOf(170.0)) // 85 %
    }

    @Test
    fun parseBounds() {
        assertEquals(listOf(60.0, 70.0, 80.0, 90.0), DisplaySettings.parseBounds("60, 70; 80,90", 4))
        assertEquals(listOf(60.5, 70.0, 80.0, 90.0), DisplaySettings.parseBounds("60.5,70,80,90", 4))
        assertNull(DisplaySettings.parseBounds("60,70,80", 4))
        assertNull(DisplaySettings.parseBounds("60,70,70,90", 4))
        assertNull(DisplaySettings.parseBounds("60,70,x,90", 4))
        assertNull(DisplaySettings.parseBounds("0,70,80,90", 4))
    }
}

class DisplaySettingsSaverTest {
    @Test
    fun saverAndDimRoundTrip() {
        val s = DisplaySettings(saverFields = listOf(DataField.SPEED, DataField.CLOCK), dimAfterS = 15)
        assertEquals(s, DisplaySettings.decode(s.encode()))
    }

    @Test
    fun mapFieldsRoundTripAndNeedExactlySix() {
        val six = listOf(
            DataField.CLOCK, DataField.ALTITUDE, DataField.GRADE,
            DataField.ASCENT, DataField.AVG_SPEED, DataField.POWER,
        )
        val s = DisplaySettings(mapFields = six)
        assertEquals(s, DisplaySettings.decode(s.encode()))
        assertEquals(DisplaySettings.DEFAULT_MAP_FIELDS, DisplaySettings.decode("").mapFields)
        // Zu wenige, zu viele oder unbekannte Felder: Vorgabe
        assertEquals(DisplaySettings.DEFAULT_MAP_FIELDS, DisplaySettings.decode("mapfields=SPEED,POWER").mapFields)
        assertEquals(
            DisplaySettings.DEFAULT_MAP_FIELDS,
            DisplaySettings.decode("mapfields=" + (six + DataField.SPEED).joinToString(",") { it.name }).mapFields,
        )
        assertEquals(6, DisplaySettings.DEFAULT_MAP_FIELDS.size)
    }

    @Test
    fun invalidSaverAndDimFallBack() {
        val d = DisplaySettings.decode("saver=SPEED\ndim=999")
        assertEquals(DisplaySettings.DEFAULT_SAVER_FIELDS, d.saverFields)
        assertEquals(8, d.dimAfterS)
        assertEquals(0, DisplaySettings.decode("dim=0").dimAfterS)
    }
}
