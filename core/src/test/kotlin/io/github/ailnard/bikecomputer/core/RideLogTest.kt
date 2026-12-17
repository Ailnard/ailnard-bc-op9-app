package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideLogTest {

    private fun write(ride: Ride): List<String> {
        val items = (ride.samples.map { it.timeMs to RideLog.encode(it) } +
            ride.events.map { it.timeMs to RideLog.encode(it) }).sortedBy { it.first }
        return listOf(RideLog.HEADER) + items.map { it.second }
    }

    @Test
    fun simulatedRideSurvivesRoundTrip() {
        val ride = Simulator.generate()
        val back = RideLog.read(write(ride).asSequence())
        assertEquals(ride.samples, back.samples)
        assertEquals(ride.events.sortedBy { it.timeMs }, back.events)
    }

    @Test
    fun missingValuesStayNullAndZeroStaysZero() {
        val s = Sample(timeMs = 5, lat = 48.1, lon = 11.5, power = 0, heartRate = null)
        val line = RideLog.encode(s)
        assertEquals("S;5;48.1;11.5;;;;;;0;;", line)
        assertEquals(s, RideLog.decode(line))
    }

    @Test
    fun balanceRoundTrip() {
        val s = Sample(timeMs = 5, power = 200, leftBalancePercent = 49.5)
        assertEquals(s, RideLog.decode(RideLog.encode(s)))
    }

    @Test
    fun linesWithoutBalanceFieldStillRead() {
        // Format vor AP04: 11 Felder
        assertEquals(Sample(timeMs = 5, lat = 48.1, lon = 11.5, power = 0), RideLog.decode("S;5;48.1;11.5;;;;;;0;"))
    }

    @Test
    fun truncatedLastLineIsSkipped() {
        val full = RideLog.encode(Sample(timeMs = 2_000, lat = 48.123456, lon = 11.5, power = 210))
        val lines = listOf(
            RideLog.HEADER,
            RideLog.encode(RideEvent.Start(1_000)),
            RideLog.encode(Sample(timeMs = 1_000, lat = 48.1, lon = 11.5)),
            full.substring(0, full.length - 6),
        )
        val ride = RideLog.read(lines.asSequence())
        assertEquals(1, ride.samples.size)
        assertTrue(RideLog.isUnfinished(ride))
    }

    @Test
    fun brokenNumbersAndUnknownLinesAreRejected() {
        assertNull(RideLog.decode("S;5;48.1;11.x;;;;;;;"))
        assertNull(RideLog.decode("E;5;STO"))
        assertNull(RideLog.decode("E;5"))
        assertNull(RideLog.decode(""))
        assertNull(RideLog.decode(RideLog.HEADER))
    }

    @Test
    fun closingStopUsesLastEntry() {
        val ride = Ride(
            samples = listOf(Sample(1_000), Sample(2_000), Sample(3_000)),
            events = listOf(RideEvent.Start(1_000), RideEvent.Pause(3_500)),
        )
        assertTrue(RideLog.isUnfinished(ride))
        val closed = ride.copy(events = ride.events + RideLog.closingStop(ride))
        assertEquals(3_500L, closed.endMs)
        assertFalse(RideLog.isUnfinished(closed))
    }

    @Test
    fun rideWithoutStartIsNotUnfinished() {
        assertFalse(RideLog.isUnfinished(Ride(listOf(Sample(1_000)), emptyList())))
    }

    @Test
    fun resumeTurnsGapIntoPause() {
        val ride = Ride(
            samples = listOf(Sample(1_000), Sample(2_000)),
            events = listOf(RideEvent.Start(1_000)),
        )
        assertEquals(
            listOf(RideEvent.Pause(2_000), RideEvent.Resume(60_000)),
            RideLog.resumeEvents(ride, 60_000),
        )
    }

    @Test
    fun resumeKeepsManualPause() {
        val ride = Ride(
            samples = listOf(Sample(1_000), Sample(2_000)),
            events = listOf(RideEvent.Start(1_000), RideEvent.Pause(2_500)),
        )
        assertTrue(RideLog.resumeEvents(ride, 60_000).isEmpty())
    }
}
