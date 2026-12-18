package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TurnInstructionTest {
    private val result = BRouterResponse.parse(javaClass.getResourceAsStream("/brouter/kurz.json")!!.bufferedReader().readText())

    @Test
    fun ausBRouter() {
        val t = TurnInstructions.fromBRouter(result)
        assertEquals(listOf(TurnType.RIGHT, TurnType.ROUNDABOUT, TurnType.ARRIVE), t.map { it.type })
        assertEquals(1, t[0].pointIndex)
        assertEquals(result.route.points[1].distM, t[0].distM, 1e-9)
        assertNull(t[0].exit)
        assertEquals(88.0, t[0].angleDeg!!, 1e-9)
        assertEquals(2, t[1].exit)
        assertEquals(3, t[2].pointIndex)
        assertEquals(result.route.lengthM, t[2].distM, 1e-9)
        assertNull(t[0].street)
    }

    @Test
    fun unbekannteBefehleFallenWeg() {
        val r = result.copy(hints = listOf(BRouterHint(2, 12, 0, 0.0, 0.0), BRouterHint(1, 16, 0, 0.0, 0.0), BRouterHint(1, 99, 0, 0.0, 0.0)))
        assertEquals(listOf(TurnType.ARRIVE), TurnInstructions.fromBRouter(r).map { it.type })
    }

    @Test
    fun alleBefehle() {
        assertEquals(TurnType.STRAIGHT, TurnInstructions.typeOf(1))
        assertEquals(TurnType.SHARP_RIGHT, TurnInstructions.typeOf(7))
        assertEquals(TurnType.U_TURN, TurnInstructions.typeOf(15))
        assertEquals(TurnType.ROUNDABOUT, TurnInstructions.typeOf(14))
        assertEquals(TurnType.EXIT_RIGHT, TurnInstructions.typeOf(18))
        assertNull(TurnInstructions.typeOf(12))
    }

    @Test
    fun schreibenUndLesen() {
        val turns = TurnInstructions.fromBRouter(result) +
            TurnInstruction(TurnType.LEFT, 2, 300.0, street = "Haupt;straße\n")
        val back = TurnInstructions.read(result.route, TurnInstructions.write(result.route, turns))!!
        assertEquals(turns.size, back.size)
        assertEquals(turns[1].copy(distM = back[1].distM), back[1])
        assertEquals(turns[1].distM, back[1].distM, 0.05)
        assertEquals("Haupt straße ", back.last().street)
        assertNull(back[2].angleDeg)
    }

    @Test
    fun passtNichtZurRoute() {
        val text = TurnInstructions.write(result.route, TurnInstructions.fromBRouter(result))
        val other = GpxRoute.of(null, listOf(Triple(48.0, 11.0, null), Triple(48.001, 11.0, null)))
        assertNull(TurnInstructions.read(other, text))
        assertNull(TurnInstructions.read(result.route, "kaputt"))
        assertNull(TurnInstructions.read(result.route, "turns1;4\nLEFT;9;1.0;;;\n"))
        assertNull(TurnInstructions.read(result.route, "turns1;4\nNACH_OBEN;1;1.0;;;\n"))
        assertEquals(emptyList<TurnInstruction>(), TurnInstructions.read(result.route, "turns1;4\n"))
    }
}
