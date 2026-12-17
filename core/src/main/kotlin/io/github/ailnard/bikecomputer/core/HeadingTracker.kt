package io.github.ailnard.bikecomputer.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fahrtrichtung für die Karte (KAR-2) aus aufeinanderfolgenden GPS-Positionen.
 * Eine neue Richtung gilt erst, wenn die Position sich um [minDistanceM] vom letzten
 * Bezugspunkt entfernt hat. So dreht die Karte im Stand nicht wegen GPS-Rauschens.
 */
class HeadingTracker(private val minDistanceM: Double = 10.0) {
    private var anchorLat: Double? = null
    private var anchorLon: Double? = null

    /** Richtung in Grad (0 = Norden, 90 = Osten), null bis zur ersten Bewegung. */
    var headingDeg: Double? = null
        private set

    /** Verarbeitet eine Position und liefert die aktuelle Richtung. Fehlende Werte ändern nichts. */
    fun update(lat: Double?, lon: Double?): Double? {
        if (lat == null || lon == null) return headingDeg
        val aLat = anchorLat
        val aLon = anchorLon
        if (aLat == null || aLon == null) {
            anchorLat = lat
            anchorLon = lon
        } else if (RideComputer.distanceM(aLat, aLon, lat, lon) >= minDistanceM) {
            headingDeg = bearingDeg(aLat, aLon, lat, lon)
            anchorLat = lat
            anchorLon = lon
        }
        return headingDeg
    }

    fun reset() {
        anchorLat = null
        anchorLon = null
        headingDeg = null
    }

    companion object {
        /** Anfangskurs auf dem Großkreis von Punkt 1 nach Punkt 2, 0 bis unter 360 Grad. */
        fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val p1 = Math.toRadians(lat1)
            val p2 = Math.toRadians(lat2)
            val dl = Math.toRadians(lon2 - lon1)
            val y = sin(dl) * cos(p2)
            val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
            return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
        }
    }
}
