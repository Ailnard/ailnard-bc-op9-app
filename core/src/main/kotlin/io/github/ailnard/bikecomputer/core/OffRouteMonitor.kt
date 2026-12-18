package io.github.ailnard.bikecomputer.core

/**
 * Warnung bei Abweichung von der Route (KAR-4): mehr als [warnM] für mindestens [delayMs].
 * Entwarnung erst unter [clearM], damit GPS-Rauschen an der Schwelle nicht ständig
 * zwischen Warnung und Entwarnung wechselt.
 */
class OffRouteMonitor(
    private val warnM: Double = 40.0,
    private val delayMs: Long = 5_000,
    /** [ANNAHME]: 10 m Abstand zur Warnschwelle. Nach der ersten Fahrt prüfen. */
    private val clearM: Double = 30.0,
) {
    enum class Event { WARN, CLEAR }

    var warning: Boolean = false
        private set

    private var offSinceMs: Long? = null

    /**
     * [offRouteM] = Abstand zur Route, `null` ohne Position oder ohne Route.
     * Gibt das Ereignis zurück, wenn sich der Zustand ändert, sonst `null`.
     */
    fun update(offRouteM: Double?, timeMs: Long): Event? {
        if (offRouteM == null) {
            // Ohne Position kein Urteil: Eine laufende Zählung beginnt neu, eine Warnung bleibt stehen.
            offSinceMs = null
            return null
        }
        if (warning) {
            if (offRouteM < clearM) {
                warning = false
                offSinceMs = null
                return Event.CLEAR
            }
            return null
        }
        if (offRouteM <= warnM) {
            offSinceMs = null
            return null
        }
        val since = offSinceMs ?: timeMs.also { offSinceMs = it }
        if (timeMs - since >= delayMs) {
            warning = true
            return Event.WARN
        }
        return null
    }

    fun reset() {
        warning = false
        offSinceMs = null
    }
}
