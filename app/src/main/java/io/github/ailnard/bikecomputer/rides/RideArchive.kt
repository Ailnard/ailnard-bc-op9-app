package io.github.ailnard.bikecomputer.rides

import android.content.Context
import android.util.Log
import io.github.ailnard.bikecomputer.core.FitExport
import io.github.ailnard.bikecomputer.core.Ride
import io.github.ailnard.bikecomputer.core.RideLog
import io.github.ailnard.bikecomputer.core.RideSummary
import java.io.File
import java.util.TimeZone

/**
 * Beendete Fahrten in `files/rides/` (EXP-1, EXP-3). Je Fahrt, benannt nach der Startzeit in ms:
 * - `<start>.log`: das Protokoll (Quelle für alles andere)
 * - `<start>.fit`: die FIT-Datei zum Teilen
 * - `<start>.summary`: Kurzfassung für die Liste
 *
 * FIT und Kurzfassung entstehen beim Beenden. Fehlen sie (Absturz, ältere Fahrten),
 * werden sie beim nächsten Gebrauch aus dem Protokoll nachgebaut.
 */
class RideArchive(context: Context) {

    data class Entry(val startMs: Long, val summary: RideSummary)

    private val dir = File(context.filesDir, "rides").apply { mkdirs() }

    private fun log(start: Long) = File(dir, "$start.log")
    private fun fit(start: Long) = File(dir, "$start.fit")
    private fun summaryFile(start: Long) = File(dir, "$start.summary")

    private fun read(start: Long): Ride = log(start).useLines { RideLog.read(it) }

    /** Nach dem Beenden: FIT und Kurzfassung im Hintergrund erzeugen. */
    fun finalizeAsync(start: Long) {
        Thread {
            try {
                summary(start)
                fitFile(start)
            } catch (e: Exception) {
                Log.e(TAG, "Fahrt $start nicht exportiert", e)
            }
        }.start()
    }

    /** Alle beendeten Fahrten, neueste zuerst. Langsam bei fehlenden Kurzfassungen: nicht im UI-Thread aufrufen. */
    fun list(): List<Entry> = (dir.listFiles() ?: emptyArray())
        .mapNotNull { f -> if (f.extension == "log") f.nameWithoutExtension.toLongOrNull() else null }
        .mapNotNull { start ->
            runCatching { summary(start) }.onFailure { Log.e(TAG, "Fahrt $start unlesbar", it) }
                .getOrNull()?.let { Entry(start, it) }
        }
        .sortedByDescending { it.startMs }

    /** Die FIT-Datei der Fahrt, bei Bedarf neu erzeugt. */
    fun fitFile(start: Long): File = synchronized(LOCK) {
        val f = fit(start)
        if (!f.exists() || f.length() == 0L) {
            val ride = read(start)
            val closed = if (ride.endMs != null) ride else ride.copy(events = ride.events + RideLog.closingStop(ride))
            val offset = TimeZone.getDefault().getOffset(start).toLong()
            writeAtomic(f, FitExport.encode(closed, offset))
        }
        f
    }

    fun delete(start: Long) {
        listOf(fit(start), summaryFile(start), log(start)).forEach { it.delete() }
    }

    private fun summary(start: Long): RideSummary? = synchronized(LOCK) {
        val sf = summaryFile(start)
        if (sf.exists()) RideSummary.decode(sf.readText())?.let { return it }
        val s = RideSummary.of(read(start)) ?: return null
        writeAtomic(sf, s.encode().toByteArray())
        s
    }

    /** Erst in eine Hilfsdatei schreiben, dann umbenennen: Nie eine halbe Datei unter dem echten Namen. */
    private fun writeAtomic(target: File, bytes: ByteArray) {
        val tmp = File(dir, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) error("Umbenennen fehlgeschlagen: ${target.name}")
    }

    companion object {
        private const val TAG = "RideArchive"

        /** Ein Schloss für alle Instanzen: Dienst und Liste können gleichzeitig dieselbe Fahrt anfassen. */
        private val LOCK = Any()
    }
}
