package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class GeometricTurnsTest {
    private val mLat = 111_195.0
    private val mLon = mLat * cos(Math.toRadians(48.0))
    private fun p(x: Double, y: Double) = Triple(48.0 + y / mLat, 11.0 + x / mLon, null as Double?)

    /** 1 km Nord, 1 km Ost (rechts), 1 km Nord (links), Punkte alle 20 m. */
    private val zigzag = GpxRoute.of(
        null,
        (0..50).map { p(0.0, it * 20.0) } + (1..50).map { p(it * 20.0, 1000.0) } + (1..50).map { p(1000.0, 1000.0 + it * 20.0) },
    )

    @Test
    fun eckenWerdenErkannt() {
        val t = GeometricTurns.detect(zigzag, listOf(0.0..zigzag.lengthM))
        assertEquals(listOf(TurnType.RIGHT, TurnType.LEFT), t.map { it.type })
        assertEquals(listOf(50, 100), t.map { it.pointIndex })
        assertEquals(90.0, t[0].angleDeg!!, 1.0)
        assertEquals(-90.0, t[1].angleDeg!!, 1.0)
    }

    @Test
    fun nurImAbschnittUndNichtDoppelt() {
        assertEquals(listOf(100), GeometricTurns.detect(zigzag, listOf(1500.0..2500.0)).map { it.pointIndex })
        val existing = listOf(TurnInstruction(TurnType.RIGHT, 50, 1000.0))
        assertEquals(listOf(100), GeometricTurns.detect(zigzag, listOf(0.0..zigzag.lengthM), existing).map { it.pointIndex })
    }

    @Test
    fun sanfteKurveOhneHinweis() {
        // Bogen mit 500 m Radius über 90°: Richtungswechsel über 50 m nur knapp 6°.
        val arc = GpxRoute.of(null, (0..80).map { i ->
            val a = Math.toRadians(i * 90.0 / 80)
            p(500.0 - 500.0 * cos(a), 500.0 * sin(a))
        })
        assertTrue(GeometricTurns.detect(arc, listOf(0.0..arc.lengthM)).isEmpty())
    }

    @Test
    fun arten() {
        assertEquals(TurnType.SLIGHT_RIGHT, GeometricTurns.typeOf(45.0))
        assertEquals(TurnType.LEFT, GeometricTurns.typeOf(-100.0))
        assertEquals(TurnType.SHARP_RIGHT, GeometricTurns.typeOf(150.0))
        assertEquals(TurnType.SHARP_LEFT, GeometricTurns.typeOf(-179.0))
    }

    @Test
    fun forGpxOhneBRouter() {
        val g = GeometricTurns.forGpx(zigzag, null)
        assertEquals(listOf(TurnType.RIGHT, TurnType.LEFT, TurnType.ARRIVE), g.turns.map { it.type })
        assertEquals(2, g.geometricCount)
    }

    @Test
    fun forGpxMitBRouter() {
        val transfer = TurnTransferResult(listOf(TurnInstruction(TurnType.RIGHT, 50, 1000.0)), listOf(1500.0..2500.0))
        val g = GeometricTurns.forGpx(zigzag, transfer)
        assertEquals(listOf(TurnType.RIGHT, TurnType.LEFT, TurnType.ARRIVE), g.turns.map { it.type })
        assertEquals(1, g.geometricCount)
    }
}
