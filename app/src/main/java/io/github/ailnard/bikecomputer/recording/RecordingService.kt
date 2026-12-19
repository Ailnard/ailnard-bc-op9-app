package io.github.ailnard.bikecomputer.recording

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.BatteryManager
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import java.util.Locale
import io.github.ailnard.bikecomputer.routing.RoutingProfile
import io.github.ailnard.bikecomputer.routing.BRouterClient
import io.github.ailnard.bikecomputer.core.RerouteTarget
import io.github.ailnard.bikecomputer.core.RerouteController
import io.github.ailnard.bikecomputer.core.Reroute
import io.github.ailnard.bikecomputer.core.BRouterRequest
import android.widget.Toast
import android.os.SystemClock
import io.github.ailnard.bikecomputer.MainActivity
import io.github.ailnard.bikecomputer.R
import io.github.ailnard.bikecomputer.core.NextTurn
import io.github.ailnard.bikecomputer.core.BatteryReading
import io.github.ailnard.bikecomputer.core.CyclingPowerMeasurement
import io.github.ailnard.bikecomputer.core.FreshValue
import io.github.ailnard.bikecomputer.core.HeartRateMeasurement
import io.github.ailnard.bikecomputer.core.OffsetResult
import io.github.ailnard.bikecomputer.core.RideComputer
import io.github.ailnard.bikecomputer.core.RideEvent
import io.github.ailnard.bikecomputer.core.RideLog
import io.github.ailnard.bikecomputer.core.RideStats
import io.github.ailnard.bikecomputer.core.RouteMatch
import io.github.ailnard.bikecomputer.core.WorkoutRunner
import io.github.ailnard.bikecomputer.route.RouteStore
import io.github.ailnard.bikecomputer.training.WorkoutSession
import io.github.ailnard.bikecomputer.core.Sample
import io.github.ailnard.bikecomputer.core.SensorType
import io.github.ailnard.bikecomputer.core.Simulator
import io.github.ailnard.bikecomputer.sensors.AxsScanner
import io.github.ailnard.bikecomputer.sensors.SensorConnections
import io.github.ailnard.bikecomputer.sensors.SensorStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Was die Oberfläche über die laufende Aufzeichnung wissen muss. */
data class RecordingStatus(
    val running: Boolean = false,
    val simulated: Boolean = false,
    val sampleCount: Int = 0,
    val last: Sample? = null,
    /** Fahrtwerte, aktualisiert mit jedem Datenpunkt und jedem Bedienereignis. */
    val stats: RideStats? = null,
    /** Je gekoppeltem Sensortyp: verbunden? Typen ohne gekoppelten Sensor fehlen. */
    val sensorLinks: Map<SensorType, Boolean> = emptyMap(),
    /** Batteriestand in % je Sensoradresse, soweit gemeldet. */
    val batteries: Map<String, Int> = emptyMap(),
    /** Ein verbundener Leistungsmesser kann den Nullpunktabgleich (SEN-5). */
    val offsetSupported: Boolean = false,
    /** Ergebnis des letzten Nullpunktabgleichs. */
    val offsetMessage: String? = null,
    /** Position auf der importierten Route (KAR-3), `null` ohne Route oder GPS. */
    val route: RouteMatch? = null,
    /** Abweichung von der Route gemeldet und noch nicht zurück (KAR-4). */
    val offRoute: Boolean = false,
    /** Nächster Abbiegehinweis (NAV-1), `null` ohne Hinweise, Position oder abseits der Route. */
    val nextTurn: NextTurn? = null,
    /** Speicherfehler seit dem Start (z. B. voller Speicher), `null` ohne Fehler. Bleibt bis zum Wegtippen. */
    val storageError: String? = null,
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
        private const val REROUTE_MAX_S = 15
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_START = "start"
        private const val ACTION_STOP = "stop"
        private const val ACTION_PAUSE = "pause"
        private const val ACTION_RESUME = "resume_ride"
        private const val ACTION_LAP = "lap"
        private const val ACTION_OFFSET = "offset"
        private const val EXTRA_SIMULATED = "simulated"
        private const val EXTRA_RESUME = "resume"

        private val _status = MutableStateFlow(RecordingStatus())
        val status: StateFlow<RecordingStatus> = _status

        /** Speicherfehler gesehen: Hinweis ausblenden. */
        fun dismissStorageError() {
            _status.value = _status.value.copy(storageError = null)
        }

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
        fun calibrate(context: Context) = send(context, ACTION_OFFSET)

        private fun send(context: Context, action: String) {
            if (!_status.value.running) return
            context.startService(Intent(context, RecordingService::class.java).setAction(action))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var simulatorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var log: RideLogFile? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var computer = RideComputer()
    private val signals by lazy { Signals(this) }
    private val routeGuide by lazy { RouteGuide(signals) }
    private val reroute = RerouteController()
    private var routeJob: Job? = null
    private var workoutJob: Job? = null
    private val locationListener = LocationListener { loc ->
        val sample = loc.toSample()
        onSample(withSensors(sample, simulated = false))
    }

    // Letzte Sensorwerte; jeder verfällt nach 3 s (SEN-3).
    private val heartRate = FreshValue<Int>()
    private val power = FreshValue<Int>()
    private val leftBalance = FreshValue<Double>()
    private val cadenceOwnSensor = FreshValue<Int>()
    private val cadencePowerMeter = FreshValue<Int>()

    /**
     * Sensorwerte in den Datenpunkt. Trittfrequenz vom eigenen Sensor hat Vorrang vor
     * der des Leistungsmessers (SEN-4). Im Simulator ersetzen echte Sensoren nur, was sie liefern.
     */
    private fun withSensors(sample: Sample, simulated: Boolean): Sample {
        val t = sample.timeMs
        val hr = heartRate.get(t)
        val p = power.get(t)
        val cad = cadenceOwnSensor.get(t) ?: cadencePowerMeter.get(t)
        val bal = leftBalance.get(t)
        return if (simulated) {
            sample.copy(
                heartRate = hr ?: sample.heartRate,
                power = p ?: sample.power,
                cadence = cad ?: sample.cadence,
                leftBalancePercent = bal ?: sample.leftBalancePercent,
            )
        } else {
            sample.copy(heartRate = hr, power = p, cadence = cad, leftBalancePercent = bal)
        }
    }

    private val sensorListener = object : SensorConnections.Listener {
        override fun onHeartRate(m: HeartRateMeasurement) = heartRate.set(m.bpm, System.currentTimeMillis())

        override fun onPower(m: CyclingPowerMeasurement, cadence: Int?) {
            val now = System.currentTimeMillis()
            power.set(m.power, now)
            leftBalance.set(m.leftBalancePercent, now)
            if (m.crank != null) cadencePowerMeter.set(cadence, now)
        }

        override fun onCadence(cadence: Int?) = cadenceOwnSensor.set(cadence, System.currentTimeMillis())

        override fun onBattery(address: String, percent: Int) {
            _status.value = _status.value.let { it.copy(batteries = it.batteries + (address to percent)) }
        }

        override fun onOffsetSupported(address: String) {
            _status.value = _status.value.copy(offsetSupported = true)
        }

        override fun onOffsetResult(address: String, result: OffsetResult) {
            _status.value = _status.value.copy(offsetMessage = result.message)
        }
    }
    private var sensors: SensorConnections? = null
    private var axsScanner: AxsScanner? = null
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
            ACTION_OFFSET -> {
                _status.value = _status.value.copy(offsetMessage = "Abgleich läuft …")
                sensors?.startOffsetCompensation()
            }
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
            _status.value = _status.value.copy(storageError = "Fahrt nicht gestartet: Speicher nicht beschreibbar")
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
        startBatteryLog()
        startRoute()
        startWorkoutClock()
    }

    /** Takt der Trainingseinheit (TRN-5): jede volle Sekunde, unabhängig vom GPS. */
    private fun startWorkoutClock() {
        workoutJob?.cancel()
        workoutJob = scope.launch {
            // Ton, Vibration, helles Display vor und bei jedem Wechsel (TRN-4).
            launch {
                WorkoutSession.events.collect {
                    signals.play(
                        when (it) {
                            WorkoutRunner.Event.PRE_CHANGE -> Signals.Kind.PRE_CHANGE
                            WorkoutRunner.Event.STEP_STARTED -> Signals.Kind.STEP_STARTED
                            WorkoutRunner.Event.FINISHED -> Signals.Kind.FINISHED
                        },
                    )
                }
            }
            while (true) {
                delay(1000 - System.currentTimeMillis() % 1000)
                WorkoutSession.tick()
            }
        }
    }

    /** Folgt der aktiven Route; ein Import oder Löschen während der Fahrt gilt sofort. */
    private fun startRoute() {
        routeJob?.cancel()
        routeJob = scope.launch {
            withContext(Dispatchers.IO) { RouteStore.load(this@RecordingService) }
            RouteStore.route.combine(RouteStore.turns) { r, t -> r to t }.collect { (r, t) ->
                routeGuide.setRoute(r)
                routeGuide.setTurns(t)
            }
        }
    }

    /**
     * Akkustand bei jeder Änderung ins Protokoll (AKK-5). Android schickt die Meldung auch bei
     * Spannungs- oder Temperaturänderung, geschrieben wird nur ein neuer Prozentwert oder Ladezustand.
     */
    private fun startBatteryLog() {
        var last: Pair<Int, Boolean>? = null
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (level < 0 || scale <= 0) return
                val percent = level * 100 / scale
                val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                if (last == percent to charging) return
                last = percent to charging
                try {
                    log?.append(BatteryReading(System.currentTimeMillis(), percent, charging))
                } catch (e: Exception) {
                    storageFailed("Akkustand nicht gespeichert", e)
                }
            }
        }
        // Die Meldung ist „sticky“: Der aktuelle Stand kommt sofort beim Anmelden.
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        batteryReceiver = receiver
    }

    private fun openLog(resume: Boolean): Boolean = try {
        val file = RideLogFile(this)
        val now = System.currentTimeMillis()
        val previous = if (resume && file.hasUnfinished()) file.read() else null
        // Eine neue Fahrt darf an keine alte angehängt werden: abgebrochene abschließen, beendete ablegen.
        if (previous == null) file.prepareNew()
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
            storageFailed("Ereignis nicht gespeichert", e)
        }
        computer.onEvent(event)
        _status.value = _status.value.copy(stats = computer.stats(event.timeMs))
    }

    private fun end() {
        stopSources()
        val stop = RideEvent.Stop(System.currentTimeMillis())
        val failed = log?.let { l -> runCatching { l.finish(stop) }.exceptionOrNull() }
        if (failed != null) Log.e(TAG, "Fahrt nicht abgelegt", failed)
        log = null
        computer.onEvent(stop)
        val error = if (failed != null) "Fahrt nicht vollständig gespeichert" else _status.value.storageError
        _status.value = _status.value.copy(running = false, storageError = error, stats = computer.stats(stop.timeMs), route = null, offRoute = false, nextTurn = null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopSources()
        // Ohne Stop beendet (z. B. vom System): Protokoll bleibt zum Fortsetzen liegen.
        log?.let { l -> runCatching { l.close() }.onFailure { Log.e(TAG, "Protokoll nicht geschlossen", it) } }
        log = null
        _status.value = _status.value.copy(running = false, route = null, offRoute = false, nextTurn = null)
        scope.cancel()
        signals.release()
        super.onDestroy()
    }

    private fun startSensors() {
        SensorStore.load(this)
        val known = SensorStore.sensors.value
        val conn = SensorConnections(this, sensorListener)
        sensors = conn
        // SRAM AXS nur mithören, auch ohne gekoppelte Sensoren (SEN-7).
        axsScanner = AxsScanner(this) { signals.play(Signals.Kind.LOW_BATTERY) }.also { it.start() }
        if (known.isEmpty()) return
        sensorJob = scope.launch {
            conn.connected.collect { set ->
                val links = known.groupBy { it.type }.mapValues { (_, list) -> list.any { it.address in set } }
                _status.value = _status.value.copy(sensorLinks = links)
            }
        }
        conn.start(known)
    }

    private fun stopSources() {
        batteryReceiver?.let { runCatching { unregisterReceiver(it) } }
        batteryReceiver = null
        sensorJob?.cancel()
        sensorJob = null
        sensors?.stop()
        sensors = null
        axsScanner?.stop()
        axsScanner = null
        listOf(heartRate, power, cadenceOwnSensor, cadencePowerMeter).forEach { it.clear() }
        leftBalance.clear()
        simulatorJob?.cancel()
        simulatorJob = null
        routeJob?.cancel()
        routeJob = null
        workoutJob?.cancel()
        workoutJob = null
        WorkoutSession.stop()
        routeGuide.setRoute(null)
        reroute.reset()
        getSystemService(LocationManager::class.java).removeUpdates(locationListener)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    /** Fehler beim Schreiben ins Protokoll: ins Log und sichtbar am Lenker (erster Fehler bleibt stehen). */
    private fun storageFailed(what: String, e: Exception) {
        Log.e(TAG, what, e)
        if (_status.value.storageError == null) {
            _status.value = _status.value.copy(storageError = "Speicherfehler: Aufzeichnung unvollständig")
        }
    }

    private fun onSample(sample: Sample) {
        try {
            log?.append(sample)
        } catch (e: Exception) {
            storageFailed("Datenpunkt nicht gespeichert", e)
        }
        computer.onSample(sample)
        val match = routeGuide.onSample(sample)
        val s = _status.value
        _status.value = s.copy(
            sampleCount = s.sampleCount + 1, last = sample, stats = computer.stats(sample.timeMs),
            route = match, offRoute = routeGuide.offRoute, nextTurn = routeGuide.nextTurn,
        )
        maybeReroute(sample)
    }

    /**
     * Neuberechnung nach Verlassen der Route (NAV-3): bei stehender Abweichungswarnung höchstens alle 30 s
     * eine BRouter-Anfrage (15 s Rechenzeit, M4). Die neue Route ersetzt die aktive; Fehler bleiben still,
     * die Warnung bleibt dann stehen und es wird nach der Wartezeit neu versucht.
     */
    private fun maybeReroute(sample: Sample) {
        val lat = sample.lat ?: return
        val lon = sample.lon ?: return
        val route = RouteStore.route.value ?: return
        if (!reroute.shouldRequest(routeGuide.offRoute, sample.timeMs)) return
        val plan = Reroute.plan(route, routeGuide.lastOnRouteAlongM, lat, lon)
        val oldTurns = RouteStore.turns.value
        scope.launch {
            val t0 = SystemClock.elapsedRealtime()
            try {
                val result = BRouterClient.route(
                    this@RecordingService,
                    BRouterRequest(plan.points, RoutingProfile.get(this@RecordingService).brouter, REROUTE_MAX_S),
                )
                val (newRoute, newTurns) = withContext(Dispatchers.Default) { Reroute.merge(route, oldTurns, plan, result) }
                // Nur wenn die alte Route noch aktiv ist (z. B. kein GPX-Import inzwischen); geprüft unter der Sperre.
                val replaced = withContext(Dispatchers.IO) { RouteStore.replace(this@RecordingService, newRoute, newTurns, onlyIfActive = route) }
                if (!replaced) return@launch
                val s = (SystemClock.elapsedRealtime() - t0) / 1000.0
                val how = if (plan.target == RerouteTarget.DIRECT) "direkt zum Ziel" else "zurück zur Route"
                Toast.makeText(this@RecordingService, String.format(Locale.GERMANY, "Neu berechnet in %.1f s, %s", s, how), Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.w(TAG, "Neuberechnung fehlgeschlagen", e)
            } finally {
                reroute.finished()
            }
        }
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
            // 4 Durchgänge der Beispielfahrt, gut 3 Stunden (Dauerlauf AP07).
            val ride = Simulator.generate(Simulator.repeated(4), startMs = System.currentTimeMillis())
            for (sample in ride.samples) {
                val wait = sample.timeMs - System.currentTimeMillis()
                if (wait > 0) delay(wait)
                // Echte Sensoren ersetzen die simulierten Werte (drinnen testbar).
                onSample(withSensors(sample, simulated = true))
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
