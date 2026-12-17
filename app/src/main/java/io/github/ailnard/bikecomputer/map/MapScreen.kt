package io.github.ailnard.bikecomputer.map

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * Kartenseite (AP08). Zeigt die Testkarte ohne Netz (KAR-1). Die Karte existiert nur,
 * solange die Seite sichtbar ist, und folgt dem Lebenszyklus der App (AKK-4).
 */
@Composable
fun MapScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var style by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching {
            withContext(Dispatchers.IO) { MapFiles.styleJson(context, MapFiles.testMap(context)) }
        }.onSuccess { style = it }.onFailure { error = it.message ?: it.toString() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        style?.let { MapLibreView(it) }
        error?.let {
            Text("Karte nicht verfügbar: $it", Modifier.align(Alignment.Center).padding(24.dp), color = Color.White)
        }
        // Hinweis nach ODbL, solange MapLibres eigener Hinweis aus ist (AP08.3 ordnet die Seite neu).
        Text(
            "© OpenStreetMap-Mitwirkende",
            Modifier.align(Alignment.BottomEnd).padding(8.dp),
            color = Color.Gray,
            style = MaterialTheme.typography.labelSmall,
        )
        TextButton(onClick = onBack, Modifier.align(Alignment.TopStart).padding(8.dp)) { Text("Zurück") }
    }
}

@Composable
private fun MapLibreView(styleJson: String) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { createMapView(context) }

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

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

    LaunchedEffect(mapView, styleJson) {
        mapView.getMapAsync { map ->
            map.uiSettings.isAttributionEnabled = false
            map.uiSettings.isLogoEnabled = false
            map.uiSettings.isRotateGesturesEnabled = false
            map.setMinZoomPreference(11.0)
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(MapFiles.TEST_LAT, MapFiles.TEST_LON))
                .zoom(14.0)
                .build()
            map.setStyle(Style.Builder().fromJson(styleJson))
        }
    }
}

private fun createMapView(context: Context): MapView {
    MapLibre.getInstance(context)
    // Fest „offline“: MapLibre lädt nichts aus dem Netz und fragt den Netzstatus nicht ab.
    MapLibre.setConnected(false)
    return MapView(context).also { it.onCreate(null) }
}
