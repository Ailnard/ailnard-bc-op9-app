package io.github.ailnard.bikecomputer.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class RideConfig(
    /** REC-5: automatische Pause an/aus. */
    val autoPause: Boolean = true,
    /** REC-5: darunter pausieren. */
    val pauseBelowKmh: Double = 2.0,
    /** REC-5: darüber fortsetzen. */
    val resumeAboveKmh: Double = 4.0,
    /** Schlechtere GPS-Fixe werden für Distanz und GPS-Höhe ignoriert. */
    val maxAccuracyM: Double = 25.0,
    /** Schnellere Sprünge zwischen zwei Positionen sind GPS-Fehler. */
    val maxPlausibleKmh: Double = 100.0,
    /** Längere Lücken zwischen zwei Datenpunkten zählen nicht als Fahrzeit (z. B. App-Absturz). */
    val maxSampleGapMs: Long = 10_000,
    /** REC-6: Schwelle gegen Höhenrauschen. */
    val baroElevationThresholdM: Double = 2.0,
    val gpsElevationThresholdM: Double = 5.0,
    /** REC-6: Höhe vor der Schwelle gleitend mitteln (Anzahl Datenpunkte). */
    val baroSmoothingSamples: Int = 5,
    val gpsSmoothingSamples: Int = 10,
    /** Steigung über die letzten so vielen m Strecke. */
    val gradeWindowM: Double = 100.0,
    /** Darunter (z. B. kurz nach dem Start) gibt es keine Steigung. */
    val gradeMinM: Double = 50.0,
)

enum class RideState { IDLE, ACTIVE, MANUAL_PAUSE, AUTO_PAUSE, STOPPED }

data class LapStats(
    val index: Int,
    val startMs: Long,
    val endMs: Long?,
    val movingMs: Long,
    val distanceM: Double,
    val avgSpeedKmh: Double?,
    val avgPower: Double?,
    val normalizedPower: Double?,
)

/** Alles, was Anzeige und Export brauchen. Fehlende Werte sind `null`. */
data class RideStats(
    val state: RideState,
    val elapsedMs: Long,
    val movingMs: Long,
    val distanceM: Double,
    val speedKmh: Double?,
    val avgSpeedKmh: Double?,
    val maxSpeedKmh: Double?,
    val altitudeM: Double?,
    /** Steigung in %, aus geglätteter Höhe und gefahrener Strecke. */
    val gradePercent: Double?,
    val ascentM: Double,
    val descentM: Double,
    val heartRate: Int?,
    val cadence: Int?,
    val power: Int?,
    /** Anteil links in %, nur bei Leistungsmessern mit Links/Rechts. */
    val leftBalancePercent: Double?,
    val power3s: Double?,
    val power10s: Double?,
    val power30s: Double?,
    val avgPower: Double?,
    val normalizedPower: Double?,
    val lap: LapStats?,
    val laps: List<LapStats>,
    val pauses: List<Pause>,
)

/**
 * Rechnet aus Bedienereignissen und Datenpunkten (in zeitlicher Reihenfolge)
 * die Fahrtwerte.
 *
 * Regeln:
 * - Fahrzeit und Distanz zählen nur im Zustand ACTIVE. Manuelle und automatische Pause zählen nicht.
 * - Automatische Pause unter [RideConfig.pauseBelowKmh], weiter über [RideConfig.resumeAboveKmh].
 *   Fehlt das Tempo (kein GPS), bleibt der Zustand, wie er ist.
 * - Die letzte Position wird auch in Pausen nachgeführt. Nach einer Pause entsteht so kein Sprung.
 * - Leistungsschnitt und NP zählen echte Nullen mit, fehlende Werte (`null`) nicht.
 * - Höhenmeter: Höhe erst gleitend mitteln, dann mit Schwelle (Hysterese) zählen. Barometer hat
 *   Vorrang vor GPS. Beim Wechsel der Quelle beginnen Mittelung und Schwelle neu.
 */
class RideComputer(private val config: RideConfig = RideConfig()) {

