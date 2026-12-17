package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadingTrackerTest {
    // 0,0001° Breite ≈ 11,1 m
    private val step = 0.0001

    @Test
    fun cardinalDirections() {
        assertEquals(0.0, HeadingTracker.bearingDeg(48.0, 11.0, 48.1, 11.0), 1e-6)
        assertEquals(180.0, HeadingTracker.bearingDeg(48.1, 11.0, 48.0, 11.0), 1e-6)
        assertEquals(90.0, HeadingTracker.bearingDeg(0.0, 11.0, 0.0, 11.1), 1e-6)
        assertEquals(270.0, HeadingTracker.bearingDeg(0.0, 11.1, 0.0, 11.0), 1e-6)
    }

    @Test
    fun munichToAugsburgIsWestNorthWest() {
        // Marienplatz → Augsburg Rathausplatz: 25,8 km nach Norden, 50,3 km nach Westen,
        // eben gerechnet atan2(-50,3; 25,8) = 297,1°
        assertEquals(297.1, HeadingTracker.bearingDeg(48.1374, 11.5755, 48.3690, 10.8978), 1.0)
    }

    @Test
    fun noHeadingBeforeMovement() {
        val t = HeadingTracker()
        assertNull(t.update(48.0, 11.0))
        assertNull(t.update(48.0 + step / 4, 11.0)) // 2,8 m: GPS-Rauschen
        assertNull(t.update(null, null))
    }

    @Test
    fun headingFollowsMovementAndHoldsAtStandstill() {
        val t = HeadingTracker()
        t.update(48.0, 11.0)
        assertEquals(0.0, t.update(48.0 + step, 11.0)!!, 0.1) // nach Norden
        // Stillstand mit Rauschen: Richtung bleibt
        assertEquals(0.0, t.update(48.0 + step + 0.00002, 11.00002)!!, 0.1)
        assertEquals(0.0, t.update(null, 11.0)!!, 0.1)
        // Abbiegen nach Osten
        val lonStep = step / kotlin.math.cos(Math.toRadians(48.0))
        assertEquals(90.0, t.update(48.0 + step, 11.0 + lonStep)!!, 2.0)
    }

    @Test
    fun resetForgetsHeading() {
        val t = HeadingTracker()
        t.update(48.0, 11.0)
        t.update(48.0 + step, 11.0)
        t.reset()
        assertNull(t.headingDeg)
        assertNull(t.update(48.0, 11.0))
    }
}
