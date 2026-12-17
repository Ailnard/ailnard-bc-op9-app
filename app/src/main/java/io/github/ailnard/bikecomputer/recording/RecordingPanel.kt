package io.github.ailnard.bikecomputer.recording

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale

private val PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.POST_NOTIFICATIONS,
)

private fun hasLocation(context: Context) =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/**
 * Vorläufiges Test-Bedienfeld für den Aufzeichnungsdienst (AP02.1).
 * Die eigentliche Bedienung (Start, Pause, Runde, Beenden) folgt in AP02.3.
 */
@Composable
fun RecordingPanel() {
    val context = LocalContext.current
    val status by RecordingService.status.collectAsState()
    var simulated by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var resume by remember { mutableStateOf(false) }
    // Liegt noch eine abgebrochene Fahrt im Protokoll? Neu prüfen, sobald die Aufzeichnung endet.
    var unfinished by remember(status.running) {
        mutableStateOf(!status.running && runCatching { RideLogFile(context).hasUnfinished() }.getOrDefault(false))
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLocation(context)) {
            denied = false
            RecordingService.start(context, simulated, resume)
        } else {
            denied = true
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (status.running) {
            Button(onClick = { RecordingService.stop(context) }) { Text("Aufzeichnung stoppen") }
        } else if (unfinished) {
            Text("Eine Fahrt wurde nicht beendet.")
            Spacer(Modifier.height(8.dp))
            Row {
                Button(onClick = {
                    resume = true
                    if (hasLocation(context)) RecordingService.start(context, simulated, true) else launcher.launch(PERMISSIONS)
                }) { Text("Fortsetzen") }
                Spacer(Modifier.width(12.dp))
                Button(onClick = {
                    runCatching { RideLogFile(context).finishUnfinished() }
                    unfinished = false
                }) { Text("Abschließen") }
            }
        } else {
            Button(onClick = {
                resume = false
                if (hasLocation(context)) RecordingService.start(context, simulated) else launcher.launch(PERMISSIONS)
            }) { Text("Aufzeichnung starten") }
        }
        if (!status.running) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = simulated, onCheckedChange = { simulated = it })
                Spacer(Modifier.width(4.dp))
                Text("Simulator statt GPS")
            }
        }
        if (denied) {
            Text("Ohne Standortberechtigung keine Aufzeichnung.", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(8.dp))
        Text(statusText(status), style = MaterialTheme.typography.bodySmall)
    }
}

private fun statusText(s: RecordingStatus): String {
    val source = if (s.simulated) "Simulator" else "GPS"
    if (!s.running && s.sampleCount == 0) return "Keine Aufzeichnung"
    val head = (if (s.running) "Läuft ($source)" else "Gestoppt ($source)") + ", ${s.sampleCount} Datenpunkte"
    val p = s.last ?: return "$head\nWarte auf ersten Datenpunkt …"
    fun f(v: Double?, fmt: String) = v?.let { String.format(Locale.GERMANY, fmt, it) } ?: "–"
    return head +
        "\nPosition: ${f(p.lat, "%.5f")}, ${f(p.lon, "%.5f")} (± ${f(p.gpsAccuracyM, "%.0f")} m)" +
        "\nTempo: ${f(p.speedMps?.times(3.6), "%.1f")} km/h · Höhe: ${f(p.gpsAltitudeM, "%.0f")} m"
}
