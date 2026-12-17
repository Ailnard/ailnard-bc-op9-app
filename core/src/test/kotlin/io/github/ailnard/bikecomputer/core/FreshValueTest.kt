package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FreshValueTest {
    @Test
    fun emptyIsNull() {
        assertNull(FreshValue<Int>().get(0))
    }

    @Test
    fun valueExpiresAfterThreeSeconds() {
        val v = FreshValue<Int>()
        v.set(72, 10_000)
        assertEquals(72, v.get(10_000))
        assertEquals(72, v.get(13_000))
        assertNull(v.get(13_001))
    }

    @Test
    fun explicitNullReplacesOldValue() {
        val v = FreshValue<Int>()
        v.set(72, 10_000)
        v.set(null, 11_000)
        assertNull(v.get(11_000))
    }

    @Test
    fun clearRemovesValue() {
        val v = FreshValue<Int>()
        v.set(72, 10_000)
        v.clear()
        assertNull(v.get(10_000))
    }
}
