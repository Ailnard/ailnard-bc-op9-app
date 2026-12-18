package io.github.ailnard.bikecomputer.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ailnard.bikecomputer.core.TargetBand
import io.github.ailnard.bikecomputer.nav.TurnBanner
import io.github.ailnard.bikecomputer.training.WorkoutSession
import io.github.ailnard.bikecomputer.training.stepLine
import io.github.ailnard.bikecomputer.training.targetText
import kotlin.math.roundToInt

/** Farben für zu niedrig, im Ziel, zu hoch (TRN-3); zusätzlich zeigt ein Symbol die Richtung. */
private fun verdictColor(v: TargetBand.Verdict) = when (v) {
    TargetBand.Verdict.LOW -> Color(0xFF1565C0)
    TargetBand.Verdict.IN -> Color(0xFF2E7D32)
    TargetBand.Verdict.HIGH -> Color(0xFFC62828)
}

/**
 * Trainingsseite (TRN-2, TRN-3): Intervall und Restzeit, 3-s-Leistung groß auf der Farbe der
 * Bewertung mit Symbol, Zielbereich, nächstes Intervall, Bedienung (TRN-5).
 * Erscheint nach der Sparansicht, solange eine Einheit läuft.
 */
@Composable
fun TrainingPage(snapshot: PageSnapshot, pageIndex: Int, pageCount: Int, locked: Boolean, onLock: (Boolean) -> Unit) {
    val colors = LocalPageColors.current
    val session by WorkoutSession.status.collectAsState()
    Column(Modifier.fillMaxSize().background(colors.background)) {
        StatusLine(snapshot, pageIndex, pageCount, locked, onLock)
        // Abbiegehinweis über der Trainingsvorgabe (NAV-5).
        snapshot.nextTurn?.let { TurnBanner(it, light = colors == PageColors.SUN, Modifier.fillMaxWidth()) }
        val s = session
        if (s == null) {
            Text("Keine Einheit", Modifier.padding(16.dp), color = colors.label)
            return@Column
        }
        val st = s.state
        if (st.finished) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("Einheit beendet", color = colors.value, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            }
            Controls(locked, finished = true, paused = false)
            return@Column
        }
        val step = st.step!!
        // Zeile 1: Intervall und Restzeit
        Row(Modifier.fillMaxWidth().weight(0.22f).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    step.kind.label + (step.repeat?.let { " $it/${step.repeats}" } ?: "") + if (st.paused) " · angehalten" else "",
                    color = colors.label, fontSize = 18.sp, maxLines = 1,
                )
                Text("Ziel " + targetText(step, s.ftpW), color = colors.value, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            FittedNumber(TargetBand.formatRemaining(st.remainingS), Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp))
        }
        Divider(horizontal = true)
        // Zeile 2: Istwert auf der Farbe der Bewertung; bei Pulsziel der Puls statt der Leistung (TRN-6)
        val band = s.band
        val heart = band?.metric == TargetBand.Metric.HEART_RATE
        val value = if (heart) snapshot.stats?.heartRate?.toDouble() else snapshot.stats?.power3s
        val unit = if (heart) "/min" else "W"
        val verdict = band?.verdict(value)
        val bg = verdict?.let { verdictColor(it) } ?: colors.background
        val fg = if (verdict != null) Color.White else colors.value
        Column(Modifier.fillMaxWidth().weight(0.42f).background(bg).padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (heart) "Puls  /min" else "Leistung 3 s  W", color = fg, fontSize = 16.sp, modifier = Modifier.weight(1f))
                band?.let { Text("${it.lowW}–${it.highW} $unit", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                FittedNumber(value?.roundToInt()?.toString() ?: "–", Modifier.weight(0.7f).fillMaxHeight(), fg)
                if (verdict != null) {
                    Column(Modifier.weight(0.3f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(verdict.symbol, color = fg, fontSize = 64.sp, fontWeight = FontWeight.Bold)
                        Text(verdict.label, color = fg, fontSize = 18.sp, maxLines = 1)
                    }
                }
            }
        }
        Divider(horizontal = true)
        // Zeile 3: danach und Gesamtrest
        Column(Modifier.fillMaxWidth().weight(0.16f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
            Text("Danach: " + (st.next?.let { stepLine(it, s.ftpW) } ?: "Ende"), color = colors.value, fontSize = 20.sp, maxLines = 1)
            Text("Einheit noch ${TargetBand.formatRemaining(st.totalRemainingS)}", color = colors.label, fontSize = 16.sp, maxLines = 1)
        }
        Controls(locked, finished = false, paused = st.paused)
    }
}

/** Bedienung (TRN-5), Flächen mindestens 14 mm hoch (ANZ-5). Gesperrt: keine Bedienung. */
@Composable
private fun Controls(locked: Boolean, finished: Boolean, paused: Boolean) {
    val colors = LocalPageColors.current
    val buttonColors = ButtonDefaults.outlinedButtonColors(contentColor = colors.value)
    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val mod = Modifier.weight(1f).heightIn(min = TOUCH_MIN)
        if (finished) {
            OutlinedButton(onClick = { WorkoutSession.repeat() }, mod, enabled = !locked, colors = buttonColors) { Text("Letztes wiederholen") }
            OutlinedButton(onClick = { WorkoutSession.stop() }, mod, enabled = !locked, colors = buttonColors) { Text("Schließen") }
        } else {
            OutlinedButton(onClick = { WorkoutSession.repeat() }, mod, enabled = !locked, colors = buttonColors) { Text("↺ Nochmal") }
            OutlinedButton(onClick = { WorkoutSession.togglePause() }, mod, enabled = !locked, colors = buttonColors) {
                Text(if (paused) "▶ Weiter" else "❚❚ Anhalten")
            }
            OutlinedButton(onClick = { WorkoutSession.skip() }, mod, enabled = !locked, colors = buttonColors) { Text("Weiter ⏭") }
        }
    }
}
