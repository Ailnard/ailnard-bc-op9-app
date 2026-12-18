package io.github.ailnard.bikecomputer.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/** Wo die Fahrerin bzw. der Fahrer auf der Route steht. */
data class RouteMatch(
    /** Strecke vom Routenstart bis zum nächsten Punkt auf der Route in m. */
    val alongM: Double,
    /** Abstand zur Route in m. */
    val offRouteM: Double,
    /** Reststrecke bis zum Ziel in m. */
    val remainingM: Double,
    /** Verbleibender Anstieg in m, `null` wenn die Route keine Höhen hat. */
    val remainingClimbM: Double?,
)

/**
 * Bestimmt fortlaufend die Position auf der Route (AP09.2).
 *
 * Schleifen und doppelt befahrene Abschnitte sind das Problem: Derselbe Ort liegt dort
 * mehrmals auf der Route. Deshalb sucht der Abgleich zuerst nur in einem Fenster um die
 * letzte Position ([BACK_M] zurück, [FORWARD_M] voraus) und bevorzugt dort Fortschritt
 * nach vorn. Erst wenn das Fenster nichts innerhalb von [MATCH_M] findet, wird die ganze
 * Route durchsucht (Abkürzung, Einstieg an anderer Stelle). Ohne Treffer bleibt die
 * letzte Position gespeichert, damit es nach der Rückkehr dort weitergeht.
 */
class RouteMatcher(val route: GpxRoute) {
    private val pts = route.points
    // Ebene Näherung um die Routenmitte: Auf Radtour-Entfernungen genauer als ein GPS.
    private val refLat = pts.sumOf { it.lat } / pts.size
    private val mPerDegLat = 111_195.0
    private val mPerDegLon = mPerDegLat * cos(Math.toRadians(refLat))
    private val xs = DoubleArray(pts.size) { pts[it].lon * mPerDegLon }
    private val ys = DoubleArray(pts.size) { pts[it].lat * mPerDegLat }

    private var lastAlong: Double? = null

    fun reset() {
        lastAlong = null
    }

    fun update(lat: Double, lon: Double): RouteMatch {
        val x = lon * mPerDegLon
        val y = lat * mPerDegLat
        val last = lastAlong
        val best = if (last == null) {
            search(x, y, 0, pts.size - 2, preferAlong = 0.0)
        } else {
            val inWindow = search(x, y, segmentAt(last - BACK_M), segmentAt(last + FORWARD_M), preferAlong = last)
            if (inWindow.dist <= MATCH_M) inWindow else search(x, y, 0, pts.size - 2, preferAlong = last)
        }
        if (best.dist <= MATCH_M) lastAlong = best.along
        return RouteMatch(
            alongM = best.along,
            offRouteM = best.dist,
            remainingM = (route.lengthM - best.along).coerceAtLeast(0.0),
            remainingClimbM = route.climbM?.let { total -> (total - climbAt(best.along)).coerceAtLeast(0.0) },
        )
    }

    private class Candidate(val along: Double, val dist: Double)

    /**
     * Nächster Punkt auf den Segmenten [from]..[to]. Liegen mehrere fast gleich nah
     * (innerhalb [TIE_M]), gewinnt der mit dem kleinsten Sprung von [preferAlong];
     * rückwärts zählt dreifach.
     */
    private fun search(x: Double, y: Double, from: Int, to: Int, preferAlong: Double): Candidate {
        val cands = ArrayList<Candidate>()
        var minDist = Double.MAX_VALUE
        for (i in from.coerceAtLeast(0)..to.coerceAtMost(pts.size - 2)) {
            val c = project(x, y, i)
            cands += c
            if (c.dist < minDist) minDist = c.dist
        }
        return cands.filter { it.dist <= minDist + TIE_M }.minBy {
            val d = it.along - preferAlong
            if (d >= 0) d else -d * 3
        }
    }

    /** Lot auf Segment [i]..[i+1]. */
    private fun project(x: Double, y: Double, i: Int): Candidate {
        val ax = xs[i]
        val ay = ys[i]
        val dx = xs[i + 1] - ax
        val dy = ys[i + 1] - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (((x - ax) * dx + (y - ay) * dy) / len2).coerceIn(0.0, 1.0)
        val px = ax + t * dx
        val py = ay + t * dy
        val segLen = pts[i + 1].distM - pts[i].distM
        return Candidate(pts[i].distM + t * segLen, hypot(x - px, y - py))
    }

    /** Index des Segments, das die Strecke [along] enthält (binäre Suche). */
    private fun segmentAt(along: Double): Int {
        if (along <= 0) return 0
        var lo = 0
        var hi = pts.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (pts[mid].distM <= along) lo = mid else hi = mid
        }
        return lo.coerceAtMost(pts.size - 2)
    }

    /** Anstieg vom Start bis [along], zwischen zwei Punkten linear. */
    private fun climbAt(along: Double): Double {
        val i = segmentAt(along)
        val a = pts[i]
        val b = pts[i + 1]
        val ca = a.climbM ?: return 0.0
        val cb = b.climbM ?: return ca
        val segLen = b.distM - a.distM
        if (segLen <= 0 || abs(cb - ca) < 1e-9) return ca
        return ca + (cb - ca) * ((along - a.distM) / segLen).coerceIn(0.0, 1.0)
    }

    companion object {
        /** Bis zu diesem Abstand gilt eine Position als auf der Route. Gleich der Warnschwelle (KAR-4). */
        const val MATCH_M = 40.0
        const val BACK_M = 50.0
        /** Reicht auch nach einem GPS-Ausfall von etwa einer Minute bei 30 km/h. */
        const val FORWARD_M = 600.0
        const val TIE_M = 5.0
    }
}
