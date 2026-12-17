package io.github.ailnard.bikecomputer

import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

sealed interface UpdateState {
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Updater.Release) : UpdateState
    data class Downloading(val progress: Float) : UpdateState
    data object Installing : UpdateState
    data object NeedsPermission : UpdateState
    data class Error(val message: String) : UpdateState
}

/** GitHub flavor: checks GitHub Releases and installs updates itself. */
class OtaController(private val activity: ComponentActivity) {

    private var state by mutableStateOf<UpdateState>(UpdateState.Checking)

    fun onCreate(intent: Intent?) {
        if (!handleInstallStatus(intent)) checkForUpdate()
    }

    fun onNewIntent(intent: Intent) {
        handleInstallStatus(intent)
    }

    fun onResume() {
        // Back from the "install unknown apps" settings page.
        if (state == UpdateState.NeedsPermission && activity.packageManager.canRequestPackageInstalls()) {
            checkForUpdate()
        }
    }

    @Composable
    fun Content() {
        UpdateCard(state, ::checkForUpdate, ::downloadAndInstall)
    }

    private fun checkForUpdate() {
        state = UpdateState.Checking
        activity.lifecycleScope.launch {
            state = try {
                val latest = Updater.fetchLatest()
                if (latest.versionCode > BuildConfig.VERSION_CODE) {
                    UpdateState.Available(latest)
                } else {
                    UpdateState.UpToDate
                }
            } catch (e: Exception) {
                UpdateState.Error("Update-Prüfung fehlgeschlagen: ${e.message}")
            }
        }
    }

    private fun downloadAndInstall(release: Updater.Release) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            state = UpdateState.NeedsPermission
            activity.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}"),
                )
            )
            return
        }
        activity.lifecycleScope.launch {
            try {
                state = UpdateState.Downloading(0f)
                val apk = Updater.download(activity, release.apkUrl) {
                    state = UpdateState.Downloading(it)
                }
                state = UpdateState.Installing
                Updater.install(activity, apk)
            } catch (e: Exception) {
                state = UpdateState.Error("Update fehlgeschlagen: ${e.message}")
            }
        }
    }

    /**
     * Returns true if [intent] was a result from the package installer.
     * Lint reports UnsafeIntentLaunch here; it is safe because only intents
     * addressed to the non-exported InstallStatus alias are accepted, and
     * other apps cannot send those.
     */
    private fun handleInstallStatus(intent: Intent?): Boolean {
        if (intent?.action != Updater.ACTION_INSTALL_STATUS) return false
        // Only trust results that came through our non-exported alias.
        if (intent.component != Updater.installStatusComponent(activity)) return false
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm != null) activity.startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> state = UpdateState.UpToDate
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unbekannter Fehler"
                state = UpdateState.Error("Installation abgebrochen: $msg")
            }
        }
        return true
    }
}

@Composable
private fun UpdateCard(
    state: UpdateState,
    onCheck: () -> Unit,
    onInstall: (Updater.Release) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state) {
                UpdateState.Checking -> {
                    Text("Suche nach Updates …")
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                UpdateState.UpToDate -> {
                    Text("Du hast die neueste Version.")
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onCheck) { Text("Erneut prüfen") }
                }
                is UpdateState.Available -> {
                    Text(
                        "Update verfügbar: ${state.release.versionName}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (state.release.notes.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            state.release.notes,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onInstall(state.release) }) { Text("Jetzt installieren") }
                }
                is UpdateState.Downloading -> {
                    Text("Lade herunter … ${(state.progress * 100).toInt()} %")
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                UpdateState.Installing -> {
                    Text("Installiere …")
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                UpdateState.NeedsPermission -> {
                    Text(
                        "Bitte erlaube „Apps aus dieser Quelle zulassen“ und komm dann zurück.",
                        textAlign = TextAlign.Center,
                    )
                }
                is UpdateState.Error -> {
                    Text(state.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onCheck) { Text("Erneut versuchen") }
                }
            }
        }
    }
}
