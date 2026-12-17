package io.github.ailnard.bikecomputer.core

/** Eine Pulsmessung aus der Bluetooth-Charakteristik 0x2A37 (Heart Rate Measurement). */
data class HeartRateMeasurement(
    /** Puls in 1/min, `null` ohne Hautkontakt oder bei 0. */
    val bpm: Int?,
    /** Hautkontakt: `null`, wenn der Gurt das nicht meldet. */
    val contact: Boolean?,
    /** Verbrauchte Energie seit dem letzten Zurücksetzen in kJ, falls gesendet. */
    val energyKj: Int?,
    /** RR-Intervalle in ms (Abstand zwischen Herzschlägen), falls gesendet. */
    val rrMs: List<Double>,
)

/**
 * Wertet die Bytes der Charakteristik 0x2A37 aus (Bluetooth Heart Rate Service 0x180D).
 *
 * Aufbau: Flags (1 Byte), Puls (uint8 oder uint16), optional Energie (uint16),
 * optional beliebig viele RR-Intervalle (uint16, Einheit 1/1024 s). Alles Little Endian.
 * Flags: Bit 0 Puls als uint16, Bit 1 Kontakt erkannt, Bit 2 Kontakterkennung vorhanden,
 * Bit 3 Energie vorhanden, Bit 4 RR-Intervalle vorhanden.
 */
object HeartRateParser {

    /** Gibt `null` zurück, wenn die Bytes zu kurz oder unvollständig sind. */
    fun parse(data: ByteArray): HeartRateMeasurement? {
        if (data.isEmpty()) return null
        val flags = u8(data, 0)
        var i = 1

        val wide = flags and 0x01 != 0
        val raw = if (wide) {
            if (data.size < i + 2) return null
            u16(data, i).also { i += 2 }
        } else {
            if (data.size < i + 1) return null
            u8(data, i).also { i += 1 }
        }

        val contactSupported = flags and 0x04 != 0
        val contact = if (contactSupported) flags and 0x02 != 0 else null

        val energy = if (flags and 0x08 != 0) {
            if (data.size < i + 2) return null
            u16(data, i).also { i += 2 }
        } else {
            null
        }

        val rr = mutableListOf<Double>()
        if (flags and 0x10 != 0) {
            while (i + 1 < data.size) {
                rr += u16(data, i) * 1000.0 / 1024.0
                i += 2
            }
        }

        // Ohne Hautkontakt oder bei 0 ist der Wert nicht gemessen: null statt 0.
        val bpm = if (raw == 0 || contact == false) null else raw
        return HeartRateMeasurement(bpm, contact, energy, rr)
    }

    private fun u8(d: ByteArray, i: Int) = d[i].toInt() and 0xFF
    private fun u16(d: ByteArray, i: Int) = u8(d, i) or (u8(d, i + 1) shl 8)
}
