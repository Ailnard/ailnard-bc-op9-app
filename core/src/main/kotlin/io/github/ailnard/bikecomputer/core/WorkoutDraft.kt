package io.github.ailnard.bikecomputer.core

import java.util.Locale
import kotlin.math.abs

/** Ziel eines Intervalls im Editor (TRN-6). */
sealed interface DraftTarget {
    /** Frei fahren, Maximalversuch. */
    data object None : DraftTarget

    /** Anteil der FTP (0,75 = 75 %); [start] ≠ [end] ist eine Rampe. */
    data class Ftp(val start: Double, val end: Double = start) : DraftTarget

    data class Watts(val watts: Int) : DraftTarget

    data class HeartRate(val low: Int, val high: Int) : DraftTarget
}

data class DraftInterval(
    val kind: WorkoutStep.Kind,
    val durationS: Int,
    val target: DraftTarget,
    /** Aus importierten Dateien, im Editor nicht änderbar, wird mitgeschrieben. */
    val cadence: Int? = null,
)

/** Baustein einer Einheit im Editor. */
sealed interface DraftBlock {
    val durationS: Int

    /** Ein einzelnes Intervall: Einfahren, Konstant, Rampe, Frei, Maximal oder Ausfahren. */
    data class Single(val interval: DraftInterval) : DraftBlock {
        override val durationS get() = interval.durationS
    }

    /** [count] Runden aus Belastung [on] und optional Erholung [off] (ZWO `IntervalsT`). */
    data class Repeat(val count: Int, val on: DraftInterval, val off: DraftInterval?) : DraftBlock {
        override val durationS get() = count * (on.durationS + (off?.durationS ?: 0))
    }
}

/**
 * Bearbeitbare Trainingseinheit (TRN-6): Blöcke mit Wiederholungen statt ausgerollter Intervalle.
 * Gespeichert wird sie als ZWO ([toZwo]); [toWorkout] ergibt dasselbe wie das Zurücklesen der Datei.
 */
data class WorkoutDraft(val name: String, val description: String?, val blocks: List<DraftBlock>) {

    val durationS: Int get() = blocks.sumOf { it.durationS }

    /** Erste Unstimmigkeit als deutscher Satz, `null` wenn die Einheit gespeichert werden kann. */
    fun validate(): String? {
        if (name.isBlank()) return "Die Einheit braucht einen Namen"
        if (name.length > MAX_NAME) return "Der Name ist zu lang (höchstens $MAX_NAME Zeichen)"
        if (blocks.isEmpty()) return "Die Einheit braucht mindestens ein Intervall"
        blocks.forEachIndexed { i, b ->
            val nr = i + 1
            val err = when (b) {
                is DraftBlock.Single -> when {
                    b.interval.kind == WorkoutStep.Kind.ON || b.interval.kind == WorkoutStep.Kind.OFF ->
                        "Belastung und Erholung gibt es nur in Wiederholungen"
                    b.interval.kind == WorkoutStep.Kind.STEADY && isRamp(b.interval.target) ->
                        "Ein konstantes Intervall kann keine Rampe sein"
                    else -> check(b.interval)
                }
                is DraftBlock.Repeat -> when {
                    b.count !in 1..MAX_REPEATS -> "Wiederholungen müssen zwischen 1 und $MAX_REPEATS liegen"
                    b.on.kind != WorkoutStep.Kind.ON -> "Wiederholung ohne Belastung"
                    b.off != null && b.off.kind != WorkoutStep.Kind.OFF -> "Wiederholung mit falscher Erholung"
                    isRamp(b.on.target) || isRamp(b.off?.target) -> "In Wiederholungen gibt es keine Rampen"
                    else -> check(b.on) ?: b.off?.let { check(it) }
                }
            }
            if (err != null) return "Block $nr: $err"
        }
        return null
    }

    /** Ausgerollte Einheit, wie der Trainingsablauf sie braucht. */
    fun toWorkout(): Workout {
        val steps = ArrayList<WorkoutStep>()
        for (b in blocks) when (b) {
            is DraftBlock.Single -> steps += b.interval.toStep(null, null)
            is DraftBlock.Repeat -> for (i in 1..b.count) {
                steps += b.on.toStep(i, b.count)
                b.off?.let { steps += it.toStep(i, b.count) }
            }
        }
        return Workout(name.trim(), description?.trim()?.ifEmpty { null }, steps)
    }

