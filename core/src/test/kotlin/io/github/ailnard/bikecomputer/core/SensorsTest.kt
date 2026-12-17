package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SensorsTest {
    @Test
    fun shortUuidsExpandToBluetoothBase() {
        assertEquals("0000180d-0000-1000-8000-00805f9b34fb", BleUuids.HEART_RATE_SERVICE.toString())
        assertEquals("00002a37-0000-1000-8000-00805f9b34fb", BleUuids.HEART_RATE_MEASUREMENT.toString())
    }
}
