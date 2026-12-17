package io.github.ailnard.bikecomputer.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ailnard.bikecomputer.core.HeadingTracker
import io.github.ailnard.bikecomputer.recording.RecordingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Kartenseite beim Wischen, vor dem Menü (KAR-2): eigene Position im unteren Drittel,
 * Karte nach Norden oder in Fahrtrichtung, hell im Sonnendesign. Die Position kommt aus
 * dem Aufzeichnungsdienst; ohne laufende Fahrt zeigt die Seite die Mitte der Karte.
 * Wird nur komponiert, solange die Seite sichtbar ist (AKK-4).
 */
@Composable
fun MapPage(light: Boolean, northUp: Boolean) {
    val context = LocalContext.current
    var active by remember { mutableStateOf<MapFiles.MapFile?>(null) }
    var style by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { MapFiles.active(context) } }
            .onSuccess { active = it }.onFailure { error = it.message ?: it.toString() }
    }
    LaunchedEffect(active, light) {
        val a = active ?: return@LaunchedEffect
        style = withContext(Dispatchers.IO) { MapFiles.styleJson(context, a.file, light) }
    }

    val status by RecordingService.status.collectAsState()
    val tracker = remember { HeadingTracker() }
    val last = status.last
    val position = remember(last, status.running) {
        if (!status.running) tracker.reset()
        val lat = last?.lat
        val lon = last?.lon
        if (status.running && lat != null && lon != null) {
            MapPosition(lat, lon, tracker.update(lat, lon), last.gpsAccuracyM)
        } else {
            null
        }
    }

    val textColor = if (light) Color.DarkGray else Color.Gray
    Box(Modifier.fillMaxSize().background(if (light) Color.White else Color.Black)) {
        val a = active
        val s = style
        if (a != null && s != null) {
            OfflineMap(s, a.header, position, northUp, gestures = false, Modifier.fillMaxSize())
        }
        // Fängt Berührungen ab, ohne sie zu verbrauchen: Die Karte bekommt keine Gesten,
        // das Wischen zur nächsten Seite funktioniert auch über der Karte.
        Box(
            Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            },
        )
        error?.let { Text("Karte nicht verfügbar: $it", Modifier.align(Alignment.Center).padding(24.dp), color = textColor) }
        if (position == null && error == null) {
            Text(
                if (status.running) "Warte auf GPS …" else "Keine Fahrt: Position erst nach dem Start",
                Modifier.align(Alignment.TopCenter).padding(12.dp),
                color = textColor,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            "© OpenStreetMap-Mitwirkende",
            Modifier.align(Alignment.BottomEnd).padding(8.dp),
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
