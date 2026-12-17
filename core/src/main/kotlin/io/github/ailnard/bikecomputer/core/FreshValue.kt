package io.github.ailnard.bikecomputer.core

/**
 * Letzter Messwert eines Sensors mit Verfallszeit (SEN-3).
 *
 * Ist der Wert älter als [maxAgeMs], gilt er als fehlend (`null`). So bleibt ein
 * alter Wert nie stehen und wird nie als 0 gespeichert.
 */
class FreshValue<T : Any>(private val maxAgeMs: Long = 3_000) {
    private var value: T? = null
    private var timeMs = Long.MIN_VALUE

    /** Neuer Messwert. `null` heißt: Sensor meldet ausdrücklich keinen Wert (z. B. kein Hautkontakt). */
    fun set(v: T?, nowMs: Long) {
        value = v
        timeMs = nowMs
    }

    fun get(nowMs: Long): T? = value?.takeIf { nowMs - timeMs <= maxAgeMs }

    fun clear() {
        value = null
    }
}
