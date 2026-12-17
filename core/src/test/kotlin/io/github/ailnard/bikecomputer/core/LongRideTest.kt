package io.github.ailnard.bikecomputer.core

import com.garmin.fit.Decode
import com.garmin.fit.MesgNum
import com.garmin.fit.SessionMesg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/**
 * Dauerlauf ohne Handy (AP07.3): gut 3 Stunden Simulator durch Protokoll, Live-Rechner,
 * Kurzfassung und FIT-Export. Prüft, dass nichts verloren geht und alles schnell genug bleibt.
 */
class LongRideTest {

    private val ride = Simulator.generate(Simulator.repeated(4))

    @Test
    fun threeHoursThroughTheWholeChain() {
        val start = ride.startMs!!
        val end = ride.endMs!!
        assertTrue("Dauer ${(end - start) / 60_000} min", end - start >= 3 * 3_600_000L)

        // Protokoll schreiben und lesen, wie die App es tut.
        val lines = sequenceOf(RideLog.HEADER) +
            (ride.samples.map { it.timeMs to RideLog.encode(it) } + ride.events.map { it.timeMs to RideLog.encode(it) })
                .sortedBy { it.first }.map { it.second }
        val back = RideLog.read(lines)
        assertEquals(ride.samples, back.samples)
        assertEquals(ride.events.sortedBy { it.timeMs }, back.events)

        // Live-Rechnung wie im Dienst: nach jedem Datenpunkt die Anzeige-Werte.
        val t0 = System.nanoTime()
        val live = RideComputer.replay(back) { s, c -> c.stats(s.timeMs) }
        val liveMs = (System.nanoTime() - t0) / 1_000_000
        val stats = live.stats(end)
        assertEquals(RideComputer.compute(ride).distanceM, stats.distanceM, 1e-6)
        assertTrue("Live-Rechnung $liveMs ms", liveMs < 10_000)

        // FIT-Export und Rücklesen.
        val t1 = System.nanoTime()
        val fit = FitExport.encode(back)
        val fitMs = (System.nanoTime() - t1) / 1_000_000
        assertTrue("FIT-Export $fitMs ms", fitMs < 5_000)
        assertTrue(Decode().checkFileIntegrity(ByteArrayInputStream(fit)))
        var records = 0
        var session: SessionMesg? = null
        Decode().read(ByteArrayInputStream(fit)) { m ->
            if (m.num == MesgNum.RECORD) records++
            if (m.num == MesgNum.SESSION) session = SessionMesg(m)
        }
        assertEquals(ride.samples.size, records)
        assertEquals(stats.distanceM, session!!.totalDistance.toDouble(), 0.01)
        assertEquals(stats.laps.size, session!!.numLaps)
        assertEquals(stats.distanceM, RideSummary.of(back)!!.distanceM, 1e-6)
    }
}
