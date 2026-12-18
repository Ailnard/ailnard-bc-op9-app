package io.github.ailnard.bikecomputer.routing

import android.content.Context
import android.widget.Toast
import io.github.ailnard.bikecomputer.core.BRouterException
import io.github.ailnard.bikecomputer.core.BRouterRequest
import io.github.ailnard.bikecomputer.core.GeometricTurns
import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.core.GpxTurnPlanner
import io.github.ailnard.bikecomputer.core.GpxTurns
import io.github.ailnard.bikecomputer.core.TurnTransfer
import io.github.ailnard.bikecomputer.route.RouteStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Abbiegehinweise für eine importierte GPX-Route (AP13.3d, NAV-2): BRouter folgt der GPX über Wegpunkte,
 * seine Hinweise werden auf die GPX-Linie übertragen; wo er abweicht oder fehlt, zählt die Kurvenform.
 */
object RouteHints {
    /** Lange Routen mit vielen Wegpunkten brauchen mehr als die 15 s einer Neuberechnung. */
    private const val MAX_RUNNING_TIME_S = 90

    /** Läuft weiter, wenn der Bildschirm, der den Import gestartet hat, schon geschlossen ist. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Berechnet die Hinweise im Hintergrund, speichert sie zur Route und meldet das Ergebnis. */
    fun computeWithToast(context: Context, route: GpxRoute) {
        val app = context.applicationContext
        scope.launch {
            val (turns, note) = compute(app, route)
            val saved = runCatching { withContext(Dispatchers.IO) { RouteStore.setTurns(app, route, turns.turns) } }
                .getOrDefault(false)
            if (!saved) return@launch // inzwischen andere Route oder Speichern fehlgeschlagen
            val count = turns.turns.size - 1 // ohne „Ziel erreicht“
            val text = buildString {
                append("$count Abbiegehinweise")
                if (turns.geometricCount > 0) append(", davon ${turns.geometricCount} aus der Kurvenform")
                note?.let { append(" · ").append(it) }
            }
            Toast.makeText(app, text, Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun compute(app: Context, route: GpxRoute): Pair<GpxTurns, String?> {
        if (!BRouterClient.isInstalled(app)) {
            return withContext(Dispatchers.Default) { GeometricTurns.forGpx(route, null) } to "ohne BRouter"
        }
        return try {
            val request = BRouterRequest(GpxTurnPlanner.viaPoints(route), RoutingProfile.get(app).brouter, MAX_RUNNING_TIME_S)
            val result = BRouterClient.route(app, request)
            withContext(Dispatchers.Default) { GeometricTurns.forGpx(route, TurnTransfer.transfer(route, result)) } to null
        } catch (e: BRouterException) {
            withContext(Dispatchers.Default) { GeometricTurns.forGpx(route, null) } to "BRouter: ${e.message}"
        }
    }
}
