package io.github.ailnard.bikecomputer.pages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ailnard.bikecomputer.core.DataField
import io.github.ailnard.bikecomputer.core.DisplaySettings
import io.github.ailnard.bikecomputer.core.ZoneModel

/** Seiten belegen, FTP, Maximalpuls und Zonen einstellen (ANZ-1, ANZ-6). Jede gültige Eingabe wird sofort gespeichert. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    remember { DisplaySettingsStore.load(context); true }
    val s by DisplaySettingsStore.settings.collectAsState()
    fun update(change: (DisplaySettings) -> DisplaySettings) = DisplaySettingsStore.update(context, change)
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Zurück") }
            Text("Datenseiten und Zonen", style = MaterialTheme.typography.titleLarge)
        }

        Section("Design")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Helles Sonnendesign", modifier = Modifier.weight(1f))
            Switch(checked = s.sunDesign, onCheckedChange = { on -> update { it.copy(sunDesign = on) } })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Karte nach Norden (sonst in Fahrtrichtung)", modifier = Modifier.weight(1f))
            Switch(checked = s.mapNorthUp, onCheckedChange = { on -> update { it.copy(mapNorthUp = on) } })
        }

        Section("Leistung")
        NumberSetting("FTP in W", s.ftp, DisplaySettings.FTP_RANGE) { v -> update { it.copy(ftp = v) } }
        BoundsSetting("Obergrenzen Zone 1–6 in % FTP", s.powerBounds, ZoneModel.POWER_BOUNDS) { b ->
            update { it.copy(powerBounds = b) }
        }

        Section("Puls")
        NumberSetting("Maximalpuls in 1/min", s.maxHeartRate, DisplaySettings.MAX_HR_RANGE) { v ->
            update { it.copy(maxHeartRate = v) }
        }
        BoundsSetting("Obergrenzen Zone 1–4 in % Maximalpuls", s.heartRateBounds, ZoneModel.HEART_RATE_BOUNDS) { b ->
            update { it.copy(heartRateBounds = b) }
        }

        Section("Sparansicht und Abdunkeln")
        NumberSetting(
            "Abdunkeln nach s (0 = nie)", s.dimAfterS, DisplaySettings.DIM_RANGE,
            hint = "Hell bei Berührung, Runde oder Pause. Vorgabe: 8",
        ) { v -> if (v != null) update { it.copy(dimAfterS = v) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sparansicht (erste Seite)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val saver = s.saverFields
            if (saver.size > DisplaySettings.SAVER_FIELD_COUNT.first) {
                TextButton(onClick = { update { it.copy(saverFields = saver.dropLast(1)) } }) { Text("Feld −") }
            }
            if (saver.size < DisplaySettings.SAVER_FIELD_COUNT.last) {
                TextButton(onClick = { update { it.copy(saverFields = saver + DataField.SPEED) } }) { Text("Feld +") }
            }
        }
        s.saverFields.forEachIndexed { f, field ->
            FieldPicker(f + 1, field) { chosen ->
                update { it.copy(saverFields = it.saverFields.mapIndexed { i, old -> if (i == f) chosen else old }) }
            }
        }

        Text("Kartenseite: 6 Felder unter der Karte", style = MaterialTheme.typography.titleMedium)
        s.mapFields.forEachIndexed { f, field ->
            FieldPicker(f + 1, field) { chosen ->
                update { it.copy(mapFields = it.mapFields.mapIndexed { i, old -> if (i == f) chosen else old }) }
            }
        }

        Section("Seiten")
        s.pages.forEachIndexed { p, fields ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Seite ${p + 2}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (fields.size > 1) TextButton(onClick = { update { it.setPage(p, fields.dropLast(1)) } }) { Text("Feld −") }
                if (fields.size < DisplaySettings.MAX_FIELDS) {
                    TextButton(onClick = { update { it.setPage(p, fields + DataField.SPEED) } }) { Text("Feld +") }
                }
                if (s.pages.size > 1) {
                    TextButton(onClick = { update { it.copy(pages = it.pages.filterIndexed { i, _ -> i != p }) } }) {
                        Text("Löschen")
                    }
                }
            }
            fields.forEachIndexed { f, field ->
                FieldPicker(f + 1, field) { chosen ->
                    update { it.setPage(p, fields.mapIndexed { i, old -> if (i == f) chosen else old }) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
        }
        Row {
            if (s.pages.size < DisplaySettings.MAX_PAGES) {
                OutlinedButton(onClick = { update { it.copy(pages = it.pages + listOf(listOf(DataField.SPEED))) } }) {
                    Text("Seite hinzufügen")
                }
            }
            Spacer(Modifier.padding(6.dp))
            OutlinedButton(onClick = { update { it.copy(pages = DisplaySettings.DEFAULT_PAGES) } }) {
                Text("Standardseiten")
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

private fun DisplaySettings.setPage(index: Int, fields: List<DataField>) =
    copy(pages = pages.mapIndexed { i, p -> if (i == index) fields else p })

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(16.dp))
    Text(title, style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(4.dp))
}

/** Zahl mit erlaubtem Bereich; leer = nicht gesetzt. Ungültiges wird angezeigt, aber nicht gespeichert. */
@Composable
private fun NumberSetting(
    label: String,
    value: Int?,
    range: IntRange,
    hint: String = "Leer lassen: keine Zonen",
    onValid: (Int?) -> Unit,
) {
    var text by remember { mutableStateOf(value?.toString() ?: "") }
    val parsed = text.trim().toIntOrNull()
    val error = text.isNotBlank() && (parsed == null || parsed !in range)
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            val v = t.trim().toIntOrNull()
            if (t.isBlank()) onValid(null) else if (v != null && v in range) onValid(v)
        },
        label = { Text(label) },
        isError = error,
        supportingText = { Text(if (error) "Erlaubt: ${range.first} bis ${range.last}" else hint) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun BoundsSetting(label: String, value: List<Double>, default: List<Double>, onValid: (List<Double>) -> Unit) {
    fun show(b: List<Double>) = b.joinToString(", ") { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
    var text by remember { mutableStateOf(show(value)) }
    val error = DisplaySettings.parseBounds(text, default.size) == null
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            DisplaySettings.parseBounds(t, default.size)?.let(onValid)
        },
        label = { Text(label) },
        isError = error,
        supportingText = {
            Text(if (error) "${default.size} aufsteigende Zahlen, durch Komma getrennt" else "Vorgabe: ${show(default)}")
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FieldPicker(number: Int, field: DataField, onChoose: (DataField) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("$number. ${field.label}") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DataField.entries.forEach { f ->
                DropdownMenuItem(text = { Text(f.label) }, onClick = { open = false; onChoose(f) })
            }
        }
    }
}
