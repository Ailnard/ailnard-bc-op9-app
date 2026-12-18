package io.github.ailnard.bikecomputer.training

import android.content.Context
import android.net.Uri
import io.github.ailnard.bikecomputer.core.Workout
import io.github.ailnard.bikecomputer.core.ZwoParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

/**
 * Die importierte Trainingseinheit (TRN-1), höchstens eine, als `files/workouts/workout.zwo`.
 * Dateizugriffe im Hintergrund aufrufen.
 */
object WorkoutStore {
    private const val FILE = "workout.zwo"
    private const val MAX_BYTES = 5L * 1024 * 1024

    private val _workout = MutableStateFlow<Workout?>(null)
    val workout: StateFlow<Workout?> = _workout

    @Volatile private var loaded = false

    private fun file(context: Context) = File(File(context.filesDir, "workouts").apply { mkdirs() }, FILE)

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val f = file(context)
            if (f.exists()) {
                _workout.value = runCatching { f.inputStream().use { ZwoParser.parse(it) } }.onFailure { f.delete() }.getOrNull()
            }
            loaded = true
        }
    }

    /** Liest, prüft und speichert die ZWO-Datei hinter [uri]. Wirft mit deutscher Meldung; die alte Einheit bleibt dann. */
    fun import(context: Context, uri: Uri): Workout {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_BYTES) throw IOException("Datei ist zu groß für eine ZWO-Einheit")
            }
            out.toByteArray()
        } ?: throw IOException("Datei lässt sich nicht öffnen")
        val workout = ZwoParser.parse(ByteArrayInputStream(bytes))
        val f = file(context)
        val tmp = File(f.parentFile, "import.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) {
            tmp.delete()
            throw IOException("Einheit konnte nicht gespeichert werden")
        }
        loaded = true
        _workout.value = workout
        return workout
    }

    fun remove(context: Context) {
        file(context).delete()
        loaded = true
        _workout.value = null
    }
}
