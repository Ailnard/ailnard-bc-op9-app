package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatteryUsageTest {
    private val min = 60_000L

    /** Start bei 80 %, dann alle 7,5 min ein Prozent weniger: 8 %/h. */
    private fun drain(minutes: Int) = listOf(BatteryReading(0, 80, false)) +
        (1..(minutes * 2 / 15)).map { i -> BatteryReading(i * 450_000L, 80 - i, false) }

    @Test
    fun percentPerHourBetweenChanges() {
        assertEquals(8.0, BatteryUsage.percentPerHour(drain(120), 0, 120 * min)!!, 1e-9)
    }

    @Test
    fun chargingOrTooShortGivesNull() {
        val charging = drain(120) + BatteryReading(100 * min, 70, true)
        assertNull(BatteryUsage.percentPerHour(charging, 0, 120 * min))
        assertNull(BatteryUsage.percentPerHour(drain(15), 0, 15 * min))
        assertNull(BatteryUsage.percentPerHour(emptyList(), 0, 120 * min))
    }

    @Test
    fun onlyReadingsInsideRide() {
        val before = listOf(BatteryReading(-60 * min, 95, false))
        assertEquals(8.0, BatteryUsage.percentPerHour(before + drain(120), 0, 120 * min)!!, 1e-9)
    }

    @Test
    fun logRoundTripAndSummary() {
        val readings = drain(60)
        val ride = Simulator.generate(startMs = 0).let { r -> r.copy(battery = readings) }
        val lines = sequenceOf(RideLog.HEADER) + ride.samples.map(RideLog::encode) +
            ride.events.map(RideLog::encode) + readings.map(RideLog::encode)
        val back = RideLog.read(lines)
        assertEquals(readings, back.battery)
        assertEquals(8.0, RideSummary.of(back)!!.batteryPercentPerHour!!, 1e-9)
        assertNull(RideLog.decode("B;1;101;0"))
        assertNull(RideLog.decode("B;1;50;2"))
    }
}