    private var state = RideState.IDLE
    private var startMs: Long? = null
    private var stopMs: Long? = null
    private var lastTimeMs: Long? = null
    private var lastSample: Sample? = null

    private val total = Totals()

    /** Gewertete Distanz bisher in m (ohne Pausen), z. B. für den FIT-Export je Datenpunkt. */
    val distanceM: Double get() = total.distanceM
    private var lap = Totals()
    private var lapIndex = 0
    private var lapStartMs = 0L
    private val finishedLaps = mutableListOf<LapStats>()
    private val pauses = mutableListOf<Pause>()

    // Distanz
    private var lastPos: Sample? = null
    private var rejectedPositions = 0

    // Höhe
    private var elevationRef: Double? = null
    private var elevationFromBaro: Boolean? = null
    private val altitudeWindow = ArrayDeque<Double>()
    private var altitudeM: Double? = null

    // Steigung: Strecke auch in Pausen (Schieben), Paare aus (Strecke, Höhe)
    private var trackM = 0.0
    private val gradeWindow = ArrayDeque<Pair<Double, Double>>()

    // Gleitende Leistung: (Zeit, Leistung) der letzten 30 s
    private val powerWindow = ArrayDeque<Pair<Long, Int>>()

    fun onEvent(e: RideEvent) {
        when (e) {
            is RideEvent.Start -> if (state == RideState.IDLE) {
                state = RideState.ACTIVE
                startMs = e.timeMs
                lapStartMs = e.timeMs
                lastTimeMs = e.timeMs
            }
            is RideEvent.Pause -> when (state) {
                RideState.ACTIVE -> {
                    state = RideState.MANUAL_PAUSE
                    pauses += Pause(e.timeMs, null, Pause.Kind.MANUAL)
                }
                RideState.AUTO_PAUSE -> {
                    closePause(e.timeMs)
                    state = RideState.MANUAL_PAUSE
                    pauses += Pause(e.timeMs, null, Pause.Kind.MANUAL)
                }
                else -> Unit
            }
            is RideEvent.Resume -> if (state == RideState.MANUAL_PAUSE) {
                closePause(e.timeMs)
                state = RideState.ACTIVE
            }
            is RideEvent.Lap -> if (state != RideState.IDLE && state != RideState.STOPPED) {
                finishedLaps += lap.toLapStats(lapIndex, lapStartMs, e.timeMs)
                lap = Totals()
                lapIndex++
                lapStartMs = e.timeMs
            }
            is RideEvent.Stop -> if (state != RideState.IDLE && state != RideState.STOPPED) {
                closePause(e.timeMs)
                state = RideState.STOPPED
                stopMs = e.timeMs
            }
        }
    }

    fun onSample(s: Sample) {
        if (state == RideState.IDLE || state == RideState.STOPPED) return
        val prevTime = lastTimeMs
        if (prevTime != null && s.timeMs < prevTime) return // Datenpunkte nur vorwärts

        updateAutoPause(s)
        val active = state == RideState.ACTIVE

        // Zeit
        val dt = if (prevTime == null) 0L else (s.timeMs - prevTime).let { if (it > config.maxSampleGapMs) 0L else it }
        if (active) { total.movingMs += dt; lap.movingMs += dt }

        // Distanz
        val goodFix = s.hasPosition && (s.gpsAccuracyM == null || s.gpsAccuracyM <= config.maxAccuracyM)
        if (goodFix) {
            val prev = lastPos
            if (prev == null) {
                lastPos = s
            } else {
                val d = distanceM(prev.lat!!, prev.lon!!, s.lat!!, s.lon!!)
                val secs = (s.timeMs - prev.timeMs) / 1000.0
                val plausible = secs > 0 && d / secs * 3.6 <= config.maxPlausibleKmh
                if (plausible || rejectedPositions >= 3) {
                    if (plausible) trackM += d
                    if (plausible && active) { total.distanceM += d; lap.distanceM += d }
                    lastPos = s
                    rejectedPositions = 0
                } else {
                    rejectedPositions++
                }
            }
        }

        // Tempo
        val kmh = s.speedMps?.times(3.6)
        if (active && kmh != null && kmh <= config.maxPlausibleKmh) {
            total.maxSpeedKmh = maxOf(total.maxSpeedKmh ?: 0.0, kmh)
        }

        // Höhe
        updateElevation(s, goodFix, active)

        // Leistung
        while (powerWindow.isNotEmpty() && powerWindow.first().first <= s.timeMs - 30_000) powerWindow.removeFirst()
        if (s.power != null) {
            powerWindow.addLast(s.timeMs to s.power)
            if (active) { total.addPower(s.power); lap.addPower(s.power) }
        }

        lastTimeMs = s.timeMs
        lastSample = s
    }

