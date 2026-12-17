package io.github.ailnard.bikecomputer.core

/**
 * Akkuverbrauch einer Fahrt in Prozent pro Stunde (AKK-5).
 *
 * Android meldet den Akkustand nur in ganzen Prozent. Gerechnet wird deshalb zwischen dem
 * ersten und dem letzten **Wechsel** des Werts: Diese Zeitpunkte sind genau, der Stand beim
 * Start liegt dagegen irgendwo innerhalb eines Prozents.
 *
 * `null`, wenn das Handy während der Fahrt geladen hat, oder wenn zwischen erstem und letztem
 * Wechsel weniger als [MIN_SPAN_MS] liegen (zu ungenau, z. B. kurze Fahrt).
 */
object BatteryUsage {
    const val MIN_SPAN_MS = 10 * 60_000L

    fun percentPerHour(readings: List<BatteryReading>, fromMs: Long, toMs: Long): Double? {
        val inRide = readings.filter { it.timeMs in fromMs..toMs }.sortedBy { it.timeMs }
        if (inRide.any { it.charging }) return null
        val changes = inRide.zipWithNext().filter { (a, b) -> a.percent != b.percent }.map { it.second }
        if (changes.size < 2) return null
        val first = changes.first()
        val last = changes.last()
        val span = last.timeMs - first.timeMs
        if (span < MIN_SPAN_MS) return null
        return (first.percent - last.percent) / (span / 3_600_000.0)
    }
}
