package io.github.ailnard.bikecomputer.core

/**
 * Kopf einer PMTiles-Datei, Version 3 (127 Bytes, Little Endian), Aufbau wie in
 * github.com/protomaps/PMTiles/blob/main/spec/v3/spec.md. Dient zur Prüfung einer
 * importierten Karte (AP08.2) und liefert Ausschnitt und Mitte für die Kamera.
 */
data class PmTilesHeader(
    val tileType: Int,
    val minZoom: Int,
    val maxZoom: Int,
    val minLon: Double,
    val minLat: Double,
    val maxLon: Double,
    val maxLat: Double,
    val centerZoom: Int,
    val centerLon: Double,
    val centerLat: Double,
    /** Ende der Kacheldaten. Ist die Datei kürzer, wurde sie nicht vollständig kopiert. */
    val tileDataEnd: Long,
) {
    val isVector: Boolean get() = tileType == TILE_TYPE_MVT

    companion object {
        const val LENGTH = 127
        const val TILE_TYPE_MVT = 1
        private val MAGIC = "PMTiles".toByteArray(Charsets.US_ASCII)

        /** Liest den Kopf. Wirft [IllegalArgumentException] mit deutscher Meldung, wenn es keine PMTiles-v3-Datei ist. */
        fun parse(bytes: ByteArray): PmTilesHeader {
            require(bytes.size >= LENGTH && bytes.copyOfRange(0, 7).contentEquals(MAGIC)) { "Keine PMTiles-Datei" }
            require(bytes[7].toInt() == 3) { "PMTiles-Version ${bytes[7].toInt() and 0xff} wird nicht unterstützt (nur 3)" }
            fun u8(i: Int) = bytes[i].toInt() and 0xff
            fun i32(i: Int) = (0..3).fold(0) { acc, k -> acc or (u8(i + k) shl (8 * k)) }
            fun i64(i: Int) = (0..7).fold(0L) { acc, k -> acc or (u8(i + k).toLong() shl (8 * k)) }
            fun deg(i: Int) = i32(i) / 1e7
            return PmTilesHeader(
                tileType = u8(99),
                minZoom = u8(100),
                maxZoom = u8(101),
                minLon = deg(102),
                minLat = deg(106),
                maxLon = deg(110),
                maxLat = deg(114),
                centerZoom = u8(118),
                centerLon = deg(119),
                centerLat = deg(123),
                tileDataEnd = i64(56) + i64(64),
            )
        }

        /**
         * Prüft eine Karte für die App: PMTiles v3, Vektorkacheln, vollständig.
         * Liefert null, wenn alles passt, sonst den Grund.
         */
        fun problem(header: ByteArray, fileLength: Long): String? {
            val h = try { parse(header) } catch (e: IllegalArgumentException) { return e.message }
            if (!h.isVector) return "Keine Vektorkarte (Kacheltyp ${h.tileType})"
            if (fileLength < h.tileDataEnd) return "Datei unvollständig ($fileLength von ${h.tileDataEnd} Bytes)"
            return null
        }
    }
}
