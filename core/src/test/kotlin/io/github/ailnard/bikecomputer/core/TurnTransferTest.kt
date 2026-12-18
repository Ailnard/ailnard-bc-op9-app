package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class TurnTransferTest {
    private val mLat = 111_195.0
    private val mLon = mLat * cos(Math.toRadians(48.0))

    /** Punkt [x] m östlich und [y] m nördlich von 48° N, 11° O. */
    private fun p(x: Double, y: Double) = Triple(48.0 + y / mLat, 11.0 + x / mLon, null as Double?)

    /** 1 km nach Norden, dann 1 km nach Osten, Punkte alle 20 m. */
    private val gpx = GpxRoute.of("L", (0..50).map { p(0.0, it * 20.0) } + (1..50).map { p(it * 20.0, 1000.0) })

    @Test
    fun hinweisAnDerEcke() {
        // BRouter: gleiche Strecke, gröbere Punkte, leicht versetzt (5 m).
        val br = GpxRoute.of(null, listOf(p(5.0, 0.0), p(5.0, 500.0), p(5.0, 1000.0), p(500.0, 1005.0), p(1000.0, 1005.0)))
        val r = TurnTransfer.transfer(gpx, BRouterResult(br, listOf(BRouterHint(2, 5, 0, 1000.0, 90.0))))
        assertEquals(1, r.turns.size)
        assertEquals(TurnType.RIGHT, r.turns[0].type)
        assertEquals(50, r.turns[0].pointIndex)
        assertEquals(1000.0, r.turns[0].distM, 1.0)
        assertEquals(emptyList<ClosedFloatingPointRange<Double>>(), r.uncovered)
    }

    @Test
    fun umwegOhneHinweiseUndAlsLuecke() {
        // BRouter weicht auf dem Ostschenkel zwischen 400 und 700 m um 100 m nach Norden aus.
        val br = GpxRoute.of(
            null,
            listOf(p(0.0, 0.0), p(0.0, 1000.0), p(400.0, 1000.0), p(400.0, 1100.0), p(700.0, 1100.0), p(700.0, 1000.0), p(1000.0, 1000.0)),
        )
        val hints = listOf(
            BRouterHint(1, 5, 0, 0.0, 90.0), // Ecke: bleibt
            BRouterHint(2, 2, 0, 0.0, -90.0), // in den Umweg: fällt weg
            BRouterHint(3, 5, 0, 0.0, 90.0), // im Umweg: fällt weg
            BRouterHint(5, 2, 0, 0.0, -90.0), // zurück auf die GPX, Punkt danach liegt auf ihr: bleibt
        )
        val r = TurnTransfer.transfer(gpx, BRouterResult(br, hints))
        assertEquals(listOf(1000L, 1700L), r.turns.map { Math.round(it.distM) })
        assertEquals(1, r.uncovered.size)
        assertEquals(1400.0, r.uncovered[0].start, 1.0)
        assertEquals(1700.0, r.uncovered[0].endInclusive, 1.0)
    }

    @Test
    fun wendenUndUnbekannteFallenWeg() {
        val br = GpxRoute.of(null, listOf(p(0.0, 0.0), p(0.0, 500.0), p(0.0, 1000.0), p(1000.0, 1000.0)))
        val hints = listOf(BRouterHint(1, 10, 0, 0.0, 180.0), BRouterHint(1, 16, 0, 0.0, 0.0), BRouterHint(2, 13, 3, 0.0, 90.0))
        val r = TurnTransfer.transfer(gpx, BRouterResult(br, hints))
        assertEquals(listOf(TurnType.ROUNDABOUT), r.turns.map { it.type })
        assertEquals(3, r.turns[0].exit)
    }

    @Test
    fun brouterNimmtGanzAndereStrecke() {
        val br = GpxRoute.of(null, listOf(p(0.0, 0.0), p(1000.0, 0.0), p(1000.0, 1000.0)))
        val r = TurnTransfer.transfer(gpx, BRouterResult(br, listOf(BRouterHint(1, 2, 0, 0.0, -90.0))))
        assertTrue(r.turns.isEmpty())
        assertEquals(listOf(0.0..gpx.lengthM), r.uncovered)
    }

    @Test
    fun indexAt() {
        assertEquals(0, TurnTransfer.indexAt(gpx, -5.0))
        assertEquals(1, TurnTransfer.indexAt(gpx, 15.0))
        assertEquals(100, TurnTransfer.indexAt(gpx, 5000.0))
    }
}
