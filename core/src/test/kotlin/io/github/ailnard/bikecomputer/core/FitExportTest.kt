package io.github.ailnard.bikecomputer.core

import com.garmin.fit.Decode
import com.garmin.fit.EventMesg
import com.garmin.fit.FileIdMesg
import com.garmin.fit.LapMesg
import com.garmin.fit.Mesg
import com.garmin.fit.MesgNum
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.Sport
import com.garmin.fit.EventType
import com.garmin.fit.File as FitFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/** Schreibt Fahrten als FIT und liest sie mit dem offiziellen Garmin-SDK zurück. */
class FitExportTest {

    private val ride = Simulator.generate()
    private val stats = RideComputer.compute(ride)
    private val bytes = FitExport.encode(ride)
    private val messages = decode(bytes)

    private fun decode(b: ByteArray): List<Mesg> {
        assertTrue("CRC und Aufbau", Decode().checkFileIntegrity(ByteArrayInputStream(b)))
        val list = mutableListOf<Mesg>()
        assertTrue(Decode().read(ByteArrayInputStream(b)) { list += it })
        return list
    }

    private fun records() = messages.filter { it.num == MesgNum.RECORD }.map(::RecordMesg)
    private fun session() = SessionMesg(messages.single { it.num == MesgNum.SESSION })

    @Test
    fun fileIsActivity() {
        val id = FileIdMesg(messages.first())
        assertEquals(FitFile.ACTIVITY, id.type)
        assertEquals(ride.startMs!! / 1000, id.timeCreated.date.time / 1000)
        assertEquals(1, messages.count { it.num == MesgNum.ACTIVITY })
    }

    @Test
    fun oneRecordPerSample() {
        val recs = records()
        assertEquals(ride.samples.size, recs.size)
        assertEquals(ride.samples.first().timeMs / 1000, recs.first().timestamp.date.time / 1000)
    }

    @Test
    fun valuesSurviveAndMissingStaysMissing() {
        val recs = records()
        ride.samples.zip(recs).forEach { (s, r) ->
            assertEquals(s.heartRate?.toShort(), r.heartRate)
            assertEquals(s.power, r.power)
            assertEquals(s.cadence?.toShort(), r.cadence)
            if (s.lat == null) assertNull(r.positionLat) else
                assertEquals(s.lat!!, r.positionLat * 180.0 / 2147483648.0, 1e-6)
            if (s.speedMps == null) assertNull(r.speed) else assertEquals(s.speedMps!!, r.speed.toDouble(), 0.001)
        }
        // Der Simulator hat Aussetzer und echte Nullen: beide müssen vorkommen.
        assertTrue(recs.any { it.heartRate == null })
        assertTrue(recs.any { it.positionLat == null })
        assertTrue(recs.any { it.power == 0 })
    }

    @Test
    fun distanceMatchesRideComputer() {
        val last = records().last().distance.toDouble()
        assertEquals(stats.distanceM, last, 0.01)
        assertEquals(stats.distanceM, session().totalDistance.toDouble(), 0.01)
        // Distanz nimmt nie ab.
        val d = records().mapNotNull { it.distance?.toDouble() }
        assertTrue(d.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun sessionSummary() {
        val s = session()
        assertEquals(Sport.CYCLING, s.sport)
        assertEquals(stats.movingMs / 1000.0, s.totalTimerTime.toDouble(), 0.001)
        assertEquals(stats.elapsedMs / 1000.0, s.totalElapsedTime.toDouble(), 0.001)
        assertEquals(Math.round(stats.avgPower!!).toInt(), s.avgPower)
        assertEquals(Math.round(stats.normalizedPower!!).toInt(), s.normalizedPower)
        assertEquals(ride.samples.mapNotNull { it.heartRate }.max().toShort(), s.maxHeartRate)
        assertEquals(stats.laps.size, s.numLaps)
    }

    @Test
    fun lapsAndPauses() {
        val laps = messages.filter { it.num == MesgNum.LAP }.map(::LapMesg)
        assertEquals(stats.laps.size, laps.size)
        assertTrue(laps.size >= 3)
        assertEquals(stats.distanceM, laps.sumOf { it.totalDistance.toDouble() }, 0.1)
        val timer = messages.filter { it.num == MesgNum.EVENT }.map(::EventMesg)
        assertEquals(EventType.START, timer.first().eventType)
        assertEquals(EventType.STOP_ALL, timer.last().eventType)
        // Jede Pause (manuell und automatisch) stoppt den Timer.
        assertEquals(stats.pauses.size + 1, timer.count { it.eventType == EventType.STOP_ALL })
    }

    @Test
    fun rideWithoutAnyValues() {
        val start = 1_700_000_000_000L
        val empty = Ride(
            samples = listOf(Sample(start + 1000), Sample(start + 2000)),
            events = listOf(RideEvent.Start(start), RideEvent.Stop(start + 3000)),
        )
        val m = decode(FitExport.encode(empty))
        val recs = m.filter { it.num == MesgNum.RECORD }.map(::RecordMesg)
        assertEquals(2, recs.size)
        assertNull(recs[0].heartRate); assertNull(recs[0].power); assertNull(recs[0].positionLat)
        val s = SessionMesg(m.single { it.num == MesgNum.SESSION })
        assertNull(s.avgPower); assertNull(s.avgHeartRate)
        assertNotNull(s.totalElapsedTime)
    }

    @Test
    fun leftRightBalance() {
        val start = 1_700_000_000_000L
        val r = Ride(
            samples = listOf(Sample(start + 1000, power = 200, leftBalancePercent = 48.0)),
            events = listOf(RideEvent.Start(start), RideEvent.Stop(start + 2000)),
        )
        val rec = RecordMesg(decode(FitExport.encode(r)).first { it.num == MesgNum.RECORD })
        assertEquals((0x80 or 52).toShort(), rec.leftRightBalance)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unfinishedRideIsRejected() {
        FitExport.encode(Ride(emptyList(), listOf(RideEvent.Start(0))))
    }
}
