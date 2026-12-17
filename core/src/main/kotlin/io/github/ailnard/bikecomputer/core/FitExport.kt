package io.github.ailnard.bikecomputer.core

import java.io.ByteArrayOutputStream
import kotlin.math.roundToLong

/**
 * Wandelt eine beendete Fahrt in eine FIT-Aktivitätsdatei um (EXP-1).
 *
 * Eigener, kleiner Schreiber nach dem FIT-Protokoll statt des Garmin-SDK: Die SDK-Lizenz
 * verbietet die Weitergabe des SDK an Dritte, die APK liegt aber öffentlich im GitHub-Release.
 * Die Tests lesen die Datei mit dem offiziellen SDK zurück (siehe `docs/entscheidungen.md`).
 *
 * Inhalt: file_id, Timer-Ereignisse (Start, manuelle und automatische Pausen, Stop),
 * ein Record pro Datenpunkt, Runden, Session (Radfahren) und Activity.
 * Fehlende Messwerte werden als FIT-Ungültigwert geschrieben, nie als 0.
 *
 * Kennzahlen:
 * - Distanz, Fahrzeit (= Timerzeit), Tempo, Höhenmeter, Leistungsschnitt und NP aus [RideComputer].
 * - Puls und Trittfrequenz: Schnitt und Maximum über alle Datenpunkte im Zeitraum.
 *   Trittfrequenz-Schnitt ohne Nullen (Rollen), wie bei Garmin-Geräten üblich.
 */
object FitExport {

    /** Sekunden zwischen 1970-01-01 und dem FIT-Bezugszeitpunkt 1989-12-31 00:00 UTC. */
    const val FIT_EPOCH_S = 631_065_600L

    /**
     * @param utcOffsetMs Versatz der Ortszeit zu UTC beim Start, für `local_timestamp`.
     * @throws IllegalArgumentException wenn die Fahrt nicht gestartet oder nicht beendet ist.
     */
    fun encode(ride: Ride, utcOffsetMs: Long = 0, config: RideConfig = RideConfig()): ByteArray {
        val startMs = requireNotNull(ride.startMs) { "Fahrt ohne Start" }
        val endMs = requireNotNull(ride.endMs) { "Fahrt ohne Stop" }

        // Distanz je Datenpunkt aus derselben Rechnung wie die Anzeige.
        val distanceAt = HashMap<Long, Double>()
        val computer = RideComputer.replay(ride, config) { s, c -> distanceAt[s.timeMs] = c.distanceM }
        val stats = computer.stats(endMs)

        val w = FitWriter()
        w.write(FILE_ID, listOf(4, 255, 0, 1, ts(startMs)))   // Aktivität, Hersteller „development“

        // Records und Timer-Ereignisse in zeitlicher Reihenfolge.
        val timeline = mutableListOf<Triple<Long, Int, () -> Unit>>()
        fun timer(t: Long, start: Boolean, order: Int) {
            timeline += Triple(t, order) { w.write(EVENT, listOf(ts(t), 0, if (start) 0 else 4)) }
        }
        timer(startMs, true, 0)
        for (p in stats.pauses) {
            timer(p.startMs, false, 0)
            if (p.endMs != null && p.endMs < endMs) timer(p.endMs, true, 0)
        }
        timer(endMs, false, 2)
        for (s in ride.samples) {
            if (s.timeMs < startMs || s.timeMs > endMs) continue
            timeline += Triple(s.timeMs, 1) { w.write(RECORD, record(s, distanceAt[s.timeMs])) }
        }
        timeline.sortedWith(compareBy({ it.first }, { it.second })).forEach { it.third() }

        val laps = stats.laps
        laps.forEachIndexed { i, lap ->
            val lapEnd = lap.endMs ?: endMs
            val a = Aggregates.of(ride.samples, lap.startMs, lapEnd)
            w.write(LAP, listOf(
                i.toLong(), ts(lapEnd), 9, 1, ts(lap.startMs),
                ms1000(lapEnd - lap.startMs), ms1000(lap.movingMs), cm(lap.distanceM),
                lap.avgSpeedKmh?.let { speed(it / 3.6) },
                a.avgHr, a.maxHr, a.avgCadence,
                lap.avgPower?.let { u16(it) }, a.maxPower,
                if (i == laps.lastIndex) 7 else 0, 2,
                lap.normalizedPower?.let { u16(it) },
            ))
        }

        val a = Aggregates.of(ride.samples, startMs, endMs)
        w.write(SESSION, listOf(
            0, ts(endMs), 8, 1, ts(startMs), 2, 0,
            ms1000(endMs - startMs), ms1000(stats.movingMs), cm(stats.distanceM),
            stats.avgSpeedKmh?.let { speed(it / 3.6) }, stats.maxSpeedKmh?.let { speed(it / 3.6) },
            a.avgHr, a.maxHr, a.avgCadence,
            stats.avgPower?.let { u16(it) }, a.maxPower,
            u16(stats.ascentM), u16(stats.descentM),
            0, laps.size.toLong(), 0,
            stats.normalizedPower?.let { u16(it) },
        ))
        w.write(ACTIVITY, listOf(
            ts(endMs), ms1000(stats.movingMs), 1, 0, 26, 1, ts(endMs + utcOffsetMs),
        ))
        return w.finish()
    }

