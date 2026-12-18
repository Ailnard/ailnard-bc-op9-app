package io.github.ailnard.bikecomputer.core

import io.github.ailnard.bikecomputer.core.TurnAnnouncer.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TurnAnnouncerTest {
    private val turns = listOf(
        TurnInstruction(TurnType.RIGHT, 10, 1000.0),
        TurnInstruction(TurnType.LEFT, 20, 1030.0),
        TurnInstruction(TurnType.ARRIVE, 30, 2000.0),
    )

    /** Fährt mit [kmh] von [from] bis [to] in 1-s-Schritten und sammelt (Position, Stufe, Hinweisindex). */
    private fun ride(a: TurnAnnouncer, from: Double, to: Double, kmh: Double?): List<Triple<Double, Stage, Int>> {
        val v = (kmh ?: 25.0) / 3.6
        val out = ArrayList<Triple<Double, Stage, Int>>()
        var s = from
        while (s <= to) {
            val u = a.update(s, kmh?.let { it / 3.6 }, onRoute = true)
            u.announce?.let { out += Triple(s, it, u.next!!.turn.pointIndex) }
            s += v
        }
        return out
    }

    @Test
    fun bei25KmhEtwa200Und50m() {
        val events = ride(TurnAnnouncer(turns), 0.0, 990.0, 25.0)
        assertEquals(listOf(Stage.PREPARE, Stage.NOW), events.map { it.second })
        assertEquals(1000.0 - 208.3, events[0].first, 7.0)
        assertEquals(1000.0 - 55.6, events[1].first, 7.0)
    }

    @Test
    fun schnellerHeisstFrueher() {
        val events = ride(TurnAnnouncer(turns), 0.0, 990.0, 40.0)
        assertEquals(1000.0 - 333.3, events[0].first, 12.0)
        assertEquals(1000.0 - 88.9, events[1].first, 12.0)
    }

    @Test
    fun langsamMitMindestabstand() {
        val events = ride(TurnAnnouncer(turns), 0.0, 995.0, 5.0)
        assertEquals(1000.0 - 50.0, events[0].first, 2.0)
        assertEquals(1000.0 - 20.0, events[1].first, 2.0)
    }

    @Test
    fun ohneTempo25Kmh() {
        val a = TurnAnnouncer(turns)
        assertNull(a.update(700.0, null, true).announce)
        assertEquals(Stage.PREPARE, a.update(800.0, null, true).announce)
    }

    @Test
    fun jedeStufeNurEinmal() {
        val a = TurnAnnouncer(turns)
        assertEquals(Stage.PREPARE, a.update(850.0, 7.0, true).announce)
        assertNull(a.update(855.0, 7.0, true).announce)
        assertEquals(Stage.NOW, a.update(960.0, 7.0, true).announce)
        assertNull(a.update(990.0, 7.0, true).announce)
    }

    @Test
    fun dichteAbbiegungen() {
        val a = TurnAnnouncer(turns)
        a.update(960.0, 7.0, true)
        // 10 m nach der ersten Abbiegung ist die zweite (20 m entfernt) sofort „jetzt“.
        val u = a.update(1010.0, 7.0, true)
        assertEquals(20, u.next!!.turn.pointIndex)
        assertEquals(20.0, u.next!!.distanceM, 1e-9)
        assertEquals(Stage.NOW, u.announce)
    }

    @Test
    fun zielNurAlsJetzt() {
        val events = ride(TurnAnnouncer(turns), 1100.0, 1995.0, 25.0)
        assertEquals(listOf(Stage.NOW), events.map { it.second })
        assertEquals(30, events[0].third)
        assertNull(TurnAnnouncer(turns).update(2020.0, 7.0, true).next)
    }

    @Test
    fun abseitsDerRouteNichts() {
        val a = TurnAnnouncer(turns)
        assertEquals(TurnAnnouncer.Update(null, null), a.update(950.0, 7.0, onRoute = false))
        assertEquals(TurnAnnouncer.Update(null, null), a.update(null, 7.0, onRoute = true))
        // Zurück auf der Route: Ansage kommt nach.
        assertEquals(Stage.NOW, a.update(960.0, 7.0, true).announce)
    }

    @Test
    fun zurueckSetzenBeiSprungNachHinten() {
        val a = TurnAnnouncer(turns)
        a.update(960.0, 7.0, true)
        a.update(1100.0, 7.0, true)
        val u = a.update(850.0, 7.0, true)
        assertEquals(10, u.next!!.turn.pointIndex)
        assertEquals(Stage.PREPARE, u.announce)
    }

    @Test
    fun ohneHinweise() {
        assertEquals(TurnAnnouncer.Update(null, null), TurnAnnouncer(emptyList()).update(10.0, 7.0, true))
    }

    @Test
    fun mitSimulatorRoute() {
        // Hinweise aus der Kurvenform einer Zickzack-Route, Fahrt entlang der Punkte mit RouteMatcher.
        val p = { x: Double, y: Double -> Triple(48.0 + y / 111_195.0, 11.0 + x / (111_195.0 * Math.cos(Math.toRadians(48.0))), null as Double?) }
        val route = GpxRoute.of(null, (0..50).map { p(0.0, it * 20.0) } + (1..50).map { p(it * 20.0, 1000.0) })
        val g = GeometricTurns.forGpx(route, null)
        val matcher = RouteMatcher(route)
        val a = TurnAnnouncer(g.turns)
        val stages = ArrayList<Pair<TurnType, Stage>>()
        for (pt in route.points) {
            val m = matcher.update(pt.lat, pt.lon)
            val u = a.update(m.alongM, 20.0 / 3.6, m.offRouteM < 40)
            u.announce?.let { stages += u.next!!.turn.type to it }
        }
        assertEquals(listOf(TurnType.RIGHT to Stage.PREPARE, TurnType.RIGHT to Stage.NOW, TurnType.ARRIVE to Stage.NOW), stages)
    }
}
