package io.github.ailnard.bikecomputer.core

/**
 * Was der Fahrer an den Datenseiten einstellt (ANZ-1, ANZ-6).
 * [ftp] und [maxHeartRate] sind `null`, solange nichts eingetragen ist; dann gibt es keine Zonen.
 */
data class DisplaySettings(
    val pages: List<List<DataField>> = DEFAULT_PAGES,
    val ftp: Int? = null,
    val maxHeartRate: Int? = null,
    val powerBounds: List<Double> = ZoneModel.POWER_BOUNDS,
    val heartRateBounds: List<Double> = ZoneModel.HEART_RATE_BOUNDS,
    /** Helles Sonnendesign statt Schwarz (ANZ-3). */
    val sunDesign: Boolean = false,
    /** Felder der Sparansicht, 2 bis 3 (AKK-2). */
    val saverFields: List<DataField> = DEFAULT_SAVER_FIELDS,
    /** Abdunkeln nach so vielen Sekunden ohne Ereignis, 0 = nie (AKK-3). */
    val dimAfterS: Int = 8,
    /** Karte nach Norden statt in Fahrtrichtung (KAR-2). */
    val mapNorthUp: Boolean = false,
    /** Felder unter der Karte auf der Kartenseite, genau [MAP_FIELD_COUNT] (3 Zeilen × 2). */
    val mapFields: List<DataField> = DEFAULT_MAP_FIELDS,
) {
    val powerZones: ZoneModel? get() = ftp?.let { ZoneModel(it, powerBounds) }
    val heartRateZones: ZoneModel? get() = maxHeartRate?.let { ZoneModel(it, heartRateBounds) }

    /** Zeilenformat `schlüssel=wert`, robust gegen fehlende oder unbekannte Einträge. */
    fun encode(): String = buildString {
        ftp?.let { appendLine("ftp=$it") }
        maxHeartRate?.let { appendLine("maxhr=$it") }
        appendLine("powerzones=" + powerBounds.joinToString(",") { fmt(it) })
        appendLine("hrzones=" + heartRateBounds.joinToString(",") { fmt(it) })
        if (sunDesign) appendLine("sun=1")
        appendLine("saver=" + saverFields.joinToString(",") { it.name })
        appendLine("dim=$dimAfterS")
        if (mapNorthUp) appendLine("mapnorth=1")
        appendLine("mapfields=" + mapFields.joinToString(",") { it.name })
        for (p in pages) appendLine("page=" + p.joinToString(",") { it.name })
    }

    companion object {
        const val MAX_FIELDS = 8
        const val MAX_PAGES = 10
        val FTP_RANGE = 50..600
        val MAX_HR_RANGE = 100..230
        val SAVER_FIELD_COUNT = 2..3
        val DIM_RANGE = 0..120

        const val MAP_FIELD_COUNT = 6
        val DEFAULT_MAP_FIELDS = listOf(
            DataField.SPEED, DataField.POWER_3S,
            DataField.HEART_RATE, DataField.CADENCE,
            DataField.DISTANCE, DataField.MOVING_TIME,
        )

        val DEFAULT_SAVER_FIELDS = listOf(DataField.POWER_3S, DataField.HEART_RATE, DataField.SPEED)

        val DEFAULT_PAGES: List<List<DataField>> = listOf(
            listOf(DataField.POWER_3S, DataField.HEART_RATE, DataField.SPEED, DataField.CADENCE),
            listOf(
                DataField.SPEED, DataField.AVG_SPEED, DataField.DISTANCE,
                DataField.MOVING_TIME, DataField.CLOCK, DataField.ASCENT,
            ),
            listOf(
                DataField.POWER, DataField.POWER_10S, DataField.POWER_30S, DataField.AVG_POWER,
                DataField.LAP_POWER, DataField.NORMALIZED_POWER, DataField.POWER_ZONE, DataField.BALANCE,
            ),
            listOf(
                DataField.HEART_RATE, DataField.HEART_RATE_ZONE, DataField.ALTITUDE,
                DataField.GRADE, DataField.PHONE_BATTERY, DataField.CLOCK,
            ),
        )

        private fun fmt(d: Double) = if (d == Math.floor(d)) d.toLong().toString() else d.toString()

        /** Liest [encode]. Ungültiges wird übergangen und durch die Vorgabe ersetzt. */
        fun decode(text: String): DisplaySettings {
            var s = DisplaySettings(pages = emptyList())
            val pages = mutableListOf<List<DataField>>()
            for (line in text.lines()) {
                val (key, value) = line.split('=', limit = 2).takeIf { it.size == 2 } ?: continue
                when (key.trim()) {
                    "ftp" -> s = s.copy(ftp = value.trim().toIntOrNull()?.takeIf { it in FTP_RANGE })
                    "maxhr" -> s = s.copy(maxHeartRate = value.trim().toIntOrNull()?.takeIf { it in MAX_HR_RANGE })
                    "powerzones" -> parseBounds(value, ZoneModel.POWER_BOUNDS.size)?.let { s = s.copy(powerBounds = it) }
                    "hrzones" -> parseBounds(value, ZoneModel.HEART_RATE_BOUNDS.size)?.let { s = s.copy(heartRateBounds = it) }
                    "sun" -> s = s.copy(sunDesign = value.trim() == "1")
                    "page" -> parsePage(value)?.let { if (pages.size < MAX_PAGES) pages += it }
                    "saver" -> parsePage(value)?.takeIf { it.size in SAVER_FIELD_COUNT }?.let { s = s.copy(saverFields = it) }
                    "mapfields" -> parsePage(value)?.takeIf { it.size == MAP_FIELD_COUNT }?.let { s = s.copy(mapFields = it) }
                    "mapnorth" -> s = s.copy(mapNorthUp = value.trim() == "1")
                    "dim" -> value.trim().toIntOrNull()?.takeIf { it in DIM_RANGE }?.let { s = s.copy(dimAfterS = it) }
                }
            }
            return s.copy(pages = pages.ifEmpty { DEFAULT_PAGES })
        }

        private fun parsePage(value: String): List<DataField>? =
            value.split(',').mapNotNull { n -> DataField.entries.firstOrNull { it.name == n.trim() } }
                .take(MAX_FIELDS).ifEmpty { null }

        /**
         * Zonengrenzen in %, z. B. „55, 75, 90“. Genau [count] Werte, aufsteigend, zwischen 1 und 300.
         * Komma oder Semikolon trennen; `null`, wenn ungültig.
         */
        fun parseBounds(text: String, count: Int): List<Double>? {
            val values = text.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                .map { it.toDoubleOrNull() ?: return null }
            if (values.size != count) return null
            if (values.any { it < 1 || it > 300 }) return null
            if (!values.zipWithNext().all { (a, b) -> a < b }) return null
            return values
        }
    }
}
