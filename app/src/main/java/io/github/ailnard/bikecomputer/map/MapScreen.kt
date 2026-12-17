package io.github.ailnard.bikecomputer.map

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.ailnard.bikecomputer.core.PmTilesHeader
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * Kartenseite (AP08). Zeigt die aktive Karte ohne Netz (KAR-1): einen importierten
 * Regionsauszug oder sonst die Testkarte. Die Karte existiert nur, solange die Seite
 * sichtbar ist, und folgt dem Lebenszyklus der App (AKK-4).
 */
@Composable
fun MapScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var map by remember { mutableStateOf<Pair<MapFiles.MapFile, String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        map = null
        runCatching {
            withContext(Dispatchers.IO) {
                val active = MapFiles.active(context)
                active to MapFiles.styleJson(context, active.file)
            }
        }.onSuccess { map = it }.onFailure { error = it.message ?: it.toString() }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            progress = null
            error = null
            map = null // Karte schließen, bevor die alte Datei gelöscht wird
            runCatching {
                withContext(Dispatchers.IO) { MapFiles.import(context, uri) { p -> progress = p } }
            }.onFailure { error = "Import fehlgeschlagen: ${it.message ?: it}" }
            importing = false
            reload++
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val current = map
        if (current != null && !importing) {
            MapLibreView(current.second, current.first.header)
        }
        Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (importing) {
                Text("Karte wird kopiert …", color = Color.White)
                Spacer(Modifier.height(12.dp))
                val p = progress
                if (p == null) LinearProgressIndicator() else LinearProgressIndicator(progress = { p })
            }
            error?.let { Text(it, color = Color(0xFFFF8080)) }
        }
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(8.dp)) {
            TextButton(onClick = onBack) { Text("Zurück") }
            Spacer(Modifier.weight(1f))
            if (!importing) {
                // MIME-Typen sind für .pmtiles nicht festgelegt, deshalb alle Dateien zeigen.
                TextButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text("Karte importieren") }
                if (current?.first?.imported == true) {
                    TextButton(onClick = {
                        map = null
                        scope.launch {
                            withContext(Dispatchers.IO) { MapFiles.removeImported(context) }
                            reload++
                        }
                    }) { Text("Löschen") }
                }
            }
        }
        current?.first?.let { m ->
            Text(
                if (m.imported) "Eigene Karte · ${m.file.length() / 1_000_000} MB · Zoom ${m.header.minZoom}–${m.header.maxZoom}"
                else "Testkarte Florenz · eigene Karte siehe docs/karten.md",
                Modifier.align(Alignment.BottomStart).padding(8.dp),
                color = Color.Gray,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        // Hinweis nach ODbL, solange MapLibres eigener Hinweis aus ist (AP08.3 ordnet die Seite neu).
        Text(
            "© OpenStreetMap-Mitwirkende",
            Modifier.align(Alignment.BottomEnd).padding(8.dp),
            color = Color.Gray,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun MapLibreView(styleJson: String, header: PmTilesHeader) {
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
            map.setMinZoomPreference(header.minZoom.toDouble())
            // Bis AP08.3 die eigene Position bringt: Mitte der Karte, Zoom wie beim Radfahren.
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(header.centerLat, header.centerLon))
                .zoom(START_ZOOM.coerceIn(header.minZoom.toDouble(), header.maxZoom + 2.0))
                .build()
            map.setStyle(Style.Builder().fromJson(styleJson))
        }
    }
}

private const val START_ZOOM = 14.0

private fun createMapView(context: Context): MapView {
    MapLibre.getInstance(context)
    // Fest „offline“: MapLibre lädt nichts aus dem Netz und fragt den Netzstatus nicht ab.
    MapLibre.setConnected(false)
    return MapView(context).also { it.onCreate(null) }
}
