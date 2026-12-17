package io.github.ailnard.bikecomputer.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.ailnard.bikecomputer.core.BleUuids
import io.github.ailnard.bikecomputer.core.HeartRateMeasurement
import io.github.ailnard.bikecomputer.core.HeartRateParser
import io.github.ailnard.bikecomputer.core.KnownSensor
import io.github.ailnard.bikecomputer.core.SensorType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Verbindungen zu den gekoppelten Sensoren während der Aufzeichnung.
 *
 * Schaltet beim Pulsgurt die Benachrichtigungen für 0x2A37 ein und meldet jede
 * Messung über [onHeartRate] auf dem Hauptthread. Automatische Wiederverbindung
 * nach Aussetzern folgt in AP03.3.
 */
@SuppressLint("MissingPermission") // start() prüft BLUETOOTH_CONNECT.
class SensorConnections(
    private val context: Context,
    private val onHeartRate: (HeartRateMeasurement) -> Unit,
) {
    companion object {
        private const val TAG = "SensorConnections"
    }

    private val main = Handler(Looper.getMainLooper())
    private val gatts = mutableMapOf<String, BluetoothGatt>()

    /** Adressen der Sensoren, die gerade Daten liefern können. */
    private val _connected = MutableStateFlow<Set<String>>(emptySet())
    val connected: StateFlow<Set<String>> = _connected

    fun start(sensors: List<KnownSensor>) {
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Keine Bluetooth-Berechtigung, Sensoren werden nicht verbunden")
            return
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        for (s in sensors.filter { it.type == SensorType.HEART_RATE }) {
            if (s.address in gatts) continue
            try {
                val device = adapter.getRemoteDevice(s.address)
                gatts[s.address] = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            } catch (e: Exception) {
                Log.e(TAG, "Verbindung zu ${s.address} nicht möglich", e)
            }
        }
    }

    fun stop() {
        gatts.values.forEach { runCatching { it.disconnect(); it.close() } }
        gatts.clear()
        _connected.value = emptySet()
    }

    private fun setConnected(address: String, on: Boolean) = main.post {
        _connected.value = if (on) _connected.value + address else _connected.value - address
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device.address
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                setConnected(address, false)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val ch = gatt.getService(BleUuids.HEART_RATE_SERVICE)?.getCharacteristic(BleUuids.HEART_RATE_MEASUREMENT)
            if (status != BluetoothGatt.GATT_SUCCESS || ch == null) {
                Log.w(TAG, "Pulsdienst nicht gefunden bei ${gatt.device.address} (Status $status)")
                return
            }
            gatt.setCharacteristicNotification(ch, true)
            val cccd = ch.getDescriptor(BleUuids.CCCD) ?: return
            val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, enable)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = enable
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (descriptor.uuid == BleUuids.CCCD && status == BluetoothGatt.GATT_SUCCESS) {
                setConnected(gatt.device.address, true)
            }
        }

        // Ab Android 13 kommt diese Variante mit den Bytes als Parameter.
        override fun onCharacteristicChanged(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            handle(ch, value)
        }

        // Android 12: alte Variante. Ab 13 ignoriert, damit kein Wert doppelt ankommt.
        @Deprecated("Nur für Android 12")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION")
            ch.value?.let { handle(ch, it) }
        }
    }

    private fun handle(ch: BluetoothGattCharacteristic, value: ByteArray) {
        if (ch.uuid != BleUuids.HEART_RATE_MEASUREMENT) return
        val m = HeartRateParser.parse(value) ?: return
        main.post { onHeartRate(m) }
    }
}
