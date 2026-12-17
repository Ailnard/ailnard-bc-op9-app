package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {

    @Test
    fun lapsFromEvents() {
        val ride = Ride(
            samples = emptyList(),
            events = listOf(
                RideEvent.Start(1_000),
                RideEvent.Lap(61_000),
                RideEvent.Lap(121_000),
                RideEvent.Stop(150_000),
            ),
        )
        assertEquals(
            listOf(Lap(0, 1_000, 61_000), Lap(1, 61_000, 121_000), Lap(2, 121_000, 150_000)),
            ride.laps,
        )
    }

    @Test
    fun lastLapIsOpenWhileRiding() {
        val ride = Ride(emptyList(), listOf(RideEvent.Start(0), RideEvent.Lap(10_000)))
        assertEquals(Lap(1, 10_000, null), ride.laps.last())
    }

    @Test
    fun manualPausesFromEvents() {
        val ride = Ride(
            samples = emptyList(),
            events = listOf(
                RideEvent.Start(0),
                RideEvent.Pause(10_000),
                RideEvent.Pause(11_000), // doppelt gedrückt: zählt nicht neu
                RideEvent.Resume(20_000),
                RideEvent.Pause(30_000),
                RideEvent.Stop(40_000), // Beenden schließt die offene Pause
            ),
        )
        assertEquals(
            listOf(
                Pause(10_000, 20_000, Pause.Kind.MANUAL),
                Pause(30_000, 40_000, Pause.Kind.MANUAL),
            ),
            ride.manualPauses,
        )
        assertEquals(10_000, ride.manualPauses[0].durationMs(0))
    }

    @Test
    fun missingValuesAreNull() {
        val s = Sample(timeMs = 0, power = 0)
        assertFalse(s.hasPosition)
        assertEquals(0, s.power) // echte 0 bleibt 0
        assertEquals(null, s.heartRate) // fehlender Wert bleibt null
        assertTrue(Sample(0, lat = 48.1, lon = 11.5).hasPosition)
    }
}
