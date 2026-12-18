package io.github.ailnard.bikecomputer.core

import io.github.ailnard.bikecomputer.core.WorkoutStep.Kind
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Eingabefelder des Trainingseditors (TRN-6) als Text, damit halbe Eingaben beim Tippen stehen
 * bleiben dürfen. [WorkoutForm.toDraft] prüft beim Speichern alles und meldet Fehler auf Deutsch.
 */
enum class TargetType(val label: String) { FTP("% FTP"), WATTS("Watt"), HEART_RATE("Puls"), NONE("frei") }

data class IntervalForm(
    val kind: Kind,
    /** „m:ss“, „h:mm:ss“ oder ganze Minuten. */
    val duration: String,
    val type: TargetType,
    /** % FTP, Watt oder untere Pulsgrenze. */
    val from: String,
    /** Endwert einer Rampe in % FTP oder obere Pulsgrenze. */
    val to: String = "",
    val cadence: Int? = null,
) {
    /** Nur einzelne Intervalle dieser Arten dürfen eine Rampe sein (wie in ZWO). */
    val rampAllowed: Boolean get() = kind == Kind.WARMUP || kind == Kind.RAMP || kind == Kind.COOLDOWN

    /** Frei und Maximal haben kein Ziel. */
    val targetAllowed: Boolean get() = kind != Kind.FREE && kind != Kind.MAX

    /** Art wechseln; Frei und Maximal verlieren dabei das Ziel. */
    fun withKind(k: Kind): IntervalForm {
        val c = copy(kind = k)
        return if (!c.targetAllowed) c.copy(type = TargetType.NONE) else c
    }
}

/** Ein Baustein: einzelnes Intervall ([on]) oder [count] Wiederholungen aus [on] und [off]. */
data class BlockForm(
    /** Fester Schlüssel für die Liste in der Oberfläche. */
    val key: Long,
    val repeat: Boolean,
    val count: String,
    val on: IntervalForm,
    val off: IntervalForm?,
)

data class WorkoutForm(val name: String, val description: String?, val blocks: List<BlockForm>) {

    val nextKey: Long get() = (blocks.maxOfOrNull { it.key } ?: 0) + 1

    fun addInterval() = copy(blocks = blocks + BlockForm(nextKey, false, "", IntervalForm(Kind.STEADY, "5:00", TargetType.FTP, "75"), null))

    fun addRepeat() = copy(blocks = blocks + BlockForm(nextKey, true, "4",
        IntervalForm(Kind.ON, "1:00", TargetType.FTP, "110"), IntervalForm(Kind.OFF, "1:00", TargetType.FTP, "50")))

    fun update(key: Long, f: (BlockForm) -> BlockForm) = copy(blocks = blocks.map { if (it.key == key) f(it) else it })

    fun remove(key: Long) = copy(blocks = blocks.filter { it.key != key })

    /** Block direkt dahinter verdoppeln. */
    fun duplicate(key: Long): WorkoutForm {
        val i = blocks.indexOfFirst { it.key == key }
        if (i < 0) return this
        return copy(blocks = blocks.toMutableList().apply { add(i + 1, blocks[i].copy(key = nextKey)) })
    }

    /** Block um [delta] Plätze verschieben (−1 nach oben, +1 nach unten). */
    fun move(key: Long, delta: Int): WorkoutForm {
        val i = blocks.indexOfFirst { it.key == key }
        val j = i + delta
        if (i < 0 || j !in blocks.indices) return this
        return copy(blocks = blocks.toMutableList().apply { add(j, removeAt(i)) })
    }

    /** Gesamtdauer der gültigen Blöcke, für die Anzeige beim Bearbeiten. */
    val durationS: Int get() = blocks.sumOf { b ->
        val on = parseDuration(b.on.duration) ?: 0
        if (!b.repeat) on else (b.count.trim().toIntOrNull() ?: 0) * (on + (b.off?.let { parseDuration(it.duration) } ?: 0))
    }

