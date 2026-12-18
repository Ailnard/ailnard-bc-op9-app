package io.github.ailnard.bikecomputer.core

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

/** Ein Punkt der Route mit der Strecke und den Höhenmetern seit dem Start (KAR-3). */
data class RoutePoint(
    val lat: Double,
    val lon: Double,
    /** Höhe über Meer in m, `null` wenn die GPX-Datei keine hat. */
    val eleM: Double?,
    /** Strecke vom Start bis hier in m. */
    val distM: Double,
    /** Anstieg vom Start bis hier in m, mit [GpxRoute.CLIMB_THRESHOLD_M] geglättet. `null` ohne Höhen. */
    val climbM: Double?,
)

/** Importierte Route aus einer GPX-Datei (KAR-3). Mindestens zwei Punkte. */
data class GpxRoute(val name: String?, val points: List<RoutePoint>) {
    init {
        require(points.size >= 2) { "Eine Route braucht mindestens zwei Punkte" }
    }

    val lengthM: Double get() = points.last().distM

    /** Gesamter Anstieg in m, `null` wenn die Datei keine Höhen enthält. */
    val climbM: Double? get() = points.last().climbM

    companion object {
        /**
         * Höhenänderungen unter 3 m zählen nicht als Anstieg (Rauschen der GPS- bzw. Kartenhöhe).
         * [ANNAHME]: Wert nach dem Vergleich mit Komoot oder Strava anpassen.
         */
        const val CLIMB_THRESHOLD_M = 3.0

        /** Baut die Route aus rohen Punkten (lat, lon, Höhe) und berechnet Strecke und Anstieg. */
        fun of(name: String?, raw: List<Triple<Double, Double, Double?>>): GpxRoute {
            val points = ArrayList<RoutePoint>(raw.size)
            val hasEle = raw.any { it.third != null }
            var dist = 0.0
            var climb = 0.0
            var ref: Double? = null // letzte gezählte Höhe (Hysterese)
            for ((i, p) in raw.withIndex()) {
                if (i > 0) {
                    val prev = raw[i - 1]
                    dist += RideComputer.distanceM(prev.first, prev.second, p.first, p.second)
                }
                val ele = p.third
                if (ele != null) {
                    val r = ref
                    if (r == null) {
                        ref = ele
                    } else if (ele - r >= CLIMB_THRESHOLD_M) {
                        climb += ele - r
                        ref = ele
                    } else if (r - ele >= CLIMB_THRESHOLD_M) {
                        ref = ele
                    }
                }
                points += RoutePoint(p.first, p.second, ele, dist, if (hasEle) climb else null)
            }
            return GpxRoute(name, points)
        }
    }
}

/** Die Datei ist keine brauchbare GPX-Route. [message] ist für die Anzeige gedacht. */
class GpxException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Liest GPX 1.0 und 1.1 (KAR-3). Verwendet die Trackpunkte (`trkpt`) aller Tracks und Segmente
 * hintereinander, ohne Trackpunkte die Routenpunkte (`rtept`). Wegpunkte (`wpt`) werden ignoriert.
 * Punkte mit ungültigen Koordinaten werden übersprungen. Läuft mit SAX, also auch bei großen Dateien
 * ohne die ganze Datei als Baum im Speicher.
 */
object GpxParser {

    fun parse(input: InputStream): GpxRoute {
        val handler = Handler()
        try {
            val factory = SAXParserFactory.newInstance()
            factory.isNamespaceAware = true
            // Keine DTDs und externen Entitäten (XXE). Android kennt nicht jede Option, deshalb einzeln versuchen.
            for (feature in listOf(
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false,
                XMLConstants.FEATURE_SECURE_PROCESSING to true,
            )) runCatching { factory.setFeature(feature.first, feature.second) }
            factory.newSAXParser().parse(InputSource(input), handler)
        } catch (e: Exception) {
            // Der SAX-Parser kann die eigene GpxException aus dem Handler verpacken.
            generateSequence<Throwable>(e) { it.cause }.filterIsInstance<GpxException>().firstOrNull()?.let { throw it }
            throw GpxException("Die Datei ist keine lesbare GPX-Datei", e)
        }
        if (!handler.sawGpx) throw GpxException("Die Datei ist keine GPX-Datei")
        val raw = handler.track.ifEmpty { handler.route }
        if (raw.size < 2) throw GpxException("Die GPX-Datei enthält keine Route oder keinen Track")
        return GpxRoute.of(handler.name, raw)
    }

    private class Handler : DefaultHandler() {
        var sawGpx = false
        var name: String? = null
        val track = ArrayList<Triple<Double, Double, Double?>>()
        val route = ArrayList<Triple<Double, Double, Double?>>()

        private val path = ArrayList<String>()
        private val text = StringBuilder()
        private var lat: Double? = null
        private var lon: Double? = null
        private var ele: Double? = null

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
            val tag = tagOf(localName, qName)
            if (path.isEmpty()) {
                if (tag != "gpx") throw GpxException("Die Datei ist keine GPX-Datei")
                sawGpx = true
            }
            path += tag
            text.setLength(0)
            if (tag == "trkpt" || tag == "rtept") {
                lat = attributes.getValue("lat")?.trim()?.toDoubleOrNull()
                lon = attributes.getValue("lon")?.trim()?.toDoubleOrNull()
                ele = null
            }
        }

        /** Externe Entitäten nie laden, falls der Parser die Abschaltung oben nicht kennt. */
        override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
            InputSource(java.io.StringReader(""))

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val tag = tagOf(localName, qName)
            val parent = path.getOrNull(path.size - 2)
            when {
                tag == "ele" && (parent == "trkpt" || parent == "rtept") ->
                    ele = text.toString().trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                tag == "name" && name == null && parent in NAME_PARENTS ->
                    name = text.toString().trim().ifEmpty { null }
                tag == "trkpt" || tag == "rtept" -> {
                    val la = lat
                    val lo = lon
                    if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
                        (if (tag == "trkpt") track else route) += Triple(la, lo, ele)
                    }
                }
            }
            path.removeAt(path.size - 1)
            text.setLength(0)
        }

        private fun tagOf(localName: String?, qName: String?): String =
            localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')
    }

    private val NAME_PARENTS = setOf("metadata", "trk", "rte")
}
