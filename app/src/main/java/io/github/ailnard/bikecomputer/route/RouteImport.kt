package io.github.ailnard.bikecomputer.route

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.IntentCompat
import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.routing.RouteHints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** GPX aus „Teilen“ oder „Öffnen mit“ anderer Apps (KAR-3). */
object RouteImport {

    /** Die Datei-URI aus einem Teilen- oder Öffnen-Intent, sonst `null`. */
    fun uriOf(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        else -> null
    }

    /** Importiert im Hintergrund und meldet das Ergebnis als kurze Einblendung. */
    fun importWithToast(context: Context, scope: CoroutineScope, uri: Uri) {
        val app = context.applicationContext
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { RouteStore.import(app, uri) } }
            val text = result.fold(
                onSuccess = { "Route geladen: ${summary(it)}" },
                onFailure = { "Route nicht geladen: ${it.message ?: it}" },
            )
            Toast.makeText(app, text, Toast.LENGTH_LONG).show()
            result.getOrNull()?.let { RouteHints.computeWithToast(app, it) }
        }
    }

    /** z. B. „Runde Ammersee · 84,3 km · 650 hm“ */
    fun summary(route: GpxRoute): String = listOfNotNull(
        route.name,
        String.format(Locale.GERMANY, "%.1f km", route.lengthM / 1000),
        route.climbM?.let { String.format(Locale.GERMANY, "%.0f hm", it) },
    ).joinToString(" · ")
}