    /** Wandelt die Eingaben um und prüft sie. Wirft [WorkoutException] mit deutscher Meldung. */
    fun toDraft(): WorkoutDraft {
        val draftBlocks = blocks.mapIndexed { i, b ->
            val nr = i + 1
            try {
                if (b.repeat) {
                    val n = b.count.trim().toIntOrNull() ?: throw WorkoutException("Anzahl der Wiederholungen fehlt")
                    DraftBlock.Repeat(n, interval(b.on), b.off?.let { interval(it) })
                } else {
                    DraftBlock.Single(interval(b.on))
                }
            } catch (e: WorkoutException) {
                throw WorkoutException("Block $nr: ${e.message}")
            }
        }
        val d = WorkoutDraft(name.trim(), description?.trim()?.ifEmpty { null }, draftBlocks)
        d.validate()?.let { throw WorkoutException(it) }
        return d
    }

    companion object {
        fun from(d: WorkoutDraft): WorkoutForm = WorkoutForm(d.name, d.description, d.blocks.mapIndexed { i, b ->
            when (b) {
                is DraftBlock.Single -> BlockForm(i + 1L, false, "", form(b.interval), null)
                is DraftBlock.Repeat -> BlockForm(i + 1L, true, b.count.toString(), form(b.on), b.off?.let { form(it) })
            }
        })

        /** „m:ss“, „h:mm:ss“ oder ganze Minuten („10“) in Sekunden, `null` bei ungültiger Eingabe. */
        fun parseDuration(text: String): Int? {
            val parts = text.trim().split(':')
            if (parts.any { p -> p.isEmpty() || p.any { !it.isDigit() } || p.length > 4 }) return null
            val n = parts.map { it.toInt() }
            return when (n.size) {
                1 -> n[0] * 60
                2 -> if (n[1] < 60) n[0] * 60 + n[1] else null
                3 -> if (n[1] < 60 && n[2] < 60) n[0] * 3600 + n[1] * 60 + n[2] else null
                else -> null
            }
        }

        fun formatDuration(s: Int): String = TargetBand.formatRemaining(s.toDouble())

        /** Prozent mit Komma, ganze Zahlen ohne Nachkommastelle („75“, „75,5“). */
        fun formatPercent(fraction: Double): String {
            val p = (fraction * 1000).roundToInt() / 10.0
            return if (p % 1.0 == 0.0) p.toInt().toString() else String.format(Locale.GERMANY, "%.1f", p)
        }

        private fun form(iv: DraftInterval): IntervalForm {
            val base = IntervalForm(iv.kind, formatDuration(iv.durationS), TargetType.NONE, "", "", iv.cadence)
            return when (val t = iv.target) {
                DraftTarget.None -> base
                is DraftTarget.Ftp -> base.copy(type = TargetType.FTP, from = formatPercent(t.start),
                    to = if (t.end != t.start) formatPercent(t.end) else "")
                is DraftTarget.Watts -> base.copy(type = TargetType.WATTS, from = t.watts.toString())
                is DraftTarget.HeartRate -> base.copy(type = TargetType.HEART_RATE, from = t.low.toString(), to = t.high.toString())
            }
        }

        private fun interval(f: IntervalForm): DraftInterval {
            val label = f.kind.label
            val dur = parseDuration(f.duration) ?: throw WorkoutException("$label: Dauer „${f.duration.trim()}“ ist keine Zeit (m:ss)")
            val target = if (!f.targetAllowed) DraftTarget.None else when (f.type) {
                TargetType.NONE -> DraftTarget.None
                TargetType.FTP -> {
                    val a = percent(f.from, label)
                    val b = if (f.rampAllowed && f.to.isNotBlank()) percent(f.to, label) else a
                    DraftTarget.Ftp(a / 100, b / 100)
                }
                TargetType.WATTS -> DraftTarget.Watts(int(f.from, "$label: Watt"))
                TargetType.HEART_RATE -> DraftTarget.HeartRate(int(f.from, "$label: Puls von"), int(f.to, "$label: Puls bis"))
            }
            return DraftInterval(f.kind, dur, target, f.cadence)
        }

        private fun percent(text: String, label: String): Double =
            text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
                ?: throw WorkoutException("$label: % FTP „${text.trim()}“ ist keine Zahl")

        private fun int(text: String, what: String): Int =
            text.trim().toIntOrNull() ?: throw WorkoutException("$what „${text.trim()}“ ist keine ganze Zahl")
    }
}
