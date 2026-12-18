package io.github.ailnard.bikecomputer.core

import io.github.ailnard.bikecomputer.core.TurnAnnouncer.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

/** Ansagen mit Tempo, Ampelstopp und GPS-Aussetzern der Simulator-Beispielfahrt (AP14.1). */
class TurnAnnouncerSimulatorTest {
    private val mLat = 111_195.0
    private val mLon = mLat * cos(Math.toRadians(48.0))
    private fun p(x: Double, y: Double) = Triple(48.0 + y / mLat, 11.0 + x / mLon, null as Double?)

    @Test
    fun stehenErzeugtKeineHinweise() {
        // Aufgezeichnete Simulatorfahrt mit Ampel und Kaffeepause (GPS zittert beim Stehen um ±1 m).
        val track = Simulator.generate(Simulator.example).samples.filter { it.lat != null && it.lon != null }
        val route = GpxRoute.of("Sim", track.map { Triple(it.lat!!, it.lon!!, null) })
        assertEquals(listOf(TurnType.ARRIVE), GeometricTurns.forGpx(route, null).turns.map { it.type })
    }

    @Test
    fun ansagenMitSimulatorTempo() {
        // Rechteckige Runde, alle 2 km eine Ecke; gefahren wird mit Tempo und Aussetzern der Simulatorfahrt.
        val corners = listOf(0.0 to 0.0, 0.0 to 2000.0, 2000.0 to 2000.0, 2000.0 to 0.0, 4000.0 to 0.0, 4000.0 to 4000.0, 6000.0 to 4000.0)
        val raw = ArrayList<Triple<Double, Double, Double?>>()
        for ((a, b) in corners.zipWithNext()) {
            for (i in 0 until 100) raw += p(a.first + (b.first - a.first) * i / 100, a.second + (b.second - a.second) * i / 100)
        }
        raw += p(corners.last().first, corners.last().second)
        val route = GpxRoute.of("Rechteck", raw)
        val turns = GeometricTurns.forGpx(route, null).turns
        assertEquals(6, turns.size) // 5 Ecken und Ziel

        val samples = Simulator.generate(Simulator.example).samples
        val matcher = RouteMatcher(route)
        val announcer = TurnAnnouncer(turns)
        val events = ArrayList<Triple<Int, Stage, Double>>() // Hinweis, Stufe, Entfernung
        var along = 0.0
        for (s in samples) {
            along += s.speedMps ?: 0.0
            if (along > route.lengthM) break
            if (s.lat == null) { announcer.update(null, null, true); continue } // GPS weg (Tunnel)
            val pt = pointOn(route, along)
            val m = matcher.update(pt.first, pt.second)
            val u = announcer.update(m.alongM, s.speedMps, m.offRouteM <= RouteMatcher.MATCH_M)
            u.announce?.let { events += Triple(turns.indexOf(u.next!!.turn), it, u.next!!.distanceM) }
        }
        for (i in 0 until 5) {
            val mine = events.filter { it.first == i }
            // Kommt der Hinweis während des GPS-Aussetzers, darf die Vorankündigung fehlen, nie die Ansage.
            assertTrue("Ecke $i: $mine", mine.map { it.second } == listOf(Stage.PREPARE, Stage.NOW) || mine.map { it.second } == listOf(Stage.NOW))
            val now = mine.first { it.second == Stage.NOW }
            assertTrue("Ecke $i Ansage bei ${now.third} m", now.third in 15.0..110.0)
        }
        assertEquals(events.size, events.distinctBy { it.first to it.second }.size)
    }

    private fun pointOn(route: GpxRoute, along: Double): Pair<Double, Double> {
        val pts = route.points
        val i = TurnTransfer.indexAt(route, along).coerceAtMost(pts.lastIndex - 1)
        val j = if (pts[i].distM > along && i > 0) i - 1 else i
        val a = pts[j]
        val b = pts[j + 1]
        val t = ((along - a.distM) / (b.distM - a.distM)).coerceIn(0.0, 1.0)
        return (a.lat + t * (b.lat - a.lat)) to (a.lon + t * (b.lon - a.lon))
    }
}
