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
import io.github.ailnard.bikecomputer.core.CadenceCalculator
import io.github.ailnard.bikecomputer.core.CscParser
import io.github.ailnard.bikecomputer.core.CyclingPowerMeasurement
import io.github.ailnard.bikecomputer.core.CyclingPowerParser
import io.github.ailnard.bikecomputer.core.HeartRateMeasurement
import io.github.ailnard.bikecomputer.core.HeartRateParser
import io.github.ailnard.bikecomputer.core.KnownSensor
import io.github.ailnard.bikecomputer.core.OffsetResult
import io.github.ailnard.bikecomputer.core.PowerControl
import io.github.ailnard.bikecomputer.core.ReconnectBackoff
import io.github.ailnard.bikecomputer.core.SensorType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * Verbindungen zu den gekoppelten Sensoren während der Aufzeichnung.
 *
 * Nach dem Verbinden laufen nacheinander (Bluetooth erlaubt je Verbindung nur einen
 * Vorgang gleichzeitig, daher die Warteschlange [Ops]):
 * 1. Benachrichtigungen für den Messwert einschalten (Puls 0x2A37, Leistung 0x2A63,
 *    Tempo/Trittfrequenz 0x2A5B). Danach gilt der Sensor als verbunden.
 * 2. Leistungsmesser: Antworten des Control Points 0x2A66 einschalten und
 *    0x2A65 lesen, ob der Nullpunktabgleich unterstützt wird (SEN-5).
 * 3. Batteriestand 0x2A19 lesen und, falls möglich, dessen Meldungen einschalten.
 *
 * Messungen gehen an [listener] auf dem Hauptthread. Die Trittfrequenz wird hier
 * aus den Kurbeldaten berechnet, je Sensor mit eigenem [CadenceCalculator].
 *
 * Wiederverbindung (SEN-2): Bricht eine Verbindung ab, wird sie geschlossen und mit
 * `autoConnect = true` neu aufgebaut. Android wartet dann selbst, bis der Sensor
 * wieder erreichbar ist. Scheitert auch das sofort (z. B. Bluetooth aus), folgt der
 * nächste Versuch nach [ReconnectBackoff]. Alle Zustände ändern sich nur auf dem Hauptthread.
 */
