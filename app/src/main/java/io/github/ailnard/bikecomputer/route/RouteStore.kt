package io.github.ailnard.bikecomputer.route

import android.content.Context
import android.net.Uri
import io.github.ailnard.bikecomputer.core.GpxException
import io.github.ailnard.bikecomputer.core.GpxParser
import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.core.GpxWriter
import io.github.ailnard.bikecomputer.core.TurnInstruction
import io.github.ailnard.bikecomputer.core.TurnInstructions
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

    /** Abbiegehinweise zur Route (AP13.2), `core/TurnInstructions.write`. */
    private const val TURNS_FILE = "route.turns"

    /** Größer ist kein Radtrack mehr, sondern ein Versehen (z. B. eine Kartendatei). */
    private const val MAX_BYTES = 50L * 1024 * 1024

    private val _route = MutableStateFlow<GpxRoute?>(null)
    val route: StateFlow<GpxRoute?> = _route

    /** Hinweise zur aktiven Route; leer, solange die Route keine hat (z. B. GPX vor AP13.3). */
    private val _turns = MutableStateFlow<List<TurnInstruction>>(emptyList())
    val turns: StateFlow<List<TurnInstruction>> = _turns

    @Volatile private var loaded = false

    private fun dir(context: Context) = File(context.filesDir, "routes").apply { mkdirs() }

    /** Lädt die gespeicherte Route einmal pro Prozess. Eine kaputte Datei wird verworfen. */
    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val file = File(dir(context), FILE)
            if (file.exists()) {
                val route = runCatching { file.inputStream().use { GpxParser.parse(it) } }
                    .onFailure { file.delete() }
                    .getOrNull()
                val turnsFile = File(dir(context), TURNS_FILE)
                _turns.value = route?.let { r ->
                    runCatching { TurnInstructions.read(r, turnsFile.readText()) }.getOrNull()
                }.orEmpty()
                _route.value = route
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
        // Eigene Temp-Datei je Vorgang: Import und Neuberechnung können gleichzeitig laufen.
        val temp = File.createTempFile("import", ".tmp", dir)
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
            synchronized(this) {
                File(dir, TURNS_FILE).delete()
                if (!temp.renameTo(File(dir, FILE))) throw IOException("Route konnte nicht gespeichert werden")
                loaded = true
                _turns.value = emptyList()
                _route.value = route
            }
            return route
        } finally {
            temp.delete()
        }
    }

    /**
     * Macht eine berechnete Route (z. B. von BRouter) mit ihren Hinweisen zur aktiven Route. Wirft [IOException].
     * Mit [onlyIfActive] nur, wenn diese Route noch aktiv ist (Neuberechnung); sonst Rückgabe `false`.
     * Prüfung und Austausch geschehen unter derselben Sperre wie der Import.
     */
    fun replace(context: Context, route: GpxRoute, turns: List<TurnInstruction>, onlyIfActive: GpxRoute? = null): Boolean {
        val dir = dir(context)
        val temp = File.createTempFile("route", ".tmp", dir)
        try {
            temp.writeText(GpxWriter.write(route))
            synchronized(this) {
                if (onlyIfActive != null && _route.value !== onlyIfActive) return false
                File(dir, TURNS_FILE).delete()
                if (!temp.renameTo(File(dir, FILE))) throw IOException("Route konnte nicht gespeichert werden")
                File(dir, TURNS_FILE).writeText(TurnInstructions.write(route, turns))
                loaded = true
                _turns.value = turns
                _route.value = route
            }
            return true
        } finally {
            temp.delete()
        }
    }

    /**
     * Speichert die Hinweise zur Route, wenn [route] noch die aktive ist (die Berechnung dauert).
     * Gibt `false` zurück, wenn inzwischen eine andere Route aktiv ist. Wirft [IOException].
     */
    fun setTurns(context: Context, route: GpxRoute, turns: List<TurnInstruction>): Boolean = synchronized(this) {
        if (_route.value !== route) return false
        File(dir(context), TURNS_FILE).writeText(TurnInstructions.write(route, turns))
        _turns.value = turns
        true
    }

    fun remove(context: Context) = synchronized(this) {
        File(dir(context), FILE).delete()
        File(dir(context), TURNS_FILE).delete()
        loaded = true
        _turns.value = emptyList()
        _route.value = null
    }
}
