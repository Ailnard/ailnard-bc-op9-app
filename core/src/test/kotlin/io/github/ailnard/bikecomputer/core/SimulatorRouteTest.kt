package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Gesamter Weg GPX → Abgleich → Warnung mit der Simulator-Fahrt. Die Route folgt der
 * Simulatorstrecke, nur ein Abschnitt liegt 120 m daneben: Dort muss genau eine Warnung
 * und danach eine Entwarnung kommen.
 *
 * Mit `-PtestrouteOut=<Datei>` bzw. der Umgebungsvariable TESTROUTE_OUT schreibt der Test die
 * GPX-Datei (für den Test auf dem Handy, `docs/testroute-simulator.gpx`).
 */
class SimulatorRouteTest {

    private val ride = Simulator.generate(Simulator.repeated(4))
    private val track = ride.samples.filter { it.lat != null && it.lon != null }
    /** Abschnitt mit Umweg: Datenpunkte 600 bis 720 (zwei Minuten). */
    private val detour = 600..720

    private fun gpx(): String {
        val sb = StringBuilder("""<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="Radcomputer-Test" xmlns="http://www.topografix.com/GPX/1/1">
  <metadata><name>Testroute Simulator</name></metadata>
  <trk><name>Testroute Simulator</name><trkseg>
""")
        // Jeden fünften Punkt, im Umweg 120 m nach Osten versetzt.
        track.forEachIndexed { i, s ->
            if (i % 5 != 0 && i != track.lastIndex) return@forEachIndexed
            val shift = if (i in detour) 120.0 / (111_195.0 * Math.cos(Math.toRadians(s.lat!!))) else 0.0
            sb.append(String.format(Locale.ROOT, "    <trkpt lat=\"%.6f\" lon=\"%.6f\"><ele>%.1f</ele></trkpt>\n", s.lat, s.lon!! + shift, s.gpsAltitudeM ?: 520.0))
        }
        sb.append("  </trkseg></trk>\n</gpx>\n")
        return sb.toString()
    }

    @Test
    fun detourWarnsOnceAndClearsOnce() {
        val text = gpx()
        System.getenv("TESTROUTE_OUT")?.let { File(it).writeText(text) }
        val route = GpxParser.parse(text.byteInputStream())
        val matcher = RouteMatcher(route)
        val monitor = OffRouteMonitor()
        val events = ArrayList<Pair<Int, OffRouteMonitor.Event>>()
        var lastAlong = 0.0
        track.forEachIndexed { i, s ->
            val m = matcher.update(s.lat!!, s.lon!!)
            monitor.update(m.offRouteM, s.timeMs)?.let { events += i to it }
            if (i !in detour) {
                assertTrue("Punkt $i: ${m.offRouteM} m daneben", m.offRouteM < 25)
                assertTrue("Punkt $i rückwärts", m.alongM >= lastAlong - 30)
                lastAlong = m.alongM
            }
        }
        assertEquals(2, events.size)
        assertEquals(OffRouteMonitor.Event.WARN, events[0].second)
        assertTrue(events[0].first in detour.first + 5..detour.first + 15)
        assertEquals(OffRouteMonitor.Event.CLEAR, events[1].second)
        assertTrue(events[1].first in detour.last - 5..detour.last + 10)
        assertEquals(0.0, matcher.update(track.last().lat!!, track.last().lon!!).remainingM, 30.0)
    }
}
