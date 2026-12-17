package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideComputerTest {

    private val t0 = 1_700_000_000_000L
    private val degPerMeterLat = 1 / 111_195.0

    /**
     * Baut eine Fahrt Sekunde für Sekunde nach Norden.
     * Die Strecke vom Start bis zum ersten Fix ist unbekannt: n Datenpunkte ergeben n-1 Abschnitte.
     */
    private inner class Rider(private val c: RideComputer = RideComputer()) {
        var t = t0
        var lat = 48.0

        init { c.onEvent(RideEvent.Start(t)) }

        fun ride(
            seconds: Int,
            kmh: Double,
            power: Int? = 200,
            hr: Int? = 140,
            position: Boolean = true,
            baro: ((Int) -> Double)? = null,
            gpsAlt: ((Int) -> Double)? = null,
        ) {
            repeat(seconds) { i ->
                t += 1000
                lat += kmh / 3.6 * degPerMeterLat
                c.onSample(
                    Sample(
                        timeMs = t,
                        lat = if (position) lat else null,
                        lon = if (position) 11.5 else null,
                        gpsAccuracyM = if (position) 5.0 else null,
                        speedMps = if (position) kmh / 3.6 else null,
                        gpsAltitudeM = gpsAlt?.invoke(i),
                        baroAltitudeM = baro?.invoke(i),
                        heartRate = hr,
                        power = power,
                        cadence = if (power == null) null else 85,
                    )
                )
            }
        }

        fun event(e: (Long) -> RideEvent) = c.onEvent(e(t))
        fun stats() = c.stats(t)
    }

    @Test
    fun distanceAverageAndMovingTime() {
        val r = Rider()
        r.ride(600, 30.0) // 10 min mit 30 km/h = 5 km
        val s = r.stats()
        assertEquals(5_000.0 - 50.0 / 6, s.distanceM, 1.0)
        assertEquals(600_000, s.movingMs)
        assertEquals(30.0, s.avgSpeedKmh!!, 0.1) // 1. Sekunde zählt als Zeit, aber ohne Distanz
        assertEquals(30.0, s.maxSpeedKmh!!, 0.01)
        assertEquals(RideState.ACTIVE, s.state)
    }

    @Test
    fun autoPauseUsesHysteresis() {
        val r = Rider()
        r.ride(60, 20.0)
        r.ride(5, 3.0) // 3 km/h: über 2, also noch keine Pause
        assertEquals(RideState.ACTIVE, r.stats().state)
        r.ride(30, 1.0) // Ampel
        assertEquals(RideState.AUTO_PAUSE, r.stats().state)
        val moving = r.stats().movingMs
        r.ride(5, 3.5) // langsam anrollen: unter 4, Pause bleibt
        assertEquals(RideState.AUTO_PAUSE, r.stats().state)
        assertEquals(moving, r.stats().movingMs)
        r.ride(10, 15.0)
        val s = r.stats()
        assertEquals(RideState.ACTIVE, s.state)
        assertEquals(1, s.pauses.size)
        assertEquals(Pause.Kind.AUTO, s.pauses[0].kind)
        assertEquals(t0 + 66_000, s.pauses[0].startMs)
        assertTrue(s.elapsedMs > s.movingMs)
    }

    @Test
    fun autoPauseCanBeSwitchedOff() {
        val r = Rider(RideComputer(RideConfig(autoPause = false)))
        r.ride(30, 1.0)
        assertEquals(RideState.ACTIVE, r.stats().state)
        assertEquals(30_000, r.stats().movingMs)
    }

    @Test
    fun manualPauseCountsNeitherTimeNorDistance() {
        val r = Rider()
        r.ride(60, 36.0) // 600 m
        r.event { RideEvent.Pause(it) }
        r.ride(60, 36.0) // geschoben während Pause
        r.event { RideEvent.Resume(it) }
        r.ride(60, 36.0)
        val s = r.stats()
        assertEquals(1_190.0, s.distanceM, 1.0) // kein Sprung über die Pausenstrecke
        assertEquals(120_000, s.movingMs)
        assertEquals(Pause.Kind.MANUAL, s.pauses.single().kind)
    }

    @Test
    fun gpsDropoutKeepsDistanceAndTime() {
        val r = Rider()
        r.ride(60, 36.0)
        r.ride(20, 36.0, position = false) // Tunnel: kein Fix, kein Tempo
        assertEquals(RideState.ACTIVE, r.stats().state) // Zustand bleibt ohne Tempo
        r.ride(60, 36.0)
        val s = r.stats()
        assertEquals(1_390.0, s.distanceM, 1.0) // Tunnelstrecke wird nach dem Fix nachgetragen
        assertEquals(140_000, s.movingMs)
    }

    @Test
    fun badAccuracyAndJumpsAreIgnored() {
        val c = RideComputer()
        c.onEvent(RideEvent.Start(t0))
        c.onSample(Sample(t0 + 1000, 48.0, 11.5, 5.0, 5.0))
        c.onSample(Sample(t0 + 2000, 48.1, 11.5, 80.0, 5.0)) // ungenau
        c.onSample(Sample(t0 + 3000, 48.1, 11.5, 5.0, 5.0)) // 11 km in 2 s
        assertEquals(0.0, c.stats(t0 + 3000).distanceM, 0.0)
    }

    @Test
    fun longSampleGapDoesNotCountAsRidingTime() {
        val c = RideComputer()
        c.onEvent(RideEvent.Start(t0))
        c.onSample(Sample(t0 + 1000, speedMps = 8.0))
        c.onSample(Sample(t0 + 2000, speedMps = 8.0))
        c.onSample(Sample(t0 + 62_000, speedMps = 8.0)) // App war 60 s weg
        assertEquals(2000, c.stats(t0 + 62_000).movingMs) // 2 × 1 s, die 60-s-Lücke nicht
    }

    @Test
    fun missingSensorValuesAreNullNotZero() {
        val r = Rider()
        r.ride(10, 25.0, power = 300)
        r.ride(10, 25.0, power = null, hr = null) // Aussetzer
        val s = r.stats()
        assertNull(s.power)
        assertNull(s.heartRate)
        assertNull(s.cadence)
        assertNull(s.power3s) // letzte 3 s nur Lücken
        assertEquals(300.0, s.avgPower!!, 0.0) // Lücken drücken den Schnitt nicht
        assertEquals(300.0, s.power30s!!, 0.0)
    }

    @Test
    fun realZerosCountInAveragePower() {
        val r = Rider()
        r.ride(10, 30.0, power = 300)
        r.ride(10, 30.0, power = 0) // rollen lassen
        assertEquals(150.0, r.stats().avgPower!!, 0.0)
        assertEquals(0.0, r.stats().power3s!!, 0.0)
    }

    @Test
    fun rollingPowerWindows() {
        val r = Rider()
        r.ride(27, 30.0, power = 100)
        r.ride(3, 30.0, power = 400)
        val s = r.stats()
        assertEquals(400.0, s.power3s!!, 0.0)
        assertEquals((7 * 100 + 3 * 400) / 10.0, s.power10s!!, 0.0)
        assertEquals((27 * 100 + 3 * 400) / 30.0, s.power30s!!, 0.0)
    }

    @Test
    fun normalizedPower() {
        val r = Rider(RideComputer(RideConfig(autoPause = false)))
        r.ride(29, 30.0, power = 250)
        assertNull(r.stats().normalizedPower) // erst ab 30 Werten
        r.ride(600, 30.0, power = 250)
        assertEquals(250.0, r.stats().normalizedPower!!, 0.01) // konstant: NP = Schnitt

        val v = Rider(RideComputer(RideConfig(autoPause = false)))
        repeat(20) { v.ride(60, 30.0, power = 400); v.ride(60, 30.0, power = 100) }
        val s = v.stats()
        assertEquals(250.0, s.avgPower!!, 0.01)
        assertTrue("NP ${s.normalizedPower} > Schnitt bei Intervallen", s.normalizedPower!! > 300)
    }

    @Test
    fun lapsHaveOwnValues() {
        val r = Rider()
        r.ride(60, 36.0, power = 200)
        r.event { RideEvent.Lap(it) }
        r.ride(30, 36.0, power = 300)
        val s = r.stats()
        assertEquals(2, s.laps.size)
        assertEquals(200.0, s.laps[0].avgPower!!, 0.0)
        assertEquals(590.0, s.laps[0].distanceM, 1.0)
        assertEquals(1, s.lap!!.index)
        assertEquals(300.0, s.lap!!.avgPower!!, 0.0)
        assertEquals(30_000, s.lap!!.movingMs)
        assertEquals(200.0 * 2 / 3 + 100.0, s.avgPower!!, 0.01)
    }

    @Test
    fun elevationFromGpsWithThreshold() {
        val r = Rider()
        // 20 m Anstieg mit ±3 m Rauschen
        r.ride(200, 15.0, gpsAlt = { i -> 500.0 + i * 0.1 + if (i % 2 == 0) 3.0 else -3.0 })
        val s = r.stats()
        assertTrue("Anstieg ${s.ascentM}", s.ascentM in 14.0..26.0)
        assertTrue("Abstieg ${s.descentM}", s.descentM < 6.0)
    }

    @Test
    fun barometerHasPriorityOverGps() {
        val r = Rider()
        // GPS rauscht um ±8 m, Barometer steigt sauber um 10 m.
        r.ride(100, 15.0, baro = { i -> 500.0 + i * 0.1 }, gpsAlt = { i -> 500.0 + if (i % 2 == 0) 8.0 else -8.0 })
        val s = r.stats()
        assertEquals(10.0, s.ascentM, 2.1)
        assertEquals(0.0, s.descentM, 0.0)
        assertEquals(509.7, s.altitudeM!!, 0.01) // Mittel der letzten 5 Werte
    }

    @Test
    fun computeWholeRide() {
        val samples = (1..120).map { i ->
            Sample(t0 + i * 1000L, 48.0 + i * 10 * degPerMeterLat, 11.5, 4.0, 10.0, power = 220)
        }
        val ride = Ride(samples, listOf(RideEvent.Start(t0), RideEvent.Lap(t0 + 60_000), RideEvent.Stop(t0 + 120_000)))
        val s = RideComputer.compute(ride)
        assertEquals(RideState.STOPPED, s.state)
        assertEquals(1_190.0, s.distanceM, 3.0)
        assertEquals(120_000, s.elapsedMs)
        assertEquals(2, s.laps.size)
        assertNull(s.speedKmh)
        assertNull(s.power3s)
    }

    @Test
    fun replayThenContinueMatchesFullComputation() {
        val ride = Simulator.generate()
        val cut = ride.samples.size / 2
        val cutMs = ride.samples[cut].timeMs
        val first = Ride(ride.samples.take(cut), ride.events.filter { it.timeMs < cutMs })
        val c = RideComputer.replay(first)
        // Rest live nachreichen, in derselben Reihenfolge wie compute (Ereignis vor Datenpunkt, Stop danach)
        val rest = (ride.events.filter { it.timeMs >= cutMs }.map { it.timeMs to it } +
            ride.samples.drop(cut).map { it.timeMs to it })
            .sortedWith(compareBy({ it.first }, { item ->
                when (item.second) { is RideEvent.Stop -> 2; is RideEvent -> 0; else -> 1 }
            }))
        for ((_, item) in rest) when (item) {
            is RideEvent -> c.onEvent(item)
            is Sample -> c.onSample(item)
        }
        val expected = RideComputer.compute(ride)
        val actual = c.stats(ride.endMs!!)
        assertEquals(expected.distanceM, actual.distanceM, 1e-6)
        assertEquals(expected.movingMs, actual.movingMs)
        assertEquals(expected.laps.size, actual.laps.size)
    }

    @Test
    fun gradeFromAltitudeOverDistance() {
        val r = Rider()
        var alt = 500.0
        r.ride(8, 18.0, baro = { alt += 0.5; alt }) // 5 m/s, 0,5 m/s Anstieg = 10 %
        assertNull(r.stats().gradePercent) // noch keine 50 m
        r.ride(40, 18.0, baro = { alt += 0.5; alt })
        assertEquals(10.0, r.stats().gradePercent!!, 0.5)
        r.ride(40, 18.0, baro = { alt }) // eben, Fenster 100 m = 20 s
        assertEquals(0.0, r.stats().gradePercent!!, 0.5)
        r.ride(40, 18.0, baro = { alt -= 0.25; alt })
        assertEquals(-5.0, r.stats().gradePercent!!, 0.5)
    }

    @Test
    fun gradeMissingWithoutAltitude() {
        val r = Rider()
        r.ride(60, 18.0)
        assertNull(r.stats().gradePercent)
    }
}
