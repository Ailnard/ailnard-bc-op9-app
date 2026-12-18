package io.github.ailnard.bikecomputer.recording

import android.content.Context
import io.github.ailnard.bikecomputer.core.BatteryReading
import io.github.ailnard.bikecomputer.core.Ride
import io.github.ailnard.bikecomputer.core.RideEvent
import io.github.ailnard.bikecomputer.core.RideLogStore
import io.github.ailnard.bikecomputer.core.Sample
import io.github.ailnard.bikecomputer.rides.RideArchive
import java.io.File

/**
 * Das Protokoll der laufenden Fahrt in `files/rides/current.log` (REC-4).
 * Die Dateilogik steckt in [RideLogStore] (`core`, mit Tests); hier kommt nur hinzu,
 * dass nach dem Ablegen einer Fahrt FIT-Datei und Kurzfassung entstehen ([RideArchive]).
 */
class RideLogFile(context: Context) {

    private val appContext = context.applicationContext
    private val store = RideLogStore(File(context.filesDir, "rides"))

    fun hasUnfinished(): Boolean = store.hasUnfinished()

    fun read(): Ride = store.read()

    /** Räumt vor einer neuen Fahrt auf (siehe [RideLogStore.prepareNew]). Wirft bei Fehlern. */
    fun prepareNew() {
        store.prepareNew()?.let(::finalize)
    }

    fun open() = store.open()

    fun append(sample: Sample) = store.append(sample)

    fun append(battery: BatteryReading) = store.append(battery)

    fun append(event: RideEvent) = store.append(event)

    /** Schreibt Stop und legt die Fahrt ab. Wirft bei Fehlern. */
    fun finish(stop: RideEvent.Stop) = finalize(store.finish(stop))

    /** Schließt eine abgebrochene Fahrt ab, ohne sie fortzusetzen. */
    fun finishUnfinished() = finalize(store.finishUnfinished())

    fun close() = store.close()

    private fun finalize(start: Long) = RideArchive(appContext).finalizeAsync(start)
}
