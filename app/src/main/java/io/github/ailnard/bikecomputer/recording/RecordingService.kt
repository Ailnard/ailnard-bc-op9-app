package io.github.ailnard.bikecomputer.recording

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import io.github.ailnard.bikecomputer.MainActivity
import io.github.ailnard.bikecomputer.R
import io.github.ailnard.bikecomputer.core.FreshValue
import io.github.ailnard.bikecomputer.core.RideComputer
import io.github.ailnard.bikecomputer.core.RideEvent
import io.github.ailnard.bikecomputer.core.RideLog
import io.github.ailnard.bikecomputer.core.RideStats
import io.github.ailnard.bikecomputer.core.Sample
import io.github.ailnard.bikecomputer.core.Simulator
import io.github.ailnard.bikecomputer.sensors.SensorConnections
import io.github.ailnard.bikecomputer.sensors.SensorStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Was die Oberfläche über die laufende Aufzeichnung wissen muss. */
data class RecordingStatus(
    val running: Boolean = false,
    val simulated: Boolean = false,
    val sampleCount: Int = 0,
    val last: Sample? = null,
    /** Fahrtwerte, aktualisiert mit jedem Datenpunkt und jedem Bedienereignis. */
    val stats: RideStats? = null,
    /** Pulsgurt verbunden? `null`, wenn keiner gekoppelt ist. */
    val heartRateConnected: Boolean? = null,
)

/**
 * Vordergrunddienst für die Aufzeichnung (REC-3).
 *
 * Läuft mit dauerhafter Benachrichtigung weiter, auch bei dunklem Display oder
 * wenn eine andere App offen ist. Datenquelle ist das GPS (1 Hz, funktioniert
 * im Flugmodus) oder der Simulator für den Emulator.
 *
 * Gestartet wird nur aus der sichtbaren App und erst nach erteilter
 * Standortberechtigung, sonst lehnt Android 14+ den Dienst ab.
 */
class RecordingService : Service() {

    companion object {
        private const val TAG = "RecordingService"
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_START = "start"
        private const val ACTION_STOP = "stop"
        private const val ACTION_PAUSE = "pause"
        private const val ACTION_RESUME = "resume_ride"
        private const val ACTION_LAP = "lap"
        private const val EXTRA_SIMULATED = "simulated"
        private const val EXTRA_RESUME = "resume"

        private val _status = MutableStateFlow(RecordingStatus())
        val status: StateFlow<RecordingStatus> = _status

        /** Neue Fahrt starten oder mit [resume] die abgebrochene Fahrt fortsetzen. */
        fun start(context: Context, simulated: Boolean, resume: Boolean = false) {
            val intent = Intent(context, RecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_SIMULATED, simulated)
                .putExtra(EXTRA_RESUME, resume)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) = send(context, ACTION_STOP)
        fun pause(context: Context) = send(context, ACTION_PAUSE)
        fun resume(context: Context) = send(context, ACTION_RESUME)
        fun lap(context: Context) = send(context, ACTION_LAP)

        private fun send(context: Context, action: String) {
            if (!_status.value.running) return
            context.startService(Intent(context, RecordingService::class.java).setAction(action))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var simulatorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var log: RideLogFile? = null
    private var computer = RideComputer()
    private val locationListener = LocationListener { loc ->
        val sample = loc.toSample()
        onSample(sample.copy(heartRate = heartRate.get(sample.timeMs)))
    }

    /** Letzter Puls vom Gurt; verfällt nach 3 s (SEN-3). */
    private val heartRate = FreshValue<Int>()
    private var sensors: SensorConnections? = null
    private var sensorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (!_status.value.running) {
                begin(intent.getBooleanExtra(EXTRA_SIMULATED, false), intent.getBooleanExtra(EXTRA_RESUME, false))
            }
            ACTION_STOP -> end()
            // Bedienereignisse mit ihrer echten Zeit, nicht der des nächsten Datenpunkts.
            ACTION_PAUSE -> onUserEvent(RideEvent.Pause(System.currentTimeMillis()))
            ACTION_RESUME -> onUserEvent(RideEvent.Resume(System.currentTimeMillis()))
            ACTION_LAP -> onUserEvent(RideEvent.Lap(System.currentTimeMillis()))
        }
        // Nach einem Abbruch startet Android den Dienst nicht von selbst neu: Ein
        // Standort-Vordergrunddienst darf nur aus der sichtbaren App starten. Die App
        // bietet beim nächsten Öffnen Fortsetzen oder Abschließen an (REC-4).
        return START_NOT_STICKY
    }

