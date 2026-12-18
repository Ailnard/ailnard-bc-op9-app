package io.github.ailnard.bikecomputer.training

import android.content.Context
import android.net.Uri
import io.github.ailnard.bikecomputer.core.Workout
import io.github.ailnard.bikecomputer.core.WorkoutDraft
import io.github.ailnard.bikecomputer.core.WorkoutException
import io.github.ailnard.bikecomputer.core.ZwoParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

/** Eine gespeicherte Einheit; [id] ist der Dateiname ohne `.zwo`. */
data class StoredWorkout(val id: String, val workout: Workout) {
    val name: String get() = workout.name ?: "Einheit ohne Namen"
}

/**
 * Die Trainingseinheiten (TRN-1, TRN-6), je eine Datei `files/workouts/<id>.zwo`. Importierte
 * Dateien werden unverändert abgelegt, eigene und geänderte schreibt [WorkoutDraft.toZwo].
 * Die eine Einheit aus AP11 (`workout.zwo`) gehört einfach mit dazu.
 * Dateizugriffe im Hintergrund aufrufen.
 */
object WorkoutStore {
    private const val EXT = ".zwo"
    private const val MAX_BYTES = 5L * 1024 * 1024

    private val _workouts = MutableStateFlow<List<StoredWorkout>>(emptyList())
    /** Nach Namen sortiert. */
    val workouts: StateFlow<List<StoredWorkout>> = _workouts

    @Volatile private var loaded = false

    private fun dir(context: Context) = File(context.filesDir, "workouts").apply { mkdirs() }

    private fun file(context: Context, id: String) = File(dir(context), id + EXT)

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            // Unlesbare Dateien bleiben liegen, werden aber nicht angezeigt.
            _workouts.value = sorted(dir(context).listFiles { f -> f.name.endsWith(EXT) }.orEmpty().mapNotNull { f ->
                runCatching { StoredWorkout(f.name.removeSuffix(EXT), f.inputStream().use { ZwoParser.parse(it) }) }.getOrNull()
            })
            loaded = true
        }
    }

    fun get(id: String): StoredWorkout? = _workouts.value.firstOrNull { it.id == id }

    /** Liest, prüft und speichert die ZWO-Datei hinter [uri] als neue Einheit. Wirft mit deutscher Meldung. */
    fun import(context: Context, uri: Uri): StoredWorkout {
        load(context)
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
        return put(context, newId(context), bytes, workout)
    }

    /** Speichert eine Einheit aus dem Editor; [id] `null` legt eine neue an. */
    fun save(context: Context, id: String?, draft: WorkoutDraft): StoredWorkout {
        load(context)
        draft.validate()?.let { throw WorkoutException(it) }
        return put(context, id ?: newId(context), draft.toZwo().toByteArray(Charsets.UTF_8), draft.toWorkout())
    }

    /** Legt eine Kopie mit dem Namen „… (Kopie)“ an. */
    fun copy(context: Context, id: String): StoredWorkout {
        val src = get(id) ?: throw IOException("Einheit nicht gefunden")
        val draft = WorkoutDraft.from(src.workout)
        val name = (src.name + " (Kopie)").take(WorkoutDraft.MAX_NAME)
        return save(context, null, draft.copy(name = name))
    }

    fun remove(context: Context, id: String) {
        file(context, id).delete()
        _workouts.value = _workouts.value.filter { it.id != id }
    }

    private fun put(context: Context, id: String, bytes: ByteArray, workout: Workout): StoredWorkout {
        val f = file(context, id)
        val tmp = File(f.parentFile, "$id.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) {
            tmp.delete()
            throw IOException("Einheit konnte nicht gespeichert werden")
        }
        val stored = StoredWorkout(id, workout)
        synchronized(this) { _workouts.value = sorted(_workouts.value.filter { it.id != id } + stored) }
        return stored
    }

    @Synchronized
    private fun newId(context: Context): String {
        var t = System.currentTimeMillis()
        while (file(context, "w$t").exists()) t++
        return "w$t"
    }

    private fun sorted(list: List<StoredWorkout>) = list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}
