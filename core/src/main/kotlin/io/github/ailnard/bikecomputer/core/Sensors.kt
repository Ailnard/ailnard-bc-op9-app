package io.github.ailnard.bikecomputer.core

import java.util.UUID

/** Bluetooth-Kennungen der unterstützten Sensoren (Lastenheft 4.2). */
object BleUuids {
    private fun short(id: Int): UUID = UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", id))

    val HEART_RATE_SERVICE: UUID = short(0x180D)
    val HEART_RATE_MEASUREMENT: UUID = short(0x2A37)

    /** Descriptor zum Einschalten der Benachrichtigungen (Client Characteristic Configuration). */
    val CCCD: UUID = short(0x2902)
}

enum class SensorType(val label: String, val service: UUID) {
    HEART_RATE("Puls", BleUuids.HEART_RATE_SERVICE),
}

/** Ein gekoppelter Sensor (SEN-1). [name] kann Simon frei vergeben. */
data class KnownSensor(
    /** Bluetooth-Adresse, z. B. „C4:7C:8D:6A:12:34“. */
    val address: String,
    val name: String,
    val type: SensorType,
)
