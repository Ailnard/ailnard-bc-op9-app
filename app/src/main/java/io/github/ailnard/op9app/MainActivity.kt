package io.github.ailnard.op9app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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

class MainActivity : ComponentActivity() {

    private var updateState by mutableStateOf<UpdateState>(UpdateState.Checking)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (!handleInstallStatus(intent)) checkForUpdate()
        setContent {
            AppTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    HomeScreen(
                        state = updateState,
                        onCheck = ::checkForUpdate,
                        onInstall = ::downloadAndInstall,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleInstallStatus(intent)
    }

    override fun onResume() {
        super.onResume()
        // Back from the "install unknown apps" settings page.
        if (updateState == UpdateState.NeedsPermission && packageManager.canRequestPackageInstalls()) {
            checkForUpdate()
        }
    }

    private fun checkForUpdate() {
        updateState = UpdateState.Checking
        lifecycleScope.launch {
            updateState = try {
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
        if (!packageManager.canRequestPackageInstalls()) {
            updateState = UpdateState.NeedsPermission
            startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            )
            return
        }
        lifecycleScope.launch {
            try {
                updateState = UpdateState.Downloading(0f)
                val apk = Updater.download(this@MainActivity, release.apkUrl) {
                    updateState = UpdateState.Downloading(it)
                }
                updateState = UpdateState.Installing
                Updater.install(this@MainActivity, apk)
            } catch (e: Exception) {
                updateState = UpdateState.Error("Update fehlgeschlagen: ${e.message}")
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
        if (intent.component != Updater.installStatusComponent(this)) return false
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm != null) startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> updateState = UpdateState.UpToDate
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unbekannter Fehler"
                updateState = UpdateState.Error("Installation abgebrochen: $msg")
            }
        }
        return true
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val ctx = LocalContext.current
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun HomeScreen(
    state: UpdateState,
    onCheck: () -> Unit,
    onInstall: (Updater.Release) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Hallo OP9 Pro!", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(4.dp))
        Text("Test-Update 1.0.5", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Installiert über: ${installerName(LocalContext.current)}",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(32.dp))
        UpdateCard(state, onCheck, onInstall)
    }
}

/** Which app installed this one (the "installer of record"). */
fun installerName(context: Context): String = try {
    val pm = context.packageManager
    val pkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        pm.getInstallSourceInfo(context.packageName).installingPackageName
    } else {
        @Suppress("DEPRECATION")
        pm.getInstallerPackageName(context.packageName)
    }
    when (pkg) {
        null -> "unbekannt"
        context.packageName -> "diese App (OTA)"
        else -> pkg
    }
} catch (e: Exception) {
    "unbekannt"
}

@Composable
fun UpdateCard(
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