    private fun begin(simulated: Boolean, resume: Boolean) {
        try {
            startForeground(NOTIFICATION_ID, buildNotification(simulated), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: Exception) {
            // Z. B. Berechtigung fehlt: Android verweigert den Vordergrunddienst.
            Log.e(TAG, "Vordergrunddienst abgelehnt", e)
            stopSelf()
            return
        }
        if (!openLog(resume)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        acquireWakeLock()
        _status.value = RecordingStatus(
            running = true, simulated = simulated, stats = computer.stats(System.currentTimeMillis()),
        )
        if (simulated) startSimulator() else startGps()
        startSensors()
    }

    private fun openLog(resume: Boolean): Boolean = try {
        val file = RideLogFile(this)
        val now = System.currentTimeMillis()
        val previous = if (resume && file.hasUnfinished()) file.read() else null
        // Eine neue Fahrt darf keine abgebrochene überschreiben: diese erst abschließen.
        if (previous == null && file.hasUnfinished()) file.finishUnfinished()
        file.open()
        computer = if (previous != null) RideComputer.replay(previous) else RideComputer()
        val events = if (previous != null) RideLog.resumeEvents(previous, now) else listOf(RideEvent.Start(now))
        events.forEach { file.append(it); computer.onEvent(it) }
        log = file
        true
    } catch (e: Exception) {
        Log.e(TAG, "Protokoll nicht beschreibbar", e)
        false
    }

    private fun onUserEvent(event: RideEvent) {
        if (log == null) return
        try {
            log?.append(event)
        } catch (e: Exception) {
            Log.e(TAG, "Ereignis nicht gespeichert", e)
        }
        computer.onEvent(event)
        _status.value = _status.value.copy(stats = computer.stats(event.timeMs))
    }

    private fun end() {
        stopSources()
        val stop = RideEvent.Stop(System.currentTimeMillis())
        log?.let { runCatching { it.finish(stop) } }
        log = null
        computer.onEvent(stop)
        _status.value = _status.value.copy(running = false, stats = computer.stats(stop.timeMs))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopSources()
        // Ohne Stop beendet (z. B. vom System): Protokoll bleibt zum Fortsetzen liegen.
        log?.close()
        log = null
        _status.value = _status.value.copy(running = false)
        scope.cancel()
        super.onDestroy()
    }

    private fun startSensors() {
        SensorStore.load(this)
        val known = SensorStore.sensors.value
        val conn = SensorConnections(this) { m -> heartRate.set(m.bpm, System.currentTimeMillis()) }
        sensors = conn
        if (known.isEmpty()) return
        sensorJob = scope.launch {
            conn.connected.collect { set -> _status.value = _status.value.copy(heartRateConnected = set.isNotEmpty()) }
        }
        conn.start(known)
    }

    private fun stopSources() {
        sensorJob?.cancel()
        sensorJob = null
        sensors?.stop()
        sensors = null
        heartRate.clear()
        simulatorJob?.cancel()
        simulatorJob = null
        getSystemService(LocationManager::class.java).removeUpdates(locationListener)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun onSample(sample: Sample) {
        try {
            log?.append(sample)
        } catch (e: Exception) {
            Log.e(TAG, "Datenpunkt nicht gespeichert", e)
        }
        computer.onSample(sample)
        val s = _status.value
        _status.value = s.copy(sampleCount = s.sampleCount + 1, last = sample, stats = computer.stats(sample.timeMs))
    }

    @SuppressLint("MissingPermission") // Die Activity startet den Dienst erst nach erteilter Berechtigung.
    private fun startGps() {
        val lm = getSystemService(LocationManager::class.java)
        val request = LocationRequest.Builder(1000L)
            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
            .setMinUpdateIntervalMillis(1000L)
            .build()
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, request, mainExecutor, locationListener)
        } catch (e: Exception) {
            Log.e(TAG, "GPS nicht verfügbar", e)
        }
    }

    /** Spielt die Beispielfahrt in Echtzeit ab, ein Datenpunkt pro Sekunde. */
    private fun startSimulator() {
        simulatorJob = scope.launch {
            val ride = Simulator.generate(startMs = System.currentTimeMillis())
            for (sample in ride.samples) {
                val wait = sample.timeMs - System.currentTimeMillis()
                if (wait > 0) delay(wait)
                // Ein echter Pulsgurt ersetzt den simulierten Puls (Gurt drinnen testbar).
                onSample(sample.copy(heartRate = heartRate.get(sample.timeMs) ?: sample.heartRate))
            }
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bikecomputer:recording").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun buildNotification(simulated: Boolean): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Aufzeichnung", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Aufzeichnung läuft")
            .setContentText(if (simulated) "Quelle: Simulator" else "Quelle: GPS")
            .setContentIntent(open)
            .setOngoing(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}

/**
 * Android-Standort in einen Datenpunkt. Was das GPS nicht liefert, bleibt `null`.
 * Zeit ist die Systemzeit beim Empfang, dieselbe Uhr wie für Bedienereignisse.
 * Mit der GPS-Uhr könnten Datenpunkte bei Abweichung vor einem Ereignis landen und verworfen werden.
 */
private fun Location.toSample() = Sample(
    timeMs = System.currentTimeMillis(),
    lat = latitude,
    lon = longitude,
    gpsAccuracyM = if (hasAccuracy()) accuracy.toDouble() else null,
    speedMps = if (hasSpeed()) speed.toDouble() else null,
    gpsAltitudeM = if (hasAltitude()) altitude else null,
)
