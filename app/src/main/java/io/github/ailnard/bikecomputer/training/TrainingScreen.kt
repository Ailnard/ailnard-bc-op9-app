package io.github.ailnard.bikecomputer.training

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ailnard.bikecomputer.core.TargetBand
import io.github.ailnard.bikecomputer.core.Workout
import io.github.ailnard.bikecomputer.core.WorkoutDraft
import io.github.ailnard.bikecomputer.core.WorkoutStep
import io.github.ailnard.bikecomputer.pages.DisplaySettingsStore
import io.github.ailnard.bikecomputer.recording.RecordingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Menü „Training“ (TRN-1, TRN-5, TRN-6): Liste der Einheiten, ZWO importieren; zu einer Einheit
 * die Intervalle, Starten oder Beenden während einer Fahrt, Kopieren und Löschen.
 * Bedient wird die laufende Einheit auf der Trainingsseite.
 */
@Composable
fun TrainingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workouts by WorkoutStore.workouts.collectAsState()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    /** Offener Editor: ID (`null` = neue Einheit) und Ausgangsstand. */
    var editing by remember { mutableStateOf<Pair<String?, WorkoutDraft>?>(null) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { WorkoutStore.load(context) } }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { WorkoutStore.import(context, uri) } }
            r.onSuccess { selectedId = it.id }
            toast(r.fold({ "Einheit geladen: ${it.name}" }, { "Einheit nicht geladen: ${it.message ?: it}" }))
        }
    }

    editing?.let { (id, draft) ->
        WorkoutEditor(draft, id) { saved ->
            editing = null
            if (saved != null) {
                selectedId = saved
                toast("Einheit gespeichert")
            }
        }
        return
    }

    val selected = selectedId?.let { id -> workouts.firstOrNull { it.id == id } }
    if (selected != null) {
        WorkoutDetail(
            selected,
            onBack = { selectedId = null },
            onEdit = { editing = selected.id to WorkoutDraft.from(selected.workout) },
            onCopy = {
                scope.launch {
                    val r = runCatching { withContext(Dispatchers.IO) { WorkoutStore.copy(context, selected.id) } }
                    r.onSuccess { selectedId = it.id }
                    toast(r.fold({ "Kopie angelegt: ${it.name}" }, { "Kopieren fehlgeschlagen: ${it.message ?: it}" }))
                }
            },
            onDelete = {
                scope.launch { withContext(Dispatchers.IO) { WorkoutStore.remove(context, selected.id) } }
                selectedId = null
            },
            onClose = onBack,
        )
        return
    }

    BackHandler(onBack = onBack)
    val session by WorkoutSession.status.collectAsState()
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("Zurück") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { editing = null to WorkoutDraft.template() }) { Text("Neu") }
            // ZWO hat keinen festen MIME-Typ, der Import prüft den Inhalt.
            TextButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text("ZWO importieren") }
        }
        Text("Training", style = MaterialTheme.typography.headlineSmall)
        if (workouts.isEmpty()) {
            Text("Keine Einheit. Mit „Neu“ eine anlegen oder eine ZWO-Datei z. B. aus Zwift, TrainerRoad oder intervals.icu importieren.", Modifier.padding(vertical = 8.dp))
            return@Column
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(workouts, key = { it.id }) { w ->
                val running = session?.workout == w.workout
                Column(Modifier.fillMaxWidth().clickable { selectedId = w.id }.padding(vertical = 10.dp)) {
                    Text((if (running) "▶ " else "") + w.name, style = MaterialTheme.typography.titleMedium)
                    Text(summary(w.workout), style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
            }
        }
    }
}

/** z. B. „1:02:00 · 14 Intervalle“. */
internal fun summary(w: Workout) = "${TargetBand.formatRemaining(w.durationS.toDouble())} · ${w.steps.size} Intervalle"

@Composable
private fun WorkoutDetail(
    stored: StoredWorkout,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val session by WorkoutSession.status.collectAsState()
    val running = RecordingService.status.collectAsState().value.running
    val ftp = DisplaySettingsStore.settings.collectAsState().value.ftp
    var confirmDelete by remember { mutableStateOf(false) }
    val w = stored.workout
    val thisRunning = session?.workout == w
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("Zurück") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text("Ändern") }
            TextButton(onClick = onCopy) { Text("Kopieren") }
            if (!thisRunning) TextButton(onClick = { confirmDelete = true }) { Text("Löschen") }
        }
        Text(stored.name, style = MaterialTheme.typography.headlineSmall)
        Text(summary(w), style = MaterialTheme.typography.bodyMedium)
        w.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 3) }
        Spacer(Modifier.height(12.dp))
        when {
            thisRunning -> Button(onClick = { WorkoutSession.stop() }) { Text("Einheit beenden") }
            session != null -> Text("Es läuft schon eine andere Einheit. Sie lässt sich auf der Trainingsseite schließen.")
            w.needsFtp && ftp == null -> Text("Zum Starten die FTP unter „Datenseiten und Zonen“ eintragen.")
            !running -> Text("Starten geht während einer Fahrt: erst die Aufzeichnung starten.")
            else -> Button(onClick = { WorkoutSession.start(w, ftp); onClose() }) { Text("Einheit starten") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(w.steps) { i, step ->
                val current = thisRunning && session?.state?.index == i
                Text(
                    (if (current) "▶ " else "") + stepLine(step, ftp),
                    Modifier.padding(vertical = 4.dp),
                    style = if (current) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Einheit löschen?") },
            text = { Text(stored.name) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

/** z. B. „Intervall 2/4 · 4:00 · 288 W“, „Einfahren · 10:00 · 45–75 % FTP“ ohne FTP oder „… · Puls 140–150“. */
internal fun stepLine(step: WorkoutStep, ftp: Int?): String {
    val name = step.kind.label + (step.repeat?.let { " $it/${step.repeats}" } ?: "")
    return "$name · ${TargetBand.formatRemaining(step.durationS.toDouble())} · ${targetText(step, ftp)}"
}

internal fun targetText(step: WorkoutStep, ftp: Int?): String {
    if (step.hrLow != null && step.hrHigh != null) return "Puls ${step.hrLow}–${step.hrHigh}"
    step.watts?.let { return "$it W" }
    val a = step.startFtp ?: return if (step.kind == WorkoutStep.Kind.MAX) "Vollgas" else "frei"
    val b = step.endFtp ?: a
    fun one(v: Double) = if (ftp != null) "${(v * ftp).roundToInt()}" else "${(v * 100).roundToInt()}"
    val unit = if (ftp != null) "W" else "% FTP"
    return if (kotlin.math.abs(a - b) < 1e-6) "${one(a)} $unit" else "${one(a)}–${one(b)} $unit"
}
