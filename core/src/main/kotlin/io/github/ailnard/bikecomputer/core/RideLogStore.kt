package io.github.ailnard.bikecomputer.core

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStreamWriter
import java.io.RandomAccessFile

/**
 * Das Protokoll der laufenden Fahrt als `current.log` in [dir] (REC-4), ohne Android.
 *
 * Jede Zeile geht sofort an das Betriebssystem (übersteht das Abschießen der App).
 * Spätestens alle [SYNC_INTERVAL_MS] wird zusätzlich auf den Speicher geschrieben
 * (`fsync`, übersteht leeren Akku). So fehlen nach einem Abbruch höchstens etwa 5 s.
 * Beim Beenden wird die Datei zu `<Startzeit>.log` umbenannt.
 *
 * Bleibt eine beendete Fahrt als `current.log` liegen (Stop geschrieben, aber nicht umbenannt),
 * archiviert [prepareNew] sie vor der nächsten Fahrt. So landen nie zwei Fahrten in einer Datei.
 */
class RideLogStore(private val dir: File) {

    companion object {
        const val SYNC_INTERVAL_MS = 4_000L
        const val CURRENT = "current.log"
    }

    private val current = File(dir.apply { mkdirs() }, CURRENT)

    private var stream: FileOutputStream? = null
    private var writer: OutputStreamWriter? = null
    private var lastSyncMs = 0L

    /** Gibt es eine abgebrochene Fahrt? */
    fun hasUnfinished(): Boolean = current.exists() && RideLog.isUnfinished(read())

    fun read(): Ride = current.useLines { RideLog.read(it) }

    /**
     * Räumt vor einer neuen Fahrt auf: Eine abgebrochene Fahrt wird abgeschlossen, eine beendete
     * nur noch archiviert, ein Rest ohne Start verworfen. Gibt die Startzeit einer archivierten
     * Fahrt zurück, sonst `null`. Wirft [IOException], wenn das Archivieren scheitert.
     */
    fun prepareNew(): Long? {
        if (!current.exists()) return null
        val ride = read()
        return when {
            RideLog.isUnfinished(ride) -> finish(RideLog.closingStop(ride))
            ride.startMs != null -> archive()
            else -> {
                if (!current.delete()) throw IOException("Altes Fahrtprotokoll lässt sich nicht löschen")
                null
            }
        }
    }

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

    /**
     * Schreibt Stop, schließt die Datei und legt sie unter ihrer Startzeit ab.
     * Gibt die Startzeit zurück. Wirft [IOException], wenn Schreiben oder Umbenennen scheitert.
     */
    fun finish(stop: RideEvent.Stop): Long {
        if (writer == null) open()
        try {
            append(stop)
        } finally {
            close()
        }
        return archive(stop.timeMs)
    }

    /** Schließt eine abgebrochene Fahrt ab, ohne sie fortzusetzen. */
    fun finishUnfinished(): Long = finish(RideLog.closingStop(read()))

    /** Schließt die Datei. Wirft [IOException], wenn das letzte Sichern scheitert. */
    fun close() {
        val w = writer ?: return
        writer = null
        val s = stream
        stream = null
        w.use {
            it.flush()
            s?.fd?.sync()
        }
    }

    /** Benennt `current.log` nach der Startzeit um. */
    private fun archive(fallbackStartMs: Long? = null): Long {
        val start = read().startMs ?: fallbackStartMs ?: throw IOException("Fahrtprotokoll ohne Start")
        if (!current.renameTo(File(dir, "$start.log"))) throw IOException("Fahrt konnte nicht abgelegt werden")
        return start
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

    private fun endsWithNewline(): Boolean = RandomAccessFile(current, "r").use { f ->
        f.length() == 0L || run { f.seek(f.length() - 1); f.read() == '\n'.code }
    }
}
