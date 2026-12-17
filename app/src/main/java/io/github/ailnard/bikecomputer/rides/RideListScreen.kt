package io.github.ailnard.bikecomputer.rides

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.ailnard.bikecomputer.core.DataFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Liste der beendeten Fahrten mit Teilen und Löschen (EXP-2, EXP-3). */
@Composable
fun RideListScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val archive = remember { RideArchive(context) }
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var rides by remember { mutableStateOf<List<RideArchive.Entry>?>(null) }
    var toDelete by remember { mutableStateOf<RideArchive.Entry?>(null) }
    BackHandler(onBack = onBack)

    LaunchedEffect(reload) { rides = withContext(Dispatchers.IO) { archive.list() } }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Zurück") }
            Text("Fahrten", style = MaterialTheme.typography.titleLarge)
        }
        val list = rides
        when {
            list == null -> Text("Wird geladen …", Modifier.padding(16.dp))
            list.isEmpty() -> Text("Noch keine beendete Fahrt.", Modifier.padding(16.dp))
            else -> LazyColumn(Modifier.fillMaxWidth()) {
                items(list, key = { it.startMs }) { entry ->
                    RideRow(
                        entry,
                        onShare = {
                            scope.launch {
                                val result = withContext(Dispatchers.IO) { runCatching { archive.fitFile(entry.startMs) } }
                                result.onSuccess { share(context, it, entry) }
                                    .onFailure { Toast.makeText(context, "FIT-Datei nicht erstellt: ${it.message}", Toast.LENGTH_LONG).show() }
                            }
                        },
                        onDelete = { toDelete = entry },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    toDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Fahrt löschen?") },
            text = { Text("Fahrt vom ${dateText(entry.startMs)} endgültig löschen? Protokoll und FIT-Datei werden entfernt.") },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    scope.launch {
                        withContext(Dispatchers.IO) { archive.delete(entry.startMs) }
                        reload++
                    }
                }) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun RideRow(entry: RideArchive.Entry, onShare: () -> Unit, onDelete: () -> Unit) {
    val s = entry.summary
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(dateText(entry.startMs), style = MaterialTheme.typography.titleMedium)
        Text(
            "${DataFields.distanceKm(s.distanceM)} km · ${DataFields.duration(s.movingMs)} · " +
                (s.avgPower?.let { "Ø ${it.roundToInt()} W" } ?: "Ø – W"),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            "Akku: " + (s.batteryPercentPerHour?.let { "%.1f %%/h".format(Locale.GERMANY, it) } ?: "– (zu kurz oder geladen)"),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row {
            TextButton(onClick = onShare) { Text("Teilen (FIT)") }
            TextButton(onClick = onDelete) { Text("Löschen") }
        }
    }
}

private fun dateText(ms: Long): String = SimpleDateFormat("EE dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date(ms))

/** Android-Menü „Teilen“ mit befristeter Leseerlaubnis für die eine Datei. Upload zu Strava bleibt Handarbeit (EXP-2). */
private fun share(context: Context, file: java.io.File, entry: RideArchive.Entry) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/octet-stream"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Radfahrt ${dateText(entry.startMs)}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "FIT-Datei teilen"))
}
