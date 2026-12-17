package io.github.ailnard.bikecomputer.recording

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow

/** Zählt bei jedem `onResume` der Activity hoch, damit der Hinweis nach der Rückkehr aus den Einstellungen neu prüft. */
object ResumeTick {
    val value = MutableStateFlow(0)
}

/**
 * Hinweis im Menü, solange Android die App im Akku optimiert (Lastenheft Kapitel 7:
 * OxygenOS beendet sonst Apps im Hintergrund). Verschwindet, sobald die Optimierung aus ist.
 * Öffnet die App-Info; der Dialog „Optimierung ignorieren“ direkt aus der App bräuchte eine
 * Berechtigung, die Google Play nur eingeschränkt erlaubt.
 */
@Composable
fun BatteryOptimizationHint() {
    val context = LocalContext.current
    val tick by ResumeTick.value.collectAsState()
    val optimized = remember(tick) { isOptimized(context) }
    if (!optimized) return
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(
            "Akku-Optimierung ist für diese App an. Das System kann dann die Aufzeichnung " +
                "bei dunklem Display beenden. In der App-Info unter „Akku“ „Uneingeschränkt“ " +
                "(bzw. „Nicht optimieren“ und Hintergrundaktivität erlauben) wählen.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
        OutlinedButton(onClick = { openAppInfo(context) }, modifier = Modifier.padding(top = 4.dp)) {
            Text("App-Info öffnen")
        }
    }
}

private fun isOptimized(context: Context): Boolean {
    val pm = context.getSystemService(PowerManager::class.java) ?: return false
    return !pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun openAppInfo(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
