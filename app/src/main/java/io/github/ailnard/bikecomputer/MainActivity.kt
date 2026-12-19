package io.github.ailnard.bikecomputer

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import io.github.ailnard.bikecomputer.pages.ScreenDimmer
import io.github.ailnard.bikecomputer.pages.ScreenWake
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import io.github.ailnard.bikecomputer.route.RouteImport
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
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
import androidx.compose.runtime.key
import io.github.ailnard.bikecomputer.core.PageLoop
import io.github.ailnard.bikecomputer.pages.DisplaySettingsStore
import io.github.ailnard.bikecomputer.pages.SettingsScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import io.github.ailnard.bikecomputer.pages.DataPage
import io.github.ailnard.bikecomputer.pages.rememberPageSnapshot
import io.github.ailnard.bikecomputer.recording.BatteryOptimizationHint
import io.github.ailnard.bikecomputer.recording.RecordingPanel
import io.github.ailnard.bikecomputer.recording.ResumeTick
import io.github.ailnard.bikecomputer.recording.RecordingService
import io.github.ailnard.bikecomputer.sensors.SensorScreen
import io.github.ailnard.bikecomputer.sensors.AxsMonitor
import io.github.ailnard.bikecomputer.rides.RideListScreen
import io.github.ailnard.bikecomputer.map.MapPage
import io.github.ailnard.bikecomputer.map.MapScreen
import io.github.ailnard.bikecomputer.training.TrainingScreen
import io.github.ailnard.bikecomputer.training.WorkoutSession
import io.github.ailnard.bikecomputer.pages.TrainingPage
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
        // GPX über „Teilen“ oder „Öffnen mit“ (KAR-3). Nach einer Drehung nicht noch einmal importieren.
        if (savedInstanceState == null) importRoute(intent)
        setContent {
            AppTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var showSensors by rememberSaveable { mutableStateOf(false) }
                    var showSettings by rememberSaveable { mutableStateOf(false) }
                    var showRides by rememberSaveable { mutableStateOf(false) }
                    var showMap by rememberSaveable { mutableStateOf(false) }
                    var showTraining by rememberSaveable { mutableStateOf(false) }
                    when {
                        showSensors -> SensorScreen(onBack = { showSensors = false })
                        showSettings -> SettingsScreen(onBack = { showSettings = false })
                        showRides -> RideListScreen(onBack = { showRides = false })
                        showMap -> MapScreen(onBack = { showMap = false })
                        showTraining -> TrainingScreen(onBack = { showTraining = false })
                        else -> MainPager {
                            HomeScreen(
                                onSensors = { showSensors = true },
                                onSettings = { showSettings = true },
                                onRides = { showRides = true },
                                onMap = { showMap = true },
                                onTraining = { showTraining = true },
                            ) {
                                ota.Content()
                            }
                        }
                    }
                }
            }
        }
    }

    /** Jede Berührung hellt das Display auf (AKK-3). */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) ScreenWake.wake()
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        ota.onNewIntent(intent)
        importRoute(intent)
    }

    private fun importRoute(intent: Intent?) {
        val uri = RouteImport.uriOf(intent) ?: return
        RouteImport.importWithToast(this, lifecycleScope, uri)
    }

    override fun onResume() {
        super.onResume()
        ota.onResume()
        ResumeTick.value.value++
    }
}

/**
 * Datenseiten zum Wischen (ANZ-1): links die Sparansicht (AKK-2), vor dem Menü die Karte (KAR-2), als letzte Seite das Menü.
 * Läuft eine Fahrt, öffnet die App auf der ersten Datenseite, sonst auf dem Menü.
 * Während der Fahrt dunkeln die Datenseiten ab ([ScreenDimmer], AKK-3).
 */
