package io.github.ailnard.bikecomputer.core

import io.github.ailnard.bikecomputer.core.WorkoutRunner.Event.FINISHED
import io.github.ailnard.bikecomputer.core.WorkoutRunner.Event.PRE_CHANGE
import io.github.ailnard.bikecomputer.core.WorkoutRunner.Event.STEP_STARTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutRunnerTest {
    private fun steady(s: Int, ftp: Double?) = WorkoutStep(WorkoutStep.Kind.STEADY, s, ftp, ftp)

    // 60 s bei 50 %, 30 s bei 100 %, 20 s frei
    private val w = Workout("Test", null, listOf(steady(60, 0.5), steady(30, 1.0), steady(20, null)))
    private val t0 = 1_000_000L
    private fun at(s: Double) = t0 + (s * 1000).toLong()

    @Test
    fun runsThroughWithPreChangeAndStepEvents() {
        val r = WorkoutRunner(w, ftpW = 200)
        r.start(t0)
        assertEquals(listOf(STEP_STARTED), r.tick(t0))
        assertEquals(100, r.state().targetW)
        assertEquals(110.0, r.state().totalRemainingS, 0.0)
        assertEquals(emptyList<WorkoutRunner.Event>(), r.tick(at(54.9)))
        assertEquals(listOf(PRE_CHANGE), r.tick(at(55.0)))
        assertEquals(emptyList<WorkoutRunner.Event>(), r.tick(at(57.0))) // nur einmal
        assertEquals(listOf(STEP_STARTED), r.tick(at(60.0)))
        val s = r.state()
        assertEquals(1, s.index)
        assertEquals(200, s.targetW)
        assertEquals(30.0, s.remainingS, 1e-9)
        assertNull(s.next!!.startFtp)
        r.tick(at(90.5))
        assertNull(r.state().targetW) // freies Fahren
        assertEquals(listOf(PRE_CHANGE), r.tick(at(105.0)))
        assertEquals(listOf(FINISHED), r.tick(at(110.0)))
    }

    @Test
    fun finishesAndLongGapAdvancesSeveralSteps() {
        val r = WorkoutRunner(w, 200)
        r.start(t0)
        r.tick(t0)
        val ev = r.tick(at(95.0)) // springt über das Ende von Intervall 1 und 2 hinweg
        // Verpasste Vorwarnungen kommen nicht nach: Ein Ton nach dem Wechsel hilft nicht.
        assertEquals(listOf(STEP_STARTED, STEP_STARTED), ev)
        assertEquals(2, r.state().index)
        assertEquals(5.0, r.state().elapsedS, 1e-9)
        assertEquals(listOf(FINISHED), r.tick(at(200.0)))
        val s = r.state()
        assertTrue(s.finished)
        assertEquals(0.0, s.totalRemainingS, 0.0)
        assertNull(s.targetW)
        assertEquals(emptyList<WorkoutRunner.Event>(), r.tick(at(300.0)))
    }

    @Test
    fun pauseStopsTheClock() {
        val r = WorkoutRunner(w, 200)
        r.start(t0)
        r.tick(at(10.0))
        r.pause(at(10.0))
        r.tick(at(500.0))
        assertTrue(r.state().paused)
        assertEquals(10.0, r.state().elapsedS, 1e-9)
        r.resume(at(500.0))
        r.tick(at(520.0))
        assertFalse(r.state().paused)
        assertEquals(30.0, r.state().elapsedS, 1e-9)
    }

    @Test
    fun skipAndRepeat() {
        val r = WorkoutRunner(w, 200)
        r.start(t0)
        r.tick(at(20.0))
        assertEquals(listOf(STEP_STARTED), r.skip(at(20.0)))
        assertEquals(1, r.state().index)
        assertEquals(0.0, r.state().elapsedS, 1e-9)
        r.tick(at(40.0))
        assertEquals(listOf(STEP_STARTED), r.repeat(at(40.0)))
        assertEquals(1, r.state().index)
        assertEquals(30.0, r.state().remainingS, 1e-9)
        r.skip(at(41.0))
        assertEquals(listOf(FINISHED), r.skip(at(42.0)))
        assertTrue(r.state().finished)
        // Nach dem Ende: letztes Intervall noch einmal.
        assertEquals(listOf(STEP_STARTED), r.repeat(at(43.0)))
        assertEquals(2, r.state().index)
        assertFalse(r.state().finished)
    }

    @Test
    fun rampTargetFollowsTime() {
        val ramp = Workout(null, null, listOf(WorkoutStep(WorkoutStep.Kind.WARMUP, 100, 0.5, 1.0)))
        val r = WorkoutRunner(ramp, 300)
        r.start(t0)
        assertEquals(150, r.state().targetW)
        r.tick(at(50.0))
        assertEquals(225, r.state().targetW)
    }

    /** „Fertig, wenn eine ganze Einheit im Simulator durchläuft“: ZWO-Datei mit 1-Hz-Takt, mit Bedienung. */
    @Test
    fun wholeZwoWorkoutRunsInSimulatedTime() {
        val zwo = ZwoParser.parse(
            """<workout_file><name>Sim</name><workout>
              <Warmup Duration="300" PowerLow="0.4" PowerHigh="0.7"/>
              <IntervalsT Repeat="3" OnDuration="60" OffDuration="60" OnPower="1.1" OffPower="0.5"/>
              <FreeRide Duration="30"/>
              <Cooldown Duration="120" PowerLow="0.6" PowerHigh="0.4"/>
            </workout></workout_file>""".byteInputStream(),
        )
        val r = WorkoutRunner(zwo, 250)
        r.start(t0)
        var starts = 0
        var pre = 0
        var finishedAt = -1
        var s = 0
        while (s < 2000 && finishedAt < 0) {
            when (s) {
                400 -> r.pause(at(s.toDouble()))
                460 -> r.resume(at(s.toDouble()))          // 60 s angehalten
                520 -> r.skip(at(s.toDouble())).forEach { if (it == STEP_STARTED) starts++ }
                600 -> r.repeat(at(s.toDouble())).forEach { if (it == STEP_STARTED) starts++ }
            }
            for (e in r.tick(at(s.toDouble()))) when (e) {
                STEP_STARTED -> starts++
                PRE_CHANGE -> pre++
                FINISHED -> finishedAt = s
            }
            val st = r.state()
            if (!st.finished && st.step!!.startFtp != null) {
                val w = st.targetW!!
                assertTrue("Ziel $w W außerhalb", w in 100..275)
            }
            s++
        }
        // 810 s Einheit + 60 s Pause. Überspringen bei s = 520 (2. Intervall, 40 s gefahren) spart 20 s,
        // Wiederholen bei s = 600 (3. Intervall, 20 s gefahren) kostet 20 s: Ende bei 870 s.
        assertEquals(870, finishedAt)
        assertEquals(zwo.steps.size + 1, starts) // jeder Start einmal, dazu die Wiederholung
        assertEquals(zwo.steps.size - 1, pre) // das übersprungene Intervall bekommt keine Vorwarnung
        assertNull(r.state().targetW)
    }
}
