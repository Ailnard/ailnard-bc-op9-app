package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PmTilesHeaderTest {
    /** Testkarte der App; Werte laut `pmtiles show`. */
    private val testMap = File("../app/src/main/assets/karte/testkarte.pmtiles")

    @Test
    fun readsTestMap() {
        val h = PmTilesHeader.parse(testMap.readBytes().copyOf(PmTilesHeader.LENGTH))
        assertTrue(h.isVector)
        assertEquals(11, h.minZoom)
        assertEquals(15, h.maxZoom)
        assertTrue(h.minLon < h.centerLon && h.centerLon < h.maxLon)
        assertTrue(h.minLat < h.centerLat && h.centerLat < h.maxLat)
        assertEquals(11.25, h.centerLon, 0.05)
        assertEquals(43.77, h.centerLat, 0.05)
        assertNull(PmTilesHeader.problem(testMap.readBytes().copyOf(PmTilesHeader.LENGTH), testMap.length()))
    }

    @Test
    fun readsNegativeCoordinatesAndOffsets() {
        val b = header(tileType = 1, minLonE7 = -1_234_567_890, tileDataOffset = 1000, tileDataLength = 5_000_000_000)
        val h = PmTilesHeader.parse(b)
        assertEquals(-123.456789, h.minLon, 1e-7)
        assertEquals(5_000_001_000, h.tileDataEnd)
    }

    @Test
    fun rejectsOtherFiles() {
        assertEquals("Keine PMTiles-Datei", PmTilesHeader.problem("<?xml version".toByteArray(), 13))
        assertEquals("Keine PMTiles-Datei", PmTilesHeader.problem(ByteArray(0), 0))
        val v2 = header(tileType = 1).also { it[7] = 2 }
        assertEquals("PMTiles-Version 2 wird nicht unterstützt (nur 3)", PmTilesHeader.problem(v2, 1000))
        assertEquals("Keine Vektorkarte (Kacheltyp 2)", PmTilesHeader.problem(header(tileType = 2), 1000))
    }

    @Test
    fun detectsTruncatedFile() {
        val b = header(tileType = 1, tileDataOffset = 500, tileDataLength = 1000)
        assertNull(PmTilesHeader.problem(b, 1500))
        assertEquals("Datei unvollständig (1499 von 1500 Bytes)", PmTilesHeader.problem(b, 1499))
    }

    private fun header(tileType: Int, minLonE7: Int = 0, tileDataOffset: Long = 0, tileDataLength: Long = 0): ByteArray {
        val b = ByteArray(PmTilesHeader.LENGTH)
        "PMTiles".toByteArray().copyInto(b)
        b[7] = 3
        fun put(i: Int, v: Long, n: Int) { for (k in 0 until n) b[i + k] = (v shr (8 * k)).toByte() }
        put(56, tileDataOffset, 8)
        put(64, tileDataLength, 8)
        b[99] = tileType.toByte()
        put(102, minLonE7.toLong(), 4)
        return b
    }
}
