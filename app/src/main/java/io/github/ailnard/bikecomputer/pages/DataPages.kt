package io.github.ailnard.bikecomputer.pages

import android.content.Context
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ailnard.bikecomputer.core.NextTurn
import io.github.ailnard.bikecomputer.core.DataField
import io.github.ailnard.bikecomputer.sensors.AxsMonitor
import io.github.ailnard.bikecomputer.core.DataFields
import io.github.ailnard.bikecomputer.core.DisplayContext
import io.github.ailnard.bikecomputer.core.RideState
import io.github.ailnard.bikecomputer.core.RideStats
import io.github.ailnard.bikecomputer.recording.RecordingService
import kotlinx.coroutines.delay

/** Farben der Datenseiten: reines Schwarz oder helles Sonnendesign (ANZ-3). */
data class PageColors(val background: Color, val value: Color, val label: Color, val divider: Color) {
    companion object {
        val BLACK = PageColors(Color.Black, Color.White, Color(0xFFBBBBBB), Color(0xFF333333))
        val SUN = PageColors(Color.White, Color.Black, Color(0xFF444444), Color(0xFFBBBBBB))
    }
}

val LocalPageColors = staticCompositionLocalOf { PageColors.BLACK }

/** Mindestgröße für Bedienflächen, 14 mm (ANZ-5). */
val TOUCH_MIN = (14 / 25.4 * 160).dp

/** Was eine Datenseite zeichnet: ein Abzug der Werte zu einem Sekundentakt. */
data class PageSnapshot(
    val stats: RideStats?,
    val ctx: DisplayContext,
    val simulated: Boolean,
    /** Nächster Abbiegehinweis (NAV-1), `null` ohne Route mit Hinweisen. */
    val nextTurn: NextTurn? = null,
)

/**
 * Liefert einmal pro Sekunde, auf die volle Sekunde, einen neuen Abzug (AKK-1).
 * Die Werte werden nur hier gelesen, damit Änderungen dazwischen nichts neu zeichnen.
 */
@Composable
fun rememberPageSnapshot(): PageSnapshot {
    val context = LocalContext.current
    val snapshot by produceState(takeSnapshot(context)) {
        while (true) {
            delay(1000 - System.currentTimeMillis() % 1000)
            value = takeSnapshot(context)
        }
    }
    return snapshot
}

private fun takeSnapshot(context: Context): PageSnapshot {
    val status = RecordingService.status.value
    val battery = context.getSystemService(BatteryManager::class.java)
        ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        ?.takeIf { it in 0..100 }
    val settings = DisplaySettingsStore.settings.value
    AxsMonitor.load(context)
    val ctx = DisplayContext(
        nowMs = System.currentTimeMillis(),
        phoneBatteryPercent = battery,
        powerZones = settings.powerZones,
        heartRateZones = settings.heartRateZones,
        route = status.route,
        axsBattery = AxsMonitor.fieldReading()?.battery,
    )
    return PageSnapshot(status.stats, ctx, status.simulated, status.nextTurn)
}

/** Eine Datenseite mit 1 bis 8 Feldern auf reinem Schwarz (ANZ-1, ANZ-3). */
@Composable
fun DataPage(
    fields: List<DataField>,
    snapshot: PageSnapshot,
    pageIndex: Int,
    pageCount: Int,
    locked: Boolean,
    onLock: (Boolean) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(LocalPageColors.current.background)) {
        StatusLine(snapshot, pageIndex, pageCount, locked, onLock)
        FieldRows(layoutRows(fields.take(8)), snapshot, Modifier.fillMaxWidth().weight(1f))
    }
}

