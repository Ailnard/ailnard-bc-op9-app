package io.github.ailnard.bikecomputer.core

import java.util.Locale

/** Schreibt eine [GpxRoute] als GPX 1.1 mit einem Track, z. B. eine von BRouter berechnete Route (AP13). */
object GpxWriter {
    fun write(route: GpxRoute): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"Radcomputer\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("<trk>\n")
        route.name?.let { append("<name>").append(escape(it)).append("</name>\n") }
        append("<trkseg>\n")
        for (p in route.points) {
            append(String.format(Locale.ROOT, "<trkpt lat=\"%.7f\" lon=\"%.7f\">", p.lat, p.lon))
            p.eleM?.let { append(String.format(Locale.ROOT, "<ele>%.2f</ele>", it)) }
            append("</trkpt>\n")
        }
        append("</trkseg>\n</trk>\n</gpx>\n")
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
