package io.github.ailnard.bikecomputer.core

/** Ergebnis eines Nullpunktabgleichs (SEN-5). */
data class OffsetResult(
    val success: Boolean,
    /** Antwortcode laut Spezifikation: 1 Erfolg, 2 nicht unterstützt, 3 ungültiger Parameter, 4 fehlgeschlagen. */
    val code: Int,
    /** Vom Sensor gemeldeter Rohwert des Nullpunkts, falls mitgesendet. */
    val offset: Int?,
) {
    val message: String
        get() = when (code) {
            1 -> "Nullpunkt abgeglichen" + (offset?.let { " (Wert $it)" } ?: "")
            2 -> "Sensor unterstützt keinen Nullpunktabgleich"
            3 -> "Sensor lehnt den Abgleich ab"
            4 -> "Abgleich fehlgeschlagen: Kurbel senkrecht stellen und nicht belasten"
            else -> "Unbekannte Antwort ($code)"
        }
}

/**
 * Cycling Power Control Point 0x2A66, Cycling Power Feature 0x2A65 und
 * Battery Level 0x2A19 (Little Endian).
 */
object PowerControl {
    private const val OP_START_OFFSET_COMPENSATION = 0x0C
    private const val OP_RESPONSE = 0x20

    /** Befehl an den Control Point: Nullpunktabgleich starten. */
    val startOffsetCompensation: ByteArray = byteArrayOf(OP_START_OFFSET_COMPENSATION.toByte())

    /**
     * Antwort (Indication) des Control Points: 0x20, Opcode der Anfrage, Ergebniscode,
     * bei Erfolg optional der Nullpunkt (sint16). `null`, wenn es keine Antwort auf den
     * Nullpunktabgleich ist.
     */
    fun parseOffsetResponse(data: ByteArray): OffsetResult? {
        val r = Reader(data)
        if (r.u8() != OP_RESPONSE) return null
        if (r.u8() != OP_START_OFFSET_COMPENSATION) return null
        val code = r.u8() ?: return null
        val offset = if (code == 1) r.s16() else null
        return OffsetResult(code == 1, code, offset)
    }

    /** Cycling Power Feature (uint32): Bit 3 heißt „Nullpunktabgleich unterstützt“. */
    fun supportsOffsetCompensation(feature: ByteArray): Boolean {
        val v = Reader(feature).u32() ?: return false
        return v and (1L shl 3) != 0L
    }

    /** Batteriestand in % (uint8). Werte über 100 sind ungültig: `null`. */
    fun parseBattery(data: ByteArray): Int? = Reader(data).u8()?.takeIf { it <= 100 }
}
