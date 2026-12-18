package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class ZwoParserTest {
    private fun parse(xml: String) = ZwoParser.parse(xml.byteInputStream())

    private fun fails(xml: String): String {
        try {
            parse(xml)
        } catch (e: WorkoutException) {
            return e.message!!
        }
        fail("WorkoutException erwartet")
        error("")
    }

    private val sample = """<workout_file>
        <author>Simon</author>
        <name>4x4 VO2max</name>
        <description>Klassiker</description>
        <sportType>bike</sportType>
        <tags><tag name="VO2"/></tags>
        <workout>
            <Warmup Duration="600" PowerLow="0.45" PowerHigh="0.75" Cadence="90"/>
            <SteadyState Duration="300" Power="0.65"/>
            <IntervalsT Repeat="4" OnDuration="240" OffDuration="180" OnPower="1.15" OffPower="0.5" Cadence="100" CadenceResting="85">
                <textevent timeoffset="10" message="Los!"/>
            </IntervalsT>
            <FreeRide Duration="120" FlatRoad="1"/>
            <MaxEffort Duration="20"/>
            <Ramp Duration="300" PowerLow="0.6" PowerHigh="0.9"/>
            <Cooldown Duration="600" PowerLow="0.7" PowerHigh="0.4"/>
        </workout>
    </workout_file>"""

    @Test
    fun readsAllElementTypesAndExpandsRepeats() {
        val w = parse(sample)
        assertEquals("4x4 VO2max", w.name)
        assertEquals("Klassiker", w.description)
        // Warmup, Steady, 4×(On, Off), Free, Max, Ramp, Cooldown
        assertEquals(2 + 8 + 4, w.steps.size)
        assertEquals(600 + 300 + 4 * 420 + 120 + 20 + 300 + 600, w.durationS)

        val warm = w.steps[0]
        assertEquals(WorkoutStep.Kind.WARMUP, warm.kind)
        assertEquals(0.45, warm.startFtp!!, 1e-9)
        assertEquals(0.75, warm.endFtp!!, 1e-9)
        assertEquals(90, warm.cadence)

        val on3 = w.steps[2 + 4]
        assertEquals(WorkoutStep.Kind.ON, on3.kind)
        assertEquals(3, on3.repeat)
        assertEquals(4, on3.repeats)
        assertEquals(1.15, on3.startFtp!!, 1e-9)
        assertEquals(100, on3.cadence)
        val off3 = w.steps[2 + 5]
        assertEquals(WorkoutStep.Kind.OFF, off3.kind)
        assertEquals(180, off3.durationS)
        assertEquals(85, off3.cadence)

        assertNull(w.steps[10].startFtp) // FreeRide
        assertEquals(WorkoutStep.Kind.MAX, w.steps[11].kind)
        val cool = w.steps.last()
        assertEquals(0.7, cool.startFtp!!, 1e-9) // Cooldown: hoch → tief
        assertEquals(0.4, cool.endFtp!!, 1e-9)
    }

    @Test
    fun rampTargetsInterpolateAndConvertToWatts() {
        val warm = parse(sample).steps[0]
        assertEquals(0.45 * 250, warm.targetWattsAt(0.0, 250)!!.toDouble(), 0.5)
        assertEquals(150, warm.targetWattsAt(300.0, 250)) // 0,60 × 250
        assertEquals(188, warm.targetWattsAt(600.0, 250)) // 0,75 × 250 = 187,5
        assertEquals(188, warm.targetWattsAt(900.0, 250)) // über das Ende hinaus: Endwert
        assertEquals(163, parse(sample).steps[1].targetWattsAt(123.0, 250)) // 0,65 × 250 = 162,5
        assertNull(parse(sample).steps[10].targetWattsAt(10.0, 250))
    }

    @Test
    fun steadyStateWithRangeAndPercentValues() {
        val w = parse(
            """<workout_file><workout>
              <SteadyState Duration="60" PowerLow="0.8" PowerHigh="0.9"/>
              <SteadyState Duration="60" Power="88"/>
              <IntervalsT Repeat="2" OnDuration="30" OffDuration="0" PowerOnLow="1.0" PowerOnHigh="1.2" OffPower="0.4"/>
            </workout></workout_file>""",
        )
        assertEquals(0.85, w.steps[0].startFtp!!, 1e-9)
        assertEquals(0.88, w.steps[1].startFtp!!, 1e-9)
        assertEquals(4, w.steps.size) // ohne Erholung bei OffDuration 0
        assertEquals(1.1, w.steps[2].startFtp!!, 1e-9)
    }

    @Test
    fun attributeNamesIgnoreCase() {
        val w = parse("""<workout_file><workout><steadystate duration="60" power="0.7"/></workout></workout_file>""")
        assertEquals(0.7, w.steps[0].startFtp!!, 1e-9)
    }

    @Test
    fun rejectsBadFiles() {
        assertEquals("Die Datei ist keine ZWO-Datei", fails("<gpx/>"))
        assertEquals("Die Datei ist keine lesbare ZWO-Datei", fails("kein xml"))
        assertEquals("Die Einheit enthält keine Intervalle", fails("<workout_file><workout/></workout_file>"))
        assertEquals("Intervall ohne Dauer (Duration)", fails("<workout_file><workout><SteadyState Power=\"1\"/></workout></workout_file>"))
        assertEquals("Ungültige Wiederholungszahl: 0", fails(
            "<workout_file><workout><IntervalsT Repeat=\"0\" OnDuration=\"1\" OffDuration=\"1\"/></workout></workout_file>",
        ))
        fails("""<?xml version="1.0"?><!DOCTYPE workout_file [<!ENTITY x SYSTEM "file:///etc/passwd">]><workout_file><name>&x;</name></workout_file>""")
    }
}
