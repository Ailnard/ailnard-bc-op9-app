package io.github.ailnard.bikecomputer.core

/**
 * Wartezeit vor dem nächsten Verbindungsversuch zu einem Sensor (SEN-2).
 *
 * Verdoppelt sich nach jedem Fehlschlag (1 s, 2 s, 4 s …) bis [maxMs] und
 * beginnt nach einer erfolgreichen Verbindung wieder bei [firstMs].
 */
class ReconnectBackoff(private val firstMs: Long = 1_000, private val maxMs: Long = 30_000) {
    private var next = firstMs

    /** Wartezeit für den nächsten Versuch; jeder Aufruf zählt als Fehlschlag. */
    fun nextDelayMs(): Long = next.also { next = minOf(next * 2, maxMs) }

    fun onConnected() {
        next = firstMs
    }
}
