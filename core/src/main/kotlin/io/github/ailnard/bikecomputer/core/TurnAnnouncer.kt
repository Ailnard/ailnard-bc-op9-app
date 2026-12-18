package io.github.ailnard.bikecomputer.core

import kotlin.math.max

/** Der nächste Abbiegehinweis und die Strecke bis dorthin (NAV-1). */
data class NextTurn(val turn: TurnInstruction, val distanceM: Double)

/**
 * Wählt den nächsten Abbiegehinweis und entscheidet, wann er angesagt wird (AP14.1, NAV-1).
 *
 * Zwei Stufen je Hinweis, jede höchstens einmal: [Stage.PREPARE] etwa [PREPARE_S] Sekunden vorher,
 * [Stage.NOW] etwa [NOW_S] Sekunden vorher. Bei 25 km/h sind das gut 200 m und 50 m (Lastenheft).
 * Ohne Tempo gelten diese 25 km/h. Abseits der Route wird nichts angesagt.
 */
class TurnAnnouncer(turns: List<TurnInstruction>) {
    enum class Stage { PREPARE, NOW }

    data class Update(val next: NextTurn?, val announce: Stage?)

    private val turns = turns.sortedBy { it.distM }
    private var index = 0
    /** Höchste bereits angesagte Stufe für [index]. */
    private var announced: Stage? = null
    private var lastAlong: Double? = null

    /**
     * @param alongM Position auf der Route aus dem [RouteMatcher], `null` ohne Position.
     * @param speedMps Tempo, `null` wenn unbekannt.
     * @param onRoute `false`, solange die Abweichungswarnung steht.
     */
    fun update(alongM: Double?, speedMps: Double?, onRoute: Boolean): Update {
        if (alongM == null || !onRoute) return Update(null, null)
        val last = lastAlong
        if (last != null && alongM < last - REWIND_M) {
            // Deutlich zurück (Einstieg an anderer Stelle): Suche von vorn, Ansagen neu.
            index = 0
            announced = null
        }
        lastAlong = alongM
        while (index < turns.size && alongM >= turns[index].distM + PASSED_M) {
            index++
            announced = null
        }
        val turn = turns.getOrNull(index) ?: return Update(null, null)
        val dist = max(0.0, turn.distM - alongM)
        val v = speedMps?.takeIf { it > 0.5 } ?: DEFAULT_SPEED_MPS
        val nowM = max(NOW_MIN_M, v * NOW_S)
        val prepareM = max(PREPARE_MIN_M, v * PREPARE_S)
        val stage = when {
            dist <= nowM -> Stage.NOW
            dist <= prepareM && turn.type != TurnType.ARRIVE -> Stage.PREPARE
            else -> null
        }
        val announce = if (stage != null && (announced == null || stage > announced!!)) stage else null
        if (announce != null) announced = announce
        return Update(NextTurn(turn, dist), announce)
    }

    companion object {
        /** [ANNAHME]: Vorankündigung 30 s vorher, mindestens 50 m. */
        const val PREPARE_S = 30.0
        const val PREPARE_MIN_M = 50.0

        /** [ANNAHME]: Ansage 8 s vorher, mindestens 20 m. */
        const val NOW_S = 8.0
        const val NOW_MIN_M = 20.0

        const val DEFAULT_SPEED_MPS = 25 / 3.6

        /** So weit hinter dem Abbiegepunkt gilt der Hinweis als erledigt (GPS-Ungenauigkeit). */
        const val PASSED_M = 10.0

        const val REWIND_M = 100.0
    }
}
