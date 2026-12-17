package io.github.ailnard.bikecomputer.core

/** Kumulierte Kurbelumdrehungen mit Zeit des letzten Kurbelereignisses (Einheit 1/1024 s). */
data class CrankRevolutions(val cumulative: Int, val lastEventTime1024: Int)

/** Kumulierte Radumdrehungen mit Zeit des letzten Radereignisses (Einheit 1/[timeUnitPerSecond] s). */
data class WheelRevolutions(val cumulative: Long, val lastEventTime: Int, val timeUnitPerSecond: Int)

/** Eine Leistungsmessung aus der Bluetooth-Charakteristik 0x2A63 (Cycling Power Measurement). */
data class CyclingPowerMeasurement(
    /** Momentanleistung in W. 0 ist ein echter Messwert (Rollen ohne Treten). */
    val power: Int,
    /** Anteil des linken Beins in %, nur wenn der Sensor die Referenz „links“ meldet (SEN-6). */
    val leftBalancePercent: Double?,
    /** Balance in %, deren Seite der Sensor nicht angibt. */
    val unknownSideBalancePercent: Double?,
    val accumulatedTorqueNm: Double?,
    /** `true`: Drehmoment an der Kurbel gemessen, `false`: am Rad. */
    val torqueFromCrank: Boolean?,
    val wheel: WheelRevolutions?,
    val crank: CrankRevolutions?,
    val maxForceN: Int?,
    val minForceN: Int?,
    val maxTorqueNm: Double?,
    val minTorqueNm: Double?,
    val maxAngleDeg: Int?,
    val minAngleDeg: Int?,
    val topDeadSpotDeg: Int?,
    val bottomDeadSpotDeg: Int?,
    val accumulatedEnergyKj: Int?,
    /** Sensor meldet, dass ein Nullpunktabgleich nötig ist bzw. gerade kompensiert wird. */
    val offsetCompensation: Boolean,
)

/**
 * Wertet die Bytes der Charakteristik 0x2A63 aus (Cycling Power Service 0x1818).
 *
 * Aufbau (Little Endian): Flags (uint16), Momentanleistung (sint16, W), dann die
 * optionalen Felder in dieser Reihenfolge, je nach Flag-Bit:
 * - Bit 0: Balance (uint8, 1/2 %), Bit 1: Balance bezieht sich auf links
 * - Bit 2: Drehmoment kumuliert (uint16, 1/32 Nm), Bit 3: Quelle Kurbel statt Rad
 * - Bit 4: Radumdrehungen (uint32) + Zeit (uint16, 1/2048 s)
 * - Bit 5: Kurbelumdrehungen (uint16) + Zeit (uint16, 1/1024 s)
 * - Bit 6: Kraft max/min (sint16, N), Bit 7: Drehmoment max/min (sint16, 1/32 Nm)
 * - Bit 8: Winkel max/min (je 12 Bit, zusammen 3 Byte, Grad)
 * - Bit 9: oberer Totpunkt (uint16, Grad), Bit 10: unterer Totpunkt (uint16, Grad)
 * - Bit 11: Energie kumuliert (uint16, kJ), Bit 12: Offset-Kompensation (nur Flag)
 */
object CyclingPowerParser {

    /** Gibt `null` zurück, wenn die Bytes für die gemeldeten Felder nicht reichen. */
    fun parse(data: ByteArray): CyclingPowerMeasurement? {
        val r = Reader(data)
        val flags = r.u16() ?: return null
        fun has(bit: Int) = flags and (1 shl bit) != 0
        val power = r.s16() ?: return null

        var left: Double? = null
        var unknownSide: Double? = null
        if (has(0)) {
            val b = (r.u8() ?: return null) / 2.0
            if (has(1)) left = b else unknownSide = b
        }
        val torque = if (has(2)) (r.u16() ?: return null) / 32.0 else null
        val torqueFromCrank = if (has(2)) has(3) else null
        val wheel = if (has(4)) {
            val revs = r.u32() ?: return null
            WheelRevolutions(revs, r.u16() ?: return null, 2048)
        } else {
            null
        }
        val crank = if (has(5)) {
            val revs = r.u16() ?: return null
            CrankRevolutions(revs, r.u16() ?: return null)
        } else {
            null
        }
        var maxF: Int? = null
        var minF: Int? = null
        if (has(6)) {
            maxF = r.s16() ?: return null
            minF = r.s16() ?: return null
        }
        var maxT: Double? = null
        var minT: Double? = null
        if (has(7)) {
            maxT = (r.s16() ?: return null) / 32.0
            minT = (r.s16() ?: return null) / 32.0
        }
        var maxA: Int? = null
        var minA: Int? = null
        if (has(8)) {
            val v = r.u24() ?: return null
            maxA = v and 0xFFF
            minA = v shr 12
        }
        val tds = if (has(9)) r.u16() ?: return null else null
        val bds = if (has(10)) r.u16() ?: return null else null
        val energy = if (has(11)) r.u16() ?: return null else null

        return CyclingPowerMeasurement(
            power = power,
            leftBalancePercent = left,
            unknownSideBalancePercent = unknownSide,
            accumulatedTorqueNm = torque,
            torqueFromCrank = torqueFromCrank,
            wheel = wheel,
            crank = crank,
            maxForceN = maxF,
            minForceN = minF,
            maxTorqueNm = maxT,
            minTorqueNm = minT,
            maxAngleDeg = maxA,
            minAngleDeg = minA,
            topDeadSpotDeg = tds,
            bottomDeadSpotDeg = bds,
            accumulatedEnergyKj = energy,
            offsetCompensation = has(12),
        )
    }
}

/** Liest vorzeichenlose und -behaftete Ganzzahlen (Little Endian); `null` am Datenende. */
internal class Reader(private val d: ByteArray) {
    private var i = 0

    private fun take(n: Int): Long? {
        if (i + n > d.size) return null
        var v = 0L
        for (k in 0 until n) v = v or ((d[i + k].toLong() and 0xFF) shl (8 * k))
        i += n
        return v
    }

    fun u8(): Int? = take(1)?.toInt()
    fun u16(): Int? = take(2)?.toInt()
    fun s16(): Int? = take(2)?.toInt()?.toShort()?.toInt()
    fun u24(): Int? = take(3)?.toInt()
    fun u32(): Long? = take(4)
}
