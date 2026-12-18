package io.github.ailnard.bikecomputer.core

import java.util.Locale
import kotlin.math.roundToInt

/** Texte der Hinweisleiste (AP14.2, NAV-1). */
object TurnText {
    /** Entfernung zum Abbiegen: unter 100 m auf 10 m, unter 1 km auf 50 m, darüber in km mit einer Stelle. */
    fun distance(m: Double): String = when {
        m < 100 -> "${((m / 10).roundToInt() * 10)} m"
        m < 975 -> "${((m / 50).roundToInt() * 50)} m"
        else -> String.format(Locale.GERMANY, "%.1f km", m / 1000)
    }

    fun label(turn: TurnInstruction): String {
        val base = when (turn.type) {
            TurnType.STRAIGHT -> "Geradeaus"
            TurnType.SLIGHT_LEFT -> "Leicht links"
            TurnType.LEFT -> "Links abbiegen"
            TurnType.SHARP_LEFT -> "Scharf links"
            TurnType.SLIGHT_RIGHT -> "Leicht rechts"
            TurnType.RIGHT -> "Rechts abbiegen"
            TurnType.SHARP_RIGHT -> "Scharf rechts"
            TurnType.KEEP_LEFT -> "Links halten"
            TurnType.KEEP_RIGHT -> "Rechts halten"
            TurnType.EXIT_LEFT -> "Links ausfahren"
            TurnType.EXIT_RIGHT -> "Rechts ausfahren"
            TurnType.U_TURN -> "Wenden"
            TurnType.ROUNDABOUT -> turn.exit?.let { "Kreisverkehr, $it. Ausfahrt" } ?: "Kreisverkehr"
            TurnType.ARRIVE -> "Ziel"
        }
        return turn.street?.let { "$base · $it" } ?: base
    }

    /** Richtung des Pfeils in Grad, 0 = geradeaus, positiv = rechts; `null` für Wenden, Kreisverkehr und Ziel. */
    fun arrowAngle(type: TurnType): Double? = when (type) {
        TurnType.STRAIGHT -> 0.0
        TurnType.SLIGHT_LEFT, TurnType.EXIT_LEFT -> -45.0
        TurnType.LEFT -> -90.0
        TurnType.SHARP_LEFT -> -135.0
        TurnType.SLIGHT_RIGHT, TurnType.EXIT_RIGHT -> 45.0
        TurnType.RIGHT -> 90.0
        TurnType.SHARP_RIGHT -> 135.0
        TurnType.KEEP_LEFT -> -25.0
        TurnType.KEEP_RIGHT -> 25.0
        TurnType.U_TURN, TurnType.ROUNDABOUT, TurnType.ARRIVE -> null
    }
}
