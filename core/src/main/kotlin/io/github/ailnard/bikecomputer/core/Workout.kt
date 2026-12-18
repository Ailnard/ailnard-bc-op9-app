package io.github.ailnard.bikecomputer.core

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory
import kotlin.math.roundToInt

/**
 * Ein Intervall einer Trainingseinheit (TRN-1, TRN-6). Das Ziel ist genau eins von:
 * Anteil der FTP (0,75 = 75 %; bei einer Rampe gilt [startFtp] am Anfang und [endFtp] am Ende,
 * dazwischen linear, bei konstantem Ziel sind beide gleich), feste Leistung [watts] oder
 * Pulsbereich [hrLow] bis [hrHigh]. Ohne Ziel (freies Fahren, Maximalversuch) alles `null`.
 */
data class WorkoutStep(
    val kind: Kind,
    val durationS: Int,
    val startFtp: Double?,
    val endFtp: Double?,
    val cadence: Int? = null,
    /** Bei Wiederholungsblöcken: 1-basierte Runde und Anzahl, sonst `null`. */
    val repeat: Int? = null,
    val repeats: Int? = null,
    /** Feste Zielleistung in W (TRN-6), dann sind die FTP-Anteile `null`. */
    val watts: Int? = null,
    /** Pulsbereich in 1/min (TRN-6), beide gesetzt oder beide `null`. */
    val hrLow: Int? = null,
    val hrHigh: Int? = null,
) {
    enum class Kind(val label: String) {
        WARMUP("Einfahren"), STEADY("Konstant"), RAMP("Rampe"), ON("Intervall"), OFF("Erholung"),
        FREE("Frei"), MAX("Maximal"), COOLDOWN("Ausfahren"),
    }

    /** Ziel als Anteil der FTP nach [offsetS] Sekunden im Intervall, `null` ohne Ziel. */
    fun targetFtpAt(offsetS: Double): Double? {
        val a = startFtp ?: return null
        val b = endFtp ?: return a
        if (durationS <= 0) return a
        return a + (b - a) * (offsetS / durationS).coerceIn(0.0, 1.0)
    }

    /** Ziel in Watt (TRN-1): feste Leistung oder Anteil der FTP bei [ftpW], auf ganze Watt gerundet. */
    fun targetWattsAt(offsetS: Double, ftpW: Int?): Int? {
        watts?.let { return it }
        val f = targetFtpAt(offsetS) ?: return null
        return ftpW?.let { (f * it).roundToInt() }
    }

    val hasHeartRateTarget: Boolean get() = hrLow != null && hrHigh != null

    /** Zielbereich nach [offsetS] Sekunden: Puls oder Leistung, `null` ohne Ziel (oder % FTP ohne FTP). */
    fun bandAt(offsetS: Double, ftpW: Int?): TargetBand? {
        if (hrLow != null && hrHigh != null) return TargetBand.heartRate(hrLow, hrHigh)
        return targetWattsAt(offsetS, ftpW)?.let { TargetBand.around(it) }
    }
}

/** Trainingseinheit aus einer ZWO-Datei. Wiederholungsblöcke sind bereits ausgerollt. */
data class Workout(val name: String?, val description: String?, val steps: List<WorkoutStep>) {
    val durationS: Int get() = steps.sumOf { it.durationS }

    /** Zum Starten wird die FTP gebraucht, sobald ein Ziel in % FTP vorkommt. */
    val needsFtp: Boolean get() = steps.any { it.startFtp != null }
}

class WorkoutException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Liest Zwift-Workouts (ZWO, TRN-1). Unterstützt Warmup, Cooldown, Ramp, SteadyState,
 * IntervalsT, FreeRide und MaxEffort. Bei Warmup, Cooldown und Ramp ist `PowerLow` der Start-
 * und `PowerHigh` der Endwert, wie Zwift es liest (Cooldown steht also meist hoch → tief).
 * Textereignisse und unbekannte Elemente werden übergangen.
 *
 * Eigene Erweiterung für den Editor (TRN-6): `Watts="250"` für eine feste Leistung und
 * `HrLow="140" HrHigh="150"` für einen Pulsbereich, in `IntervalsT` mit Vorsilbe `On`/`Off`
 * (`OnWatts`, `OffHrLow` …). Sie gehen vor `Power`. Andere Programme übergehen diese Attribute.
 */
object ZwoParser {
    /** Zulässige Zielleistung in W (Editor und Erweiterung). */
    val WATTS_RANGE = 1..3000
    /** Zulässiger Puls in 1/min. */
    val HR_RANGE = 30..250

    fun parse(input: InputStream): Workout {
        val h = Handler()
        try {
            val factory = SAXParserFactory.newInstance()
            factory.isNamespaceAware = true
            for ((f, v) in listOf(
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false,
                XMLConstants.FEATURE_SECURE_PROCESSING to true,
            )) runCatching { factory.setFeature(f, v) }
            factory.newSAXParser().parse(InputSource(input), h)
        } catch (e: Exception) {
            generateSequence<Throwable>(e) { it.cause }.filterIsInstance<WorkoutException>().firstOrNull()?.let { throw it }
            throw WorkoutException("Die Datei ist keine lesbare ZWO-Datei", e)
        }
        if (!h.sawRoot) throw WorkoutException("Die Datei ist keine ZWO-Datei")
        if (h.steps.isEmpty()) throw WorkoutException("Die Einheit enthält keine Intervalle")
        return Workout(h.name, h.description, h.steps)
    }

    private class Handler : DefaultHandler() {
        var sawRoot = false
        var name: String? = null
        var description: String? = null
        val steps = ArrayList<WorkoutStep>()
        private val path = ArrayList<String>()
        private val text = StringBuilder()

