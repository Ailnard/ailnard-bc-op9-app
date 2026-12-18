package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JsonTest {
    @Test
    fun liestAlleArten() {
        val v = Json.parse("""{"a": [1, -2.5e1, true, false, null], "b": {"c": "x\"\\\/\n\u00e4"}, "d": []}""")
        assertEquals(
            mapOf("a" to listOf(1.0, -25.0, true, false, null), "b" to mapOf("c" to "x\"\\/\nä"), "d" to emptyList<Any?>()),
            v,
        )
    }

    @Test
    fun fehler() {
        for (bad in listOf("", "{", "[1,]", "{\"a\" 1}", "[1] 2", "\"abc", "tru", "[01x]", "{\"a\":\"\\u12\"}")) {
            assertThrows(bad, JsonException::class.java) { Json.parse(bad) }
        }
    }

    @Test
    fun zuTief() {
        assertThrows(JsonException::class.java) { Json.parse("[".repeat(100) + "]".repeat(100)) }
    }
}
