package io.github.ailnard.bikecomputer.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ailnard.bikecomputer.core.BlockForm
import io.github.ailnard.bikecomputer.core.IntervalForm
import io.github.ailnard.bikecomputer.core.TargetType
import io.github.ailnard.bikecomputer.core.WorkoutDraft
import io.github.ailnard.bikecomputer.core.WorkoutForm
import io.github.ailnard.bikecomputer.core.WorkoutStep.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Arten für einzelne Intervalle; Belastung und Erholung gibt es nur in Wiederholungen. */
private val SINGLE_KINDS = listOf(Kind.WARMUP, Kind.STEADY, Kind.RAMP, Kind.FREE, Kind.MAX, Kind.COOLDOWN)

/**
 * Trainingseditor (TRN-6): Name, Blöcke aus einzelnen Intervallen oder Wiederholungen mit
 * Belastung und Erholung, je Dauer und Ziel in % FTP, Watt, Pulsbereich oder frei.
 * [id] `null` legt beim Speichern eine neue Einheit an. [onDone] bekommt die gespeicherte ID
 * oder `null` bei Abbruch.
 */
@Composable
fun WorkoutEditor(initial: WorkoutDraft, id: String?, onDone: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val start = remember { WorkoutForm.from(initial) }
    var form by remember { mutableStateOf(start) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val cancel = { if (form != start) confirmDiscard = true else onDone(null) }
    BackHandler(onBack = cancel)

    fun save() {
        val draft = try {
            form.toDraft()
        } catch (e: Exception) {
            error = e.message
            return
        }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { WorkoutStore.save(context, id, draft) } }
                .onSuccess { onDone(it.id) }
                .onFailure { error = it.message ?: it.toString() }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = cancel) { Text("Abbrechen") }
            Spacer(Modifier.weight(1f))
            Text(WorkoutForm.formatDuration(form.durationS), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = ::save) { Text("Speichern") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(4.dp)) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(
                    value = form.name, onValueChange = { form = form.copy(name = it); error = null },
                    label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            itemsIndexed(form.blocks, key = { _, b -> b.key }) { i, b ->
                BlockCard(
                    b, i + 1, first = i == 0, last = i == form.blocks.lastIndex,
                    onChange = { nb -> form = form.update(b.key) { nb }; error = null },
                    onMove = { d -> form = form.move(b.key, d) },
                    onDuplicate = { form = form.duplicate(b.key) },
                    onRemove = { form = form.remove(b.key) },
                )
            }
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { form = form.addInterval() }, Modifier.weight(1f)) { Text("+ Intervall") }
                    OutlinedButton(onClick = { form = form.addRepeat() }, Modifier.weight(1f)) { Text("+ Wiederholung") }
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Änderungen verwerfen?") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onDone(null) }) { Text("Verwerfen") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Weiter bearbeiten") } },
        )
    }
}

@Composable
private fun BlockCard(
    b: BlockForm,
    nr: Int,
    first: Boolean,
    last: Boolean,
    onChange: (BlockForm) -> Unit,
    onMove: (Int) -> Unit,
    onDuplicate: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$nr", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(28.dp))
                if (b.repeat) {
                    NumberField(b.count, "Wiederholungen", Modifier.width(140.dp)) { onChange(b.copy(count = it)) }
                } else {
                    KindChooser(b.on.kind) { onChange(b.copy(on = b.on.withKind(it))) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onMove(-1) }, enabled = !first) { Text("▲") }
                TextButton(onClick = { onMove(1) }, enabled = !last) { Text("▼") }
            }
            if (b.repeat) {
                Text("Belastung", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                IntervalFields(b.on) { onChange(b.copy(on = it)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = b.off != null, onCheckedChange = { on ->
                        onChange(b.copy(off = if (on) IntervalForm(Kind.OFF, "1:00", TargetType.FTP, "50") else null))
                    })
                    Text("Erholung", style = MaterialTheme.typography.labelLarge)
                }
                b.off?.let { off -> IntervalFields(off) { onChange(b.copy(off = it)) } }
            } else {
                IntervalFields(b.on) { onChange(b.copy(on = it)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDuplicate) { Text("Verdoppeln") }
                TextButton(onClick = onRemove) { Text("Entfernen") }
            }
        }
    }
}

@Composable
private fun KindChooser(kind: Kind, onChoose: (Kind) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(kind.label + " ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (k in SINGLE_KINDS) DropdownMenuItem(text = { Text(k.label) }, onClick = { open = false; onChoose(k) })
        }
    }
}

/** Dauer und Ziel eines Intervalls. */
@Composable
private fun IntervalFields(f: IntervalForm, onChange: (IntervalForm) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = f.duration, onValueChange = { onChange(f.copy(duration = it)) },
                label = { Text("Dauer m:ss") }, singleLine = true, modifier = Modifier.width(130.dp),
            )
            if (f.targetAllowed) {
                when (f.type) {
                    TargetType.FTP -> {
                        NumberField(f.from, if (f.rampAllowed) "% von" else "% FTP", Modifier.weight(1f), decimal = true) { onChange(f.copy(from = it)) }
                        if (f.rampAllowed) NumberField(f.to, "% bis", Modifier.weight(1f), decimal = true) { onChange(f.copy(to = it)) }
                    }
                    TargetType.WATTS -> NumberField(f.from, "Watt", Modifier.weight(1f)) { onChange(f.copy(from = it)) }
                    TargetType.HEART_RATE -> {
                        NumberField(f.from, "Puls von", Modifier.weight(1f)) { onChange(f.copy(from = it)) }
                        NumberField(f.to, "bis", Modifier.weight(1f)) { onChange(f.copy(to = it)) }
                    }
                    TargetType.NONE -> Unit
                }
            }
        }
        if (f.targetAllowed) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in TargetType.entries) {
                    FilterChip(
                        selected = f.type == t,
                        onClick = {
                            if (t != f.type) onChange(f.copy(type = t, from = defaultFrom(t), to = if (t == TargetType.HEART_RATE) "150" else ""))
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        }
    }
}

private fun defaultFrom(t: TargetType) = when (t) {
    TargetType.FTP -> "75"
    TargetType.WATTS -> "200"
    TargetType.HEART_RATE -> "140"
    TargetType.NONE -> ""
}

@Composable
private fun NumberField(value: String, label: String, modifier: Modifier, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
    )
}
