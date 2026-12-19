package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class DataFieldTest {

    private val berlin = ZoneId.of("Europe/Berlin")
    private val t0 = 1_700_000_000_000L // 14.11.2023 23:13:20 MEZ

    private fun stats(
        speed: Double? = 27.46,
        heartRate: Int? = 150,
        power: Int? = 230,
        power3s: Double? = 221.4,
        grade: Double? = -0.4,
        balance: Double? = 48.4,
    ) = RideStats(
        state = RideState.ACTIVE, elapsedMs = 3_725_000, movingMs = 3_661_000, distanceM = 12_345.6,
        speedKmh = speed, avgSpeedKmh = 25.04, maxSpeedKmh = 50.0, altitudeM = 512.6, gradePercent = grade,
        ascentM = 123.4, descentM = 100.0, heartRate = heartRate, cadence = 88, power = power,
        leftBalancePercent = balance, power3s = power3s, power10s = 210.0, power30s = 205.5, avgPower = 180.2,
        normalizedPower = 195.7, lap = LapStats(1, t0, null, 0, 0.0, null, 199.6, null), laps = emptyList(),
        pauses = emptyList(),
    )

    private val ctx = DisplayContext(
        nowMs = t0, zone = berlin, phoneBatteryPercent = 87,
        powerZones = ZoneModel.power(200), heartRateZones = ZoneModel.heartRate(190),
    )

    private fun text(f: DataField, s: RideStats? = stats(), c: DisplayContext = ctx) = DataFields.format(f, s, c).text

    @Test
    fun formatsAllFields() {
        assertEquals("27,5", text(DataField.SPEED))
        assertEquals("25,0", text(DataField.AVG_SPEED))
        assertEquals("12,35", text(DataField.DISTANCE))
        assertEquals("1:01:01", text(DataField.MOVING_TIME))
        assertEquals("23:13", text(DataField.CLOCK))
        assertEquals("150", text(DataField.HEART_RATE))
        assertEquals("3", text(DataField.HEART_RATE_ZONE))
        assertEquals("230", text(DataField.POWER))
        assertEquals("221", text(DataField.POWER_3S))
        assertEquals("210", text(DataField.POWER_10S))
        assertEquals("206", text(DataField.POWER_30S))
        assertEquals("180", text(DataField.AVG_POWER))
        assertEquals("200", text(DataField.LAP_POWER))
        assertEquals("196", text(DataField.NORMALIZED_POWER))
        assertEquals("5", text(DataField.POWER_ZONE)) // 3-s-Leistung 221 W = 111 % FTP
        assertEquals("48/52", text(DataField.BALANCE))
        assertEquals("88", text(DataField.CADENCE))
        assertEquals("513", text(DataField.ALTITUDE))
        assertEquals("123", text(DataField.ASCENT))
        assertEquals("0", text(DataField.GRADE)) // kein „-0“
        assertEquals("87", text(DataField.PHONE_BATTERY))
    }

    @Test
    fun axsBattery() {
        fun axs(b: AxsBattery?) = DataFields.format(DataField.AXS_BATTERY, null, DisplayContext(nowMs = t0, axsBattery = b))
        assertEquals(FieldValue(DataFields.MISSING, "%"), axs(null))
        assertEquals(FieldValue("81", "%"), axs(AxsBattery(7883, AxsBatteryStatus.OK, 81)))
        assertEquals(FieldValue("19", "%", warning = true), axs(AxsBattery(7479, AxsBatteryStatus.LOW, 19)))
        assertEquals(FieldValue("2,94", "V"), axs(AxsBattery(2936, null, null)))
        assertEquals(FieldValue("2,30", "V", warning = true), axs(AxsBattery(2300, null, null)))
    }

    @Test
    fun missingValuesShowDash() {
        val s = stats(speed = null, heartRate = null, power = null, power3s = null, grade = null, balance = null)
        val bare = DisplayContext(nowMs = t0, zone = berlin)
        for (f in listOf(
            DataField.SPEED, DataField.HEART_RATE, DataField.HEART_RATE_ZONE, DataField.POWER,
            DataField.POWER_3S, DataField.POWER_ZONE, DataField.GRADE, DataField.BALANCE,
        )) assertEquals(f.name, DataFields.MISSING, text(f, s))
        assertEquals(DataFields.MISSING, text(DataField.PHONE_BATTERY, s, bare))
        assertEquals(DataFields.MISSING, text(DataField.POWER_ZONE, stats(), bare)) // keine FTP gesetzt
        assertEquals(DataFields.MISSING, text(DataField.DISTANCE, null)) // keine Fahrt
        assertEquals("23:13", text(DataField.CLOCK, null)) // Uhrzeit geht immer
    }

    @Test
    fun zoneFieldsCarryZoneNumber() {
        assertEquals(5, DataFields.format(DataField.POWER_ZONE, stats(), ctx).zone)
        assertEquals(5, DataFields.format(DataField.POWER_3S, stats(), ctx).zone)
        assertEquals(3, DataFields.format(DataField.HEART_RATE, stats(), ctx).zone)
        assertNull(DataFields.format(DataField.SPEED, stats(), ctx).zone)
    }

    @Test
    fun longDistanceUsesOneDecimal() {
        assertEquals("123,5", DataFields.distanceKm(123_456.0))
        assertEquals("0,00", DataFields.distanceKm(0.0))
    }

    @Test
    fun routeFieldsUseRouteMatchAndShowDashWithout() {
        val withRoute = ctx.copy(route = RouteMatch(alongM = 1000.0, offRouteM = 3.0, remainingM = 42_345.0, remainingClimbM = 612.4))
        assertEquals("42,35", DataFields.format(DataField.ROUTE_REMAINING, stats(), withRoute).text)
        assertEquals("612", DataFields.format(DataField.ROUTE_REMAINING_CLIMB, stats(), withRoute).text)
        assertEquals("–", DataFields.format(DataField.ROUTE_REMAINING, stats(), ctx).text)
        val noEle = withRoute.copy(route = withRoute.route!!.copy(remainingClimbM = null))
        assertEquals("–", DataFields.format(DataField.ROUTE_REMAINING_CLIMB, stats(), noEle).text)
    }
}
