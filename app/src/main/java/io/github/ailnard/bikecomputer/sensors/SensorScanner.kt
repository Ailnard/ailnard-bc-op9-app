package io.github.ailnard.bikecomputer.sensors

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import io.github.ailnard.bikecomputer.core.SensorType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Ein bei der Suche gefundener Sensor. */
data class FoundSensor(val address: String, val name: String, val type: SensorType, val rssi: Int)

/**
 * Sucht 15 s lang nach Sensoren, die einen der unterstützten Dienste anbieten, und hört dabei die SRAM AXS mit.
 * Braucht die Berechtigung BLUETOOTH_SCAN; die prüft die Oberfläche vorher.
 */
@SuppressLint("MissingPermission")
class SensorScanner(private val context: Context) {
    companion object {
        private const val TAG = "SensorScanner"
        private const val SCAN_MS = 15_000L
    }

    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val handler = Handler(Looper.getMainLooper())

    private val _found = MutableStateFlow<List<FoundSensor>>(emptyList())
    val found: StateFlow<List<FoundSensor>> = _found
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    val bluetoothOn: Boolean get() = adapter?.isEnabled == true

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            // SRAM AXS wird nicht gekoppelt, nur der Akkustand gemerkt (SEN-7).
            AxsMonitor.onScanResult(context, result)
            val uuids = result.scanRecord?.serviceUuids.orEmpty().map { it.uuid }
            val type = SensorType.entries.firstOrNull { it.service in uuids } ?: return
            val name = result.scanRecord?.deviceName ?: "Unbekannter Sensor"
            val sensor = FoundSensor(result.device.address, name, type, result.rssi)
            _found.value = _found.value.filterNot { it.address == sensor.address } + sensor
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "Suche fehlgeschlagen: $errorCode")
            _scanning.value = false
        }
    }

    fun start() {
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        if (_scanning.value) return
        _found.value = emptyList()
        val filters = SensorType.entries.map { ScanFilter.Builder().setServiceUuid(ParcelUuid(it.service)).build() } +
            AxsMonitor.scanFilters()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(filters, settings, callback)
            _scanning.value = true
            handler.postDelayed({ stop() }, SCAN_MS)
        } catch (e: Exception) {
            Log.e(TAG, "Suche nicht möglich", e)
        }
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        if (!_scanning.value) return
        _scanning.value = false
        runCatching { adapter?.bluetoothLeScanner?.stopScan(callback) }
    }
}