    // ---- Umrechnungen in FIT-Einheiten; außerhalb des Wertebereichs wird der Wert ungültig ----

    private fun ts(ms: Long): Long = ms / 1000 - FIT_EPOCH_S
    private fun ms1000(ms: Long): Long = ms.coerceAtLeast(0)          // s mit Faktor 1000
    private fun cm(m: Double): Long = (m * 100).roundToLong()           // m mit Faktor 100
    private fun speed(mps: Double): Long? = (mps * 1000).roundToLong().takeIf { it in 0..65534 }
    private fun u16(v: Double): Long? = v.roundToLong().takeIf { it in 0..65534 }
    private fun u8(v: Int?): Long? = v?.toLong()?.takeIf { it in 0..254 }
    private fun semicircles(deg: Double): Long = (deg * (2147483648.0 / 180.0)).roundToLong()

    private fun record(s: Sample, distanceM: Double?): List<Long?> {
        val alt = s.baroAltitudeM ?: s.gpsAltitudeM
        // FIT: Bit 7 gesetzt = Wert gilt für das rechte Bein.
        val balance = s.leftBalancePercent?.let { (100.0 - it).roundToLong().takeIf { r -> r in 0..100 }?.or(0x80) }
        return listOf(
            ts(s.timeMs),
            s.lat?.let(::semicircles), s.lon?.let(::semicircles),
            alt?.let { ((it + 500) * 5).roundToLong().takeIf { v -> v in 0..65534 } },
            u8(s.heartRate), u8(s.cadence),
            distanceM?.let(::cm),
            s.speedMps?.let(::speed),
            s.power?.toLong()?.takeIf { it in 0..65534 },
            balance,
        )
    }

    private class Aggregates(val avgHr: Long?, val maxHr: Long?, val avgCadence: Long?, val maxPower: Long?) {
        companion object {
            fun of(samples: List<Sample>, fromMs: Long, toMs: Long): Aggregates {
                val inRange = samples.filter { it.timeMs in fromMs..toMs }
                val hr = inRange.mapNotNull { it.heartRate }
                val cad = inRange.mapNotNull { it.cadence }.filter { it > 0 }
                val pw = inRange.mapNotNull { it.power }
                return Aggregates(
                    hr.takeIf { it.isNotEmpty() }?.let { u8(Math.round(it.average()).toInt()) },
                    u8(hr.maxOrNull()),
                    cad.takeIf { it.isNotEmpty() }?.let { u8(Math.round(it.average()).toInt()) },
                    pw.maxOrNull()?.let { u16(it.toDouble()) },
                )
            }
        }
    }

    // ---- Nachrichtendefinitionen (globale Nummern und Feldnummern laut FIT-Profil) ----

