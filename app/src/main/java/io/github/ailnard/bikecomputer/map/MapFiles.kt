package io.github.ailnard.bikecomputer.map

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.ailnard.bikecomputer.core.PmTilesHeader
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Kartendateien auf dem Gerät (KAR-1). MapLibre liest PMTiles nur aus echten Dateien
 * (`pmtiles://file://…`), deshalb liegen alle Karten in `files/maps/`:
 * - `testkarte.pmtiles`: aus den Assets kopiert, gilt solange keine eigene Karte da ist.
 * - `karte-<Zeit>.pmtiles`: importierter Regionsauszug (`docs/karten.md`). Jeder Import
 *   bekommt einen neuen Namen, damit MapLibre nie eine Datei liest, die gerade ersetzt wird.
 * Der Stil kommt aus den Assets, sein Platzhalter KARTE wird durch den Dateipfad ersetzt.
 */
object MapFiles {
    private const val TEST_MAP_ASSET = "karte/testkarte.pmtiles"
    private const val STYLE_DARK = "karte/stil_dunkel.json"
    private const val STYLE_LIGHT = "karte/stil_hell.json"
    private const val PLACEHOLDER = "pmtiles://file://KARTE"
    private const val IMPORT_PREFIX = "karte-"

    data class MapFile(val file: File, val header: PmTilesHeader, val imported: Boolean)

    private fun dir(context: Context) = File(context.filesDir, "maps").apply { mkdirs() }

    private fun importedMaps(context: Context): List<File> =
        dir(context).listFiles { f -> f.name.startsWith(IMPORT_PREFIX) && f.name.endsWith(".pmtiles") }
            ?.sortedBy { it.name }.orEmpty()

    /** Aktive Karte: der neueste Import, sonst die Testkarte. Blockiert: nicht im Hauptthread aufrufen. */
    fun active(context: Context): MapFile {
        importedMaps(context).lastOrNull()?.let { f ->
            runCatching { return MapFile(f, readHeader(f), imported = true) }
        }
        val test = testMap(context)
        return MapFile(test, readHeader(test), imported = false)
    }

    private fun testMap(context: Context): File {
        val target = File(dir(context), "testkarte.pmtiles")
        val assetSize = context.assets.openFd(TEST_MAP_ASSET).use { it.length }
        if (target.length() != assetSize) {
            val tmp = File(target.path + ".tmp")
            context.assets.open(TEST_MAP_ASSET).use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(target)) throw IOException("Testkarte konnte nicht gespeichert werden")
        }
        return target
    }

    private fun readHeader(file: File): PmTilesHeader {
        val bytes = file.inputStream().use { readHead(it) }
        PmTilesHeader.problem(bytes, file.length())?.let { throw IOException(it) }
        return PmTilesHeader.parse(bytes)
    }

    /**
     * Kopiert eine gewählte Datei als neue Karte und löscht ältere Importe.
     * [onProgress] bekommt den Anteil 0..1 (oder null, wenn die Größe unbekannt ist).
     * Wirft [IOException] mit deutscher Meldung, wenn die Datei nicht passt.
     * Blockiert: nicht im Hauptthread aufrufen.
     */
    fun import(context: Context, uri: Uri, onProgress: (Float?) -> Unit) {
        val resolver = context.contentResolver
        val head = resolver.openInputStream(uri)?.use { readHead(it) }
            ?: throw IOException("Datei lässt sich nicht öffnen")
        // Schnelle Prüfung vor dem langen Kopieren; die Länge prüft erst der Abschluss.
        PmTilesHeader.problem(head, Long.MAX_VALUE)?.let { throw IOException(it) }
        val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
        if (size != null && size > dir(context).usableSpace - FREE_RESERVE) {
            throw IOException("Zu wenig Speicher frei (${size / 1_000_000} MB nötig)")
        }
        val target = File(dir(context), "$IMPORT_PREFIX${System.currentTimeMillis()}.pmtiles")
        val tmp = File(target.path + ".tmp")
        try {
            resolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 20)
                    var copied = 0L
                    var lastReport = -1
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        copied += n
                        val percent = if (size != null && size > 0) (copied * 100 / size).toInt() else -1
                        if (percent != lastReport) { lastReport = percent; onProgress(if (percent < 0) null else percent / 100f) }
                    }
                    output.fd.sync()
                }
            } ?: throw IOException("Datei lässt sich nicht öffnen")
            readHeader(tmp) // vollständig kopiert?
            if (!tmp.renameTo(target)) throw IOException("Karte konnte nicht gespeichert werden")
        } finally {
            tmp.delete()
        }
        importedMaps(context).filter { it != target }.forEach { it.delete() }
    }

    /** Löscht alle importierten Karten; danach gilt wieder die Testkarte. */
    fun removeImported(context: Context) {
        importedMaps(context).forEach { it.delete() }
    }

    /** Stil für [map], dunkel oder hell (Sonnendesign, KAR-2). */
    fun styleJson(context: Context, map: File, light: Boolean): String {
        val style = context.assets.open(if (light) STYLE_LIGHT else STYLE_DARK).bufferedReader().use { it.readText() }
        check(PLACEHOLDER in style) { "Platzhalter fehlt im Kartenstil" }
        return style.replace(PLACEHOLDER, "pmtiles://file://" + map.absolutePath)
    }

    /** Die ersten Bytes für den Kopf (InputStream.readNBytes gibt es erst ab API 33). */
    private fun readHead(input: InputStream): ByteArray {
        val bytes = ByteArray(PmTilesHeader.LENGTH)
        var n = 0
        while (n < bytes.size) {
            val r = input.read(bytes, n, bytes.size - n)
            if (r < 0) break
            n += r
        }
        return bytes.copyOf(n)
    }

    /** Platz, der nach dem Import mindestens frei bleiben soll (Fahrten, System). */
    private const val FREE_RESERVE = 500_000_000L
}
