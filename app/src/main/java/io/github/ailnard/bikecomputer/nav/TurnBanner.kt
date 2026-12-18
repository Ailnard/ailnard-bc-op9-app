package io.github.ailnard.bikecomputer.nav

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ailnard.bikecomputer.core.NextTurn
import io.github.ailnard.bikecomputer.core.TurnText
import io.github.ailnard.bikecomputer.core.TurnType
import kotlin.math.cos
import kotlin.math.sin

/** Höhe der Hinweisleiste auf Karten- und Trainingsseite (NAV-5). */
val TURN_BANNER_HEIGHT = 88.dp

/**
 * Hinweisleiste (AP14.2b, NAV-1): Pfeil, Entfernung und Text, z. B. „200 m · Rechts abbiegen“.
 * Kontrastreich auf Dunkelblau bzw. im Sonnendesign auf Weiß mit dunkler Schrift.
 */
@Composable
fun TurnBanner(next: NextTurn, light: Boolean, modifier: Modifier = Modifier) {
    val bg = if (light) Color(0xFFE8EEF8) else Color(0xFF0D2A4A)
    val fg = if (light) Color.Black else Color.White
    Row(modifier.height(TURN_BANNER_HEIGHT).background(bg).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        TurnArrow(next.turn.type, next.turn.exit, fg, Modifier.fillMaxHeight().aspectRatio(1f))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(TurnText.distance(next.distanceM), color = fg, fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(TurnText.label(next.turn), color = fg, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Pfeil je Art: Stiel von unten zur Mitte, dann in Abbiegerichtung; Wenden als U, Kreisverkehr als Ring mit Ausfahrt, Ziel als Zielscheibe. */
@Composable
fun TurnArrow(type: TurnType, exit: Int?, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.minDimension
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val c = Offset(size.width / 2, size.height * 0.55f)
        val bottom = Offset(c.x, size.height * 0.95f)
        when (type) {
            TurnType.ARRIVE -> {
                drawCircle(color, w * 0.38f, center, style = stroke)
                drawCircle(color, w * 0.14f, center)
            }
            TurnType.ROUNDABOUT -> {
                val r = w * 0.2f
                val ring = Offset(c.x, size.height * 0.45f)
                drawCircle(color, r, ring, style = stroke)
                drawLine(color, bottom, Offset(ring.x, ring.y + r), stroke.width, StrokeCap.Round)
                // Ausfahrt nach oben rechts angedeutet, Nummer daneben
                val out = Offset(ring.x + r * 0.7f, ring.y - r * 0.7f)
                arrowLine(out, Offset(out.x + w * 0.2f, out.y - w * 0.2f), color, stroke)
                exit?.let { drawExitNumber(it, color, Offset(size.width * 0.12f, size.height * 0.12f), w * 0.3f) }
            }
            TurnType.U_TURN -> {
                val r = w * 0.18f
                val path = Path().apply {
                    moveTo(c.x + r, bottom.y)
                    lineTo(c.x + r, size.height * 0.4f)
                    arcTo(Rect(Offset(c.x, size.height * 0.4f), r), 0f, -180f, false)
                    lineTo(c.x - r, size.height * 0.75f)
                }
                drawPath(path, color, style = stroke)
                arrowHead(Offset(c.x - r, size.height * 0.75f), Math.PI / 2, color, stroke, w)
            }
            else -> {
                val angle = Math.toRadians(TurnText.arrowAngle(type) ?: 0.0)
                val len = w * 0.4f
                // 0° = nach oben, positiv im Uhrzeigersinn
                val tip = Offset(c.x + (len * sin(angle)).toFloat(), c.y - (len * cos(angle)).toFloat())
                drawLine(color, bottom, c, stroke.width, StrokeCap.Round)
                arrowLine(c, tip, color, stroke)
            }
        }
    }
}

private fun DrawScope.arrowLine(from: Offset, to: Offset, color: Color, stroke: Stroke) {
    drawLine(color, from, to, stroke.width, StrokeCap.Round)
    val dir = Math.atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
    arrowHead(to, dir, color, stroke, size.minDimension)
}

/** Pfeilspitze an [tip], [dir] im Bildschirm-Bogenmaß (0 = nach rechts, π/2 = nach unten). */
private fun DrawScope.arrowHead(tip: Offset, dir: Double, color: Color, stroke: Stroke, w: Float) {
    val l = w * 0.18f
    for (side in listOf(-1, 1)) {
        val a = dir + Math.PI + side * Math.PI / 4
        drawLine(color, tip, Offset(tip.x + (l * cos(a)).toFloat(), tip.y + (l * sin(a)).toFloat()), stroke.width, StrokeCap.Round)
    }
}

private fun DrawScope.drawExitNumber(n: Int, color: Color, at: Offset, h: Float) {
    drawContext.canvas.nativeCanvas.drawText(
        n.toString(), at.x, at.y + h * 0.8f,
        android.graphics.Paint().apply {
            this.color = android.graphics.Color.argb((color.alpha * 255).toInt(), (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
            textSize = h
            isFakeBoldText = true
            isAntiAlias = true
        },
    )
}
