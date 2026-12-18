package io.github.ailnard.bikecomputer.core

/**
 * Ablaufsteuerung einer Trainingseinheit (TRN-5): zählt die Zeit im aktuellen Intervall,
 * wechselt zum nächsten, erlaubt Überspringen, Wiederholen und Anhalten.
 *
 * Rein zeitgesteuert über [tick] mit der Uhrzeit in ms, damit sie im Simulator und in Tests
 * genauso läuft wie auf dem Handy. Angehaltene Zeit zählt nicht.
 */
class WorkoutRunner(val workout: Workout, val ftpW: Int?) {
    init {
        require(ftpW != null || !workout.needsFtp) { "Einheit mit Zielen in % FTP braucht die FTP" }
    }


    enum class Event {
        /** Neues Intervall hat begonnen (auch nach Überspringen oder Wiederholen). */
        STEP_STARTED,
        /**
         * Noch [PRE_CHANGE_S] Sekunden bis zum Wechsel (für Ton und Vibration, TRN-4). Einmal je Intervall.
         * Springt die Zeit über diesen Moment hinweg (lange kein [tick]), entfällt sie.
         */
        PRE_CHANGE,
        /** Letztes Intervall beendet. */
        FINISHED,
    }

    data class State(
        val index: Int,
        val step: WorkoutStep?,
        val next: WorkoutStep?,
        /** Sekunden im aktuellen Intervall. */
        val elapsedS: Double,
        val remainingS: Double,
        /** Restzeit der ganzen Einheit. */
        val totalRemainingS: Double,
        /** Ziel in Watt jetzt, `null` ohne Leistungsziel oder nach dem Ende. */
        val targetW: Int?,
        /** Zielbereich jetzt (Leistung oder Puls), `null` ohne Ziel oder nach dem Ende. */
        val band: TargetBand?,
        val paused: Boolean,
        val finished: Boolean,
    )

    private var index = 0
    private var started = false
    private var finished = false
    /** Aktive Zeit im aktuellen Intervall bis [lastMs] in ms. */
    private var stepMs = 0L
    private var lastMs = 0L
    private var paused = false
    private var preChangeSent = false

    val events = ArrayList<Event>()

    /** Startet die Einheit beim ersten Intervall. */
    fun start(nowMs: Long) {
        index = 0
        stepMs = 0
        lastMs = nowMs
        started = true
        finished = false
        paused = false
        preChangeSent = false
        events.clear()
        events += Event.STEP_STARTED
    }

    /**
     * Zeit fortschreiben und dabei fällige Wechsel ausführen. Gibt die seit dem letzten Aufruf
     * entstandenen Ereignisse zurück (in Reihenfolge), danach ist die Liste leer.
     */
    fun tick(nowMs: Long): List<Event> {
        check(started) { "start() zuerst" }
        advance(nowMs)
        return drain()
    }

    /** Einheit anhalten (TRN-5); die Zeit steht, bis [resume]. */
    fun pause(nowMs: Long) {
        advance(nowMs)
        paused = true
    }

    fun resume(nowMs: Long) {
        advance(nowMs)
        paused = false
    }

    /** Zum nächsten Intervall springen (TRN-5). Am letzten Intervall endet die Einheit. */
    fun skip(nowMs: Long): List<Event> {
        advance(nowMs)
        if (!finished) nextStep()
        return drain()
    }

    /** Das aktuelle Intervall beginnt von vorn (TRN-5). Nach dem Ende: das letzte noch einmal. */
    fun repeat(nowMs: Long): List<Event> {
        advance(nowMs)
        if (finished) {
            finished = false
            index = workout.steps.lastIndex
        }
        stepMs = 0
        preChangeSent = false
        events += Event.STEP_STARTED
        return drain()
    }

    fun state(): State {
        val steps = workout.steps
        if (finished || !started) {
            return State(
                index = if (finished) steps.size else 0,
                step = if (finished) null else steps.first(),
                next = if (finished) null else steps.getOrNull(1),
                elapsedS = 0.0,
                remainingS = if (finished) 0.0 else steps.first().durationS.toDouble(),
                totalRemainingS = if (finished) 0.0 else workout.durationS.toDouble(),
                targetW = if (finished) null else steps.first().targetWattsAt(0.0, ftpW),
                band = if (finished) null else steps.first().bandAt(0.0, ftpW),
                paused = paused,
                finished = finished,
            )
        }
        val step = steps[index]
        val elapsed = stepMs / 1000.0
        val remaining = (step.durationS - elapsed).coerceAtLeast(0.0)
        val after = steps.drop(index + 1).sumOf { it.durationS }
        return State(index, step, steps.getOrNull(index + 1), elapsed, remaining, remaining + after,
            step.targetWattsAt(elapsed, ftpW), step.bandAt(elapsed, ftpW), paused, false)
    }

    private fun advance(nowMs: Long) {
        check(started) { "start() zuerst" }
        val dt = (nowMs - lastMs).coerceAtLeast(0)
        lastMs = nowMs
        if (paused || finished) return
        stepMs += dt
        // Auch mehrere Wechsel auf einmal, falls lange kein tick kam.
        while (!finished) {
            val durMs = workout.steps[index].durationS * 1000L
            if (!preChangeSent && durMs - stepMs <= PRE_CHANGE_S * 1000L && stepMs < durMs) {
                preChangeSent = true
                events += Event.PRE_CHANGE
            }
            if (stepMs < durMs) break
            val over = stepMs - durMs
            nextStep()
            stepMs = over
        }
    }

    private fun nextStep() {
        stepMs = 0
        preChangeSent = false
        if (index >= workout.steps.lastIndex) {
            finished = true
            events += Event.FINISHED
        } else {
            index++
            events += Event.STEP_STARTED
        }
    }

    private fun drain(): List<Event> = events.toList().also { events.clear() }

    companion object {
        /** Vorwarnung vor jedem Wechsel (TRN-4). */
        const val PRE_CHANGE_S = 5
    }
}
