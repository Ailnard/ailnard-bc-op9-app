package io.github.ailnard.bikecomputer.core

import java.util.Locale

/**
 * Anfrage an die Dienst-Schnittstelle der BRouter-App (AP13, NAV-2).
 * Die App legt [toParams] als Strings in ein Bundle und ruft `IBRouterService.getTrackFromParams`.
 *
 * @param points Wegpunkte (lat, lon), mindestens Start und Ziel.
 * @param profile Name einer Profildatei in `brouter/profiles2` ohne `.brf`, z. B. [PROFILE_ROAD].
 */
data class BRouterRequest(
    val points: List<Pair<Double, Double>>,
    val profile: String = PROFILE_ROAD,
    val maxRunningTimeS: Int = 15,
) {
    init {
        require(points.size >= 2) { "Start und Ziel nötig" }
        require(maxRunningTimeS > 0)
    }

    fun toParams(): Map<String, String> = mapOf(
        "lonlats" to points.joinToString("|") { (lat, lon) -> String.format(Locale.ROOT, "%.6f,%.6f", lon, lat) },
        "profile" to profile,
        "trackFormat" to "json",
        "timode" to TURN_INSTRUCTION_MODE.toString(),
        "maxRunningTime" to maxRunningTimeS.toString(),
    )

    companion object {
        /** Rennrad (NAV-4). */
        const val PROFILE_ROAD = "fastbike"

        /** Gravel (NAV-4). */
        const val PROFILE_GRAVEL = "gravel"

        /** Locus-Stil: unterscheidet Ausfahrten links und rechts (Befehle 17, 18). */
        const val TURN_INSTRUCTION_MODE = 2
    }
}

/**
 * Hinweis so, wie BRouter ihn in `voicehints` liefert: `[Index, Befehl, Ausfahrt, Strecke bis zum nächsten, Winkel]`.
 * Die Umwandlung in ein eigenes Format folgt in AP13.2.
 */
data class BRouterHint(
    /** Index des Punkts in [BRouterResult.route], an dem der Hinweis gilt. */
    val index: Int,
    /** Befehlsnummer von BRouter (1 = geradeaus, 2 = links, 5 = rechts, 13 = Kreisverkehr …). */
    val command: Int,
    /** Ausfahrt im Kreisverkehr, sonst 0. */
    val exit: Int,
    /** Strecke bis zum nächsten Hinweis in m. */
    val distanceToNextM: Double,
    /** Abbiegewinkel in Grad, negativ = links. */
    val angleDeg: Double,
)

data class BRouterResult(val route: GpxRoute, val hints: List<BRouterHint>)

class BRouterException(message: String) : Exception(message)

object BRouterResponse {
    private val MISSING_TILE = Regex("""([EW]\d+_[NS]\d+\.rd5)""")
    private val MISSING_PROFILE = Regex("""Profile (\S+) does not exists?""")

    /** Übersetzt die häufigen Meldungen von BRouter; unbekannte bleiben englisch. */
    fun germanError(text: String): String {
        MISSING_PROFILE.find(text)?.let { return "Profil ${it.groupValues[1]} fehlt in BRouter" }
        if (text.contains("not found")) {
            MISSING_TILE.find(text)?.let { return "Kachel ${it.groupValues[1]} fehlt, in der BRouter-App laden" }
        }
        if (text.contains("position not mapped")) return "Start, Ziel oder Wegpunkt liegt nicht an einem Weg in den geladenen Kacheln"
        if (text.contains("timeout", ignoreCase = true)) return "BRouter hat zu lange gerechnet ($text)"
        return text
    }

    /**
     * Liest die Rückgabe von `getTrackFromParams`. BRouter gibt bei Fehlern statt GeoJSON einen Text zurück;
     * der wird als [BRouterException] weitergereicht.
     */
    fun parse(text: String?): BRouterResult {
        val t = text?.trim()
        if (t.isNullOrEmpty()) throw BRouterException("BRouter hat keine Route geliefert")
        if (!t.startsWith("{")) throw BRouterException(germanError(t))
        val root = try {
            Json.parse(t)
        } catch (e: JsonException) {
            throw BRouterException("Antwort von BRouter nicht lesbar: ${e.message}")
        }
        val feature = ((root as? Map<*, *>)?.get("features") as? List<*>)?.firstOrNull() as? Map<*, *>
            ?: throw BRouterException("Antwort von BRouter ohne Route")
        val props = feature["properties"] as? Map<*, *> ?: emptyMap<String, Any?>()
        val coords = (feature["geometry"] as? Map<*, *>)?.get("coordinates") as? List<*>
            ?: throw BRouterException("Antwort von BRouter ohne Punkte")
        val raw = coords.map { c ->
            val p = c as? List<*> ?: throw BRouterException("Falscher Punkt in der Antwort")
            val lon = p.getOrNull(0) as? Double ?: throw BRouterException("Falscher Punkt in der Antwort")
            val lat = p.getOrNull(1) as? Double ?: throw BRouterException("Falscher Punkt in der Antwort")
            Triple(lat, lon, p.getOrNull(2) as? Double)
        }
        if (raw.size < 2) throw BRouterException("Route von BRouter zu kurz")
        val name = (props["name"] as? String)?.takeIf { it.isNotBlank() }
        val route = GpxRoute.of(name, raw)
        val hints = (props["voicehints"] as? List<*>).orEmpty().map { h ->
            val v = (h as? List<*>)?.map { it as? Double } ?: throw BRouterException("Falscher Hinweis in der Antwort")
            val index = v.getOrNull(0)?.toInt()
            val cmd = v.getOrNull(1)?.toInt()
            if (index == null || cmd == null || index !in raw.indices) {
                throw BRouterException("Falscher Hinweis in der Antwort")
            }
            BRouterHint(index, cmd, v.getOrNull(2)?.toInt() ?: 0, v.getOrNull(3) ?: 0.0, v.getOrNull(4) ?: 0.0)
        }
        return BRouterResult(route, hints)
    }
}
