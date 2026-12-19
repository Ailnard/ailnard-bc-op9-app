package io.github.ailnard.bikecomputer.core

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/** Alle Felder, die eine Datenseite zeigen kann (ANZ-2). */
enum class DataField(val label: String, val unit: String) {
    SPEED("Tempo", "km/h"),
    AVG_SPEED("Schnitt", "km/h"),
    DISTANCE("Distanz", "km"),
    MOVING_TIME("Fahrzeit", ""),
    CLOCK("Uhrzeit", ""),
    HEART_RATE("Puls", "1/min"),
    HEART_RATE_ZONE("Pulszone", ""),
    POWER("Leistung", "W"),
    POWER_3S("Leistung 3 s", "W"),
    POWER_10S("Leistung 10 s", "W"),
    POWER_30S("Leistung 30 s", "W"),
    AVG_POWER("Ø Leistung", "W"),
    LAP_POWER("Runde Ø Leistung", "W"),
    NORMALIZED_POWER("NP", "W"),
    POWER_ZONE("Leistungszone", ""),
    BALANCE("Links/Rechts", "%"),
    CADENCE("Trittfrequenz", "1/min"),
    ALTITUDE("Höhe", "m"),
    ASCENT("Höhenmeter", "m"),
    GRADE("Steigung", "%"),
    PHONE_BATTERY("Handyakku", "%"),
    ROUTE_REMAINING("Reststrecke", "km"),
    ROUTE_REMAINING_CLIMB("Rest-Höhenmeter", "m"),
    /** Schaltwerk in %, ohne Prozentangabe (Knopfzelle) in Volt (SEN-7). */
    AXS_BATTERY("AXS-Akku", "%"),
}

/** Was außer den Fahrtwerten in die Anzeige eingeht. */
data class DisplayContext(
    val nowMs: Long,
    val zone: ZoneId = ZoneId.systemDefault(),
    val phoneBatteryPercent: Int? = null,
    val powerZones: ZoneModel? = null,
    val heartRateZones: ZoneModel? = null,
    /** Position auf der importierten Route (KAR-3), `null` ohne Route oder Position. */
    val route: RouteMatch? = null,
    /** Letzter Akkustand der SRAM AXS (SEN-7), `null` ohne Meldung. */
    val axsBattery: AxsBattery? = null,
)

/**
 * Fertig formatierter Feldinhalt. [zone] ist gesetzt, wenn das Feld eine Zonenfarbe bekommt (ANZ-4).
 * [warning]: Wert ist kritisch (z. B. AXS-Akku niedrig), die Anzeige markiert ihn rot.
 */
data class FieldValue(val text: String, val unit: String, val zone: Int? = null, val warning: Boolean = false)

object DataFields {
    /** Anzeige für einen fehlenden Wert. */
    const val MISSING = "–"

    private val DE = Locale.GERMANY

    fun format(field: DataField, stats: RideStats?, ctx: DisplayContext): FieldValue {
        val unit = field.unit
        fun v(text: String?, zone: Int? = null) = FieldValue(text ?: MISSING, unit, zone)
        fun watts(w: Double?) = w?.roundToInt()?.toString()
        val powerZone = ctx.powerZones?.zoneOf(stats?.power3s)
        val hrZone = ctx.heartRateZones?.zoneOf(stats?.heartRate?.toDouble())
        return when (field) {
            DataField.CLOCK -> v(clock(ctx.nowMs, ctx.zone))
            DataField.PHONE_BATTERY -> v(ctx.phoneBatteryPercent?.toString())
            DataField.SPEED -> v(stats?.speedKmh?.let { "%.1f".format(DE, it) })
            DataField.AVG_SPEED -> v(stats?.avgSpeedKmh?.let { "%.1f".format(DE, it) })
            DataField.DISTANCE -> v(stats?.distanceM?.let { distanceKm(it) })
            DataField.MOVING_TIME -> v(stats?.movingMs?.let { duration(it) })
            DataField.HEART_RATE -> v(stats?.heartRate?.toString(), hrZone)
            DataField.HEART_RATE_ZONE -> v(hrZone?.toString(), hrZone)
            DataField.POWER -> v(stats?.power?.toString(), powerZone)
            DataField.POWER_3S -> v(watts(stats?.power3s), powerZone)
            DataField.POWER_10S -> v(watts(stats?.power10s))
            DataField.POWER_30S -> v(watts(stats?.power30s))
            DataField.AVG_POWER -> v(watts(stats?.avgPower))
            DataField.LAP_POWER -> v(watts(stats?.lap?.avgPower))
            DataField.NORMALIZED_POWER -> v(watts(stats?.normalizedPower))
            DataField.POWER_ZONE -> v(powerZone?.toString(), powerZone)
            DataField.BALANCE -> v(stats?.leftBalancePercent?.let { balance(it) })
            DataField.CADENCE -> v(stats?.cadence?.toString())
            DataField.ALTITUDE -> v(stats?.altitudeM?.roundToInt()?.toString())
            DataField.ASCENT -> v(stats?.ascentM?.roundToInt()?.toString())
            DataField.GRADE -> v(stats?.gradePercent?.roundToInt()?.toString())
            DataField.ROUTE_REMAINING -> v(ctx.route?.remainingM?.let { distanceKm(it) })
            DataField.ROUTE_REMAINING_CLIMB -> v(ctx.route?.remainingClimbM?.roundToInt()?.toString())
            DataField.AXS_BATTERY -> axs(ctx.axsBattery)
        }
    }

    /** Prozent, sonst Spannung in Volt (Knopfzelle). Warnung bei niedrigem Stand. */
    private fun axs(b: AxsBattery?): FieldValue {
        val warn = b?.status == AxsBatteryStatus.LOW || b?.status == AxsBatteryStatus.CRITICAL
        return when {
            b == null -> FieldValue(MISSING, "%")
            b.percent != null -> FieldValue(b.percent.toString(), "%", warning = warn)
            else -> FieldValue("%.2f".format(DE, b.millivolts / 1000.0), "V", warning = warn)
        }
    }

    /** h:mm:ss */
    fun duration(ms: Long): String {
        val s = ms / 1000
        return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    }

    /** Unter 100 km zwei Nachkommastellen, darüber eine. */
    fun distanceKm(m: Double): String {
        val km = m / 1000
        return if (km < 100) "%.2f".format(DE, km) else "%.1f".format(DE, km)
    }

    fun clock(nowMs: Long, zone: ZoneId): String {
        val t = Instant.ofEpochMilli(nowMs).atZone(zone)
        return "%02d:%02d".format(t.hour, t.minute)
    }

    /** z. B. „48/52“ */
    fun balance(leftPercent: Double): String {
        val left = leftPercent.roundToInt()
        return "$left/${100 - left}"
    }
}
