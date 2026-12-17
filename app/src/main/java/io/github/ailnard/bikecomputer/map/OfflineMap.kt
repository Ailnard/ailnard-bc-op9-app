package io.github.ailnard.bikecomputer.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.ailnard.bikecomputer.core.PmTilesHeader
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/** Eigene Position für die Karte, aus dem Aufzeichnungsdienst (kein zweiter GPS-Empfänger). */
data class MapPosition(val lat: Double, val lon: Double, val headingDeg: Double?, val accuracyM: Double?)

/**
 * MapLibre-Karte aus einer lokalen PMTiles-Datei (KAR-1). Existiert nur, solange sie
 * komponiert ist, und folgt dem Lebenszyklus der App (AKK-4).
 *
 * Mit [position] folgt die Kamera der Position, die im unteren Drittel steht, nach Norden
 * oder in Fahrtrichtung ([northUp], KAR-2). [gestures] = false schaltet Wischen und Zoomen
 * der Karte ab (Wischseite: das Wischen gehört dem Seitenwechsel).
 */
@Composable
fun OfflineMap(
    styleJson: String,
    header: PmTilesHeader,
    position: MapPosition?,
    northUp: Boolean,
    gestures: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { createMapView(context) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var locationReady by remember { mutableStateOf(false) }
    var heightPx by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer) // meldet den aktuellen Zustand nach, also auch ON_START/ON_RESUME
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }

    AndroidView(factory = { mapView }, modifier = modifier.onSizeChanged { heightPx = it.height })

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            m.uiSettings.isAttributionEnabled = false // eigener Hinweis auf der Seite
            m.uiSettings.isLogoEnabled = false
            m.uiSettings.isCompassEnabled = false
            m.uiSettings.setAllGesturesEnabled(gestures)
            // Drehen und Neigen nie: die Ausrichtung bestimmt die Einstellung (KAR-2).
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            m.setMinZoomPreference(header.minZoom.toDouble())
            // Ohne Position: Mitte der Karte.
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(header.centerLat, header.centerLon))
                .zoom(START_ZOOM.coerceIn(header.minZoom.toDouble(), header.maxZoom + 2.0))
                .build()
            map = m
        }
    }

    // Stil setzen und bei Wechsel (Sonnendesign) neu laden. Die Positionsanzeige wird einmal
    // aktiviert und übersteht spätere Stilwechsel.
    LaunchedEffect(map, styleJson) {
        val m = map ?: return@LaunchedEffect
        m.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            if (!locationReady && hasLocationPermission(context)) {
                m.locationComponent.activateLocationComponent(
                    LocationComponentActivationOptions.Builder(context, style)
                        .useDefaultLocationEngine(false) // Positionen kommen vom Aufzeichnungsdienst
                        .build(),
                )
                // Zwischen zwei GPS-Punkten wird der Pfeil animiert; wenige Bilder je Sekunde sparen Akku.
                m.locationComponent.setMaxAnimationFps(MAX_ANIMATION_FPS)
                m.locationComponent.renderMode = RenderMode.GPS
                locationReady = true
            }
        }
    }

    LaunchedEffect(locationReady, position, northUp, heightPx) {
        val m = map ?: return@LaunchedEffect
        if (!locationReady) return@LaunchedEffect
        // Berechtigung kann seit der Aktivierung entzogen worden sein.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) return@LaunchedEffect
        val lc = m.locationComponent
        if (position == null) {
            lc.isLocationComponentEnabled = false
            return@LaunchedEffect
        }
        lc.isLocationComponentEnabled = true
        lc.forceLocationUpdate(
            Location("gps").apply {
                latitude = position.lat
                longitude = position.lon
                position.headingDeg?.let { bearing = it.toFloat() }
                position.accuracyM?.let { accuracy = it.toFloat() }
                time = System.currentTimeMillis()
            },
        )
        val mode = if (northUp || position.headingDeg == null) CameraMode.TRACKING_GPS_NORTH else CameraMode.TRACKING_GPS
        if (lc.cameraMode != mode) lc.cameraMode = mode
        // Oberer Abstand = halbe Höhe: Die Position steht bei 3/4 der Höhe, also im unteren Drittel (KAR-2).
        lc.paddingWhileTracking(doubleArrayOf(0.0, heightPx / 2.0, 0.0, 0.0), 0)
    }
}

private const val START_ZOOM = 15.0
private const val MAX_ANIMATION_FPS = 10

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun createMapView(context: Context): MapView {
    MapLibre.getInstance(context)
    // Fest „offline“: MapLibre lädt nichts aus dem Netz und fragt den Netzstatus nicht ab.
    MapLibre.setConnected(false)
    return MapView(context).also { it.onCreate(null) }
}