    private val FILE_ID = FitWriter.Def(0, 0, listOf(
        0 to FitWriter.ENUM, 1 to FitWriter.UINT16, 2 to FitWriter.UINT16, 3 to FitWriter.UINT32Z, 4 to FitWriter.UINT32,
    ))
    private val EVENT = FitWriter.Def(1, 21, listOf(
        253 to FitWriter.UINT32, 0 to FitWriter.ENUM, 1 to FitWriter.ENUM,
    ))
    private val RECORD = FitWriter.Def(2, 20, listOf(
        253 to FitWriter.UINT32, 0 to FitWriter.SINT32, 1 to FitWriter.SINT32, 2 to FitWriter.UINT16,
        3 to FitWriter.UINT8, 4 to FitWriter.UINT8, 5 to FitWriter.UINT32, 6 to FitWriter.UINT16,
        7 to FitWriter.UINT16, 30 to FitWriter.UINT8,
    ))
    private val LAP = FitWriter.Def(3, 19, listOf(
        254 to FitWriter.UINT16, 253 to FitWriter.UINT32, 0 to FitWriter.ENUM, 1 to FitWriter.ENUM,
        2 to FitWriter.UINT32, 7 to FitWriter.UINT32, 8 to FitWriter.UINT32, 9 to FitWriter.UINT32,
        13 to FitWriter.UINT16, 15 to FitWriter.UINT8, 16 to FitWriter.UINT8, 17 to FitWriter.UINT8,
        19 to FitWriter.UINT16, 20 to FitWriter.UINT16, 24 to FitWriter.ENUM, 25 to FitWriter.ENUM,
        33 to FitWriter.UINT16,
    ))
    private val SESSION = FitWriter.Def(4, 18, listOf(
        254 to FitWriter.UINT16, 253 to FitWriter.UINT32, 0 to FitWriter.ENUM, 1 to FitWriter.ENUM,
        2 to FitWriter.UINT32, 5 to FitWriter.ENUM, 6 to FitWriter.ENUM,
        7 to FitWriter.UINT32, 8 to FitWriter.UINT32, 9 to FitWriter.UINT32,
        14 to FitWriter.UINT16, 15 to FitWriter.UINT16,
        16 to FitWriter.UINT8, 17 to FitWriter.UINT8, 18 to FitWriter.UINT8,
        20 to FitWriter.UINT16, 21 to FitWriter.UINT16, 22 to FitWriter.UINT16, 23 to FitWriter.UINT16,
        25 to FitWriter.UINT16, 26 to FitWriter.UINT16, 28 to FitWriter.ENUM, 34 to FitWriter.UINT16,
    ))
    private val ACTIVITY = FitWriter.Def(5, 34, listOf(
        253 to FitWriter.UINT32, 0 to FitWriter.UINT32, 1 to FitWriter.UINT16, 2 to FitWriter.ENUM,
        3 to FitWriter.ENUM, 4 to FitWriter.ENUM, 5 to FitWriter.UINT32,
    ))
}

/**
 * Minimaler FIT-Schreiber: 14-Byte-Kopf, Definitions- und Datennachrichten (Little Endian), CRC-16.
 * Jede Definition wird beim ersten Gebrauch einmal geschrieben.
 */
class FitWriter {
    class BaseType(val code: Int, val size: Int, val invalid: Long)
    class Def(val local: Int, val global: Int, val fields: List<Pair<Int, BaseType>>)

    private val body = ByteArrayOutputStream()
    private val defined = HashSet<Int>()

    fun write(def: Def, values: List<Number?>) {
        require(values.size == def.fields.size) { "Nachricht ${def.global}: ${values.size} Werte für ${def.fields.size} Felder" }
        if (defined.add(def.local)) {
            body.write(0x40 or def.local)
            body.write(0); body.write(0)                     // reserviert, Little Endian
            le(body, def.global.toLong(), 2)
            body.write(def.fields.size)
            for ((num, type) in def.fields) { body.write(num); body.write(type.size); body.write(type.code) }
        }
        body.write(def.local)
        def.fields.forEachIndexed { i, (_, type) -> le(body, values[i]?.toLong() ?: type.invalid, type.size) }
    }

    fun finish(): ByteArray {
        val data = body.toByteArray()
        val header = ByteArrayOutputStream()
        header.write(14); header.write(0x20)                 // Kopfgröße, Protokoll 2.0
        le(header, 21223, 2)                                 // Profilversion
        le(header, data.size.toLong(), 4)
        header.write(".FIT".toByteArray(Charsets.US_ASCII))
        le(header, crc(header.toByteArray()).toLong(), 2)
        val out = ByteArrayOutputStream()
        out.write(header.toByteArray()); out.write(data)
        le(out, crc(out.toByteArray()).toLong(), 2)
        return out.toByteArray()
    }

    companion object {
        val ENUM = BaseType(0x00, 1, 0xFF)
        val UINT8 = BaseType(0x02, 1, 0xFF)
        val UINT16 = BaseType(0x84, 2, 0xFFFF)
        val SINT32 = BaseType(0x85, 4, 0x7FFFFFFF)
        val UINT32 = BaseType(0x86, 4, 0xFFFFFFFFL)
        val UINT32Z = BaseType(0x8C, 4, 0)

        private val CRC_TABLE = intArrayOf(
            0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401,
            0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400,
        )

        fun crc(bytes: ByteArray): Int {
            var crc = 0
            for (b in bytes) {
                val byte = b.toInt() and 0xFF
                var tmp = CRC_TABLE[crc and 0xF]
                crc = (crc shr 4) and 0x0FFF
                crc = crc xor tmp xor CRC_TABLE[byte and 0xF]
                tmp = CRC_TABLE[crc and 0xF]
                crc = (crc shr 4) and 0x0FFF
                crc = crc xor tmp xor CRC_TABLE[(byte shr 4) and 0xF]
            }
            return crc
        }

        private fun le(out: ByteArrayOutputStream, v: Long, size: Int) {
            for (i in 0 until size) out.write(((v shr (8 * i)) and 0xFF).toInt())
        }
    }
}
