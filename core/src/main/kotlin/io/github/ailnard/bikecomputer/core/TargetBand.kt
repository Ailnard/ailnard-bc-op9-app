package io.github.ailnard.bikecomputer.core

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Zielbereich um eine Zielleistung (TRN-2, TRN-3). Breite ±[TOLERANCE] der Zielleistung,
 * mindestens ±[MIN_HALF_WIDTH_W], damit niedrige Ziele (Erholung) nicht unfahrbar eng werden.
 * [ANNAHME]: ±5 %, mindestens ±10 W. Nach den ersten Einheiten anpassen.
 */
data class TargetBand(val targetW: Int, val lowW: Int, val highW: Int) {

    enum class Verdict(val label: String, val symbol: String) {
        /** Symbol zeigt, was zu tun ist: mehr treten. */
        LOW("zu niedrig", "▲"),
        IN("im Ziel", "●"),
        HIGH("zu hoch", "▼"),
    }

    /** Bewertung der Ist-Leistung, `null` ohne Messwert. */
    fun verdict(powerW: Double?): Verdict? = when {
        powerW == null -> null
        powerW < lowW -> Verdict.LOW
        powerW > highW -> Verdict.HIGH
        else -> Verdict.IN
    }

    companion object {
        const val TOLERANCE = 0.05
        const val MIN_HALF_WIDTH_W = 10

        fun around(targetW: Int): TargetBand {
            val half = max((targetW * TOLERANCE).roundToInt(), MIN_HALF_WIDTH_W)
            return TargetBand(targetW, (targetW - half).coerceAtLeast(0), targetW + half)
        }

        /** Restzeit als „m:ss“, ab einer Stunde „h:mm:ss“. Angefangene Sekunden zählen voll. */
        fun formatRemaining(seconds: Double): String {
            val t = kotlin.math.ceil(seconds.coerceAtLeast(0.0)).toInt()
            return if (t >= 3600) "%d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60)
            else "%d:%02d".format(t / 60, t % 60)
        }
    }
}
