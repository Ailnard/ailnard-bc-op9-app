package io.github.ailnard.bikecomputer.recording

import android.content.Context
import io.github.ailnard.bikecomputer.core.BatteryReading
import io.github.ailnard.bikecomputer.core.Ride
import io.github.ailnard.bikecomputer.core.RideEvent
import io.github.ailnard.bikecomputer.core.RideLog
import io.github.ailnard.bikecomputer.core.Sample
import io.github.ailnard.bikecomputer.rides.RideArchive
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter

/**
 * Das Protokoll der laufenden Fahrt in `files/rides/current.log` (REC-4).
 *
 * Jede Zeile geht sofort an das Betriebssystem (übersteht das Abschießen der App).
 * Spätestens alle [SYNC_INTERVAL_MS] wird zusätzlich auf den Speicher geschrieben
 * (`fsync`, übersteht leeren Akku). So fehlen nach einem Abbruch höchstens etwa 5 s.
 * Beim Beenden wird die Datei zu `rides/<Startzeit>.log` umbenannt; FIT-Datei und Kurzfassung
 * erzeugt danach [RideArchive].
 */
class RideLogFile(context: Context) {

    private val appContext = context.applicationContext

    companion object {
        const val SYNC_INTERVAL_MS = 4_000L
    }

    private val dir = File(context.filesDir, "rides").apply { mkdirs() }
    private val current = File(dir, "current.log")

    private var stream: FileOutputStream? = null
    private var writer: OutputStreamWriter? = null
    private var lastSyncMs = 0L

    /** Gibt es eine abgebrochene Fahrt? */
    fun hasUnfinished(): Boolean = current.exists() && RideLog.isUnfinished(read())

    fun read(): Ride = current.useLines { RideLog.read(it) }

    /** Öffnet das Protokoll zum Anhängen. Neue Fahrt: Kopfzeile schreiben. */
    fun open() {
        val isNew = !current.exists() || current.length() == 0L
        val s = FileOutputStream(current, true)
        stream = s
        writer = OutputStreamWriter(s, Charsets.UTF_8)
        if (isNew) {
            writeLine(RideLog.HEADER)
        } else if (!endsWithNewline()) {
            // Abgeschnittene letzte Zeile abschließen, damit die nächste sauber beginnt.
            writeLine("")
        }
        sync()
    }

    fun append(sample: Sample) = writeLine(RideLog.encode(sample))

    fun append(battery: BatteryReading) = writeLine(RideLog.encode(battery))

    fun append(event: RideEvent) {
        writeLine(RideLog.encode(event))
        sync() // Bedienereignisse sind selten und wichtig: sofort sichern.
    }

    /** Schreibt Stop, schließt die Datei und legt sie unter ihrer Startzeit ab. */
    fun finish(stop: RideEvent.Stop) {
        if (writer == null) open()
        append(stop)
        close()
        val start = read().startMs ?: stop.timeMs
        if (current.renameTo(File(dir, "$start.log"))) RideArchive(appContext).finalizeAsync(start)
    }

    /** Schließt eine abgebrochene Fahrt ab, ohne sie fortzusetzen. */
    fun finishUnfinished() = finish(RideLog.closingStop(read()))

    fun close() {
        writer?.let { runCatching { it.flush(); stream?.fd?.sync(); it.close() } }
        writer = null
        stream = null
    }

    private fun writeLine(line: String) {
        val w = writer ?: return
        w.write(line)
        w.write("\n")
        w.flush()
        val now = System.currentTimeMillis()
        if (now - lastSyncMs >= SYNC_INTERVAL_MS) sync()
    }

    private fun sync() {
        writer?.flush()
        stream?.fd?.sync()
        lastSyncMs = System.currentTimeMillis()
    }

    private fun endsWithNewline(): Boolean = java.io.RandomAccessFile(current, "r").use { f ->
        f.length() == 0L || run { f.seek(f.length() - 1); f.read() == '\n'.code }
    }
}
