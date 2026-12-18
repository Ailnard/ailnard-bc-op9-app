package io.github.ailnard.bikecomputer.core

import kotlin.math.abs

/** Ergebnis von [TurnTransfer]: Hinweise auf der GPX-Linie und die Abschnitte, die BRouter anders gelegt hat. */
data class TurnTransferResult(
    /** Hinweise nach Strecke sortiert, ohne „Ziel erreicht“. */
    val turns: List<TurnInstruction>,
    /** Strecken-Abschnitte der GPX (von, bis in m), auf denen BRouter nicht der GPX folgt. */
    val uncovered: List<ClosedFloatingPointRange<Double>>,
)

/**
 * Überträgt die Hinweise einer BRouter-Route auf die importierte GPX-Linie (AP13.3b, NAV-2).
 * Angezeigt und abgeglichen wird weiter die GPX; BRouter liefert nur die Kreuzungen.
 */
object TurnTransfer {
    /** [ANNAHME]: bis zu diesem Abstand folgt BRouter der GPX (GPS- und Kartenungenauigkeit). */
    const val ON_ROUTE_M = 25.0

    /** Kürzere Lücken zählen nicht als Abweichung. */
    const val MIN_GAP_M = 50.0

    fun transfer(gpx: GpxRoute, brouter: BRouterResult): TurnTransferResult {
        val br = brouter.route.points
        val matcher = RouteMatcher(gpx)
        val match = br.map { matcher.update(it.lat, it.lon) }
        val on = match.map { it.offRouteM <= ON_ROUTE_M }

        // Folgt BRouter zwischen Punkt i und i+1 der GPX? Beide Punkte nah dran, vorwärts, ohne Sprung.
        fun follows(i: Int): Boolean {
            if (i + 1 > br.lastIndex || !on[i] || !on[i + 1]) return false
            val step = match[i + 1].alongM - match[i].alongM
            val brStep = br[i + 1].distM - br[i].distM
            return step >= -1.0 && step <= brStep * 1.5 + MIN_GAP_M
        }

        val covered = ArrayList<DoubleArray>()
        for (i in 0 until br.lastIndex) {
            if (!follows(i)) continue
            val from = match[i].alongM
            val to = maxOf(match[i + 1].alongM, from)
            val last = covered.lastOrNull()
            if (last != null && from <= last[1] + 1.0) last[1] = maxOf(last[1], to) else covered += doubleArrayOf(from, to)
        }
        val uncovered = ArrayList<ClosedFloatingPointRange<Double>>()
        var pos = 0.0
        for (c in covered) {
            if (c[0] - pos >= MIN_GAP_M) uncovered += pos..c[0]
            pos = maxOf(pos, c[1])
        }
        if (gpx.lengthM - pos >= MIN_GAP_M) uncovered += pos..gpx.lengthM

        val turns = ArrayList<TurnInstruction>()
        for (h in brouter.hints.sortedBy { it.index }) {
            val type = TurnInstructions.typeOf(h.command) ?: continue
            // Wenden kommen von Wegpunkten neben der GPX, nicht von der Route selbst.
            if (type == TurnType.U_TURN) continue
            // Abbiegepunkt auf der GPX und danach weiter auf ihr, sonst führt der Hinweis in einen Umweg.
            if (!follows(h.index)) continue
            val idx = indexAt(gpx, match[h.index].alongM)
            if (turns.any { it.pointIndex == idx }) continue
            turns += TurnInstruction(
                type = type,
                pointIndex = idx,
                distM = gpx.points[idx].distM,
                exit = if (type == TurnType.ROUNDABOUT && h.exit > 0) h.exit else null,
                angleDeg = h.angleDeg,
            )
        }
        return TurnTransferResult(turns.sortedBy { it.distM }, uncovered)
    }

    /** Index des GPX-Punkts, der der Strecke [alongM] am nächsten liegt. */
    fun indexAt(route: GpxRoute, alongM: Double): Int {
        val pts = route.points
        var lo = 0
        var hi = pts.lastIndex
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (pts[mid].distM <= alongM) lo = mid else hi = mid
        }
        return if (abs(pts[hi].distM - alongM) < abs(alongM - pts[lo].distM)) hi else lo
    }
}
