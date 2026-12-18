package io.github.ailnard.bikecomputer.core

import java.util.Locale

/** Art eines Abbiegehinweises (NAV-1). Die Anzeige wählt danach den Pfeil. */
enum class TurnType {
    STRAIGHT, SLIGHT_LEFT, LEFT, SHARP_LEFT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT,
    KEEP_LEFT, KEEP_RIGHT, EXIT_LEFT, EXIT_RIGHT, U_TURN, ROUNDABOUT, ARRIVE,
}

/**
 * Ein Abbiegehinweis an einem Punkt der Route (AP13.2).
 *
 * @param pointIndex Index in [GpxRoute.points], an dem abgebogen wird.
 * @param distM Strecke vom Start der Route bis dorthin in m.
 * @param exit Ausfahrt im Kreisverkehr ab 1, sonst `null`.
 * @param angleDeg Abbiegewinkel, negativ = links; `null` wenn unbekannt.
 * @param street Straßenname; BRouter liefert keinen, deshalb bisher immer `null`.
 */
data class TurnInstruction(
    val type: TurnType,
    val pointIndex: Int,
    val distM: Double,
    val exit: Int? = null,
    val angleDeg: Double? = null,
    val street: String? = null,
)

object TurnInstructions {
    /**
     * Wandelt die Rohhinweise von BRouter in eigene Hinweise und hängt „Ziel erreicht“ an.
     * Befehle ohne Bedeutung fürs Abbiegen (abseits der Route, Luftlinie) und unbekannte fallen weg.
     */
    fun fromBRouter(result: BRouterResult): List<TurnInstruction> {
        val points = result.route.points
        val turns = result.hints.sortedBy { it.index }.mapNotNull { h ->
            val type = typeOf(h.command) ?: return@mapNotNull null
            TurnInstruction(
                type = type,
                pointIndex = h.index,
                distM = points[h.index].distM,
                exit = if (type == TurnType.ROUNDABOUT && h.exit > 0) h.exit else null,
                angleDeg = h.angleDeg,
            )
        }
        return turns + TurnInstruction(TurnType.ARRIVE, points.lastIndex, points.last().distM)
    }

    /** Befehlsnummern aus BRouter (`Formatter.getJsonCommandIndex`, Locus-Stil). */
    fun typeOf(command: Int): TurnType? = when (command) {
        1 -> TurnType.STRAIGHT
        2 -> TurnType.LEFT
        3 -> TurnType.SLIGHT_LEFT
        4 -> TurnType.SHARP_LEFT
        5 -> TurnType.RIGHT
        6 -> TurnType.SLIGHT_RIGHT
        7 -> TurnType.SHARP_RIGHT
        8 -> TurnType.KEEP_LEFT
        9 -> TurnType.KEEP_RIGHT
        10, 11, 15 -> TurnType.U_TURN
        13, 14 -> TurnType.ROUNDABOUT
        17 -> TurnType.EXIT_LEFT
        18 -> TurnType.EXIT_RIGHT
        else -> null // 12 abseits der Route, 16 Luftlinie
    }

    private const val HEADER = "turns1"

    /**
     * Begleitdatei zur gespeicherten Route: Kopfzeile mit Punktzahl der Route, dann je Hinweis
     * `Art;Index;Strecke;Ausfahrt;Winkel;Straße` (leere Felder = `null`).
     */
    fun write(route: GpxRoute, turns: List<TurnInstruction>): String = buildString {
        append(HEADER).append(';').append(route.points.size).append('\n')
        for (t in turns) {
            append(t.type.name).append(';')
            append(t.pointIndex).append(';')
            append(String.format(Locale.ROOT, "%.1f", t.distM)).append(';')
            append(t.exit?.toString() ?: "").append(';')
            append(t.angleDeg?.let { String.format(Locale.ROOT, "%.0f", it) } ?: "").append(';')
            append(t.street?.replace(Regex("[;\\r\\n]"), " ") ?: "").append('\n')
        }
    }

    /**
     * Liest die Begleitdatei. Passt sie nicht zur Route (andere Punktzahl) oder ist sie kaputt,
     * kommt `null`: dann gilt die Route als ohne Hinweise.
     */
    fun read(route: GpxRoute, text: String): List<TurnInstruction>? {
        val lines = text.lines().filter { it.isNotEmpty() }
        val head = lines.firstOrNull()?.split(';') ?: return null
        if (head.size != 2 || head[0] != HEADER || head[1].toIntOrNull() != route.points.size) return null
        return lines.drop(1).map { line ->
            val f = line.split(';')
            if (f.size != 6) return null
            val type = TurnType.entries.firstOrNull { it.name == f[0] } ?: return null
            val index = f[1].toIntOrNull()?.takeIf { it in route.points.indices } ?: return null
            val dist = f[2].toDoubleOrNull() ?: return null
            TurnInstruction(
                type, index, dist,
                exit = f[3].ifEmpty { null }?.let { it.toIntOrNull() ?: return null },
                angleDeg = f[4].ifEmpty { null }?.let { it.toDoubleOrNull() ?: return null },
                street = f[5].ifEmpty { null },
            )
        }
    }
}
