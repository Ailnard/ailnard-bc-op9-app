package io.github.ailnard.bikecomputer.core

/** Eine Messung aus der Bluetooth-Charakteristik 0x2A5B (CSC Measurement). */
data class CscMeasurement(val wheel: WheelRevolutions?, val crank: CrankRevolutions?)

/**
 * Wertet die Bytes der Charakteristik 0x2A5B aus (Cycling Speed and Cadence Service 0x1816).
 *
 * Aufbau (Little Endian): Flags (uint8). Bit 0: Radumdrehungen (uint32) + Zeit
 * (uint16, 1/1024 s). Bit 1: Kurbelumdrehungen (uint16) + Zeit (uint16, 1/1024 s).
 */
object CscParser {
    fun parse(data: ByteArray): CscMeasurement? {
        val r = Reader(data)
        val flags = r.u8() ?: return null
        val wheel = if (flags and 0x01 != 0) {
            val revs = r.u32() ?: return null
            WheelRevolutions(revs, r.u16() ?: return null, 1024)
        } else {
            null
        }
        val crank = if (flags and 0x02 != 0) {
            val revs = r.u16() ?: return null
            CrankRevolutions(revs, r.u16() ?: return null)
        } else {
            null
        }
        return CscMeasurement(wheel, crank)
    }
}
