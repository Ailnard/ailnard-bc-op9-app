package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GpxWriterTest {
    @Test
    fun schreibenUndZuruecklesen() {
        val route = GpxRoute.of("A & B <Test>", listOf(Triple(48.1, 11.5, 520.25), Triple(48.101, 11.501, null), Triple(48.102, 11.5, 530.0)))
        val back = GpxParser.parse(GpxWriter.write(route).byteInputStream())
        assertEquals("A & B <Test>", back.name)
        assertEquals(3, back.points.size)
        for ((a, b) in route.points.zip(back.points)) {
            assertEquals(a.lat, b.lat, 1e-7)
            assertEquals(a.lon, b.lon, 1e-7)
        }
        assertEquals(520.25, back.points[0].eleM!!, 1e-9)
        assertNull(back.points[1].eleM)
        assertEquals(route.lengthM, back.lengthM, 0.01)
    }

    @Test
    fun ohneName() {
        val route = GpxRoute.of(null, listOf(Triple(48.1, 11.5, null), Triple(48.101, 11.501, null)))
        assertNull(GpxParser.parse(GpxWriter.write(route).byteInputStream()).name)
    }
}
