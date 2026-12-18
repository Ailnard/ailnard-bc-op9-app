package io.github.ailnard.bikecomputer.recording

import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.core.OffRouteMonitor
import io.github.ailnard.bikecomputer.core.RouteMatch
import io.github.ailnard.bikecomputer.core.RouteMatcher
import io.github.ailnard.bikecomputer.core.Sample

/**
 * Routenabgleich im Aufzeichnungsdienst (KAR-3, KAR-4): läuft mit jedem GPS-Punkt, also auch
 * bei dunklem Display oder auf einer anderen Seite. Bei Abweichung vibriert das Handy, piept
 * und das Display wird hell; bei Rückkehr kurz zur Entwarnung ([Signals]).
 */
class RouteGuide(private val signals: Signals) {
    private var route: GpxRoute? = null
    private var matcher: RouteMatcher? = null
    private val monitor = OffRouteMonitor()

    /** Neue oder gelöschte Route: Abgleich beginnt von vorn. */
    fun setRoute(r: GpxRoute?) {
        if (r === route) return
        route = r
        matcher = r?.let { RouteMatcher(it) }
        monitor.reset()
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
        return match
    }

    val offRoute: Boolean get() = monitor.warning
}
