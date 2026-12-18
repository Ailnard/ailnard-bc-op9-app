package io.github.ailnard.bikecomputer.map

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import io.github.ailnard.bikecomputer.route.RouteImport
import io.github.ailnard.bikecomputer.route.RouteStore
import io.github.ailnard.bikecomputer.routing.RouteRecalc
import io.github.ailnard.bikecomputer.routing.RoutingProfile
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Karten verwalten (Menü „Karte“): Regionsauszug importieren oder löschen, Karte frei
 * verschieben und zoomen. Während der Fahrt zeigt die Wischseite [MapPage] die Karte.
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
    // Ziel aus langem Tippen auf die Karte (NAV-4), wartet auf Bestätigung.
    var target by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    val route by RouteStore.route.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { RouteStore.load(context) } }
    val routePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) RouteImport.importWithToast(context, scope, uri)
    }

    LaunchedEffect(reload) {
        map = null
        runCatching {
            withContext(Dispatchers.IO) {
                val active = MapFiles.active(context)
                active to MapFiles.styleJson(context, active.file, light = false)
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
            OfflineMap(
                current.second, current.first.header, position = null, northUp = true, gestures = true, Modifier.fillMaxSize(),
                route = route, onLongPress = { lat, lon -> target = lat to lon },
            )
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
        // Bedienung oben auf dunklem, halbdurchsichtigem Balken: unter der Statusleiste und auf
        // jeder Karte lesbar. Der Balken reicht hinter die Statusleiste, damit deren Symbole lesbar bleiben.
        val buttons = ButtonDefaults.textButtonColors(contentColor = Color.White)
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth().background(SCRIM).statusBarsPadding().padding(horizontal = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack, colors = buttons) { Text("Zurück") }
                Spacer(Modifier.weight(1f))
                if (!importing) {
                    // MIME-Typen sind für .pmtiles nicht festgelegt, deshalb alle Dateien zeigen.
                    TextButton(onClick = { picker.launch(arrayOf("*/*")) }, colors = buttons) { Text("Karte importieren") }
                    if (current?.first?.imported == true) {
                        TextButton(onClick = {
                            map = null
                            scope.launch {
                                withContext(Dispatchers.IO) { MapFiles.removeImported(context) }
                                reload++
                            }
                        }, colors = buttons) { Text("Karte löschen") }
                    }
                }
            }
            // Route (KAR-3): GPX importieren oder löschen, auch über „Teilen“ aus anderen Apps.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                // GPX hat oft keinen festen MIME-Typ, deshalb alle Dateien zeigen; der Import prüft den Inhalt.
                TextButton(onClick = { routePicker.launch(arrayOf("*/*")) }, colors = buttons) { Text("Route importieren") }
                if (route != null) {
                    TextButton(onClick = {
                        scope.launch { withContext(Dispatchers.IO) { RouteStore.remove(context) } }
                    }, colors = buttons) { Text("Route löschen") }
                }
            }
            // Routing (NAV-4): Profil wählen, aktive Route mit BRouter neu berechnen. Ziel: lange auf die Karte tippen.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                // Profil für BRouter (NAV-4): Tippen wechselt zwischen Rennrad und Gravel.
                val profile by RoutingProfile.kind.collectAsState()
                LaunchedEffect(Unit) { RoutingProfile.get(context) }
                profile?.let { p ->
                    TextButton(onClick = {
                        RoutingProfile.set(context, if (p == RoutingProfile.Kind.ROAD) RoutingProfile.Kind.GRAVEL else RoutingProfile.Kind.ROAD)
                    }, colors = buttons) { Text(p.label) }
                }
                route?.let { r ->
                    TextButton(onClick = { RouteRecalc.startToEnd(context, scope, r) }, colors = buttons) { Text("Mit BRouter") }
                }
            }
        }
        target?.let { t -> TargetDialog(context, scope, t) { target = null } }
        // Hinweise unten, ebenfalls auf dem Balken und über der Navigationsleiste.
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(SCRIM).navigationBarsPadding().padding(8.dp)) {
            val info = Color(0xFFCCCCCC)
            route?.let {
                Text("Route: " + RouteImport.summary(it), color = info, style = MaterialTheme.typography.labelSmall)
            }
            Row {
                current?.first?.let { m ->
                    Text(
                        if (m.imported) "Eigene Karte · ${m.file.length() / 1_000_000} MB · Zoom ${m.header.minZoom}–${m.header.maxZoom}"
                        else "Testkarte Florenz · eigene Karte siehe docs/karten.md",
                        Modifier.weight(1f),
                        color = info,
                        style = MaterialTheme.typography.labelSmall,
                    )
                } ?: Spacer(Modifier.weight(1f))
                // Hinweis nach ODbL, solange MapLibres eigener Hinweis aus ist.
                Text("© OpenStreetMap-Mitwirkende", color = info, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun TargetDialog(context: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, target: Pair<Double, Double>, onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Route hierher?") },
        text = { Text("Ab der aktuellen Position mit dem Profil ${RoutingProfile.get(context).label}. Die aktive Route wird ersetzt.") },
        confirmButton = {
            TextButton(onClick = { RouteRecalc.toTarget(context, scope, target.first, target.second); onDone() }) { Text("Berechnen") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Abbrechen") } },
    )
}

/** Dunkler, halbdurchsichtiger Hintergrund für Bedienung und Hinweise über der Karte. */
private val SCRIM = Color(0xB3000000)
