package io.github.ailnard.bikecomputer.core

/**
 * Kurzfassung einer beendeten Fahrt für die Fahrtenliste (EXP-3).
 *
 * Wird beim Beenden einmal berechnet und neben dem Protokoll gespeichert, damit die Liste
 * nicht jedes Protokoll neu rechnen muss. Format: eine Zeile
 * `R;1;<startMs>;<endMs>;<distanceM>;<movingMs>;<avgPower>` (fehlende Leistung = leeres Feld).
 */
data class RideSummary(
    val startMs: Long,
    val endMs: Long,
    val distanceM: Double,
    val movingMs: Long,
    /** Schnittleistung in W, `null` ohne Leistungsmesser. */
    val avgPower: Double?,
) {
    fun encode(): String = listOf("R", 1, startMs, endMs, distanceM, movingMs, avgPower)
        .joinToString(";") { it?.toString() ?: "" }

    companion object {
        /** `null`, wenn die Fahrt nicht gestartet wurde. Eine nicht beendete Fahrt endet beim letzten Eintrag. */
        fun of(ride: Ride, config: RideConfig = RideConfig()): RideSummary? {
            val start = ride.startMs ?: return null
            val closed = if (ride.endMs != null) ride else ride.copy(events = ride.events + RideLog.closingStop(ride))
            val stats = RideComputer.compute(closed, config)
            return RideSummary(start, closed.endMs!!, stats.distanceM, stats.movingMs, stats.avgPower)
        }

        /** `null` bei unbekanntem oder beschädigtem Inhalt; die Liste rechnet dann neu. */
        fun decode(line: String): RideSummary? {
            val f = line.trim().split(';')
            if (f.size != 7 || f[0] != "R" || f[1] != "1") return null
            return runCatching {
                RideSummary(
                    f[2].toLong(), f[3].toLong(), f[4].toDouble(), f[5].toLong(),
                    if (f[6].isEmpty()) null else f[6].toDouble(),
                )
            }.getOrNull()
        }
    }
}
