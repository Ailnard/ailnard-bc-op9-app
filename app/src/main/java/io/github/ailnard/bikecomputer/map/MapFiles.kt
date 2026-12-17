package io.github.ailnard.bikecomputer.map

import android.content.Context
import java.io.File

/**
 * Kartendateien auf dem Gerät (KAR-1). MapLibre liest PMTiles nur aus echten Dateien
 * (`pmtiles://file://…`), deshalb wird die Testkarte aus den Assets einmal nach
 * `files/maps/` kopiert. Der Stil kommt aus den Assets, sein Platzhalter KARTE wird
 * durch den Dateipfad ersetzt.
 */
object MapFiles {
    private const val TEST_MAP_ASSET = "karte/testkarte.pmtiles"
    private const val STYLE_ASSET = "karte/stil_dunkel.json"
    private const val PLACEHOLDER = "pmtiles://file://KARTE"

    /** Mitte der Testkarte (Florenz, Altstadt). */
    const val TEST_LAT = 43.7695
    const val TEST_LON = 11.2555

    /** Kopiert die Testkarte, falls sie fehlt oder eine andere Größe hat. Blockiert: nicht im Hauptthread aufrufen. */
    fun testMap(context: Context): File {
        val target = File(context.filesDir, "maps/testkarte.pmtiles")
        val assetSize = context.assets.openFd(TEST_MAP_ASSET).use { it.length }
        if (target.length() != assetSize) {
            target.parentFile?.mkdirs()
            val tmp = File(target.path + ".tmp")
            context.assets.open(TEST_MAP_ASSET).use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(target)) error("Testkarte konnte nicht gespeichert werden")
        }
        return target
    }

    fun styleJson(context: Context, map: File): String {
        val style = context.assets.open(STYLE_ASSET).bufferedReader().use { it.readText() }
        check(PLACEHOLDER in style) { "Platzhalter fehlt im Kartenstil" }
        return style.replace(PLACEHOLDER, "pmtiles://file://" + map.absolutePath)
    }
}