/** Felder in Zeilen, alle Zeilen gleich hoch, mit Trennlinien. Auch für die Kartenseite. */
@Composable
fun FieldRows(rows: List<List<DataField>>, snapshot: PageSnapshot, modifier: Modifier) {
    Column(modifier.background(LocalPageColors.current.background)) {
        rows.forEachIndexed { r, row ->
            if (r > 0) Divider(horizontal = true)
            Row(Modifier.fillMaxWidth().weight(1f)) {
                row.forEachIndexed { c, field ->
                    if (c > 0) Divider(horizontal = false)
                    FieldCell(field, snapshot, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

/**
 * Bis 4 Felder untereinander, so werden die Ziffern am größten (ANZ-4).
 * Ab 5 Feldern zwei Spalten; bei ungerader Zahl bekommt das erste Feld eine ganze Zeile.
 */
fun layoutRows(fields: List<DataField>): List<List<DataField>> {
    if (fields.size <= 4) return fields.map { listOf(it) }
    val head = if (fields.size % 2 == 1) listOf(listOf(fields.first())) else emptyList()
    return head + fields.drop(head.size).chunked(2)
}

@Composable
internal fun Divider(horizontal: Boolean) {
    val size = if (horizontal) Modifier.fillMaxWidth().height(1.dp) else Modifier.fillMaxHeight().width(1.dp)
    Box(size.background(LocalPageColors.current.divider))
}

@Composable
internal fun StatusLine(snapshot: PageSnapshot, pageIndex: Int, pageCount: Int, locked: Boolean, onLock: (Boolean) -> Unit) {
    val colors = LocalPageColors.current
    val state = when (snapshot.stats?.state) {
        RideState.ACTIVE -> "Läuft"
        RideState.MANUAL_PAUSE -> "Pause"
        RideState.AUTO_PAUSE -> "Auto-Pause"
        RideState.STOPPED -> "Beendet"
        RideState.IDLE, null -> "Keine Fahrt"
    } + if (snapshot.simulated) " · Simulator" else ""
    var hint by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(TOUCH_MIN).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(state, color = colors.value, fontSize = 16.sp)
            Text(
                if (hint) "Zum Entsperren lang drücken" else "Seite ${pageIndex + 1}/$pageCount",
                color = colors.label, fontSize = 14.sp,
            )
        }
        // Sperre gegen Regentropfen (ANZ-5): Tippen sperrt, Entsperren nur durch langes Drücken.
        Box(
            Modifier.fillMaxHeight().width(TOUCH_MIN * 1.6f)
                .background(if (locked) colors.value else colors.background)
                .pointerInput(locked) {
                    detectTapGestures(
                        onTap = { if (locked) hint = true else onLock(true) },
                        onLongPress = { if (locked) { hint = false; onLock(false) } },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (locked) "Gesperrt" else "Sperren",
                color = if (locked) colors.background else colors.value,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun FieldCell(field: DataField, snapshot: PageSnapshot, modifier: Modifier) {
    val value = DataFields.format(field, snapshot.stats, snapshot.ctx)
    val zones = when (field) {
        DataField.HEART_RATE, DataField.HEART_RATE_ZONE -> snapshot.ctx.heartRateZones
        else -> snapshot.ctx.powerZones
    }
    val zoneColor = if (value.warning) Color(0xFFD00000) else value.zone?.let { zoneColor(it, zones?.count ?: 7) }
    Row(modifier) {
        // Zonen haben Farbe und Zahl (ANZ-4): Farbbalken links, Zahl in der Beschriftung.
        Box(Modifier.width(8.dp).fillMaxHeight().background(zoneColor ?: LocalPageColors.current.background))
        Column(Modifier.fillMaxSize().padding(start = 4.dp, end = 8.dp, top = 2.dp)) {
            val label = field.label + (value.zone?.let { "  Z$it" } ?: "") +
                if (value.unit.isNotEmpty()) "  ${value.unit}" else ""
            Text(label, color = LocalPageColors.current.label, fontSize = 14.sp, maxLines = 1)
            FittedNumber(value.text, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** Ziffern so groß, wie die Zelle es zulässt. Feste Ziffernbreite (tnum), damit nichts springt. */
@Composable
internal fun FittedNumber(text: String, modifier: Modifier, color: Color = LocalPageColors.current.value) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val base = remember { TextStyle(fontWeight = FontWeight.Bold, fontSize = 100.sp, lineHeight = 100.sp, fontFeatureSettings = "tnum") }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val ref = measurer.measure(text, base)
        // Zeilenhöhe = Schriftgröße; die Ziffern selbst sind etwa 0,72 × Schriftgröße hoch.
        val scale = minOf(
            constraints.maxWidth.toFloat() / ref.size.width,
            constraints.maxHeight.toFloat() / ref.size.height,
        )
        val size = with(density) { (100.sp.toPx() * scale).toSp() }
        Text(text, style = base.copy(fontSize = size, lineHeight = size), color = color, maxLines = 1, softWrap = false)
    }
}

/** Zonenfarben von kühl nach heiß; 5er-Pulszonen nutzen Zone 1–4 und 6 der 7er-Skala. */
fun zoneColor(zone: Int, count: Int): Color {
    val seven = listOf(
        Color(0xFF9E9E9E), Color(0xFF2196F3), Color(0xFF4CAF50), Color(0xFFFFEB3B),
        Color(0xFFFF9800), Color(0xFFF44336), Color(0xFFB040FF),
    )
    val five = listOf(seven[0], seven[1], seven[2], seven[4], seven[5])
    val list = if (count <= 5) five else seven
    return list[(zone - 1).coerceIn(0, list.size - 1)]
}
