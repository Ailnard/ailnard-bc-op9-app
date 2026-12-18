package io.github.ailnard.bikecomputer.routing

import android.content.Context
import io.github.ailnard.bikecomputer.recording.RecordingService
import androidx.core.content.ContextCompat
import android.location.LocationManager
import android.content.pm.PackageManager
import android.annotation.SuppressLint
import android.Manifest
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

/** Route mit BRouter berechnen und als aktive Route übernehmen: Start → Ziel der aktiven Route (AP13.1) oder zu einem Ziel auf der Karte (AP15.2b). */
object RouteRecalc {
    private const val MAX_RUNNING_TIME_S = 60

    /** Route von der aktuellen Position zum Ziel (AP15.2b, NAV-4); ersetzt die aktive Route. */
    fun toTarget(context: Context, scope: CoroutineScope, lat: Double, lon: Double) {
        val app = context.applicationContext
        val here = currentPosition(app)
        if (here == null) {
            Toast.makeText(app, "Keine Position: Fahrt starten oder GPS-Empfang abwarten", Toast.LENGTH_LONG).show()
            return
        }
        run(app, scope, listOf(here, lat to lon), "Ziel")
    }

    /** Position der laufenden Fahrt, sonst die letzte bekannte GPS-Position (höchstens 10 min alt). */
    @SuppressLint("MissingPermission")
    private fun currentPosition(context: Context): Pair<Double, Double>? {
        val last = RecordingService.status.value.last
        val lat = last?.lat
        val lon = last?.lon
        if (RecordingService.status.value.running && lat != null && lon != null) return lat to lon
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val loc = context.getSystemService(LocationManager::class.java).getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: return null
        if (System.currentTimeMillis() - loc.time > 10 * 60_000L) return null
        return loc.latitude to loc.longitude
    }

    fun startToEnd(context: Context, scope: CoroutineScope, route: GpxRoute) {
        val start = route.points.first()
        val end = route.points.last()
        run(context.applicationContext, scope, listOf(start.lat to start.lon, end.lat to end.lon), "BRouter: " + (route.name ?: "Route"))
    }

    private fun run(app: Context, scope: CoroutineScope, points: List<Pair<Double, Double>>, name: String) {
        Toast.makeText(app, "BRouter rechnet …", Toast.LENGTH_SHORT).show()
        scope.launch {
            val t0 = SystemClock.elapsedRealtime()
            val result = runCatching {
                val r = BRouterClient.route(app, BRouterRequest(points, RoutingProfile.get(app).brouter, MAX_RUNNING_TIME_S))
                val named = r.route.copy(name = name)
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