@SuppressLint("MissingPermission") // start() prüft BLUETOOTH_CONNECT.
class SensorConnections(
    private val context: Context,
    private val listener: Listener,
) {
    /** Alle Aufrufe kommen auf dem Hauptthread. */
    interface Listener {
        fun onHeartRate(m: HeartRateMeasurement)

        /** [cadence] aus den Kurbeldaten des Leistungsmessers, `null` wenn er keine sendet. */
        fun onPower(m: CyclingPowerMeasurement, cadence: Int?)

        /** Trittfrequenz vom eigenen Trittfrequenzsensor. */
        fun onCadence(cadence: Int?)

        fun onBattery(address: String, percent: Int)

        /** Ein Leistungsmesser kann den Nullpunktabgleich. */
        fun onOffsetSupported(address: String)

        fun onOffsetResult(address: String, result: OffsetResult)
    }

    companion object {
        private const val TAG = "SensorConnections"
    }

    private val main = Handler(Looper.getMainLooper())
    private val gatts = mutableMapOf<String, BluetoothGatt>()
    private val ops = mutableMapOf<String, Ops>()
    private val backoffs = mutableMapOf<String, ReconnectBackoff>()
    private var running = false
    private val types = mutableMapOf<String, SensorType>()
    private val cadences = mutableMapOf<String, CadenceCalculator>()

    /** Adressen der Sensoren, die gerade Daten liefern können. */
    private val _connected = MutableStateFlow<Set<String>>(emptySet())
    val connected: StateFlow<Set<String>> = _connected

    fun start(sensors: List<KnownSensor>) {
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Keine Bluetooth-Berechtigung, Sensoren werden nicht verbunden")
            return
        }
        running = true
        // Erster Versuch direkt (schnell, wenn der Sensor schon wach ist), danach automatisch.
        for (s in sensors) {
            types[s.address] = s.type
            connect(s.address, autoConnect = false)
        }
    }

    fun stop() {
        running = false
        main.removeCallbacksAndMessages(null)
        gatts.values.forEach { runCatching { it.disconnect(); it.close() } }
        gatts.clear()
        ops.clear()
        backoffs.clear()
        cadences.clear()
        _connected.value = emptySet()
    }

    /** Startet den Nullpunktabgleich an allen verbundenen Leistungsmessern (SEN-5). */
    fun startOffsetCompensation() {
        for ((address, gatt) in gatts) {
            if (types[address] != SensorType.POWER || address !in _connected.value) continue
            val cp = characteristic(gatt, BleUuids.CYCLING_POWER_SERVICE, BleUuids.CYCLING_POWER_CONTROL_POINT) ?: continue
            ops[address]?.add { writeCharacteristic(gatt, cp, PowerControl.startOffsetCompensation) }
        }
    }

    private fun connect(address: String, autoConnect: Boolean) {
        if (!running || address in gatts) return
        val gatt = try {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            adapter?.getRemoteDevice(address)?.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: Exception) {
            Log.e(TAG, "Verbindung zu $address nicht möglich", e)
            null
        }
        if (gatt != null) gatts[address] = gatt else scheduleReconnect(address)
    }

    private fun scheduleReconnect(address: String) {
        if (!running) return
        val delay = backoffs.getOrPut(address) { ReconnectBackoff() }.nextDelayMs()
        Log.i(TAG, "Neuer Verbindungsversuch zu $address in $delay ms")
        main.postDelayed({ connect(address, autoConnect = true) }, delay)
    }

    /** Verbindung weg: alte schließen, neu verbinden. Läuft auf dem Hauptthread. */
    private fun onDisconnected(gatt: BluetoothGatt) {
        val address = gatt.device.address
        _connected.value = _connected.value - address
        if (gatts[address] !== gatt) return // schon ersetzt oder gestoppt
        gatts.remove(address)
        ops.remove(address)
        runCatching { gatt.close() }
        scheduleReconnect(address)
    }

    private fun onReady(address: String) {
        if (!running) return
        backoffs[address]?.onConnected()
        cadences[address]?.reset() // Zählerstände von vor dem Abbruch gelten nicht mehr
        _connected.value = _connected.value + address
    }

    /** Dienste gefunden: Einrichtungsschritte in die Warteschlange. Läuft auf dem Hauptthread. */
    private fun setUp(gatt: BluetoothGatt) {
        val address = gatt.device.address
        val type = types[address] ?: return
        if (gatts[address] !== gatt) return
        val queue = Ops().also { ops[address] = it }

        val measurement = characteristic(gatt, type.service, type.measurement)
        if (measurement == null) {
            Log.w(TAG, "Dienst ${type.label} nicht gefunden bei $address")
            return
        }
        queue.add { enable(gatt, measurement, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) }

        if (type == SensorType.POWER) {
            characteristic(gatt, BleUuids.CYCLING_POWER_SERVICE, BleUuids.CYCLING_POWER_CONTROL_POINT)?.let { cp ->
                queue.add { enable(gatt, cp, BluetoothGattDescriptor.ENABLE_INDICATION_VALUE) }
                characteristic(gatt, BleUuids.CYCLING_POWER_SERVICE, BleUuids.CYCLING_POWER_FEATURE)?.let { f ->
                    queue.add { gatt.readCharacteristic(f) }
                }
            }
        }
        characteristic(gatt, BleUuids.BATTERY_SERVICE, BleUuids.BATTERY_LEVEL)?.let { b ->
            queue.add { gatt.readCharacteristic(b) }
            if (b.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
                queue.add { enable(gatt, b, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) }
            }
        }
    }

    private fun characteristic(gatt: BluetoothGatt, service: UUID, ch: UUID) =
        gatt.getService(service)?.getCharacteristic(ch)

    /** Meldungen einschalten: lokal und über den CCCD am Sensor. */
    private fun enable(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray): Boolean {
        gatt.setCharacteristicNotification(ch, true)
        val cccd = ch.getDescriptor(BleUuids.CCCD) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, value) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.value = value
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }
    }

    private fun writeCharacteristic(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray): Boolean {
        val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(ch, value, type) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            ch.value = value
            ch.writeType = type
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(ch)
        }
    }

    /**
     * Warteschlange der GATT-Vorgänge einer Verbindung. Ein Vorgang gibt `true` zurück,
     * wenn er gestartet wurde; dann wartet die Schlange auf dessen Rückmeldung ([done]).
     */
    private inner class Ops {
        private val queue = ArrayDeque<() -> Boolean>()
        private var busy = false

        fun add(op: () -> Boolean) {
            queue.addLast(op)
            if (!busy) next()
        }

        fun done() {
            busy = false
            next()
        }

        private fun next() {
            while (queue.isNotEmpty()) {
                val started = runCatching { queue.removeFirst()() }.getOrDefault(false)
                if (started) {
                    busy = true
                    return
                }
            }
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device.address
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.i(TAG, "Getrennt von $address (Status $status)")
                main.post { onDisconnected(gatt) }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w(TAG, "Dienste nicht lesbar bei ${gatt.device.address} (Status $status)")
                return
            }
            main.post { setUp(gatt) }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            val address = gatt.device.address
            val ch = descriptor.characteristic.uuid
            main.post {
                if (status == BluetoothGatt.GATT_SUCCESS && ch == types[address]?.measurement) onReady(address)
                ops[address]?.done()
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            val address = gatt.device.address
            main.post { ops[address]?.done() }
        }

        // Ab Android 13 kommt diese Variante mit den Bytes als Parameter.
        override fun onCharacteristicRead(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            onRead(gatt.device.address, ch.uuid, value.copyOf(), status)
        }

        @Deprecated("Nur für Android 12")
        override fun onCharacteristicRead(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION")
            onRead(gatt.device.address, ch.uuid, ch.value?.copyOf() ?: ByteArray(0), status)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            handle(gatt.device.address, ch.uuid, value.copyOf())
        }

        // Android 12: alte Variante. Ab 13 ignoriert, damit kein Wert doppelt ankommt.
        @Deprecated("Nur für Android 12")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION")
            ch.value?.let { handle(gatt.device.address, ch.uuid, it.copyOf()) }
        }
    }

    private fun onRead(address: String, uuid: UUID, bytes: ByteArray, status: Int) = main.post {
        if (running && status == BluetoothGatt.GATT_SUCCESS) {
            when (uuid) {
                BleUuids.CYCLING_POWER_FEATURE ->
                    if (PowerControl.supportsOffsetCompensation(bytes)) listener.onOffsetSupported(address)
                BleUuids.BATTERY_LEVEL -> PowerControl.parseBattery(bytes)?.let { listener.onBattery(address, it) }
            }
        }
        ops[address]?.done()
    }

    /** Meldung eines Sensors; ausgewertet wird auf dem Hauptthread. */
    private fun handle(address: String, uuid: UUID, bytes: ByteArray) = main.post {
        if (!running) return@post
        val now = System.currentTimeMillis()
        when (uuid) {
            BleUuids.HEART_RATE_MEASUREMENT -> HeartRateParser.parse(bytes)?.let { listener.onHeartRate(it) }
            BleUuids.CYCLING_POWER_MEASUREMENT -> CyclingPowerParser.parse(bytes)?.let { m ->
                listener.onPower(m, m.crank?.let { cadenceOf(address).update(it, now) })
            }
            BleUuids.CSC_MEASUREMENT -> CscParser.parse(bytes)?.crank?.let { crank ->
                listener.onCadence(cadenceOf(address).update(crank, now))
            }
            BleUuids.CYCLING_POWER_CONTROL_POINT ->
                PowerControl.parseOffsetResponse(bytes)?.let { listener.onOffsetResult(address, it) }
            BleUuids.BATTERY_LEVEL -> PowerControl.parseBattery(bytes)?.let { listener.onBattery(address, it) }
        }
    }

    private fun cadenceOf(address: String) = cadences.getOrPut(address) { CadenceCalculator() }
}
