package io.github.ailnard.bikecomputer.core

import kotlin.math.roundToInt

/**
 * Trittfrequenz aus Kurbeldaten (SEN-4), vom Leistungsmesser (0x2A63) oder
 * vom Trittfrequenzsensor (0x2A5B), die beide dasselbe Format senden.
 *
 * - Umdrehungen und Ereigniszeit sind 16-Bit-Zähler; Differenzen modulo 2^16
 *   behandeln den Überlauf.
 * - Stillstand: Kommen weiter Pakete, aber [standstillMs] lang keine neue
 *   Umdrehung, ist die Trittfrequenz 0 (echter Wert: nicht getreten).
 * - Bleiben die Pakete ganz aus, sorgt [FreshValue] beim Aufrufer für „--“.
 */
class CadenceCalculator(
    private val standstillMs: Long = 3_000,
    private val maxRpm: Int = 250,
    private val maxRevsPerPacket: Int = 20,
) {
    private var prev: CrankRevolutions? = null
    private var lastRevolutionMs = 0L
    private var cadence: Int? = null

    /**
     * Verarbeitet ein Paket, empfangen zur Zeit [nowMs] (ms, Uhr des Handys).
     * Gibt die aktuelle Trittfrequenz in 1/min zurück, `null` solange unbekannt.
     */
    fun update(crank: CrankRevolutions, nowMs: Long): Int? {
        val p = prev
        prev = crank
        if (p == null) {
            lastRevolutionMs = nowMs
            return null
        }
        val dRevs = (crank.cumulative - p.cumulative) and 0xFFFF
        val dTime = (crank.lastEventTime1024 - p.lastEventTime1024) and 0xFFFF
        when {
            dRevs == 0 -> if (nowMs - lastRevolutionMs > standstillMs) cadence = 0
            dRevs > maxRevsPerPacket || dTime == 0 -> Unit // Zähler zurückgesetzt oder unsinnig: verwerfen
            else -> {
                val rpm = (dRevs * 60.0 * 1024.0 / dTime).roundToInt()
                if (rpm <= maxRpm) {
                    cadence = rpm
                    lastRevolutionMs = nowMs
                }
            }
        }
        return cadence
    }

    /** Nach einer neuen Verbindung: alte Zählerstände gelten nicht mehr. */
    fun reset() {
        prev = null
        cadence = null
    }
}
