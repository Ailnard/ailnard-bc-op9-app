package io.github.ailnard.bikecomputer.core

/**
 * Kurzfassung einer beendeten Fahrt für die Fahrtenliste (EXP-3).
 *
 * Wird beim Beenden einmal berechnet und neben dem Protokoll gespeichert, damit die Liste
 * nicht jedes Protokoll neu rechnen muss. Format: eine Zeile
 * `R;2;<startMs>;<endMs>;<distanceM>;<movingMs>;<avgPower>;<akkuProzentProStunde>` (fehlend = leeres Feld).
 * Ältere Fassungen gelten als ungültig und werden aus dem Protokoll neu berechnet.
 */
data class RideSummary(
    val startMs: Long,
    val endMs: Long,
    val distanceM: Double,
    val movingMs: Long,
    /** Schnittleistung in W, `null` ohne Leistungsmesser. */
    val avgPower: Double?,
    /** Akkuverbrauch in %/h, `null` wenn nicht bestimmbar ([BatteryUsage]). */
    val batteryPercentPerHour: Double? = null,
) {
    fun encode(): String = listOf("R", 2, startMs, endMs, distanceM, movingMs, avgPower, batteryPercentPerHour)
        .joinToString(";") { it?.toString() ?: "" }

    companion object {
        /** `null`, wenn die Fahrt nicht gestartet wurde. Eine nicht beendete Fahrt endet beim letzten Eintrag. */
        fun of(ride: Ride, config: RideConfig = RideConfig()): RideSummary? {
            val start = ride.startMs ?: return null
            val closed = if (ride.endMs != null) ride else ride.copy(events = ride.events + RideLog.closingStop(ride))
            val stats = RideComputer.compute(closed, config)
            val end = closed.endMs!!
            return RideSummary(
                start, end, stats.distanceM, stats.movingMs, stats.avgPower,
                BatteryUsage.percentPerHour(ride.battery, start, end),
            )
        }

        /** `null` bei unbekanntem oder beschädigtem Inhalt; die Liste rechnet dann neu. */
        fun decode(line: String): RideSummary? {
            val f = line.trim().split(';')
            if (f.size != 8 || f[0] != "R" || f[1] != "2") return null
            fun opt(i: Int) = if (f[i].isEmpty()) null else f[i].toDouble()
            return runCatching {
                RideSummary(f[2].toLong(), f[3].toLong(), f[4].toDouble(), f[5].toLong(), opt(6), opt(7))
            }.getOrNull()
        }
    }
}
