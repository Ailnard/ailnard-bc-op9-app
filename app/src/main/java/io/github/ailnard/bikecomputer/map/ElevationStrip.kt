package io.github.ailnard.bikecomputer.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.ailnard.bikecomputer.core.ElevationProfile
import kotlin.math.roundToInt

/**
 * Höhenprofil der Route mit aktueller Position (KAR-5) als Streifen über dem unteren Kartenrand.
 * Der gefahrene Teil ist kräftig, der Rest blass; der Punkt markiert die Position.
 * Gezeichnet wird nur, wenn sich die Position ändert (höchstens einmal pro Sekunde).
 */
@Composable
fun ElevationStrip(profile: ElevationProfile, alongM: Double?, light: Boolean, modifier: Modifier) {
    val bg = if (light) Color(0xCCFFFFFF) else Color(0xCC000000)
    val text = if (light) Color.DarkGray else Color.LightGray
    val done = Color(0xFFE6007E)
    val ahead = if (light) Color(0xFFBBBBBB) else Color(0xFF555555)
    Box(modifier.background(bg)) {
        val pos = alongM?.let { profile.fraction(it).toFloat() }
        Canvas(Modifier.matchParentSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
            val w = size.width
            val h = size.height
            fun x(d: Double) = (profile.fraction(d) * w).toFloat()
            fun y(e: Double) = (h - profile.heightFraction(e) * h).toFloat()
            val area = Path().apply {
                moveTo(x(profile.distM.first()), h)
                for (i in profile.distM.indices) lineTo(x(profile.distM[i]), y(profile.eleM[i]))
                lineTo(x(profile.distM.last()), h)
                close()
            }
            drawPath(area, ahead)
            if (pos != null) {
                // Gefahrenen Teil kräftig: Fläche bis zur Position abschneiden.
                drawContext.canvas.save()
                drawContext.canvas.clipRect(0f, 0f, pos * w, h)
                drawPath(area, done)
                drawContext.canvas.restore()
                drawLine(text, Offset(pos * w, 0f), Offset(pos * w, h), strokeWidth = 2.dp.toPx())
            } else {
                drawPath(area, done, style = Stroke(width = 1.dp.toPx()))
            }
        }
        val range = remember(profile) { "${profile.minEleM.roundToInt()}–${profile.maxEleM.roundToInt()} m" }
        Text(range, Modifier.align(Alignment.TopStart).padding(horizontal = 10.dp, vertical = 2.dp), color = text, style = MaterialTheme.typography.labelSmall)
    }
}
