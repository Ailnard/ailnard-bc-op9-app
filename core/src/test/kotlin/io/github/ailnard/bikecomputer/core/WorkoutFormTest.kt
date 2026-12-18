package io.github.ailnard.bikecomputer.core

import io.github.ailnard.bikecomputer.core.WorkoutStep.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

/** Eingabefelder des Trainingseditors (TRN-6). */
class WorkoutFormTest {

    private fun error(f: WorkoutForm): String {
        try {
            f.toDraft()
        } catch (e: WorkoutException) {
            return e.message!!
        }
        fail("Fehler erwartet")
        error("")
    }

    @Test
    fun parsesDurations() {
        assertEquals(600, WorkoutForm.parseDuration("10"))
        assertEquals(90, WorkoutForm.parseDuration("1:30"))
        assertEquals(30, WorkoutForm.parseDuration(" 0:30 "))
        assertEquals(3723, WorkoutForm.parseDuration("1:02:03"))
        for (bad in listOf("", "1:60", "a", "1:", ":30", "1:2:3:4", "-1", "1,5", "1:00:60")) assertNull(bad, WorkoutForm.parseDuration(bad))
    }

    @Test
    fun formatsPercent() {
        assertEquals("75", WorkoutForm.formatPercent(0.75))
        assertEquals("75,5", WorkoutForm.formatPercent(0.755))
        assertEquals("115", WorkoutForm.formatPercent(1.15))
    }

    @Test
    fun templateRoundTrip() {
        val d = WorkoutDraft.template()
        assertEquals(d, WorkoutForm.from(d).toDraft())
    }

    @Test
    fun allTargetTypesToDraft() {
        val f = WorkoutForm("  Test ", "", listOf(
            BlockForm(1, false, "", IntervalForm(Kind.WARMUP, "10", TargetType.FTP, "50", "75,5"), null),
            BlockForm(2, false, "", IntervalForm(Kind.STEADY, "5:00", TargetType.FTP, "80", "99"), null),
            BlockForm(3, true, "3", IntervalForm(Kind.ON, "0:30", TargetType.WATTS, "450"), IntervalForm(Kind.OFF, "1:00", TargetType.HEART_RATE, "100", "120")),
            BlockForm(4, false, "", IntervalForm(Kind.FREE, "2:00", TargetType.WATTS, "100"), null),
        ))
        val d = f.toDraft()
        assertEquals("Test", d.name)
        assertNull(d.description)
        assertEquals(DraftTarget.Ftp(0.5, 0.755), (d.blocks[0] as DraftBlock.Single).interval.target)
        assertEquals("Ende einer Rampe gilt nur für Rampen-Arten", DraftTarget.Ftp(0.8, 0.8), (d.blocks[1] as DraftBlock.Single).interval.target)
        val rep = d.blocks[2] as DraftBlock.Repeat
        assertEquals(3, rep.count)
        assertEquals(DraftTarget.Watts(450), rep.on.target)
        assertEquals(DraftTarget.HeartRate(100, 120), rep.off!!.target)
        assertEquals(DraftTarget.None, (d.blocks[3] as DraftBlock.Single).interval.target)
        assertEquals(600 + 300 + 3 * 90 + 120, f.durationS)
        assertEquals(d, WorkoutForm.from(d).toDraft())
    }

    @Test
    fun errorsNameTheBlock() {
        val ok = WorkoutForm.from(WorkoutDraft.template())
        assertEquals("Block 2: Intervall: Dauer „x“ ist keine Zeit (m:ss)",
            error(ok.update(2) { it.copy(on = it.on.copy(duration = "x")) }))
        assertEquals("Block 2: Anzahl der Wiederholungen fehlt", error(ok.update(2) { it.copy(count = "") }))
        assertEquals("Block 1: Einfahren: % FTP „viel“ ist keine Zahl",
            error(ok.update(1) { it.copy(on = it.on.copy(from = "viel")) }))
        assertEquals("Block 3: Ausfahren: Watt „“ ist keine ganze Zahl",
            error(ok.update(3) { it.copy(on = it.on.copy(type = TargetType.WATTS, from = "")) }))
        assertEquals("Block 2: Wiederholungen müssen zwischen 1 und 100 liegen", error(ok.update(2) { it.copy(count = "0") }))
        assertEquals("Die Einheit braucht einen Namen", error(ok.copy(name = "")))
    }

    @Test
    fun editingOperations() {
        var f = WorkoutForm.from(WorkoutDraft.template())
        f = f.addInterval().addRepeat()
        assertEquals(listOf(1L, 2, 3, 4, 5), f.blocks.map { it.key })
        f = f.move(4, -3)
        assertEquals(listOf(4L, 1, 2, 3, 5), f.blocks.map { it.key })
        assertEquals(f, f.move(4, -1))
        f = f.duplicate(1).remove(5)
        assertEquals(listOf(4L, 1, 6, 2, 3), f.blocks.map { it.key })
        assertEquals(TargetType.NONE, IntervalForm(Kind.STEADY, "1", TargetType.FTP, "70").withKind(Kind.MAX).type)
        f.toDraft()
    }
}