        override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))

        override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
            val tag = localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()
            if (path.isEmpty()) {
                if (!tag.equals("workout_file", ignoreCase = true)) throw WorkoutException("Die Datei ist keine ZWO-Datei")
                sawRoot = true
            }
            val parent = path.lastOrNull()
            path += tag
            text.setLength(0)
            if (parent.equals("workout", ignoreCase = true)) step(tag, Attrs(a))
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val tag = localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()
            if (path.size == 2) {
                val t = text.toString().trim().ifEmpty { null }
                when (tag.lowercase()) {
                    "name" -> name = t
                    "description" -> description = t
                }
            }
            path.removeAt(path.size - 1)
            text.setLength(0)
        }

        private fun step(tag: String, a: Attrs) {
            val cadence = a.int("Cadence")
            when (tag.lowercase()) {
                "warmup", "cooldown", "ramp" -> {
                    val kind = when (tag.lowercase()) {
                        "warmup" -> WorkoutStep.Kind.WARMUP
                        "cooldown" -> WorkoutStep.Kind.COOLDOWN
                        else -> WorkoutStep.Kind.RAMP
                    }
                    val lo = a.ftp("PowerLow") ?: a.ftp("Power")
                    val hi = a.ftp("PowerHigh") ?: lo
                    add(a.target("", WorkoutStep(kind, a.duration("Duration"), lo, hi, cadence)))
                }
                "steadystate" -> {
                    val p = a.ftp("Power") ?: run {
                        val lo = a.ftp("PowerLow")
                        val hi = a.ftp("PowerHigh")
                        if (lo != null && hi != null) (lo + hi) / 2 else lo ?: hi
                    }
                    add(a.target("", WorkoutStep(WorkoutStep.Kind.STEADY, a.duration("Duration"), p, p, cadence)))
                }
                "intervalst" -> {
                    val n = a.int("Repeat") ?: 1
                    if (n !in 1..100) throw WorkoutException("Ungültige Wiederholungszahl: $n")
                    val onDur = a.duration("OnDuration")
                    val offDur = a.duration("OffDuration")
                    val on = a.ftp("OnPower") ?: avg(a.ftp("PowerOnLow"), a.ftp("PowerOnHigh"))
                    val off = a.ftp("OffPower") ?: avg(a.ftp("PowerOffLow"), a.ftp("PowerOffHigh"))
                    val onCad = a.int("Cadence")
                    val offCad = a.int("CadenceResting")
                    val onStep = a.target("On", WorkoutStep(WorkoutStep.Kind.ON, onDur, on, on, onCad))
                    val offStep = a.target("Off", WorkoutStep(WorkoutStep.Kind.OFF, offDur, off, off, offCad))
                    for (i in 1..n) {
                        add(onStep.copy(repeat = i, repeats = n))
                        if (offDur > 0) add(offStep.copy(repeat = i, repeats = n))
                    }
                }
                "freeride" -> add(WorkoutStep(WorkoutStep.Kind.FREE, a.duration("Duration"), null, null, cadence))
                "maxeffort" -> add(WorkoutStep(WorkoutStep.Kind.MAX, a.duration("Duration"), null, null, cadence))
                else -> Unit // z. B. textevent, unbekannte Erweiterungen
            }
        }

        private fun add(s: WorkoutStep) {
            if (s.durationS > 0) steps += s
        }

        private fun avg(a: Double?, b: Double?) = if (a != null && b != null) (a + b) / 2 else a ?: b
    }

    /** Attributzugriff ohne Rücksicht auf Groß- und Kleinschreibung (Dateien aus verschiedenen Werkzeugen). */
    private class Attrs(private val a: Attributes) {
        fun get(name: String): String? {
            for (i in 0 until a.length) {
                val n = a.getLocalName(i)?.takeIf { it.isNotEmpty() } ?: a.getQName(i)
                if (n.equals(name, ignoreCase = true)) return a.getValue(i)?.trim()
            }
            return null
        }

        fun int(name: String): Int? = get(name)?.toDoubleOrNull()?.takeIf { it.isFinite() }?.roundToInt()

        fun duration(name: String): Int {
            val d = int(name) ?: throw WorkoutException("Intervall ohne Dauer ($name)")
            if (d < 0 || d > 24 * 3600) throw WorkoutException("Ungültige Dauer: $d s")
            return d
        }

        /**
         * Eigene Ziele (Watt, Puls) mit Vorsilbe [prefix] auf [s] anwenden; sie ersetzen die FTP-Anteile.
         * Ungültige Werte führen zu einer Fehlermeldung statt zu einem stillen falschen Ziel.
         */
        fun target(prefix: String, s: WorkoutStep): WorkoutStep {
            val lo = int(prefix + "HrLow")
            val hi = int(prefix + "HrHigh")
            if (lo != null || hi != null) {
                if (lo == null || hi == null || lo !in HR_RANGE || hi !in HR_RANGE || lo > hi) {
                    throw WorkoutException("Ungültiger Pulsbereich: ${lo ?: "–"}–${hi ?: "–"}")
                }
                return s.copy(startFtp = null, endFtp = null, watts = null, hrLow = lo, hrHigh = hi)
            }
            val w = int(prefix + "Watts") ?: return s
            if (w !in WATTS_RANGE) throw WorkoutException("Ungültige Zielleistung: $w W")
            return s.copy(startFtp = null, endFtp = null, watts = w)
        }

        /** Anteil der FTP. Werte über 5 sind offenbar Prozent (manche Werkzeuge schreiben 75 statt 0,75). */
        fun ftp(name: String): Double? {
            val v = get(name)?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return null
            return if (v > 5) v / 100 else v
        }
    }
}
