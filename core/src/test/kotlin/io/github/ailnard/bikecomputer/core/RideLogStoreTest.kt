package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RideLogStoreTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun sample(t: Long) = Sample(timeMs = t, lat = 48.0, lon = 11.0, speedMps = 5.0)

    private fun current(dir: File) = File(dir, RideLogStore.CURRENT)

    @Test
    fun finishArchivesUnderStartTime() {
        val dir = tmp.root
        val store = RideLogStore(dir)
        store.prepareNew()
        store.open()
        store.append(RideEvent.Start(1_000))
        store.append(sample(2_000))
        assertEquals(1_000L, store.finish(RideEvent.Stop(3_000)))
        assertFalse(current(dir).exists())
        val ride = File(dir, "1000.log").useLines { RideLog.read(it) }
        assertEquals(1_000L, ride.startMs)
        assertEquals(3_000L, ride.endMs)
    }

    /** Regression (externes Review): Stop geschrieben, aber nicht umbenannt. */
    @Test
    fun finishedLeftoverIsArchivedBeforeNextRide() {
        val dir = tmp.root
        current(dir).writeText(
            listOf(RideLog.HEADER, RideLog.encode(RideEvent.Start(1_000)), RideLog.encode(sample(2_000)),
                RideLog.encode(RideEvent.Stop(3_000))).joinToString("\n", postfix = "\n"),
        )
        val store = RideLogStore(dir)
        assertFalse(store.hasUnfinished())
        assertEquals(1_000L, store.prepareNew())
        store.open()
        store.append(RideEvent.Start(10_000))
        store.append(sample(11_000))
        assertEquals(10_000L, store.finish(RideEvent.Stop(12_000)))

        val first = File(dir, "1000.log").useLines { RideLog.read(it) }
        val second = File(dir, "10000.log").useLines { RideLog.read(it) }
        assertEquals(listOf(2_000L), first.samples.map { it.timeMs })
        assertEquals(listOf(11_000L), second.samples.map { it.timeMs })
        assertEquals(1, second.events.count { it is RideEvent.Start })
    }

    @Test
    fun unfinishedLeftoverIsClosedBeforeNextRide() {
        val dir = tmp.root
        current(dir).writeText(
            listOf(RideLog.HEADER, RideLog.encode(RideEvent.Start(1_000)), RideLog.encode(sample(2_000)))
                .joinToString("\n", postfix = "\n"),
        )
        val store = RideLogStore(dir)
        assertTrue(store.hasUnfinished())
        assertEquals(1_000L, store.prepareNew())
        assertFalse(current(dir).exists())
        assertEquals(2_000L, File(dir, "1000.log").useLines { RideLog.read(it) }.endMs)
    }

    @Test
    fun leftoverWithoutStartIsDiscarded() {
        val dir = tmp.root
        current(dir).writeText(RideLog.HEADER + "\n")
        assertNull(RideLogStore(dir).prepareNew())
        assertFalse(current(dir).exists())
    }

    @Test
    fun nothingToPrepare() {
        assertNull(RideLogStore(tmp.root).prepareNew())
    }
}
