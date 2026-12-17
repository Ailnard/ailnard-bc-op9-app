package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatorTest {

    private val ride = Simulator.generate()
    private val start = ride.startMs!!
    private val stats = RideComputer.compute(ride)

    private fun sampleAt(second: Int) = ride.samples.first { it.timeMs == start + second * 1000L }

    @Test
    fun onePointPerSecond() {
        assertEquals(2805, ride.samples.size)
        assertTrue(ride.samples.zipWithNext().all { (a, b) -> b.timeMs - a.timeMs == 1000L })
        assertEquals(2_805_000, stats.elapsedMs)
    }

    @Test
    fun sameSeedSameRide() {
        assertEquals(ride, Simulator.generate())
        assertNotEquals(ride, Simulator.generate(Simulator.example.copy(seed = 2)))
    }

    @Test
    fun distanceAndMovingTimeMatchTheScript() {
        // Soll aus dem Skript: Summe Tempo × Dauer aller gefahrenen Abschnitte.
        val expectedM = (120 * 25 + 300 * 28 + 10 * 10 + 10 * 15 + 600 * 14 + 400 * 36 + 600 * 30 +
            4 * (60 * 35 + 60 * 25) + 120 * 22) / 3.6
        assertEquals(expectedM, stats.distanceM, expectedM * 0.02) // Abnahme M1: 2 %
        // Stillstand: 40 s Ampel + 5 s vor der Kaffeepause + 120 s Kaffee
        assertEquals(2_805_000.0 - 165_000.0, stats.movingMs.toDouble(), 3_000.0)
    }

    @Test
    fun pausesAreDetected() {
        val auto = stats.pauses.filter { it.kind == Pause.Kind.AUTO }
        val manual = stats.pauses.filter { it.kind == Pause.Kind.MANUAL }
        assertEquals("Ampel und Halt vor dem Kaffee", 2, auto.size)
        assertEquals(1, manual.size)
        assertEquals(40_000.0, auto[0].durationMs(0).toDouble(), 2_000.0)
        assertEquals(120_000L, manual[0].durationMs(0))
        assertEquals(3, stats.laps.size)
    }

    @Test
    fun dropoutsAreNullNeverZero() {
        assertNull(sampleAt(215).heartRate)
        assertNull(sampleAt(905).power)
        assertNull(sampleAt(960).cadence)
        sampleAt(1530).let { assertNull(it.lat); assertNull(it.speedMps); assertNull(it.gpsAltitudeM) }
        // Außerhalb der Aussetzer sind die Werte da
        assertTrue(sampleAt(240).heartRate!! > 0)
        assertTrue(sampleAt(920).power!! > 0)
        // Echte Nullen beim Rollen bleiben 0
        assertEquals(0, sampleAt(1100).power)
    }

    @Test
    fun elevationFromBarometer() {
        val climb = 600 * 14 / 3.6 * 0.05
        val descent = 400 * 36 / 3.6 * 0.035
        assertEquals(climb, stats.ascentM, climb * 0.1)
        assertEquals(descent, stats.descentM, descent * 0.1)
    }

    @Test
    fun elevationFromGpsOnly() {
        val s = RideComputer.compute(Simulator.generate(Simulator.example.copy(withBarometer = false)))
        val climb = 600 * 14 / 3.6 * 0.05
        assertEquals(climb, s.ascentM, climb * 0.2)
    }

    @Test
    fun intervalsRaiseNormalizedPower() {
        val intervals = stats.laps[2]
        assertEquals((4 * (60 * 400 + 60 * 120) + 120 * 140) / 600.0, intervals.avgPower!!, 3.0)
        assertTrue(intervals.normalizedPower!! > intervals.avgPower!!)
        assertTrue(stats.normalizedPower!! > stats.avgPower!!)
    }
}
