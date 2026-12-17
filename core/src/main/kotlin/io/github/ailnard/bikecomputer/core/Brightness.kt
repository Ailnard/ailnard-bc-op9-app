package io.github.ailnard.bikecomputer.core

/**
 * Display nur bei Ereignissen hell, danach nach [dimAfterMs] abdunkeln (AKK-3).
 * [dimAfterMs] ≤ 0 heißt: nie abdunkeln. Vor dem ersten [wake] ist das Display dunkel.
 */
class BrightnessTimer(var dimAfterMs: Long) {
    private var brightUntilMs = Long.MIN_VALUE

    fun wake(nowMs: Long) {
        brightUntilMs = nowMs + dimAfterMs
    }

    fun isBright(nowMs: Long): Boolean = dimAfterMs <= 0 || nowMs < brightUntilMs

    /** Zeit bis zum Abdunkeln; `null`, wenn nie abgedunkelt wird oder es schon dunkel ist. */
    fun msUntilDim(nowMs: Long): Long? =
        if (dimAfterMs <= 0 || nowMs >= brightUntilMs) null else brightUntilMs - nowMs

    companion object {
        /**
         * Ereignisse aus der Fahrt, die das Display aufhellen: neue Runde, Pause beginnt oder
         * endet (manuell oder automatisch), Start und Stop. Abbiegen, Intervallwechsel und
         * Routenabweichung kommen mit Navigation und Training dazu.
         */
        fun isRideEvent(before: RideStats?, after: RideStats?): Boolean {
            if (before == null || after == null) return false
            return before.state != after.state || before.laps.size != after.laps.size
        }
    }
}
