package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RideSummaryTest {

    @Test
    fun matchesRideComputer() {
        val ride = Simulator.generate()
        val stats = RideComputer.compute(ride)
        val s = RideSummary.of(ride)!!
        assertEquals(ride.startMs, s.startMs)
        assertEquals(ride.endMs, s.endMs)
        assertEquals(stats.distanceM, s.distanceM, 1e-9)
        assertEquals(stats.movingMs, s.movingMs)
        assertEquals(stats.avgPower!!, s.avgPower!!, 1e-9)
    }

    @Test
    fun roundTrip() {
        val a = RideSummary(1_700_000_000_000, 1_700_000_100_000, 1234.5, 90_000, 187.25)
        assertEquals(a, RideSummary.decode(a.encode()))
        val withBattery = a.copy(batteryPercentPerHour = 7.5)
        assertEquals(withBattery, RideSummary.decode(withBattery.encode()))
        val noPower = a.copy(avgPower = null)
        assertEquals(noPower, RideSummary.decode(noPower.encode()))
    }

    @Test
    fun brokenLinesAreRejected() {
        assertNull(RideSummary.decode(""))
        assertNull(RideSummary.decode("R;1;1;2;x;4;"))
        assertNull(RideSummary.decode("R;2;1;2;3;4;"))
        assertNull(RideSummary.decode("R;1;1;2;3"))
        // Alte Fassung ohne Akku: wird neu berechnet.
        assertNull(RideSummary.decode("R;1;1;2;3;4;5"))
    }

    @Test
    fun unfinishedRideEndsAtLastEntry() {
        val ride = Ride(listOf(Sample(5_000, power = 100)), listOf(RideEvent.Start(1_000)))
        val s = RideSummary.of(ride)!!
        assertEquals(5_000, s.endMs)
        assertNull(RideSummary.of(Ride(emptyList(), emptyList())))
    }
}