@Composable
fun MainPager(menu: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { DisplaySettingsStore.load(context); true }
    val settings = DisplaySettingsStore.settings.collectAsState().value
    val pages = settings.pages
    var locked by rememberSaveable { mutableStateOf(false) }
    // Seite 0 = Sparansicht (AKK-2), bei laufender Einheit die Trainingsseite (TRN-2), dann die
    // Datenseiten, die Karte (KAR-2), zuletzt das Menü. Startet oder endet eine Einheit, ändert sich
    // die Seitenzahl und der Pager beginnt neu, bei laufender Fahrt also auf der Trainingsseite.
    val training = WorkoutSession.status.collectAsState().value != null
    val first = if (training) 2 else 1 // erste Datenseite
    val pageCount = pages.size + 3 + (if (training) 1 else 0)
    val mapPage = pageCount - 2
    // Im Kreis wischen: vom Menü nach links zur Sparansicht, von der Sparansicht nach rechts zum Menü.
    // Ändert sich die Seitenzahl (Einstellungen), beginnt der Pager neu.
    val loop = remember(pageCount) { PageLoop(pageCount) }
    val pagerState = key(pageCount) {
        rememberPagerState(
            initialPage = loop.start(if (RecordingService.status.value.running) 1 else pageCount - 1),
            pageCount = { loop.virtualCount },
        )
    }
    val snapshot = rememberPageSnapshot()
    val status by RecordingService.status.collectAsState()
    val running = status.running
    ScreenDimmer(active = running && loop.page(pagerState.currentPage) < pageCount - 1, dimAfterS = settings.dimAfterS)
    val pageColors = if (settings.sunDesign) PageColors.SUN else PageColors.BLACK
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        // Gesperrt: kein Wischen, die Seite bleibt stehen (ANZ-5).
        HorizontalPager(pagerState, Modifier.fillMaxSize(), userScrollEnabled = !locked) { virtual ->
            val page = loop.page(virtual)
            when {
                // Sparansicht immer schwarz, auch im Sonnendesign.
                page == 0 -> CompositionLocalProvider(LocalPageColors provides PageColors.BLACK) {
                    DataPage(settings.saverFields, snapshot, 0, pageCount - 1, locked) { locked = it }
                }
                training && page == 1 -> CompositionLocalProvider(LocalPageColors provides pageColors) {
                    TrainingPage(snapshot, page, pageCount - 1, locked) { locked = it }
                }
                page < mapPage -> CompositionLocalProvider(LocalPageColors provides pageColors) {
                    DataPage(pages[page - first], snapshot, page, pageCount - 1, locked) { locked = it }
                }
                page == mapPage -> CompositionLocalProvider(LocalPageColors provides pageColors) {
                    MapPage(light = settings.sunDesign, northUp = settings.mapNorthUp, fields = settings.mapFields, snapshot = snapshot)
                }
                else -> menu()
            }
        }
        // Abweichung von der Route über jeder Seite (KAR-4).
        if (status.running && status.offRoute) OffRouteBanner(status.route?.offRouteM, Modifier.align(Alignment.TopCenter))
        // AXS-Akku niedrig (SEN-7) während der Fahrt; Tippen blendet aus.
        val axsWarning by AxsMonitor.warning.collectAsState()
        if (running) axsWarning?.let { AxsWarningBanner(it, Modifier.align(Alignment.BottomCenter)) }
        // Speicherfehler über jeder Seite, auch nach dem Beenden; Tippen blendet aus.
        status.storageError?.let { StorageErrorBanner(it, Modifier.align(Alignment.BottomCenter)) }
    }
}

@Composable
private fun AxsWarningBanner(text: String, modifier: Modifier) {
    Text(
        text,
        modifier.fillMaxWidth().background(Color(0xFFD00000)).clickable { AxsMonitor.dismissWarning() }.padding(vertical = 12.dp),
        color = Color.White,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun StorageErrorBanner(text: String, modifier: Modifier) {
    Text(
        text,
        modifier.fillMaxWidth().background(Color(0xFFD00000)).clickable { RecordingService.dismissStorageError() }
            .padding(vertical = 16.dp, horizontal = 8.dp),
        color = Color.White,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun OffRouteBanner(distanceM: Double?, modifier: Modifier) {
    Text(
        "Route verlassen" + (distanceM?.let { " · ${it.roundToInt()} m" } ?: ""),
        modifier.fillMaxWidth().background(Color(0xFFD00000)).padding(vertical = 16.dp),
        color = Color.White,
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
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
fun HomeScreen(
    onSensors: () -> Unit,
    onSettings: () -> Unit,
    onRides: () -> Unit,
    onMap: () -> Unit,
    onTraining: () -> Unit,
    updateSection: @Composable () -> Unit,
) {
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
        Spacer(Modifier.height(16.dp))
        BatteryOptimizationHint()
        Spacer(Modifier.height(16.dp))
        RecordingPanel()
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onRides) { Text("Fahrten") }
        TextButton(onClick = onMap) { Text("Karte") }
        TextButton(onClick = onTraining) { Text("Training") }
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
