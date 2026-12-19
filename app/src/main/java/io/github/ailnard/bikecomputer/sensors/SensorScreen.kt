package io.github.ailnard.bikecomputer.sensors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ailnard.bikecomputer.core.AxsBatteryBook
import io.github.ailnard.bikecomputer.core.AxsComponent
import io.github.ailnard.bikecomputer.core.KnownSensor
import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import io.github.ailnard.bikecomputer.recording.RecordingService

private val BT_PERMISSIONS = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

private fun hasBtPermissions(context: Context) = BT_PERMISSIONS.all {
    context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
}

/** Sensoren suchen, koppeln, benennen, entfernen (SEN-1). */
@Composable
fun SensorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scanner = remember { SensorScanner(context) }
    remember { SensorStore.load(context); true }
    val known by SensorStore.sensors.collectAsState()
    val recording by RecordingService.status.collectAsState()
    val found by scanner.found.collectAsState()
    val scanning by scanner.scanning.collectAsState()
    remember { AxsMonitor.load(context); true }
    val axs by AxsMonitor.components.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<KnownSensor?>(null) }

    BackHandler(onBack = onBack)
    DisposableEffect(Unit) { onDispose { scanner.stop() } }

    fun search() {
        message = if (!scanner.bluetoothOn) "Bluetooth ist ausgeschaltet." else null
        if (message == null) scanner.start()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasBtPermissions(context)) search() else message = "Ohne Bluetooth-Berechtigung keine Sensoren."
    }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Zurück") }
            Text("Sensoren", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(12.dp))
        Text("Gekoppelt", style = MaterialTheme.typography.titleMedium)
        if (known.isEmpty()) Text("Noch keine Sensoren gekoppelt.", style = MaterialTheme.typography.bodySmall)
        known.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name)
                    val battery = recording.batteries[s.address]?.let { " · Batterie $it %" } ?: ""
                    Text("${s.type.label} · ${s.address}$battery", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { renaming = s }) { Text("Umbenennen") }
                TextButton(onClick = { SensorStore.remove(context, s.address) }) { Text("Entfernen") }
            }
            HorizontalDivider()
        }

        Spacer(Modifier.height(24.dp))
        Text("SRAM AXS (nur Akkustand)", style = MaterialTheme.typography.titleMedium)
        val withBattery = axs.filter { it.battery != null }
        if (withBattery.isEmpty()) {
            Text(
                "Noch nichts empfangen. Bei laufender Suche oder Fahrt das Rad kurz bewegen. " +
                    "Die AXS-App muss geschlossen sein.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        withBattery.forEach { c -> AxsRow(c) }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { if (hasBtPermissions(context)) search() else launcher.launch(BT_PERMISSIONS) },
            enabled = !scanning,
        ) { Text(if (scanning) "Suche läuft …" else "Sensoren suchen") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val newOnes = found.filterNot { f -> known.any { it.address == f.address } }.sortedByDescending { it.rssi }
        if (scanning && newOnes.isEmpty()) {
            Text("Sensor aufwecken, z. B. Brustgurt anlegen.", style = MaterialTheme.typography.bodySmall)
        }
        newOnes.forEach { f ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable { SensorStore.add(context, KnownSensor(f.address, f.name, f.type)) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(f.name)
                    Text("${f.type.label} · Signal ${f.rssi} dBm", style = MaterialTheme.typography.bodySmall)
                }
                Text("Koppeln", color = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider()
        }
    }

    renaming?.let { s ->
        var text by remember(s.address) { mutableStateOf(s.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Sensor umbenennen") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (text.isNotBlank()) SensorStore.rename(context, s.address, text.trim())
                        renaming = null
                    },
                ) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Abbrechen") } },
        )
    }
}

/** Ein AXS-Teil mit letztem Akkustand und Uhrzeit (SEN-7). */
@Composable
private fun AxsRow(c: AxsComponent) {
    val b = c.battery ?: return
    val de = Locale.GERMANY
    val volts = "%.2f V".format(de, b.millivolts / 1000.0)
    val value = b.percent?.let { "$it % ($volts)" } ?: volts
    val time = c.batteryTimeMs?.let {
        val t = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
        DateTimeFormatter.ofPattern("d.M. HH:mm", de).format(t)
    }
    val low = AxsBatteryBook.isLow(c)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(c.label + " · " + value, color = if (low) MaterialTheme.colorScheme.error else Color.Unspecified)
        Text(
            listOfNotNull(
                b.status?.label,
                // Zur Prüfung: Weicht der vom Teil gemeldete Zustand ab, steht er dabei.
                b.reportedStatus?.takeIf { it != b.status }?.let { "Teil meldet: ${it.label}" },
                time?.let { "zuletzt $it" },
                c.address,
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    HorizontalDivider()
}
