package io.github.ailnard.bikecomputer.core

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Zielbereich um eine Zielleistung (TRN-2, TRN-3). Breite ±[TOLERANCE] der Zielleistung,
 * mindestens ±[MIN_HALF_WIDTH_W], damit niedrige Ziele (Erholung) nicht unfahrbar eng werden.
 * [ANNAHME]: ±5 %, mindestens ±10 W. Nach den ersten Einheiten anpassen.
 */
data class TargetBand(
    val targetW: Int,
    val lowW: Int,
    val highW: Int,
    /** Bewertete Größe; bei [Metric.HEART_RATE] sind die Grenzen in 1/min. */
    val metric: Metric = Metric.POWER,
) {
    enum class Metric { POWER, HEART_RATE }

    enum class Verdict(val label: String, val symbol: String) {
        /** Symbol zeigt, was zu tun ist: mehr treten. */
        LOW("zu niedrig", "▲"),
        IN("im Ziel", "●"),
        HIGH("zu hoch", "▼"),
    }

    /** Bewertung des Istwerts (Leistung oder Puls je nach [metric]), `null` ohne Messwert. */
    fun verdict(value: Double?): Verdict? = when {
        value == null -> null
        value < lowW -> Verdict.LOW
        value > highW -> Verdict.HIGH
        else -> Verdict.IN
    }

    companion object {
        const val TOLERANCE = 0.05
        const val MIN_HALF_WIDTH_W = 10

        fun around(targetW: Int): TargetBand {
            val half = max((targetW * TOLERANCE).roundToInt(), MIN_HALF_WIDTH_W)
            return TargetBand(targetW, (targetW - half).coerceAtLeast(0), targetW + half)
        }

        /** Pulsbereich (TRN-6): die Grenzen gelten so, wie sie eingegeben wurden. */
        fun heartRate(lowBpm: Int, highBpm: Int): TargetBand =
            TargetBand((lowBpm + highBpm) / 2, lowBpm, highBpm, Metric.HEART_RATE)

        /** Restzeit als „m:ss“, ab einer Stunde „h:mm:ss“. Angefangene Sekunden zählen voll. */
        fun formatRemaining(seconds: Double): String {
            val t = kotlin.math.ceil(seconds.coerceAtLeast(0.0)).toInt()
            return if (t >= 3600) "%d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60)
            else "%d:%02d".format(t / 60, t % 60)
        }
    }
}
