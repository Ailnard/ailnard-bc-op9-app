package io.github.ailnard.bikecomputer.core

/** Wohin die Neuberechnung führt (NAV-3). */
enum class RerouteTarget { REJOIN, DIRECT }

/** Anfrage für eine Neuberechnung: von der Position zum Wiedereinstieg bzw. zum Ziel. */
data class ReroutePlan(
    val target: RerouteTarget,
    val points: List<Pair<Double, Double>>,
    /** Strecke auf der alten Route, an der wieder eingestiegen wird; beim Ziel deren Länge. */
    val rejoinAlongM: Double,
)

/**
 * Neuberechnung nach Verlassen der Route (AP15.1a, NAV-3). Ausgelöst durch die Abweichungswarnung
 * (40 m für 5 s), danach höchstens eine Anfrage je [MIN_INTERVAL_MS], damit nicht ständig umgeplant wird.
 */
class RerouteController(private val minIntervalMs: Long = MIN_INTERVAL_MS) {
    private var lastRequestMs: Long? = null
    private var busy = false

    /** `true`, wenn jetzt eine Anfrage gestellt werden soll. Danach [finished] aufrufen. */
    fun shouldRequest(offRouteWarning: Boolean, nowMs: Long): Boolean {
        if (!offRouteWarning || busy) return false
        val last = lastRequestMs
        if (last != null && nowMs - last < minIntervalMs) return false
        lastRequestMs = nowMs
        busy = true
        return true
    }

    fun finished() {
        busy = false
    }

    /** Neue Route oder Fahrtende: Wartezeit beginnt von vorn. */
    fun reset() {
        lastRequestMs = null
        busy = false
    }

    companion object {
        const val MIN_INTERVAL_MS = 30_000L
    }
}

object Reroute {
    /** [ANNAHME]: so weit vor der letzten Position auf der Route wird wieder eingestiegen. */
    const val REJOIN_AHEAD_M = 300.0

    /** Unter dieser Reststrecke lohnt kein Wiedereinstieg mehr, es geht direkt zum Ziel. */
    const val MIN_REST_M = 500.0

    /**
     * @param lastAlongM letzte Position auf der Route vor dem Verlassen, `null` wenn unbekannt.
     */
    fun plan(route: GpxRoute, lastAlongM: Double?, lat: Double, lon: Double): ReroutePlan {
        val end = route.points.last()
        val direct = ReroutePlan(RerouteTarget.DIRECT, listOf(lat to lon, end.lat to end.lon), route.lengthM)
        val rejoinAlong = (lastAlongM ?: 0.0) + REJOIN_AHEAD_M
        if (route.lengthM - rejoinAlong < MIN_REST_M) return direct
        val idx = TurnTransfer.indexAt(route, rejoinAlong)
        val rejoin = route.points[idx]
        val rest = route.lengthM - rejoin.distM
        val beeline = RideComputer.distanceM(lat, lon, end.lat, end.lon)
        if (beeline < rest / 2) return direct
        return ReroutePlan(RerouteTarget.REJOIN, listOf(lat to lon, rejoin.lat to rejoin.lon), rejoin.distM)
    }

    /**
     * Baut die neue Route: BRouter-Stück bis zum Wiedereinstieg, danach die alte Route ab dort mit ihren Hinweisen.
     * Beim Ziel nur das BRouter-Stück.
     */
    fun merge(
        old: GpxRoute,
        oldTurns: List<TurnInstruction>,
        plan: ReroutePlan,
        result: BRouterResult,
    ): Pair<GpxRoute, List<TurnInstruction>> {
        val name = old.name
        if (plan.target == RerouteTarget.DIRECT) {
            val r = result.route.copy(name = name)
            return r to TurnInstructions.fromBRouter(result.copy(route = r))
        }
        val startIdx = TurnTransfer.indexAt(old, plan.rejoinAlongM)
        val head = result.route.points.map { Triple(it.lat, it.lon, it.eleM) }
        // Der letzte BRouter-Punkt liegt am Wiedereinstieg; der alte Punkt dort entfällt.
        val tail = old.points.drop(startIdx + 1).map { Triple(it.lat, it.lon, it.eleM) }
        val merged = GpxRoute.of(name, head + tail)
        val headTurns = TurnInstructions.fromBRouter(result).dropLast(1) // ohne „Ziel erreicht“ am Wiedereinstieg
        val offset = result.route.lengthM - old.points[startIdx].distM
        val shift = result.route.points.size - 1 - startIdx
        val tailTurns = oldTurns.filter { it.pointIndex > startIdx }.map {
            it.copy(pointIndex = it.pointIndex + shift, distM = it.distM + offset)
        }
        // Strecken genau aus der neuen Route, damit Ziel und Hinweise zusammenpassen.
        val turns = (headTurns + tailTurns).map { it.copy(distM = merged.points[it.pointIndex].distM) }
        val withArrive = if (turns.lastOrNull()?.type == TurnType.ARRIVE) turns
        else turns + TurnInstruction(TurnType.ARRIVE, merged.points.lastIndex, merged.lengthM)
        return merged to withArrive
    }
}
