package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ElevationProfileTest {
    private fun route(eles: List<Double?>) =
        GpxRoute.of(null, eles.mapIndexed { i, e -> Triple(48.0 + i * 0.001, 11.0, e) })

    @Test
    fun condensesToBucketsAndKeepsPeak() {
        val eles = (0..1000).map { if (it == 500) 900.0 else 500.0 + it * 0.1 }
        val p = ElevationProfile.of(route(eles), buckets = 10)!!
        assertEquals(10, p.eleM.size)
        assertEquals(900.0, p.maxEleM, 0.0)
        assertEquals(500.0, p.minEleM, 0.0)
        assertEquals(900.0, p.eleM[5], 0.0)
        assertEquals(p.lengthM * 0.05, p.distM[0], 1e-6)
    }

    @Test
    fun noElevationGivesNull() {
        assertNull(ElevationProfile.of(route(listOf(null, null, null))))
        assertNull(ElevationProfile.of(route(listOf(500.0, null, null)), buckets = 2))
    }

    @Test
    fun fractions() {
        val p = ElevationProfile.of(route(listOf(500.0, 600.0, 700.0)), buckets = 2)!!
        assertEquals(0.5, p.fraction(p.lengthM / 2), 1e-9)
        assertEquals(1.0, p.fraction(p.lengthM * 2), 0.0)
        assertEquals(0.0, p.heightFraction(p.minEleM), 0.0)
        assertEquals(1.0, p.heightFraction(p.maxEleM), 0.0)
        val flat = ElevationProfile.of(route(listOf(500.0, 500.0, 500.0)), buckets = 2)!!
        assertEquals(0.5, flat.heightFraction(500.0), 0.0)
    }
}
