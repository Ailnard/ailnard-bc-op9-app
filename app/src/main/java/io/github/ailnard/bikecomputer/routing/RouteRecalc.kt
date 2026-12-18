package io.github.ailnard.bikecomputer.routing

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import io.github.ailnard.bikecomputer.core.BRouterRequest
import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.core.TurnInstructions
import io.github.ailnard.bikecomputer.route.RouteImport
import io.github.ailnard.bikecomputer.route.RouteStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Route mit BRouter neu berechnen und als aktive Route übernehmen (AP13.1, Test der Anbindung). */
object RouteRecalc {
    private const val MAX_RUNNING_TIME_S = 60

    fun startToEnd(context: Context, scope: CoroutineScope, route: GpxRoute) {
        val app = context.applicationContext
        val start = route.points.first()
        val end = route.points.last()
        Toast.makeText(app, "BRouter rechnet …", Toast.LENGTH_SHORT).show()
        scope.launch {
            val t0 = SystemClock.elapsedRealtime()
            val result = runCatching {
                val r = BRouterClient.route(
                    app,
                    BRouterRequest(listOf(start.lat to start.lon, end.lat to end.lon), RoutingProfile.get(app).brouter, MAX_RUNNING_TIME_S),
                )
                val named = r.route.copy(name = "BRouter: " + (route.name ?: "Route"))
                val turns = TurnInstructions.fromBRouter(r.copy(route = named))
                withContext(Dispatchers.IO) { RouteStore.replace(app, named, turns) }
                named to turns.size - 1 // ohne „Ziel erreicht“
            }
            val seconds = (SystemClock.elapsedRealtime() - t0) / 1000.0
            val text = result.fold(
                onSuccess = { (r, hints) ->
                    String.format(Locale.GERMANY, "Route berechnet in %.1f s: %s · %d Hinweise", seconds, RouteImport.summary(r), hints)
                },
                onFailure = { "BRouter: ${it.message ?: it}" },
            )
            Toast.makeText(app, text, Toast.LENGTH_LONG).show()
        }
    }
}
