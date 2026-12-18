package io.github.ailnard.bikecomputer.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import io.github.ailnard.bikecomputer.core.NextTurn
import io.github.ailnard.bikecomputer.core.DataField
import io.github.ailnard.bikecomputer.core.ElevationProfile
import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.core.HeadingTracker
import io.github.ailnard.bikecomputer.route.RouteStore
import io.github.ailnard.bikecomputer.nav.TurnBanner
import io.github.ailnard.bikecomputer.pages.Divider
import io.github.ailnard.bikecomputer.pages.FieldRows
import io.github.ailnard.bikecomputer.pages.PageSnapshot
import io.github.ailnard.bikecomputer.recording.RecordingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Kartenseite beim Wischen, vor dem Menü: oben 60 % Karte (später Navigation), unten 40 %
 * mit sechs Feldern in 3 Zeilen × 2 ([fields]). Auf der Karte (KAR-2): eigene Position im unteren Drittel,
 * Karte nach Norden oder in Fahrtrichtung, hell im Sonnendesign. Die Position kommt aus
 * dem Aufzeichnungsdienst; ohne laufende Fahrt zeigt die Seite die Mitte der Karte.
 * Wird nur komponiert, solange die Seite sichtbar ist (AKK-4).
 */
@Composable
fun MapPage(light: Boolean, northUp: Boolean, fields: List<DataField>, snapshot: PageSnapshot) {
    val context = LocalContext.current
    var active by remember { mutableStateOf<MapFiles.MapFile?>(null) }
    var style by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val route by RouteStore.route.collectAsState()
    val profile = remember(route) { route?.let { ElevationProfile.of(it) } }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { RouteStore.load(context) } }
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
    Column(Modifier.fillMaxSize()) {
        MapArea(active, style, error, position, route, profile, status.route?.alongM, status.running, status.nextTurn, northUp, light, textColor, Modifier.fillMaxWidth().weight(0.6f))
        Divider(horizontal = true)
        FieldRows(fields.chunked(2), snapshot, Modifier.fillMaxWidth().weight(0.4f))
    }
}

@Composable
private fun MapArea(
    active: MapFiles.MapFile?,
    style: String?,
    error: String?,
    position: MapPosition?,
    route: GpxRoute?,
    profile: ElevationProfile?,
    alongM: Double?,
    running: Boolean,
    nextTurn: NextTurn?,
    northUp: Boolean,
    light: Boolean,
    textColor: Color,
    modifier: Modifier,
) {
    Box(modifier.background(if (light) Color.White else Color.Black)) {
        val a = active
        val s = style
        if (a != null && s != null) {
            OfflineMap(s, a.header, position, northUp, gestures = false, Modifier.fillMaxSize(), route = route)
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
                if (running) "Warte auf GPS …" else "Keine Fahrt: Position erst nach dem Start",
                Modifier.align(Alignment.TopCenter).padding(12.dp),
                color = textColor,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        // Abbiegehinweis oben über der Karte (NAV-1).
        nextTurn?.let { TurnBanner(it, light, Modifier.align(Alignment.TopCenter).fillMaxWidth()) }
        // Höhenprofil unten über der Karte (KAR-5), der OSM-Hinweis steht dann darüber.
        val strip = profile != null
        if (profile != null) {
            ElevationStrip(profile, alongM, light, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(PROFILE_HEIGHT))
        }
        Text(
            "© OpenStreetMap-Mitwirkende",
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = if (strip) PROFILE_HEIGHT + 4.dp else 8.dp),
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

private val PROFILE_HEIGHT = 56.dp