    /** ZWO-Datei mit der eigenen Erweiterung für Watt und Puls (siehe [ZwoParser]). */
    fun toZwo(): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<workout_file>\n")
        sb.append("    <name>").append(xml(name.trim())).append("</name>\n")
        description?.trim()?.takeIf { it.isNotEmpty() }?.let { sb.append("    <description>").append(xml(it)).append("</description>\n") }
        sb.append("    <sportType>bike</sportType>\n    <workout>\n")
        for (b in blocks) {
            sb.append("        ")
            when (b) {
                is DraftBlock.Single -> {
                    val iv = b.interval
                    val tag = when (iv.kind) {
                        WorkoutStep.Kind.WARMUP -> "Warmup"
                        WorkoutStep.Kind.COOLDOWN -> "Cooldown"
                        WorkoutStep.Kind.RAMP -> "Ramp"
                        WorkoutStep.Kind.FREE -> "FreeRide"
                        WorkoutStep.Kind.MAX -> "MaxEffort"
                        else -> "SteadyState"
                    }
                    sb.append('<').append(tag).attr("Duration", iv.durationS)
                    when (val t = iv.target) {
                        is DraftTarget.Ftp -> if (tag == "SteadyState") sb.attr("Power", num(t.start))
                            else sb.attr("PowerLow", num(t.start)).attr("PowerHigh", num(t.end))
                        else -> sb.ext("", t)
                    }
                    iv.cadence?.let { sb.attr("Cadence", it) }
                }
                is DraftBlock.Repeat -> {
                    sb.append("<IntervalsT").attr("Repeat", b.count)
                        .attr("OnDuration", b.on.durationS).attr("OffDuration", b.off?.durationS ?: 0)
                    sb.power("On", b.on.target)
                    b.off?.let { sb.power("Off", it.target) }
                    b.on.cadence?.let { sb.attr("Cadence", it) }
                    b.off?.cadence?.let { sb.attr("CadenceResting", it) }
                }
            }
            sb.append("/>\n")
        }
        sb.append("    </workout>\n</workout_file>\n")
        return sb.toString()
    }

    companion object {
        const val MAX_NAME = 80
        const val MAX_REPEATS = 100
        const val MAX_DURATION_S = 24 * 3600
        /** % FTP im Editor; über 500 % liest [ZwoParser] den Wert als Prozent. */
        val FTP_PERCENT_RANGE = 1..500

        /** Vorlage für „Neue Einheit“. */
        fun template(name: String = "Neue Einheit") = WorkoutDraft(name, null, listOf(
            DraftBlock.Single(DraftInterval(WorkoutStep.Kind.WARMUP, 600, DraftTarget.Ftp(0.5, 0.75))),
            DraftBlock.Repeat(4, DraftInterval(WorkoutStep.Kind.ON, 240, DraftTarget.Ftp(1.05)),
                DraftInterval(WorkoutStep.Kind.OFF, 180, DraftTarget.Ftp(0.5))),
            DraftBlock.Single(DraftInterval(WorkoutStep.Kind.COOLDOWN, 600, DraftTarget.Ftp(0.6, 0.4))),
        ))

        /**
         * Fasst eine ausgerollte Einheit wieder zu Blöcken zusammen: Eine Runde beginnt mit einer
         * Belastung, danach höchstens eine Erholung derselben Runde.
         */
        fun from(workout: Workout): WorkoutDraft {
            val blocks = ArrayList<DraftBlock>()
            val s = workout.steps
            var i = 0
            while (i < s.size) {
                val step = s[i]
                val n = step.repeats
                if (n == null || step.kind != WorkoutStep.Kind.ON) {
                    val kind = if (step.kind == WorkoutStep.Kind.ON || step.kind == WorkoutStep.Kind.OFF) WorkoutStep.Kind.STEADY else step.kind
                    blocks += DraftBlock.Single(step.toInterval().copy(kind = kind))
                    i++
                    continue
                }
                val off = s.getOrNull(i + 1)?.takeIf { it.kind == WorkoutStep.Kind.OFF && it.repeat == step.repeat && it.repeats == n }
                blocks += DraftBlock.Repeat(n, step.toInterval(), off?.toInterval())
                // Alle Runden dieses Blocks überspringen.
                i += if (off != null) 2 else 1
                while (i < s.size && s[i].repeats == n && (s[i].repeat ?: 0) > (step.repeat ?: 0)) i++
            }
            return WorkoutDraft(workout.name ?: "Einheit ohne Namen", workout.description, blocks)
        }

        private fun WorkoutStep.toInterval(): DraftInterval {
            val target = when {
                hrLow != null && hrHigh != null -> DraftTarget.HeartRate(hrLow, hrHigh)
                watts != null -> DraftTarget.Watts(watts)
                startFtp != null -> DraftTarget.Ftp(startFtp, endFtp ?: startFtp)
                else -> DraftTarget.None
            }
            return DraftInterval(kind, durationS, target, cadence)
        }

        private fun isRamp(t: DraftTarget?) = t is DraftTarget.Ftp && abs(t.start - t.end) > 1e-9

        private fun check(iv: DraftInterval): String? {
            if (iv.durationS !in 1..MAX_DURATION_S) return "Die Dauer muss zwischen 0:01 und 24:00:00 liegen"
            val free = iv.kind == WorkoutStep.Kind.FREE || iv.kind == WorkoutStep.Kind.MAX
            return when (val t = iv.target) {
                DraftTarget.None -> null
                is DraftTarget.Ftp -> when {
                    free -> "${iv.kind.label} hat kein Ziel"
                    listOf(t.start, t.end).any { (it * 100) < FTP_PERCENT_RANGE.first - 0.5 || (it * 100) > FTP_PERCENT_RANGE.last + 1e-9 } ->
                        "% FTP muss zwischen ${FTP_PERCENT_RANGE.first} und ${FTP_PERCENT_RANGE.last} liegen"
                    else -> null
                }
                is DraftTarget.Watts -> when {
                    free -> "${iv.kind.label} hat kein Ziel"
                    t.watts !in ZwoParser.WATTS_RANGE -> "Watt müssen zwischen ${ZwoParser.WATTS_RANGE.first} und ${ZwoParser.WATTS_RANGE.last} liegen"
                    else -> null
                }
                is DraftTarget.HeartRate -> when {
                    free -> "${iv.kind.label} hat kein Ziel"
                    t.low !in ZwoParser.HR_RANGE || t.high !in ZwoParser.HR_RANGE ->
                        "Puls muss zwischen ${ZwoParser.HR_RANGE.first} und ${ZwoParser.HR_RANGE.last} liegen"
                    t.low > t.high -> "Die untere Pulsgrenze liegt über der oberen"
                    else -> null
                }
            }
        }

        private fun DraftInterval.toStep(repeat: Int?, repeats: Int?): WorkoutStep {
            val base = WorkoutStep(kind, durationS, null, null, cadence, repeat, repeats)
            return when (val t = target) {
                DraftTarget.None -> base
                is DraftTarget.Ftp -> base.copy(startFtp = round4(t.start), endFtp = round4(if (kind == WorkoutStep.Kind.STEADY) t.start else t.end))
                is DraftTarget.Watts -> base.copy(watts = t.watts)
                is DraftTarget.HeartRate -> base.copy(hrLow = t.low, hrHigh = t.high)
            }
        }

        private fun StringBuilder.attr(name: String, value: Any): StringBuilder =
            append(' ').append(name).append("=\"").append(xml(value.toString())).append('"')

        private fun StringBuilder.ext(prefix: String, t: DraftTarget): StringBuilder = when (t) {
            is DraftTarget.Watts -> attr(prefix + "Watts", t.watts)
            is DraftTarget.HeartRate -> attr(prefix + "HrLow", t.low).attr(prefix + "HrHigh", t.high)
            else -> this
        }

        private fun StringBuilder.power(prefix: String, t: DraftTarget): StringBuilder =
            if (t is DraftTarget.Ftp) attr(prefix + "Power", num(t.start)) else ext(prefix, t)

        /** Anteil mit Punkt und höchstens 4 Nachkommastellen, ohne Nullen am Ende. */
        private fun num(v: Double): String =
            String.format(Locale.ROOT, "%.4f", v).trimEnd('0').trimEnd('.')

        /** Wie [num] gerundet, damit [toWorkout] genau dem Zurücklesen der Datei entspricht. */
        private fun round4(v: Double): Double = num(v).toDouble()

        private fun xml(s: String): String = buildString(s.length) {
            for (c in s) when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (c < ' ' && c != '\n' && c != '\t') append(' ') else append(c)
            }
        }
    }
}
