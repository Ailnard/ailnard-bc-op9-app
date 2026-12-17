package io.github.ailnard.bikecomputer.core

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Erzeugt abspielbare Fahrten für Tests und den Emulator: ein Datenpunkt pro
 * Sekunde mit GPS, Höhe, Puls, Leistung und Trittfrequenz, samt Rauschen und
 * Aussetzern. Gleicher Seed, gleiche Fahrt.
 */
object Simulator {

    enum class Sensor { GPS, HEART_RATE, POWER, CADENCE }

    sealed interface Step {
        /** [seconds] Sekunden mit Zieltempo, Steigung und Leistung. `null`-Leistung = Sensor liefert nichts. */
        data class Segment(
            val seconds: Int,
            val kmh: Double,
            val gradePct: Double = 0.0,
            val power: Int? = 200,
            val cadence: Int? = 88,
            val heartRate: Int = 140,
        ) : Step

        /** Bedienung: Pause, Fortsetzen oder Runde, eine halbe Sekunde nach dem letzten Datenpunkt. */
        data class Action(val event: (Long) -> RideEvent) : Step
    }

    /** Sensor [sensor] fällt von Sekunde [fromS] bis [toS] (ab Start, ausschließlich) aus. */
    data class Dropout(val sensor: Sensor, val fromS: Int, val toS: Int)

    data class Scenario(
        val steps: List<Step>,
        val dropouts: List<Dropout> = emptyList(),
        val withBarometer: Boolean = true,
        val seed: Int = 1,
    )

    /**
     * Beispielfahrt, 2805 s (ca. 47 Minuten):
     * Einrollen, Ampel (Auto-Pause), Runde, Anstieg 5 %, Abfahrt, Tunnel (GPS weg),
     * Kaffeepause (manuell), Runde, 4 Intervalle, Stopp.
     * Aussetzer: Puls 30 s, Leistung 15 s, Trittfrequenz 20 s, GPS 60 s.
     */
    val example = Scenario(
        steps = listOf(
            Step.Segment(120, 25.0, power = 170, heartRate = 125),
            Step.Segment(300, 28.0, power = 200, heartRate = 140),
            Step.Segment(10, 10.0, power = 0, cadence = 0, heartRate = 135), // bremsen
            Step.Segment(40, 0.0, power = 0, cadence = 0, heartRate = 115), // Ampel
            Step.Segment(10, 15.0, power = 350, heartRate = 130), // anfahren
            Step.Action { RideEvent.Lap(it) },
            Step.Segment(600, 14.0, gradePct = 5.0, power = 280, cadence = 78, heartRate = 162), // Anstieg
            Step.Segment(400, 36.0, gradePct = -3.5, power = 0, cadence = 0, heartRate = 130), // Abfahrt
            Step.Segment(600, 30.0, power = 210, heartRate = 145), // mit Tunnel
            Step.Segment(5, 0.0, power = 0, cadence = 0, heartRate = 120),
            Step.Action { RideEvent.Pause(it) },
            Step.Segment(120, 0.0, power = null, cadence = null, heartRate = 100), // Kaffee, Pedale schlafen
            Step.Action { RideEvent.Resume(it) },
            Step.Action { RideEvent.Lap(it) },
            *Array(4) {
                listOf(
                    Step.Segment(60, 35.0, power = 400, cadence = 100, heartRate = 170),
                    Step.Segment(60, 25.0, power = 120, cadence = 85, heartRate = 140),
                )
            }.flatMap { it }.toTypedArray(),
            Step.Segment(120, 22.0, power = 140, heartRate = 130),
        ),
        dropouts = listOf(
            Dropout(Sensor.HEART_RATE, 200, 230),
            Dropout(Sensor.POWER, 900, 915),
            Dropout(Sensor.CADENCE, 950, 970),
            Dropout(Sensor.GPS, 1500, 1560),
        ),
    )

    /** Die Schritte von [scenario] mehrfach hintereinander, z. B. für einen Dauerlauf. Aussetzer nur im ersten Durchgang. */
    fun repeated(times: Int, scenario: Scenario = example): Scenario =
        scenario.copy(steps = List(times) { scenario.steps }.flatten())

    fun generate(scenario: Scenario = example, startMs: Long = 1_700_000_000_000L): Ride {
        val rnd = Random(scenario.seed)
        val samples = mutableListOf<Sample>()
        val events = mutableListOf<RideEvent>(RideEvent.Start(startMs))
        var lat = 48.137
        var lon = 11.575
        var heading = 0.6 // rad, grob Nordost
        var altitude = 520.0
        var hr = 100.0
        var second = 0

        fun down(sensor: Sensor) = scenario.dropouts.any { it.sensor == sensor && second >= it.fromS && second < it.toS }

        for (step in scenario.steps) when (step) {
            // Ein Tastendruck liegt zwischen zwei Datenpunkten, nicht auf einem.
            is Step.Action -> events += step.event(startMs + second * 1000L + 500)
            is Step.Segment -> repeat(step.seconds) {
                second++
                val t = startMs + second * 1000L
                // Fahren: bei Stillstand nur leichtes GPS-Zittern.
                val kmh = if (step.kmh == 0.0) rnd.nextDouble(0.0, 1.0) else step.kmh + rnd.nextDouble(-0.5, 0.5)
                val mps = if (step.kmh == 0.0) 0.0 else kmh / 3.6
                heading += rnd.nextDouble(-0.02, 0.02)
                lat += mps * cos(heading) / 111_195.0
                lon += mps * kotlin.math.sin(heading) / (111_195.0 * cos(Math.toRadians(lat)))
                altitude += mps * step.gradePct / 100.0
                hr += (step.heartRate - hr) / 15.0 // Puls folgt träge

                val gps = !down(Sensor.GPS)
                samples += Sample(
                    timeMs = t,
                    lat = if (gps) lat + rnd.nextDouble(-1.0, 1.0) / 111_195.0 else null,
                    lon = if (gps) lon else null,
                    gpsAccuracyM = if (gps) rnd.nextDouble(3.0, 8.0) else null,
                    speedMps = if (gps) kmh / 3.6 else null,
                    gpsAltitudeM = if (gps) altitude + rnd.nextDouble(-4.0, 4.0) else null,
                    baroAltitudeM = if (scenario.withBarometer) altitude + rnd.nextDouble(-0.3, 0.3) else null,
                    heartRate = if (down(Sensor.HEART_RATE)) null else (hr + rnd.nextDouble(-2.0, 2.0)).roundToInt(),
                    power = if (down(Sensor.POWER) || step.power == null) null
                    else if (step.power == 0) 0 else (step.power + rnd.nextDouble(-15.0, 15.0)).roundToInt(),
                    cadence = if (down(Sensor.CADENCE) || step.cadence == null) null
                    else if (step.cadence == 0) 0 else (step.cadence + rnd.nextDouble(-3.0, 3.0)).roundToInt(),
                )
            }
        }
        events += RideEvent.Stop(startMs + second * 1000L)
        return Ride(samples, events)
    }
}
