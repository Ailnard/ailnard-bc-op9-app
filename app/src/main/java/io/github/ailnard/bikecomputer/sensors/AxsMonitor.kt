package io.github.ailnard.bikecomputer.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelUuid
import android.util.Log
import io.github.ailnard.bikecomputer.core.AxsAdvertParser
import io.github.ailnard.bikecomputer.core.AxsBatteryBook
import io.github.ailnard.bikecomputer.core.AxsComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Akkustand der SRAM-AXS-Teile (SEN-7). Hört nur Werbepakete mit, ohne Kopplung und ohne Verbindung.
 * Der letzte Stand je Teil bleibt mit Uhrzeit gespeichert, weil die Teile nur kurz nach Bewegung senden.
 */
object AxsMonitor {
    private const val TAG = "AxsMonitor"
    private const val PREFS = "axs"
    private const val KEY = "components"
    /** Gleicher Stand wird höchstens so oft neu gespeichert (nur die Uhrzeit ändert sich). */
    private const val SAVE_EVERY_MS = 10 * 60_000L

    private var book = AxsBatteryBook()
    private var loaded = false
    private var lastSaveMs = 0L

    private val _components = MutableStateFlow<List<AxsComponent>>(emptyList())
    val components: StateFlow<List<AxsComponent>> = _components

    /** Hinweis am Lenker, wenn ein Teil neu niedrig ist. Bleibt bis zum Wegtippen. */
    private val _warning = MutableStateFlow<String?>(null)
    val warning: StateFlow<String?> = _warning

    fun dismissWarning() {
        _warning.value = null
    }

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        book = AxsBatteryBook(text?.let { AxsBatteryBook.decode(it) } ?: emptyList())
        _components.value = book.components
        loaded = true
    }

    fun fieldReading(): AxsComponent? = synchronized(this) { book.fieldReading() }

    /**
     * Ein Werbepaket auswerten. Gibt das Teil zurück, wenn es gerade niedrig geworden ist,
     * damit der Aufzeichnungsdienst Ton und Vibration auslösen kann.
     */
    @Synchronized
    fun onScanResult(context: Context, result: ScanResult): AxsComponent? {
        load(context)
        val raw = result.scanRecord?.bytes ?: return null
        val advert = AxsAdvertParser.parse(raw) ?: return null
        val now = System.currentTimeMillis()
        val update = book.onAdvert(result.device.address, advert, now)
        _components.value = book.components
        if (update.changed || now - lastSaveMs > SAVE_EVERY_MS) {
            lastSaveMs = now
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, AxsBatteryBook.encode(book.components)).apply()
        }
        update.newlyLow?.let { c ->
            val value = c.battery?.percent?.let { "$it %" } ?: c.battery?.let { "%.2f V".format(java.util.Locale.GERMANY, it.millivolts / 1000.0) }
            _warning.value = "AXS-Akku ${c.battery?.status?.label ?: "niedrig"}: ${c.label} ${value ?: ""}".trim()
            Log.i(TAG, "Niedrig: ${c.address} ${c.battery}")
        }
        return update.newlyLow
    }

    /** Scanfilter: Herstellerdaten von SRAM oder Dienstdaten 0xFE51 (Bildschirm aus braucht Filter). */
    fun scanFilters(): List<ScanFilter> = listOf(
        ScanFilter.Builder().setManufacturerData(AxsAdvertParser.COMPANY_ID, ByteArray(0)).build(),
        ScanFilter.Builder().setServiceData(ParcelUuid(SERVICE_UUID), ByteArray(0)).build(),
    )

    private val SERVICE_UUID = java.util.UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", AxsAdvertParser.SERVICE_UUID16))
}

/**
 * Stromsparende Dauersuche während der Fahrt (SCAN_MODE_LOW_POWER). Ohne Berechtigung oder mit
 * ausgeschaltetem Bluetooth passiert nichts.
 */
@SuppressLint("MissingPermission")
class AxsScanner(private val context: Context, private val onLow: (AxsComponent) -> Unit) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var running = false

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            AxsMonitor.onScanResult(context, result)?.let(onLow)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { onScanResult(0, it) }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "AXS-Suche fehlgeschlagen: $errorCode")
            running = false
        }
    }

    fun start() {
        if (running) return
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) return
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        AxsMonitor.load(context)
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build()
        try {
            scanner.startScan(AxsMonitor.scanFilters(), settings, callback)
            running = true
        } catch (e: Exception) {
            Log.e(TAG, "AXS-Suche nicht möglich", e)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        runCatching { adapter?.bluetoothLeScanner?.stopScan(callback) }
    }

    private companion object {
        const val TAG = "AxsScanner"
    }
}
