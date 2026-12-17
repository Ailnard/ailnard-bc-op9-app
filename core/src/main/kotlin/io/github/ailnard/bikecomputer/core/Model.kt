package io.github.ailnard.bikecomputer.core

/**
 * Ein Datenpunkt pro Sekunde (REC-2).
 *
 * Jeder Messwert ist `null`, wenn er fehlt (kein Fix, Sensor aus, Aussetzer).
 * Fehlende Werte werden nie als 0 gespeichert. Eine echte 0 (z. B. Leistung
 * beim Rollen) ist dagegen ein gültiger Messwert.
 */
data class Sample(
    /** Zeitpunkt in ms seit 1970 (UTC). */
    val timeMs: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    /** Horizontale GPS-Genauigkeit in m. */
    val gpsAccuracyM: Double? = null,
    /** Geschwindigkeit laut GPS in m/s. */
    val speedMps: Double? = null,
    val gpsAltitudeM: Double? = null,
    /** Höhe aus dem Luftdrucksensor in m, falls das Handy einen hat. */
    val baroAltitudeM: Double? = null,
    /** Puls in 1/min. */
    val heartRate: Int? = null,
    /** Leistung in W. */
    val power: Int? = null,
    /** Trittfrequenz in 1/min. */
    val cadence: Int? = null,
    /** Anteil des linken Beins an der Leistung in %, nur bei Leistungsmessern mit Links/Rechts (SEN-6). */
    val leftBalancePercent: Double? = null,
) {
    val hasPosition: Boolean get() = lat != null && lon != null
}

/** Bedienereignisse während einer Fahrt (REC-1). Automatische Pausen werden berechnet, nicht gespeichert. */
sealed interface RideEvent {
    val timeMs: Long

    data class Start(override val timeMs: Long) : RideEvent
    data class Pause(override val timeMs: Long) : RideEvent
    data class Resume(override val timeMs: Long) : RideEvent
    data class Lap(override val timeMs: Long) : RideEvent
    data class Stop(override val timeMs: Long) : RideEvent
}

/** Akkustand des Handys, protokolliert bei jeder Änderung (AKK-5). */
data class BatteryReading(val timeMs: Long, val percent: Int, val charging: Boolean)

/** Zeitraum ohne Wertung von Fahrzeit und Distanz. [endMs] ist `null`, solange die Pause läuft. */
data class Pause(val startMs: Long, val endMs: Long?, val kind: Kind) {
    enum class Kind { MANUAL, AUTO }

    fun durationMs(nowMs: Long): Long = (endMs ?: nowMs) - startMs
}

/** Eine Runde. Die erste beginnt mit dem Start, jede weitere mit einem Rundendruck. */
data class Lap(val index: Int, val startMs: Long, val endMs: Long?)

/**
 * Eine Fahrt, so wie sie im Protokoll steht: Datenpunkte und Bedienereignisse
 * in zeitlicher Reihenfolge. Alles Weitere (Distanz, Pausen, Runden-Werte)
 * berechnet [RideComputer] daraus.
 */
data class Ride(
    val samples: List<Sample>,
    val events: List<RideEvent>,
    val battery: List<BatteryReading> = emptyList(),
) {
    val startMs: Long? get() = events.firstOrNull { it is RideEvent.Start }?.timeMs
    val endMs: Long? get() = events.lastOrNull { it is RideEvent.Stop }?.timeMs

    /** Runden aus den Ereignissen. Leer, solange die Fahrt nicht gestartet ist. */
    val laps: List<Lap>
        get() {
            val start = startMs ?: return emptyList()
            val bounds = listOf(start) + events.filterIsInstance<RideEvent.Lap>().map { it.timeMs }
            return bounds.mapIndexed { i, s -> Lap(i, s, bounds.getOrNull(i + 1) ?: endMs) }
        }

    /** Manuelle Pausen aus den Ereignissen. */
    val manualPauses: List<Pause>
        get() {
            val result = mutableListOf<Pause>()
            var open: Long? = null
            for (e in events) when (e) {
                is RideEvent.Pause -> if (open == null) open = e.timeMs
                is RideEvent.Resume -> open?.let { result += Pause(it, e.timeMs, Pause.Kind.MANUAL); open = null }
                is RideEvent.Stop -> open?.let { result += Pause(it, e.timeMs, Pause.Kind.MANUAL); open = null }
                else -> Unit
            }
            open?.let { result += Pause(it, null, Pause.Kind.MANUAL) }
            return result
        }
}
