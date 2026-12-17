package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrightnessTest {

    @Test
    fun darkUntilWokenThenDimsAfterTimeout() {
        val t = BrightnessTimer(8_000)
        assertFalse(t.isBright(0))
        t.wake(1_000)
        assertTrue(t.isBright(1_000))
        assertTrue(t.isBright(8_999))
        assertEquals(1L, t.msUntilDim(8_999))
        assertFalse(t.isBright(9_000))
        assertNull(t.msUntilDim(9_000))
    }

    @Test
    fun newEventExtends() {
        val t = BrightnessTimer(8_000)
        t.wake(0)
        t.wake(5_000)
        assertTrue(t.isBright(12_000))
        assertFalse(t.isBright(13_000))
    }

    @Test
    fun zeroMeansNeverDim() {
        val t = BrightnessTimer(0)
        assertTrue(t.isBright(0))
        assertNull(t.msUntilDim(0))
    }

    @Test
    fun rideEventsFromLapsAndStateChanges() {
        val ride = Simulator.generate()
        val lapMs = ride.events.first { it is RideEvent.Lap }.timeMs
        var before: RideStats? = null
        var events = 0
        var lapSeen = false
        RideComputer.replay(ride) { sample, c ->
            val after = c.stats(sample.timeMs)
            if (BrightnessTimer.isRideEvent(before, after)) {
                events++
                if (sample.timeMs in lapMs..lapMs + 1000) lapSeen = true
            }
            before = after
        }
        assertTrue(lapSeen)
        // Runden, Ampel-Pause und manuelle Pause, aber nicht bei jedem Datenpunkt.
        assertTrue("Ereignisse: $events", events in 3..ride.samples.size / 20)
        assertFalse(BrightnessTimer.isRideEvent(null, RideComputer.compute(ride)))
    }
}
