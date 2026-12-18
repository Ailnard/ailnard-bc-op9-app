package io.github.ailnard.bikecomputer.core

import kotlin.math.abs

/**
 * Abbiegehinweise allein aus der Form der GPX-Linie (AP13.3c, NAV-2). Rückfall für Abschnitte, auf denen
 * BRouter der Route nicht folgt, und für die ganze Route, wenn BRouter fehlt. Kennt keine Kreuzungen:
 * enge Kurven ohne Abzweig ergeben ebenfalls einen Hinweis.
 */
object GeometricTurns {
    /** Richtung wird über diese Strecke vor und nach dem Punkt bestimmt ([ANNAHME]). */
    const val ARM_M = 25.0

    /** Ab diesem Richtungswechsel gilt es als Abbiegung ([ANNAHME]). */
    const val MIN_ANGLE_DEG = 40.0

    private const val STEP_M = 5.0

    /** Luftlinie mindestens dieser Anteil der Strecke, sonst zählt der Abschnitt nicht als gerichtet. */
    private const val MIN_STRAIGHTNESS = 0.6

    /** Abstand, unter dem zwei Hinweise als einer gelten. */
    const val MERGE_M = 30.0

    /**
     * Hinweise in den Abschnitten [ranges] (Strecke von, bis in m), nicht näher als [MERGE_M]
     * an einem Hinweis aus [existing].
     */
    fun detect(
        route: GpxRoute,
        ranges: List<ClosedFloatingPointRange<Double>>,
        existing: List<TurnInstruction> = emptyList(),
    ): List<TurnInstruction> {
        val peaks = ArrayList<Pair<Double, Double>>() // Strecke, Winkel
        for (range in ranges) {
            var cluster: Pair<Double, Double>? = null
            var lastS = Double.NEGATIVE_INFINITY
            var s = maxOf(range.start, ARM_M)
            val end = minOf(range.endInclusive, route.lengthM - ARM_M)
            while (s <= end) {
                val d = turnAngle(route, s)
                if (d != null && abs(d) >= MIN_ANGLE_DEG) {
                    val c = cluster
                    if (c != null && s - lastS <= 2 * STEP_M && (c.second > 0) == (d > 0)) {
                        if (abs(d) > abs(c.second)) cluster = s to d
                    } else {
                        c?.let { peaks += it }
                        cluster = s to d
                    }
                    lastS = s
                }
                s += STEP_M
            }
            cluster?.let { peaks += it }
        }
        val result = ArrayList<TurnInstruction>()
        for ((s, d) in peaks) {
            if (existing.any { abs(it.distM - s) < MERGE_M } || result.any { abs(it.distM - s) < MERGE_M }) continue
            val idx = TurnTransfer.indexAt(route, s)
            result += TurnInstruction(typeOf(d), idx, route.points[idx].distM, angleDeg = d)
        }
        return result
    }

    /** Alle Hinweise für eine GPX-Route: übertragene von BRouter plus Kurvenform, dazu „Ziel erreicht“. */
    fun forGpx(route: GpxRoute, transfer: TurnTransferResult?): GpxTurns {
        val fromBRouter = transfer?.turns.orEmpty()
        val geometric = detect(route, transfer?.uncovered ?: listOf(0.0..route.lengthM), fromBRouter)
        val all = (fromBRouter + geometric).sortedBy { it.distM } +
            TurnInstruction(TurnType.ARRIVE, route.points.lastIndex, route.lengthM)
        return GpxTurns(all, geometric.size)
    }

    /**
     * Richtungswechsel bei Strecke [s] in Grad, positiv = rechts. `null`, wenn die Linie vor oder nach dem
     * Punkt zusammengeknäult ist (GPS-Zittern beim Stehen in aufgezeichneten Tracks): dort gibt es keine Richtung.
     */
    fun turnAngle(route: GpxRoute, s: Double): Double? {
        val a = pointAt(route, s - ARM_M)
        val b = pointAt(route, s)
        val c = pointAt(route, s + ARM_M)
        val minChord = ARM_M * MIN_STRAIGHTNESS
        if (RideComputer.distanceM(a.first, a.second, b.first, b.second) < minChord) return null
        if (RideComputer.distanceM(b.first, b.second, c.first, c.second) < minChord) return null
        val inDeg = HeadingTracker.bearingDeg(a.first, a.second, b.first, b.second)
        val outDeg = HeadingTracker.bearingDeg(b.first, b.second, c.first, c.second)
        var d = outDeg - inDeg
        while (d > 180) d -= 360
        while (d <= -180) d += 360
        return d
    }

    fun typeOf(angleDeg: Double): TurnType {
        val a = abs(angleDeg)
        val right = angleDeg > 0
        return when {
            a < 60 -> if (right) TurnType.SLIGHT_RIGHT else TurnType.SLIGHT_LEFT
            a < 135 -> if (right) TurnType.RIGHT else TurnType.LEFT
            else -> if (right) TurnType.SHARP_RIGHT else TurnType.SHARP_LEFT
        }
    }

    /** Punkt (lat, lon) bei Strecke [s], zwischen zwei GPX-Punkten linear. */
    private fun pointAt(route: GpxRoute, s: Double): Pair<Double, Double> {
        val pts = route.points
        if (s <= 0) return pts.first().lat to pts.first().lon
        if (s >= route.lengthM) return pts.last().lat to pts.last().lon
        var lo = 0
        var hi = pts.lastIndex
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (pts[mid].distM <= s) lo = mid else hi = mid
        }
        val a = pts[lo]
        val b = pts[hi]
        val len = b.distM - a.distM
        val t = if (len <= 0) 0.0 else (s - a.distM) / len
        return (a.lat + t * (b.lat - a.lat)) to (a.lon + t * (b.lon - a.lon))
    }
}

/** Hinweise einer GPX-Route und wie viele davon aus der Kurvenform stammen. */
data class GpxTurns(val turns: List<TurnInstruction>, val geometricCount: Int)
