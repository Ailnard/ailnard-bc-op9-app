package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ZonesTest {

    @Test
    fun powerZonesAfterCoggan() {
        val z = ZoneModel.power(200)
        assertEquals(7, z.count)
        assertEquals(1, z.zoneOf(0.0))
        assertEquals(1, z.zoneOf(110.0)) // genau 55 % gehört noch zu Zone 1
        assertEquals(2, z.zoneOf(111.0))
        assertEquals(4, z.zoneOf(200.0)) // FTP
        assertEquals(7, z.zoneOf(400.0))
    }

    @Test
    fun heartRateZones() {
        val z = ZoneModel.heartRate(190)
        assertEquals(5, z.count)
        assertEquals(1, z.zoneOf(100.0))
        assertEquals(3, z.zoneOf(150.0)) // 79 %
        assertEquals(5, z.zoneOf(185.0))
    }

    @Test
    fun missingValueOrReferenceGivesNoZone() {
        assertNull(ZoneModel.power(200).zoneOf(null))
        assertNull(ZoneModel.power(0).zoneOf(150.0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun boundsMustAscend() {
        ZoneModel(200, listOf(60.0, 50.0))
    }
}
