package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectBackoffTest {
    @Test
    fun doublesUpToMaximum() {
        val b = ReconnectBackoff()
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), List(7) { b.nextDelayMs() })
    }

    @Test
    fun resetsAfterConnection() {
        val b = ReconnectBackoff()
        repeat(4) { b.nextDelayMs() }
        b.onConnected()
        assertEquals(1_000L, b.nextDelayMs())
    }
}
