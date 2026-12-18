package io.github.ailnard.bikecomputer.recording

import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.core.NextTurn
import io.github.ailnard.bikecomputer.core.OffRouteMonitor
import io.github.ailnard.bikecomputer.core.RouteMatch
import io.github.ailnard.bikecomputer.core.RouteMatcher
import io.github.ailnard.bikecomputer.core.Sample
import io.github.ailnard.bikecomputer.core.TurnAnnouncer
import io.github.ailnard.bikecomputer.core.TurnInstruction

/**
 * Routenabgleich im Aufzeichnungsdienst (KAR-3, KAR-4): läuft mit jedem GPS-Punkt, also auch
 * bei dunklem Display oder auf einer anderen Seite. Bei Abweichung vibriert das Handy, piept
 * und das Display wird hell; bei Rückkehr kurz zur Entwarnung ([Signals]).
 * Abbiegehinweise (NAV-1) werden ebenso hier angesagt ([TurnAnnouncer]).
 */
class RouteGuide(private val signals: Signals) {
    private var route: GpxRoute? = null
    private var matcher: RouteMatcher? = null
    private val monitor = OffRouteMonitor()
    private var turns: List<TurnInstruction>? = null
    private var announcer: TurnAnnouncer? = null

    /** Letzte Position auf der Route (innerhalb 40 m), Ausgangspunkt der Neuberechnung (NAV-3). */
    var lastOnRouteAlongM: Double? = null
        private set

    /** Nächster Abbiegehinweis nach dem letzten GPS-Punkt, `null` ohne Hinweise, Position oder abseits der Route. */
    var nextTurn: NextTurn? = null
        private set

    /** Neue oder gelöschte Route: Abgleich beginnt von vorn. */
    fun setRoute(r: GpxRoute?) {
        if (r === route) return
        route = r
        matcher = r?.let { RouteMatcher(it) }
        monitor.reset()
        turns = null
        announcer = null
        nextTurn = null
        lastOnRouteAlongM = null
    }

    /** Hinweise zur aktiven Route; kommen nach dem Import mit Verzögerung (Berechnung im Hintergrund). */
    fun setTurns(t: List<TurnInstruction>) {
        if (t === turns) return
        turns = t
        // Beim Wechsel der Route kommen Route und Hinweise kurz versetzt; Hinweise einer anderen Route enden nicht an deren Ziel.
        val r = route
        val fits = r != null && t.isNotEmpty() && t.all { it.pointIndex <= r.points.lastIndex } &&
            kotlin.math.abs(t.last().distM - r.lengthM) < 1.0
        announcer = if (fits) TurnAnnouncer(t) else null
        nextTurn = null
    }

    /** Gibt die Position auf der Route zurück, `null` ohne Route oder ohne GPS-Position. */
    fun onSample(sample: Sample): RouteMatch? {
        val m = matcher
        val lat = sample.lat
        val lon = sample.lon
        val match = if (m != null && lat != null && lon != null) m.update(lat, lon) else null
        when (monitor.update(match?.offRouteM, sample.timeMs)) {
            OffRouteMonitor.Event.WARN -> signals.play(Signals.Kind.OFF_ROUTE)
            OffRouteMonitor.Event.CLEAR -> signals.play(Signals.Kind.BACK_ON_ROUTE)
            null -> Unit
        }
        if (match != null && match.offRouteM <= RouteMatcher.MATCH_M) lastOnRouteAlongM = match.alongM
        val update = announcer?.update(match?.alongM, sample.speedMps, onRoute = match != null && !monitor.warning)
        nextTurn = update?.next
        when (update?.announce) {
            TurnAnnouncer.Stage.PREPARE -> signals.play(Signals.Kind.TURN_PREPARE)
            TurnAnnouncer.Stage.NOW -> signals.play(Signals.Kind.TURN_NOW)
            null -> Unit
        }
        return match
    }

    val offRoute: Boolean get() = monitor.warning
}
