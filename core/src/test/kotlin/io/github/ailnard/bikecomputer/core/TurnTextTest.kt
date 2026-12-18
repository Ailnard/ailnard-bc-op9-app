package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TurnTextTest {
    @Test
    fun entfernung() {
        assertEquals("0 m", TurnText.distance(3.0))
        assertEquals("50 m", TurnText.distance(47.0))
        assertEquals("90 m", TurnText.distance(94.0))
        assertEquals("200 m", TurnText.distance(208.0))
        assertEquals("950 m", TurnText.distance(960.0))
        assertEquals("1,0 km", TurnText.distance(980.0))
        assertEquals("12,3 km", TurnText.distance(12_340.0))
    }

    @Test
    fun texte() {
        assertEquals("Rechts abbiegen", TurnText.label(TurnInstruction(TurnType.RIGHT, 0, 0.0)))
        assertEquals("Kreisverkehr, 2. Ausfahrt", TurnText.label(TurnInstruction(TurnType.ROUNDABOUT, 0, 0.0, exit = 2)))
        assertEquals("Kreisverkehr", TurnText.label(TurnInstruction(TurnType.ROUNDABOUT, 0, 0.0)))
        assertEquals("Links halten · Hauptstraße", TurnText.label(TurnInstruction(TurnType.KEEP_LEFT, 0, 0.0, street = "Hauptstraße")))
        // Jede Art hat einen Text.
        TurnType.entries.forEach { TurnText.label(TurnInstruction(it, 0, 0.0)) }
    }

    @Test
    fun pfeile() {
        assertEquals(-90.0, TurnText.arrowAngle(TurnType.LEFT)!!, 0.0)
        assertEquals(135.0, TurnText.arrowAngle(TurnType.SHARP_RIGHT)!!, 0.0)
        assertNull(TurnText.arrowAngle(TurnType.ROUNDABOUT))
    }
}
