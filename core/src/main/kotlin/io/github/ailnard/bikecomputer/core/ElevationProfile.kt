package io.github.ailnard.bikecomputer.core

/**
 * Höhenprofil der Route zum Zeichnen (KAR-5): auf [ElevationProfile.of] Stützstellen verdichtet,
 * damit das Bild unabhängig von der Punktzahl der GPX-Datei gleich schnell gezeichnet wird.
 */
data class ElevationProfile(
    val lengthM: Double,
    /** Strecke in m und Höhe in m je Stützstelle, aufsteigend nach Strecke. */
    val distM: DoubleArray,
    val eleM: DoubleArray,
    val minEleM: Double,
    val maxEleM: Double,
) {
    /** Position [alongM] als Anteil 0..1 der Länge. */
    fun fraction(alongM: Double): Double = if (lengthM <= 0) 0.0 else (alongM / lengthM).coerceIn(0.0, 1.0)

    /** Höhe als Anteil 0..1 zwischen [minEleM] und [maxEleM]; flache Route liegt in der Mitte. */
    fun heightFraction(ele: Double): Double =
        if (maxEleM - minEleM < 1e-6) 0.5 else ((ele - minEleM) / (maxEleM - minEleM)).coerceIn(0.0, 1.0)

    override fun equals(other: Any?) = other is ElevationProfile && lengthM == other.lengthM &&
        distM.contentEquals(other.distM) && eleM.contentEquals(other.eleM)

    override fun hashCode() = 31 * lengthM.hashCode() + eleM.contentHashCode()

    companion object {
        /**
         * Teilt die Route in [buckets] gleich lange Abschnitte und nimmt je Abschnitt die höchste
         * Höhe (Gipfel sollen nicht verschwinden). Abschnitte ohne Höhenwert entfallen.
         * Die Skala beginnt beim tiefsten Punkt der ganzen Route.
         * `null`, wenn die Route keine oder nur eine Höhe hat.
         */
        fun of(route: GpxRoute, buckets: Int = 200): ElevationProfile? {
            require(buckets >= 2)
            val length = route.lengthM
            val max = DoubleArray(buckets) { Double.NaN }
            var lowest = Double.MAX_VALUE // Skala ab dem tiefsten echten Punkt, damit Täler sichtbar bleiben
            for (p in route.points) {
                val e = p.eleM ?: continue
                if (e < lowest) lowest = e
                val b = if (length <= 0) 0 else ((p.distM / length) * buckets).toInt().coerceIn(0, buckets - 1)
                if (max[b].isNaN() || e > max[b]) max[b] = e
            }
            val idx = (0 until buckets).filter { !max[it].isNaN() }
            if (idx.size < 2) return null
            val dist = DoubleArray(idx.size) { (idx[it] + 0.5) / buckets * length }
            val ele = DoubleArray(idx.size) { max[idx[it]] }
            return ElevationProfile(length, dist, ele, lowest, ele.max())
        }
    }
}
