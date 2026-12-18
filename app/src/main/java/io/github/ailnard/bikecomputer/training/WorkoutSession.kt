package io.github.ailnard.bikecomputer.training

import io.github.ailnard.bikecomputer.core.TargetBand
import io.github.ailnard.bikecomputer.core.Workout
import io.github.ailnard.bikecomputer.core.WorkoutRunner
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Die laufende Trainingseinheit (TRN-5). Nur während einer Fahrt; der Aufzeichnungsdienst ruft
 * [tick] jede Sekunde auf, auch bei dunklem Display. Alle Aufrufe auf dem Hauptthread.
 */
object WorkoutSession {

    data class Status(
        val workout: Workout,
        /** `null`, wenn die Einheit keine Ziele in % FTP hat und keine FTP eingetragen ist. */
        val ftpW: Int?,
        val state: WorkoutRunner.State,
        /** Zielbereich jetzt (Leistung oder Puls), `null` ohne Ziel (frei, maximal) oder nach dem Ende. */
        val band: TargetBand?,
    )

    private var runner: WorkoutRunner? = null

    private val _status = MutableStateFlow<Status?>(null)
    val status: StateFlow<Status?> = _status

    /** Ereignisse für Ton und Vibration (TRN-4). */
    private val _events = MutableSharedFlow<WorkoutRunner.Event>(extraBufferCapacity = 8)
    val events: SharedFlow<WorkoutRunner.Event> = _events

    val active: Boolean get() = runner != null

    fun start(workout: Workout, ftpW: Int?, nowMs: Long = System.currentTimeMillis()) {
        val r = WorkoutRunner(workout, ftpW)
        r.start(nowMs)
        runner = r
        emit(r.tick(nowMs))
        publish()
    }

    fun tick(nowMs: Long = System.currentTimeMillis()) {
        val r = runner ?: return
        emit(r.tick(nowMs))
        publish()
    }

    fun skip(nowMs: Long = System.currentTimeMillis()) {
        val r = runner ?: return
        emit(r.skip(nowMs))
        publish()
    }

    fun repeat(nowMs: Long = System.currentTimeMillis()) {
        val r = runner ?: return
        emit(r.repeat(nowMs))
        publish()
    }

    fun togglePause(nowMs: Long = System.currentTimeMillis()) {
        val r = runner ?: return
        if (r.state().paused) r.resume(nowMs) else r.pause(nowMs)
        publish()
    }

    /** Einheit beenden (auch beim Ende der Fahrt). */
    fun stop() {
        runner = null
        _status.value = null
    }

    private fun emit(events: List<WorkoutRunner.Event>) = events.forEach { _events.tryEmit(it) }

    private fun publish() {
        val r = runner ?: return
        val s = r.state()
        _status.value = Status(r.workout, r.ftpW, s, s.band)
    }
}
