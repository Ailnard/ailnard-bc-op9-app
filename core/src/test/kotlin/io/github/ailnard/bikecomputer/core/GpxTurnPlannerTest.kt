package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxTurnPlannerTest {
    /** Gerade nach Norden, ein Punkt alle [stepM] m. */
    private fun line(lengthM: Double, stepM: Double): GpxRoute {
        val n = (lengthM / stepM).toInt()
        return GpxRoute.of(null, (0..n).map { Triple(48.0 + it * stepM / 111_195.0, 11.0, null) })
    }

    @Test
    fun alle500m() {
        val route = line(2000.0, 10.0)
        val via = GpxTurnPlanner.viaPoints(route)
        assertEquals(5, via.size) // 0, 500, 1000, 1500, 2000
        assertEquals(route.points.first().lat, via.first().first, 1e-12)
        assertEquals(route.points.last().lat, via.last().first, 1e-12)
        val d = via.zipWithNext { a, b -> RideComputer.distanceM(a.first, a.second, b.first, b.second) }
        assertTrue(d.toString(), d.all { it in 485.0..515.0 })
    }

    @Test
    fun kurzeRouteNurStartUndZiel() {
        val via = GpxTurnPlanner.viaPoints(line(300.0, 10.0))
        assertEquals(2, via.size)
    }

    @Test
    fun keinPunktKurzVorDemZiel() {
        val via = GpxTurnPlanner.viaPoints(line(1050.0, 10.0))
        assertEquals(3, via.size) // 0, 500, Ziel; 1000 liegt zu nah am Ziel
    }

    @Test
    fun langeRouteHoechstens300() {
        val via = GpxTurnPlanner.viaPoints(line(400_000.0, 100.0))
        assertTrue(via.size.toString(), via.size <= GpxTurnPlanner.MAX_POINTS)
        assertTrue(via.size > 250)
    }

    @Test
    fun weitAuseinanderliegendePunkte() {
        // GPX mit Punkten nur alle 2 km: jeder Punkt wird Wegpunkt, keiner doppelt.
        val via = GpxTurnPlanner.viaPoints(line(10_000.0, 2000.0))
        assertEquals(6, via.size)
    }
}
