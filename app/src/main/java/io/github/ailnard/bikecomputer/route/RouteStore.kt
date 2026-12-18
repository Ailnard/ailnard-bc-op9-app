package io.github.ailnard.bikecomputer.route

import android.content.Context
import android.net.Uri
import io.github.ailnard.bikecomputer.core.GpxException
import io.github.ailnard.bikecomputer.core.GpxParser
import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.core.GpxWriter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException

/**
 * Die aktive Route (KAR-3). Es gibt höchstens eine; ein neuer Import ersetzt sie.
 * Gespeichert als `files/routes/route.gpx`, damit sie einen Neustart der App übersteht.
 * Alle Funktionen mit Dateizugriff im Hintergrund aufrufen.
 */
object RouteStore {
    private const val FILE = "route.gpx"

    /** Größer ist kein Radtrack mehr, sondern ein Versehen (z. B. eine Kartendatei). */
    private const val MAX_BYTES = 50L * 1024 * 1024

    private val _route = MutableStateFlow<GpxRoute?>(null)
    val route: StateFlow<GpxRoute?> = _route

    @Volatile private var loaded = false

    private fun dir(context: Context) = File(context.filesDir, "routes").apply { mkdirs() }

    /** Lädt die gespeicherte Route einmal pro Prozess. Eine kaputte Datei wird verworfen. */
    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val file = File(dir(context), FILE)
            if (file.exists()) {
                _route.value = runCatching { file.inputStream().use { GpxParser.parse(it) } }
                    .onFailure { file.delete() }
                    .getOrNull()
            }
            loaded = true
        }
    }

    /**
     * Kopiert die GPX-Datei hinter [uri], prüft sie und macht sie zur aktiven Route.
     * Wirft [GpxException] oder [IOException] mit deutscher Meldung; die alte Route bleibt dann.
     */
    fun import(context: Context, uri: Uri): GpxRoute {
        val dir = dir(context)
        val temp = File(dir, "import.tmp")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Datei lässt sich nicht öffnen")
            input.use { inp ->
                temp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) throw IOException("Datei ist zu groß für eine GPX-Route")
                        out.write(buf, 0, n)
                    }
                }
            }
            val route = temp.inputStream().use { GpxParser.parse(it) }
            if (!temp.renameTo(File(dir, FILE))) throw IOException("Route konnte nicht gespeichert werden")
            loaded = true
            _route.value = route
            return route
        } finally {
            temp.delete()
        }
    }

    /** Macht eine berechnete Route (z. B. von BRouter) zur aktiven Route. Wirft [IOException]. */
    fun replace(context: Context, route: GpxRoute) {
        val dir = dir(context)
        val temp = File(dir, "import.tmp")
        try {
            temp.writeText(GpxWriter.write(route))
            if (!temp.renameTo(File(dir, FILE))) throw IOException("Route konnte nicht gespeichert werden")
            loaded = true
            _route.value = route
        } finally {
            temp.delete()
        }
    }

    fun remove(context: Context) {
        File(dir(context), FILE).delete()
        loaded = true
        _route.value = null
    }
}
