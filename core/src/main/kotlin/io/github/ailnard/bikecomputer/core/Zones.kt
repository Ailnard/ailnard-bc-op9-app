package io.github.ailnard.bikecomputer.core

/**
 * Trainingszonen relativ zu einem Bezugswert (FTP in W oder Maximalpuls in 1/min).
 *
 * [upperBoundsPercent] sind die Obergrenzen der Zonen 1 bis n-1 in % des Bezugswerts,
 * aufsteigend. Die letzte Zone ist nach oben offen. Ein Wert genau auf der Grenze
 * gehört noch zur unteren Zone.
 */
data class ZoneModel(val reference: Int, val upperBoundsPercent: List<Double>) {
    init {
        require(upperBoundsPercent.zipWithNext().all { (a, b) -> a < b }) { "Zonengrenzen müssen aufsteigen" }
    }

    val count: Int get() = upperBoundsPercent.size + 1

    /** Zone 1..[count], oder `null`, wenn der Wert fehlt oder kein Bezugswert gesetzt ist. */
    fun zoneOf(value: Double?): Int? {
        if (value == null || reference <= 0) return null
        val percent = value * 100 / reference
        return 1 + upperBoundsPercent.count { percent > it }
    }

    companion object {
        /** 7 Leistungszonen nach Coggan. */
        val POWER_BOUNDS = listOf(55.0, 75.0, 90.0, 105.0, 120.0, 150.0)

        /** 5 Pulszonen in % des Maximalpulses. */
        val HEART_RATE_BOUNDS = listOf(60.0, 70.0, 80.0, 90.0)

        fun power(ftp: Int) = ZoneModel(ftp, POWER_BOUNDS)
        fun heartRate(maxHr: Int) = ZoneModel(maxHr, HEART_RATE_BOUNDS)
    }
}
