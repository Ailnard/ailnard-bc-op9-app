package io.github.ailnard.bikecomputer.training

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ailnard.bikecomputer.core.TargetBand
import io.github.ailnard.bikecomputer.core.WorkoutStep
import io.github.ailnard.bikecomputer.pages.DisplaySettingsStore
import io.github.ailnard.bikecomputer.recording.RecordingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Menü „Training“ (TRN-1, TRN-5): ZWO-Datei importieren, Intervalle ansehen, Einheit während
 * einer Fahrt starten oder beenden. Bedient wird die laufende Einheit auf der Trainingsseite.
 */
@Composable
fun TrainingScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workout by WorkoutStore.workout.collectAsState()
    val session by WorkoutSession.status.collectAsState()
    val running = RecordingService.status.collectAsState().value.running
    val ftp = DisplaySettingsStore.settings.collectAsState().value.ftp
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { WorkoutStore.load(context) } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { WorkoutStore.import(context, uri) } }
            val text = r.fold({ "Einheit geladen: ${it.name ?: "ohne Namen"}" }, { "Einheit nicht geladen: ${it.message ?: it}" })
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("Zurück") }
            Spacer(Modifier.weight(1f))
            if (session == null) {
                // ZWO hat keinen festen MIME-Typ, der Import prüft den Inhalt.
                TextButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text("ZWO importieren") }
                if (workout != null) {
                    TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { WorkoutStore.remove(context) } } }) { Text("Löschen") }
                }
            }
        }
        val w = workout
        if (w == null) {
            Text("Keine Einheit. ZWO-Datei z. B. aus Zwift, TrainerRoad oder intervals.icu importieren.", Modifier.padding(8.dp))
            return@Column
        }
        Text(w.name ?: "Einheit ohne Namen", style = MaterialTheme.typography.headlineSmall)
        Text("${TargetBand.formatRemaining(w.durationS.toDouble())} · ${w.steps.size} Intervalle", style = MaterialTheme.typography.bodyMedium)
        w.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 3) }
        Spacer(Modifier.height(12.dp))
        when {
            session != null -> Button(onClick = { WorkoutSession.stop() }) { Text("Einheit beenden") }
            w.needsFtp && ftp == null -> Text("Zum Starten die FTP unter „Datenseiten und Zonen“ eintragen.")
            !running -> Text("Starten geht während einer Fahrt: erst die Aufzeichnung starten.")
            else -> Button(onClick = { WorkoutSession.start(w, ftp); onBack() }) { Text("Einheit starten") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            itemsIndexed(w.steps) { i, step ->
                val current = session?.state?.index == i
                Text(
                    (if (current) "▶ " else "") + stepLine(step, ftp),
                    Modifier.padding(vertical = 4.dp),
                    style = if (current) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                )
            }
        }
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
