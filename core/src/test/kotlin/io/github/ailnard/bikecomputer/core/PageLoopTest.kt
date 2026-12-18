package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PageLoopTest {

    @Test
    fun startPointsToRequestedPage() {
        val loop = PageLoop(6)
        for (p in 0 until 6) assertEquals(p, loop.page(loop.start(p)))
    }

    @Test
    fun wrapsAroundInBothDirections() {
        val loop = PageLoop(6)
        val menu = loop.start(5)
        assertEquals(0, loop.page(menu + 1)) // vom Menü nach links wischen: Sparansicht
        val saver = loop.start(0)
        assertEquals(5, loop.page(saver - 1)) // von der Sparansicht nach rechts wischen: Menü
    }

    @Test
    fun startLeavesRoomOnBothSides() {
        val loop = PageLoop(11)
        val s = loop.start(0)
        assertEquals(loop.virtualCount / 2, s)
        assert(s - 10_000 >= 0 && s + 10_000 < loop.virtualCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyLoop() {
        PageLoop(0)
    }
}
