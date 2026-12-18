package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Ziele in Watt und als Pulsbereich (TRN-6). */
class WorkoutTargetTest {
    private fun parse(body: String) = ZwoParser.parse("<workout_file><workout>$body</workout></workout_file>".byteInputStream())

    @Test
    fun readsWattsAndHeartRateExtension() {
        val w = parse(
            """<SteadyState Duration="600" Power="0.7" Watts="250"/>
               <Warmup Duration="300" HrLow="120" HrHigh="135"/>
               <IntervalsT Repeat="2" OnDuration="60" OffDuration="30" OnWatts="400" OffHrLow="100" OffHrHigh="130"/>""",
        )
        val steady = w.steps[0]
        assertEquals(250, steady.watts)
        assertNull("Watt gehen vor Power", steady.startFtp)
        assertEquals(120, w.steps[1].hrLow)
        assertEquals(135, w.steps[1].hrHigh)
        assertEquals(WorkoutStep.Kind.WARMUP, w.steps[1].kind)
        assertEquals(listOf(400, null, 400, null), w.steps.drop(2).map { it.watts })
        assertEquals(listOf(null, 100, null, 100), w.steps.drop(2).map { it.hrLow })
        assertEquals(listOf(1, 1, 2, 2), w.steps.drop(2).map { it.repeat })
        assertFalse(w.needsFtp)
    }

    @Test
    fun rejectsInvalidTargets() {
        for (bad in listOf(
            """<SteadyState Duration="60" HrLow="150"/>""",
            """<SteadyState Duration="60" HrLow="160" HrHigh="150"/>""",
            """<SteadyState Duration="60" HrLow="10" HrHigh="150"/>""",
            """<SteadyState Duration="60" Watts="0"/>""",
            """<SteadyState Duration="60" Watts="5000"/>""",
        )) {
            try {
                parse(bad)
                fail("Fehler erwartet: $bad")
            } catch (e: WorkoutException) {
                assertTrue(e.message!!.startsWith("Ungültige"))
            }
        }
    }

    @Test
    fun bandsForEachTargetKind() {
        val ftp = WorkoutStep(WorkoutStep.Kind.STEADY, 60, 0.8, 0.8)
        assertEquals(TargetBand.around(200), ftp.bandAt(0.0, 250))
        assertNull("% FTP ohne FTP hat kein Ziel", ftp.bandAt(0.0, null))

        val watts = WorkoutStep(WorkoutStep.Kind.STEADY, 60, null, null, watts = 300)
        assertEquals(300, watts.targetWattsAt(10.0, null))
        assertEquals(TargetBand.around(300), watts.bandAt(0.0, null))

        val hr = WorkoutStep(WorkoutStep.Kind.STEADY, 60, null, null, hrLow = 140, hrHigh = 150)
        val band = hr.bandAt(0.0, 250)!!
        assertEquals(TargetBand.Metric.HEART_RATE, band.metric)
        assertEquals(140, band.lowW)
        assertEquals(150, band.highW)
        assertNull(hr.targetWattsAt(0.0, 250))
        assertEquals(TargetBand.Verdict.LOW, band.verdict(139.0))
        assertEquals(TargetBand.Verdict.IN, band.verdict(150.0))
        assertEquals(TargetBand.Verdict.HIGH, band.verdict(151.0))
        assertNull(band.verdict(null))
    }

    @Test
    fun runnerWithoutFtpForWattAndHeartRateWorkouts() {
        val w = Workout(null, null, listOf(
            WorkoutStep(WorkoutStep.Kind.STEADY, 10, null, null, watts = 220),
            WorkoutStep(WorkoutStep.Kind.STEADY, 10, null, null, hrLow = 130, hrHigh = 140),
        ))
        val r = WorkoutRunner(w, null)
        r.start(0)
        assertEquals(220, r.state().targetW)
        r.tick(10_000)
        val s = r.state()
        assertEquals(1, s.index)
        assertNull(s.targetW)
        assertEquals(TargetBand.heartRate(130, 140), s.band)
    }

    @Test(expected = IllegalArgumentException::class)
    fun runnerNeedsFtpForPercentTargets() {
        WorkoutRunner(Workout(null, null, listOf(WorkoutStep(WorkoutStep.Kind.STEADY, 10, 0.5, 0.5))), null)
    }
}