    fun stats(nowMs: Long): RideStats {
        val start = startMs
        val end = stopMs ?: nowMs
        val last = lastSample
        val fresh = last != null && state != RideState.STOPPED
        val currentLap = if (start == null) null else lap.toLapStats(lapIndex, lapStartMs, stopMs)
        return RideStats(
            state = state,
            elapsedMs = if (start == null) 0 else end - start,
            movingMs = total.movingMs,
            distanceM = total.distanceM,
            speedKmh = if (state == RideState.ACTIVE || state == RideState.AUTO_PAUSE) last?.speedMps?.times(3.6) else null,
            avgSpeedKmh = total.avgSpeedKmh(),
            maxSpeedKmh = total.maxSpeedKmh,
            altitudeM = altitudeM,
            gradePercent = gradePercent(),
            ascentM = total.ascentM,
            descentM = total.descentM,
            heartRate = if (fresh) last?.heartRate else null,
            cadence = if (fresh) last?.cadence else null,
            power = if (fresh) last?.power else null,
            leftBalancePercent = if (fresh) last?.leftBalancePercent else null,
            power3s = rollingPower(3),
            power10s = rollingPower(10),
            power30s = rollingPower(30),
            avgPower = total.avgPower(),
            normalizedPower = total.normalizedPower(),
            lap = currentLap,
            laps = finishedLaps + listOfNotNull(currentLap),
            pauses = pauses.toList(),
        )
    }

    private fun updateAutoPause(s: Sample) {
        if (!config.autoPause) return
        val kmh = s.speedMps?.times(3.6) ?: return
        if (state == RideState.ACTIVE && kmh < config.pauseBelowKmh) {
            state = RideState.AUTO_PAUSE
            pauses += Pause(s.timeMs, null, Pause.Kind.AUTO)
        } else if (state == RideState.AUTO_PAUSE && kmh > config.resumeAboveKmh) {
            closePause(s.timeMs)
            state = RideState.ACTIVE
        }
    }

    private fun closePause(timeMs: Long) {
        val i = pauses.indexOfLast { it.endMs == null }
        if (i >= 0) pauses[i] = pauses[i].copy(endMs = timeMs)
    }

    private fun updateElevation(s: Sample, goodFix: Boolean, active: Boolean) {
        val (raw, baro) = when {
            s.baroAltitudeM != null -> s.baroAltitudeM to true
            s.gpsAltitudeM != null && goodFix -> s.gpsAltitudeM to false
            else -> return
        }
        if (baro != elevationFromBaro) {
            elevationFromBaro = baro
            altitudeWindow.clear()
            elevationRef = null
            gradeWindow.clear()
        }
        altitudeWindow.addLast(raw)
        val window = if (baro) config.baroSmoothingSamples else config.gpsSmoothingSamples
        while (altitudeWindow.size > window) altitudeWindow.removeFirst()
        val alt = altitudeWindow.average()
        altitudeM = alt
        gradeWindow.addLast(trackM to alt)
        while (gradeWindow.size > 1 && trackM - gradeWindow[1].first >= config.gradeWindowM) gradeWindow.removeFirst()
        if (altitudeWindow.size < window) return // erst mitteln, dann zählen
        val ref = elevationRef ?: run { elevationRef = alt; return }
        val threshold = if (baro) config.baroElevationThresholdM else config.gpsElevationThresholdM
        val diff = alt - ref
        if (diff >= threshold || diff <= -threshold) {
            if (active) {
                if (diff > 0) { total.ascentM += diff; lap.ascentM += diff } else { total.descentM -= diff; lap.descentM -= diff }
            }
            elevationRef = alt
        }
    }

