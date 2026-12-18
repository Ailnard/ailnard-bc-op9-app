package io.github.ailnard.bikecomputer.core

import kotlin.math.max

/**
 * Wegpunkte, mit denen BRouter einer importierten GPX-Route folgt (AP13.3, NAV-2).
 * Genommen werden Punkte der GPX selbst, weil sie eher auf dem Weg liegen als Zwischenwerte.
 */
object GpxTurnPlanner {
    /** [ANNAHME]: dicht genug, dass BRouter nicht auf Parallelwege ausweicht. */
    const val SPACING_M = 500.0

    /** Obergrenze, damit BRouter auch lange Routen in seiner Rechenzeit schafft. */
    const val MAX_POINTS = 300

    fun viaPoints(route: GpxRoute): List<Pair<Double, Double>> {
        val pts = route.points
        val spacing = max(SPACING_M, route.lengthM / (MAX_POINTS - 1))
        val indices = ArrayList<Int>()
        indices += 0
        var next = spacing
        for (i in 1 until pts.lastIndex) {
            if (pts[i].distM >= next) {
                indices += i
                while (next <= pts[i].distM) next += spacing
            }
        }
        // Letzten Zwischenpunkt weglassen, wenn er fast am Ziel liegt.
        if (indices.size > 1 && route.lengthM - pts[indices.last()].distM < spacing / 4) indices.removeAt(indices.lastIndex)
        indices += pts.lastIndex
        return indices.map { pts[it].lat to pts[it].lon }
    }
}
