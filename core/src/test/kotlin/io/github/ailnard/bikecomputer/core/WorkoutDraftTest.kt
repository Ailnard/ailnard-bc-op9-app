package io.github.ailnard.bikecomputer.core

import io.github.ailnard.bikecomputer.core.WorkoutStep.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Editor-Modell und ZWO-Schreiber (TRN-6). */
class WorkoutDraftTest {
    private fun parse(xml: String) = ZwoParser.parse(xml.byteInputStream())

    private val mixed = WorkoutDraft("Puls & <Watt> \"Test\"", "Zeile 1\nZeile 2", listOf(
        DraftBlock.Single(DraftInterval(Kind.WARMUP, 600, DraftTarget.Ftp(0.45, 0.75), cadence = 90)),
        DraftBlock.Single(DraftInterval(Kind.STEADY, 300, DraftTarget.Watts(230))),
        DraftBlock.Repeat(5, DraftInterval(Kind.ON, 60, DraftTarget.Ftp(1.2)), DraftInterval(Kind.OFF, 60, DraftTarget.HeartRate(100, 125))),
        DraftBlock.Repeat(3, DraftInterval(Kind.ON, 30, DraftTarget.Watts(500)), null),
        DraftBlock.Single(DraftInterval(Kind.STEADY, 1200, DraftTarget.HeartRate(140, 150))),
        DraftBlock.Single(DraftInterval(Kind.RAMP, 300, DraftTarget.Ftp(0.6, 0.9))),
        DraftBlock.Single(DraftInterval(Kind.FREE, 120, DraftTarget.None)),
        DraftBlock.Single(DraftInterval(Kind.MAX, 20, DraftTarget.None)),
        DraftBlock.Single(DraftInterval(Kind.COOLDOWN, 600, DraftTarget.Ftp(0.7, 0.4))),
    ))

    @Test
    fun writtenZwoReadsBackAsSameWorkout() {
        assertNull(mixed.validate())
        val back = parse(mixed.toZwo())
        assertEquals(mixed.toWorkout(), back)
        assertEquals("Puls & <Watt> \"Test\"", back.name)
        assertEquals(2 + 10 + 3 + 5, back.steps.size)
        assertEquals(mixed.durationS, back.durationS)
    }

    @Test
    fun draftFromWorkoutRestoresBlocks() {
        val back = WorkoutDraft.from(parse(mixed.toZwo()))
        assertEquals(mixed.copy(name = mixed.name, description = "Zeile 1\nZeile 2"), back)
    }

    @Test
    fun importedZwoSurvivesEditorRoundTrip() {
        val zwo = """<workout_file><name>4x4</name><workout>
            <Warmup Duration="600" PowerLow="0.45" PowerHigh="0.75" Cadence="90"/>
            <IntervalsT Repeat="4" OnDuration="240" OffDuration="180" OnPower="1.15" OffPower="0.5" Cadence="100" CadenceResting="85"/>
            <IntervalsT Repeat="4" OnDuration="30" OffDuration="30" OnPower="1.5" OffPower="0.4"/>
            <SteadyState Duration="300" Power="0.65"/>
            <Cooldown Duration="600" PowerLow="0.7" PowerHigh="0.4"/>
        </workout></workout_file>"""
        val original = parse(zwo)
        val draft = WorkoutDraft.from(original)
        assertEquals(5, draft.blocks.size)
        assertEquals(4, (draft.blocks[1] as DraftBlock.Repeat).count)
        assertNull(draft.validate())
        assertEquals(original, draft.toWorkout())
        assertEquals(original, parse(draft.toZwo()))
    }

    @Test
    fun templateIsValid() {
        val t = WorkoutDraft.template()
        assertNull(t.validate())
        assertEquals(600 + 4 * 420 + 600, t.durationS)
    }

    @Test
    fun validationMessages() {
        fun single(kind: Kind, s: Int, t: DraftTarget) = WorkoutDraft("x", null, listOf(DraftBlock.Single(DraftInterval(kind, s, t))))
        assertEquals("Die Einheit braucht einen Namen", WorkoutDraft(" ", null, WorkoutDraft.template().blocks).validate())
        assertEquals("Die Einheit braucht mindestens ein Intervall", WorkoutDraft("x", null, emptyList()).validate())
        assertEquals("Block 1: Die Dauer muss zwischen 0:01 und 24:00:00 liegen", single(Kind.STEADY, 0, DraftTarget.None).validate())
        assertEquals("Block 1: % FTP muss zwischen 1 und 500 liegen", single(Kind.STEADY, 60, DraftTarget.Ftp(5.5)).validate())
        assertEquals("Block 1: Watt müssen zwischen 1 und 3000 liegen", single(Kind.STEADY, 60, DraftTarget.Watts(0)).validate())
        assertEquals("Block 1: Die untere Pulsgrenze liegt über der oberen", single(Kind.STEADY, 60, DraftTarget.HeartRate(150, 140)).validate())
        assertEquals("Block 1: Puls muss zwischen 30 und 250 liegen", single(Kind.STEADY, 60, DraftTarget.HeartRate(20, 140)).validate())
        assertEquals("Block 1: Frei hat kein Ziel", single(Kind.FREE, 60, DraftTarget.Watts(100)).validate())
        assertEquals("Block 1: Ein konstantes Intervall kann keine Rampe sein", single(Kind.STEADY, 60, DraftTarget.Ftp(0.5, 0.6)).validate())
        assertEquals("Block 1: Belastung und Erholung gibt es nur in Wiederholungen", single(Kind.ON, 60, DraftTarget.None).validate())
        val rep = { n: Int, on: DraftTarget -> WorkoutDraft("x", null, listOf(DraftBlock.Repeat(n, DraftInterval(Kind.ON, 60, on), null))) }
        assertEquals("Block 1: Wiederholungen müssen zwischen 1 und 100 liegen", rep(0, DraftTarget.None).validate())
        assertEquals("Block 1: In Wiederholungen gibt es keine Rampen", rep(2, DraftTarget.Ftp(1.0, 1.1)).validate())
        assertTrue(rep(2, DraftTarget.Ftp(1.0)).validate() == null)
    }
}
