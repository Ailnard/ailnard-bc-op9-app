package io.github.ailnard.bikecomputer.recording

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ailnard.bikecomputer.core.RideState
import io.github.ailnard.bikecomputer.core.RideStats
import io.github.ailnard.bikecomputer.core.SensorType
import java.util.Locale

private val PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
    Manifest.permission.POST_NOTIFICATIONS,
)

private fun hasLocation(context: Context) =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/**
 * Einfache Bedienung der Aufzeichnung (REC-1): Start, Pause, Fortsetzen, Runde,
 * Beenden (nur lang drücken). Die eigentlichen Datenseiten folgen in AP05.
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
    fun startRide(resumeRide: Boolean) {
        resume = resumeRide
        if (hasLocation(context)) RecordingService.start(context, simulated, resumeRide) else launcher.launch(PERMISSIONS)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        status.stats?.let { RideValues(it, status.simulated) }
        if (status.running) {
            // Werte nur aus dem letzten Datenpunkt: fehlt einer, steht „--“ (SEN-3).
            val last = status.last
            SensorLine("Puls", "${last?.heartRate ?: "--"} /min", status.sensorLinks[SensorType.HEART_RATE])
            val balance = last?.leftBalancePercent?.let {
                String.format(Locale.GERMANY, " · L %.0f / R %.0f", it, 100 - it)
            } ?: ""
            SensorLine("Leistung", "${last?.power ?: "--"} W$balance", status.sensorLinks[SensorType.POWER])
            val cadenceLink = status.sensorLinks[SensorType.SPEED_CADENCE] ?: status.sensorLinks[SensorType.POWER]
            SensorLine("Trittfrequenz", "${last?.cadence ?: "--"} /min", cadenceLink)
            if (status.offsetSupported) {
                // Kurbel senkrecht, nicht treten: Der Sensor misst dann den Nullpunkt (SEN-5).
                TextButton(onClick = { RecordingService.calibrate(context) }) { Text("Nullpunkt abgleichen") }
            }
            status.offsetMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        Spacer(Modifier.height(16.dp))
        when {
            status.running -> RideControls(status.stats?.state)
            unfinished -> {
                Text("Eine Fahrt wurde nicht beendet.")
                Spacer(Modifier.height(8.dp))
                Row {
                    Button(onClick = { startRide(true) }) { Text("Fortsetzen") }
                    Spacer(Modifier.width(12.dp))
                    Button(onClick = {
                        runCatching { RideLogFile(context).finishUnfinished() }
                        unfinished = false
                    }) { Text("Abschließen") }
                }
            }
            else -> Button(onClick = { startRide(false) }) { Text("Fahrt starten") }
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
    }
}

/** Messwertzeile; [link] `false`: Sensor getrennt, `null`: keiner gekoppelt. */
@Composable
private fun SensorLine(label: String, value: String, link: Boolean?) {
    val suffix = when (link) {
        true -> ""
        false -> " (getrennt)"
        null -> ""
    }
    Text("$label: $value$suffix", style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun RideControls(state: RideState?) {
    val context = LocalContext.current
    var hint by remember { mutableStateOf(false) }
    Row {
        if (state == RideState.MANUAL_PAUSE) {
            Button(onClick = { RecordingService.resume(context) }) { Text("Weiter") }
        } else {
            Button(onClick = { RecordingService.pause(context) }) { Text("Pause") }
        }
        Spacer(Modifier.width(12.dp))
        Button(onClick = { RecordingService.lap(context) }) { Text("Runde") }
    }
    Spacer(Modifier.height(12.dp))
    // Beenden nur durch langes Drücken, damit ein versehentlicher Tipp die Fahrt nicht beendet.
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError,
        modifier = Modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = { hint = true },
                onLongPress = { hint = false; RecordingService.stop(context) },
            )
        },
    ) {
        Box(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) { Text("Beenden (lang drücken)") }
    }
    if (hint) Text("Zum Beenden lang drücken.", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun RideValues(s: RideStats, simulated: Boolean) {
    val stateText = when (s.state) {
        RideState.ACTIVE -> "Läuft"
        RideState.MANUAL_PAUSE -> "Pause"
        RideState.AUTO_PAUSE -> "Auto-Pause"
        RideState.STOPPED -> "Beendet"
        RideState.IDLE -> "Bereit"
    }
    Text(
        stateText + if (simulated) " (Simulator)" else "",
        style = MaterialTheme.typography.titleMedium,
    )
    Text(formatDuration(s.movingMs), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
    Text(
        "${fmt(s.distanceM / 1000, "%.2f")} km · ${fmt(s.speedKmh, "%.1f")} km/h · Runde ${(s.lap?.index ?: 0) + 1}",
        style = MaterialTheme.typography.titleMedium,
    )
}

private fun fmt(v: Double?, pattern: String) = v?.let { String.format(Locale.GERMANY, pattern, it) } ?: "–"

private fun formatDuration(ms: Long): String {
    val t = ms / 1000
    return String.format(Locale.GERMANY, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60)
}