    private fun gradePercent(): Double? {
        if (state == RideState.STOPPED) return null
        val (lastM, lastAlt) = gradeWindow.lastOrNull() ?: return null
        val (firstM, firstAlt) = gradeWindow.first()
        val span = lastM - firstM
        return if (span < config.gradeMinM) null else (lastAlt - firstAlt) / span * 100
    }

    private fun rollingPower(seconds: Int): Double? {
        val now = lastTimeMs ?: return null
        if (state == RideState.STOPPED) return null
        val values = powerWindow.filter { it.first > now - seconds * 1000L }.map { it.second }
        return if (values.isEmpty()) null else values.average()
    }

    /** Summen für die ganze Fahrt bzw. eine Runde. */
    private class Totals {
        var movingMs = 0L
        var distanceM = 0.0
        var maxSpeedKmh: Double? = null
        var ascentM = 0.0
        var descentM = 0.0
        private var powerSum = 0L
        private var powerCount = 0
        // NP: gleitender 30-Punkte-Schnitt, davon die 4. Potenz gemittelt
        private val npWindow = ArrayDeque<Int>()
        private var npWindowSum = 0L
        private var npFourthSum = 0.0
        private var npCount = 0

        fun addPower(w: Int) {
            powerSum += w
            powerCount++
            npWindow.addLast(w)
            npWindowSum += w
            if (npWindow.size > 30) npWindowSum -= npWindow.removeFirst()
            if (npWindow.size == 30) {
                npFourthSum += (npWindowSum / 30.0).pow(4)
                npCount++
            }
        }

        fun avgPower(): Double? = if (powerCount == 0) null else powerSum.toDouble() / powerCount
        fun normalizedPower(): Double? = if (npCount == 0) null else (npFourthSum / npCount).pow(0.25)
        fun avgSpeedKmh(): Double? = if (movingMs < 1000) null else distanceM / (movingMs / 1000.0) * 3.6

        fun toLapStats(index: Int, startMs: Long, endMs: Long?) = LapStats(
            index, startMs, endMs, movingMs, distanceM, avgSpeedKmh(), avgPower(), normalizedPower(),
        )
    }

    companion object {
        /** Berechnet eine gespeicherte Fahrt komplett. */
        fun compute(ride: Ride, config: RideConfig = RideConfig()): RideStats =
            replay(ride, config).stats(ride.endMs ?: ride.samples.lastOrNull()?.timeMs ?: 0)

        /**
         * Spielt eine gespeicherte Fahrt ein und gibt den Rechner im erreichten Zustand
         * zurück, z. B. um eine abgebrochene Fahrt live weiterzurechnen.
         */
        fun replay(
            ride: Ride,
            config: RideConfig = RideConfig(),
            afterSample: ((Sample, RideComputer) -> Unit)? = null,
        ): RideComputer {
            val c = RideComputer(config)
            val items = (ride.events.map { it.timeMs to it } + ride.samples.map { it.timeMs to it })
                // Bei gleicher Zeit: Ereignisse vor dem Datenpunkt, nur Stop danach.
                .sortedWith(compareBy({ it.first }, { item ->
                    when (item.second) { is RideEvent.Stop -> 2; is RideEvent -> 0; else -> 1 }
                }))
            for ((_, item) in items) when (item) {
                is RideEvent -> c.onEvent(item)
                is Sample -> { c.onSample(item); afterSample?.invoke(item, c) }
            }
            return c
        }

        /** Großkreisentfernung (Haversine) in m. */
        fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * r * atan2(sqrt(a), sqrt(1 - a))
        }
    }
}
