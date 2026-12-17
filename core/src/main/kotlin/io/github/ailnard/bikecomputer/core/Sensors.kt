package io.github.ailnard.bikecomputer.core

import java.util.UUID

/** Bluetooth-Kennungen der unterstützten Sensoren (Lastenheft 4.2). */
object BleUuids {
    private fun short(id: Int): UUID = UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", id))

    val HEART_RATE_SERVICE: UUID = short(0x180D)
    val HEART_RATE_MEASUREMENT: UUID = short(0x2A37)

    val CYCLING_POWER_SERVICE: UUID = short(0x1818)
    val CYCLING_POWER_MEASUREMENT: UUID = short(0x2A63)
    val CYCLING_POWER_FEATURE: UUID = short(0x2A65)
    val CYCLING_POWER_CONTROL_POINT: UUID = short(0x2A66)
    val BATTERY_SERVICE: UUID = short(0x180F)
    val BATTERY_LEVEL: UUID = short(0x2A19)
    val CSC_SERVICE: UUID = short(0x1816)
    val CSC_MEASUREMENT: UUID = short(0x2A5B)

    /** Descriptor zum Einschalten der Benachrichtigungen (Client Characteristic Configuration). */
    val CCCD: UUID = short(0x2902)
}

/** Reihenfolge zählt: Meldet ein Sensor mehrere Dienste, gilt der erste passende Typ. */
enum class SensorType(val label: String, val service: UUID, val measurement: UUID) {
    HEART_RATE("Puls", BleUuids.HEART_RATE_SERVICE, BleUuids.HEART_RATE_MEASUREMENT),
    POWER("Leistung", BleUuids.CYCLING_POWER_SERVICE, BleUuids.CYCLING_POWER_MEASUREMENT),
    SPEED_CADENCE("Tempo/Trittfrequenz", BleUuids.CSC_SERVICE, BleUuids.CSC_MEASUREMENT),
}

/** Ein gekoppelter Sensor (SEN-1). [name] kann Simon frei vergeben. */
data class KnownSensor(
    /** Bluetooth-Adresse, z. B. „C4:7C:8D:6A:12:34“. */
    val address: String,
    val name: String,
    val type: SensorType,
)
