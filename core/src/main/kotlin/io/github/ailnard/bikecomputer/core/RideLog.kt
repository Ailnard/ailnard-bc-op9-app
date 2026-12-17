package io.github.ailnard.bikecomputer.core

/**
 * Zeilenformat des anhängenden Fahrtprotokolls (REC-4, Lastenheft Kapitel 5).
 *
 * Jede Zeile steht für sich, damit ein Absturz höchstens die letzte, halb
 * geschriebene Zeile beschädigt:
 * ```
 * V;1
 * S;<timeMs>;<lat>;<lon>;<gpsAccuracyM>;<speedMps>;<gpsAltitudeM>;<baroAltitudeM>;<heartRate>;<power>;<cadence>;<leftBalancePercent>
 * E;<timeMs>;START|PAUSE|RESUME|LAP|STOP
 * B;<timeMs>;<akkuProzent>;<lädt 0|1>
 * ```
 * Fehlende Werte sind leere Felder (nie 0). Zeilen ohne das letzte Feld
 * (Protokolle vor AP04) werden weiter gelesen. Zahlen ohne Gebietsschema („.“ als Dezimalzeichen).
 */
object RideLog {
    const val HEADER = "V;1"

    fun encode(sample: Sample): String = listOf(
        "S", sample.timeMs, sample.lat, sample.lon, sample.gpsAccuracyM, sample.speedMps,
        sample.gpsAltitudeM, sample.baroAltitudeM, sample.heartRate, sample.power, sample.cadence,
        sample.leftBalancePercent,
    ).joinToString(";") { it?.toString() ?: "" }

    fun encode(event: RideEvent): String {
        val name = when (event) {
            is RideEvent.Start -> "START"
            is RideEvent.Pause -> "PAUSE"
            is RideEvent.Resume -> "RESUME"
            is RideEvent.Lap -> "LAP"
            is RideEvent.Stop -> "STOP"
        }
        return "E;${event.timeMs};$name"
    }

    fun encode(b: BatteryReading): String = "B;${b.timeMs};${b.percent};${if (b.charging) 1 else 0}"

    /** Eine Zeile lesen: [Sample], [RideEvent], [BatteryReading] oder `null` für Kopfzeile und beschädigte Zeilen. */
    fun decode(line: String): Any? {
        val f = line.trimEnd('\r').split(';')
        return when (f[0]) {
            "S" -> decodeSample(f)
            "E" -> decodeEvent(f)
            "B" -> decodeBattery(f)
            else -> null
        }
    }

    private fun decodeSample(f: List<String>): Sample? {
        if (f.size != 11 && f.size != 12) return null
        val time = f[1].toLongOrNull() ?: return null
        // Ein Feld, das nicht leer, aber unlesbar ist, macht die Zeile ungültig (abgeschnitten).
        fun d(i: Int): Result<Double?> = if (f[i].isEmpty()) Result.success(null)
            else f[i].toDoubleOrNull()?.let { Result.success(it) } ?: Result.failure(IllegalArgumentException())
        fun n(i: Int): Result<Int?> = if (f[i].isEmpty()) Result.success(null)
            else f[i].toIntOrNull()?.let { Result.success(it) } ?: Result.failure(IllegalArgumentException())
        return runCatching {
            Sample(
                timeMs = time,
                lat = d(2).getOrThrow(), lon = d(3).getOrThrow(),
                gpsAccuracyM = d(4).getOrThrow(), speedMps = d(5).getOrThrow(),
                gpsAltitudeM = d(6).getOrThrow(), baroAltitudeM = d(7).getOrThrow(),
                heartRate = n(8).getOrThrow(), power = n(9).getOrThrow(), cadence = n(10).getOrThrow(),
                leftBalancePercent = if (f.size == 12) d(11).getOrThrow() else null,
            )
        }.getOrNull()
    }

    private fun decodeBattery(f: List<String>): BatteryReading? {
        if (f.size != 4) return null
        val t = f[1].toLongOrNull() ?: return null
        val p = f[2].toIntOrNull()?.takeIf { it in 0..100 } ?: return null
        val c = when (f[3]) { "0" -> false; "1" -> true; else -> return null }
        return BatteryReading(t, p, c)
    }

    private fun decodeEvent(f: List<String>): RideEvent? {
        if (f.size != 3) return null
        val t = f[1].toLongOrNull() ?: return null
        return when (f[2]) {
            "START" -> RideEvent.Start(t)
            "PAUSE" -> RideEvent.Pause(t)
            "RESUME" -> RideEvent.Resume(t)
            "LAP" -> RideEvent.Lap(t)
            "STOP" -> RideEvent.Stop(t)
            else -> null
        }
    }

    /** Ganzes Protokoll in eine Fahrt zurückverwandeln. Beschädigte Zeilen werden übersprungen. */
    fun read(lines: Sequence<String>): Ride {
        val samples = mutableListOf<Sample>()
        val events = mutableListOf<RideEvent>()
        val battery = mutableListOf<BatteryReading>()
        for (line in lines) {
            when (val item = decode(line)) {
                is Sample -> samples += item
                is RideEvent -> events += item
                is BatteryReading -> battery += item
            }
        }
        return Ride(samples, events, battery)
    }

    /** Eine Fahrt, die gestartet, aber nicht beendet wurde, kann fortgesetzt werden. */
    fun isUnfinished(ride: Ride): Boolean = ride.startMs != null && ride.endMs == null

    /**
     * Ereignisse beim Fortsetzen einer abgebrochenen Fahrt: Die Lücke zwischen
     * letztem Eintrag und [nowMs] wird zur Pause, damit sie nicht als Fahrzeit zählt.
     * War die Fahrt schon pausiert, bleibt sie es (keine Ereignisse).
     */
    fun resumeEvents(ride: Ride, nowMs: Long): List<RideEvent> {
        val lastPauseState = ride.events.lastOrNull { it is RideEvent.Pause || it is RideEvent.Resume }
        if (lastPauseState is RideEvent.Pause) return emptyList()
        val lastMs = closingStop(ride).timeMs
        return listOf(RideEvent.Pause(lastMs), RideEvent.Resume(maxOf(nowMs, lastMs)))
    }

    /**
     * Abschluss einer abgebrochenen Fahrt: Stop zum Zeitpunkt des letzten
     * Eintrags, damit keine Fahrzeit für die Zeit nach dem Abbruch entsteht.
     */
    fun closingStop(ride: Ride): RideEvent.Stop {
        val last = maxOf(ride.samples.lastOrNull()?.timeMs ?: Long.MIN_VALUE, ride.events.lastOrNull()?.timeMs ?: Long.MIN_VALUE)
        // Akkueinträge zählen nicht: Sie kommen auch, wenn sonst nichts mehr aufgezeichnet wird.
        return RideEvent.Stop(last)
    }
}
