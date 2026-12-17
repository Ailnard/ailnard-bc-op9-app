package io.github.ailnard.bikecomputer

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import io.github.ailnard.bikecomputer.pages.LocalPageColors
import io.github.ailnard.bikecomputer.pages.PageColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import io.github.ailnard.bikecomputer.pages.DisplaySettingsStore
import io.github.ailnard.bikecomputer.pages.SettingsScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import io.github.ailnard.bikecomputer.pages.DataPage
import io.github.ailnard.bikecomputer.pages.rememberPageSnapshot
import io.github.ailnard.bikecomputer.recording.RecordingPanel
import io.github.ailnard.bikecomputer.recording.RecordingService
import io.github.ailnard.bikecomputer.sensors.SensorScreen
import io.github.ailnard.bikecomputer.rides.RideListScreen
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private val ota = OtaController(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ota.onCreate(intent)
        setContent {
            AppTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var showSensors by rememberSaveable { mutableStateOf(false) }
                    var showSettings by rememberSaveable { mutableStateOf(false) }
                    var showRides by rememberSaveable { mutableStateOf(false) }
                    when {
                        showSensors -> SensorScreen(onBack = { showSensors = false })
                        showSettings -> SettingsScreen(onBack = { showSettings = false })
                        showRides -> RideListScreen(onBack = { showRides = false })
                        else -> MainPager {
                            HomeScreen(
                                onSensors = { showSensors = true },
                                onSettings = { showSettings = true },
                                onRides = { showRides = true },
                            ) {
                                ota.Content()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        ota.onNewIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        ota.onResume()
    }
}

/**
 * Datenseiten zum Wischen (ANZ-1), als letzte Seite das Menü mit Start und Sensoren.
 * Läuft eine Fahrt, öffnet die App auf der ersten Datenseite, sonst auf dem Menü.
 */
@Composable
fun MainPager(menu: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { DisplaySettingsStore.load(context); true }
    val settings = DisplaySettingsStore.settings.collectAsState().value
    val pages = settings.pages
    var locked by rememberSaveable { mutableStateOf(false) }
    val pagerState = rememberPagerState(
        initialPage = if (RecordingService.status.value.running) 0 else pages.size,
        pageCount = { pages.size + 1 },
    )
    val snapshot = rememberPageSnapshot()
    // Gesperrt: kein Wischen, die Seite bleibt stehen (ANZ-5).
    CompositionLocalProvider(LocalPageColors provides if (settings.sunDesign) PageColors.SUN else PageColors.BLACK) {
        HorizontalPager(pagerState, Modifier.fillMaxSize().safeDrawingPadding(), userScrollEnabled = !locked) { page ->
            if (page < pages.size) {
                DataPage(pages[page], snapshot, page, pages.size, locked) { locked = it }
            } else {
                menu()
            }
        }
    }
}

/** Reines Schwarz mit weißer Schrift (OLED) oder helles Sonnendesign (ANZ-3). */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { DisplaySettingsStore.load(context); true }
    val sun = DisplaySettingsStore.settings.collectAsState().value.sunDesign
    val colors = if (sun) {
        lightColorScheme(background = Color.White, surface = Color.White, onBackground = Color.Black, onSurface = Color.Black)
    } else {
        darkColorScheme(background = Color.Black, surface = Color.Black, onBackground = Color.White, onSurface = Color.White)
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun HomeScreen(onSensors: () -> Unit, onSettings: () -> Unit, onRides: () -> Unit, updateSection: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Ailnard Bikecomputer", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR})",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Installiert über: ${installerName(LocalContext.current)}",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(32.dp))
        RecordingPanel()
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onRides) { Text("Fahrten") }
        TextButton(onClick = onSensors) { Text("Sensoren") }
        TextButton(onClick = onSettings) { Text("Datenseiten und Zonen") }
        Spacer(Modifier.height(16.dp))
        updateSection()
    }
}

/** Which app installed this one (the "installer of record"). */
fun installerName(context: Context): String = try {
    val pm = context.packageManager
    val pkg = pm.getInstallSourceInfo(context.packageName).installingPackageName
    when (pkg) {
        null -> "unbekannt"
        context.packageName -> "diese App (OTA)"
        "com.android.vending" -> "Google Play"
        else -> pkg
    }
} catch (e: Exception) {
    "unbekannt"
}
