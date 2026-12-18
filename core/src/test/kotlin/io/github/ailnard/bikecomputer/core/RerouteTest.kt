package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class RerouteTest {
    private val mLat = 111_195.0
    private val mLon = mLat * cos(Math.toRadians(48.0))
    private fun p(x: Double, y: Double) = Triple(48.0 + y / mLat, 11.0 + x / mLon, null as Double?)

    /** 5 km nach Norden, Punkte alle 50 m. */
    private val route = GpxRoute.of("Nord", (0..100).map { p(0.0, it * 50.0) })
    private val turns = listOf(
        TurnInstruction(TurnType.LEFT, 20, 1000.0),
        TurnInstruction(TurnType.RIGHT, 60, 3000.0),
        TurnInstruction(TurnType.ARRIVE, 100, 5000.0),
    )

    @Test
    fun wartezeit() {
        val c = RerouteController()
        assertFalse(c.shouldRequest(false, 0))
        assertTrue(c.shouldRequest(true, 1_000))
        assertFalse(c.shouldRequest(true, 2_000)) // läuft noch
        c.finished()
        assertFalse(c.shouldRequest(true, 20_000)) // Wartezeit
        assertTrue(c.shouldRequest(true, 31_000))
        c.finished()
        c.reset()
        assertTrue(c.shouldRequest(true, 32_000))
    }

    @Test
    fun wiedereinstiegVorn() {
        // Bei 2000 m 100 m nach Osten abgebogen.
        val plan = Reroute.plan(route, 2000.0, p(100.0, 2050.0).first, p(100.0, 2050.0).second)
        assertEquals(RerouteTarget.REJOIN, plan.target)
        assertEquals(2300.0, plan.rejoinAlongM, 1.0)
        assertEquals(route.points[46].lat, plan.points[1].first, 1e-9)
    }

    @Test
    fun direktZumZielWennKuerzer() {
        // Weit voraus neben der Route: Luftlinie zum Ziel kürzer als die halbe Reststrecke ab Wiedereinstieg.
        val pos = p(300.0, 4000.0)
        val plan = Reroute.plan(route, 1000.0, pos.first, pos.second)
        assertEquals(RerouteTarget.DIRECT, plan.target)
        assertEquals(route.lengthM, plan.rejoinAlongM, 1e-9)
    }

    @Test
    fun direktKurzVorDemZiel() {
        val pos = p(100.0, 4500.0)
        assertEquals(RerouteTarget.DIRECT, Reroute.plan(route, 4400.0, pos.first, pos.second).target)
    }

    @Test
    fun zusammensetzen() {
        // Abweichung bei 2000 m, BRouter führt von (100, 2050) über (100, 2300) zurück auf (0, 2300).
        val plan = Reroute.plan(route, 2000.0, p(100.0, 2050.0).first, p(100.0, 2050.0).second)
        val br = GpxRoute.of(null, listOf(p(100.0, 2050.0), p(100.0, 2300.0), p(0.0, 2300.0)))
        val (merged, mergedTurns) = Reroute.merge(route, turns, plan, BRouterResult(br, listOf(BRouterHint(1, 2, 0, 0.0, -90.0))))
        assertEquals("Nord", merged.name)
        assertEquals(3 + (100 - 46), merged.points.size)
        assertEquals(350.0 + 2700.0, merged.lengthM, 2.0)
        assertEquals(listOf(TurnType.LEFT, TurnType.RIGHT, TurnType.ARRIVE), mergedTurns.map { it.type })
        assertEquals(1, mergedTurns[0].pointIndex)
        assertEquals(250.0, mergedTurns[0].distM, 1.0)
        // Alte Rechtsabbiegung bei 3000 m liegt jetzt 700 m hinter dem Wiedereinstieg.
        assertEquals(350.0 + 700.0, mergedTurns[1].distM, 2.0)
        assertEquals(merged.points[mergedTurns[1].pointIndex].distM, mergedTurns[1].distM, 1e-9)
        assertEquals(merged.points.lastIndex, mergedTurns[2].pointIndex)
        // Passt zur Begleitdatei.
        assertEquals(mergedTurns.size, TurnInstructions.read(merged, TurnInstructions.write(merged, mergedTurns))!!.size)
    }

    @Test
    fun zusammensetzenDirekt() {
        val pos = p(300.0, 4000.0)
        val plan = Reroute.plan(route, 1000.0, pos.first, pos.second)
        val br = GpxRoute.of(null, listOf(pos, p(0.0, 4200.0), p(0.0, 5000.0)))
        val (merged, t) = Reroute.merge(route, turns, plan, BRouterResult(br, listOf(BRouterHint(1, 2, 0, 0.0, -90.0))))
        assertEquals(3, merged.points.size)
        assertEquals(listOf(TurnType.LEFT, TurnType.ARRIVE), t.map { it.type })
    }
}
