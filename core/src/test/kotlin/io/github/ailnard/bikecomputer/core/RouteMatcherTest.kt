package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMatcherTest {
    // Rund um 48° N: 0,001° Breite ≈ 111 m, 0,001° Länge ≈ 74 m.
    private val lat0 = 48.0
    private val lon0 = 11.0
    private fun north(m: Double) = lat0 + m / 111_195.0
    private fun east(m: Double) = lon0 + m / (111_195.0 * Math.cos(Math.toRadians(lat0)))

    private fun route(vararg ne: Pair<Double, Double>, ele: List<Double>? = null) =
        GpxRoute.of(null, ne.mapIndexed { i, (n, e) -> Triple(north(n), east(e), ele?.get(i)) })

    @Test
    fun straightRouteGivesAlongAndRemaining() {
        val m = RouteMatcher(route(0.0 to 0.0, 1000.0 to 0.0))
        val r = m.update(north(300.0), east(10.0))
        assertEquals(300.0, r.alongM, 1.0)
        assertEquals(10.0, r.offRouteM, 0.5)
        assertEquals(700.0, r.remainingM, 1.0)
        assertNull(r.remainingClimbM)
    }

    @Test
    fun loopStartingAndEndingAtSamePlaceBeginsAtStartAndEndsAtGoal() {
        // Quadrat 500 m: Start = Ziel.
        val m = RouteMatcher(route(0.0 to 0.0, 500.0 to 0.0, 500.0 to 500.0, 0.0 to 500.0, 0.0 to 0.0))
        assertEquals(0.0, m.update(north(0.0), east(0.0)).alongM, 1.0)
        var along = 0.0
        // Einmal herum fahren, alle 20 m.
        val path = (0..25).map { north(it * 20.0) to east(0.0) } +
            (1..25).map { north(500.0) to east(it * 20.0) } +
            (1..25).map { north(500.0 - it * 20.0) to east(500.0) } +
            (1..25).map { north(0.0) to east(500.0 - it * 20.0) }
        for ((la, lo) in path) {
            val r = m.update(la, lo)
            assertTrue("rückwärts: ${r.alongM} < $along", r.alongM >= along - 1.0)
            along = r.alongM
        }
        assertEquals(2000.0, along, 1.0)
        assertEquals(0.0, m.update(north(0.0), east(0.0)).remainingM, 1.0)
    }

    @Test
    fun outAndBackFollowsTheRightDirection() {
        // 1 km hin, auf derselben Straße zurück.
        val m = RouteMatcher(route(0.0 to 0.0, 1000.0 to 0.0, 0.0 to 0.0))
        for (n in 0..1000 step 20) m.update(north(n.toDouble()), east(2.0))
        // Auf dem Rückweg bei 600 m vom Start: 1400 m gefahren, nicht 600.
        var r = m.update(north(980.0), east(-2.0))
        for (n in 960 downTo 600 step 20) r = m.update(north(n.toDouble()), east(-2.0))
        assertEquals(1400.0, r.alongM, 3.0)
        assertEquals(600.0, r.remainingM, 3.0)
    }

    @Test
    fun figureEightCrossingKeepsProgress() {
        // Acht: Die Route kreuzt sich bei (250, 250).
        val m = RouteMatcher(
            route(0.0 to 0.0, 500.0 to 500.0, 500.0 to 0.0, 0.0 to 500.0, 0.0 to 0.0),
        )
        for (k in 0..35) m.update(north(k * 10.0), east(k * 10.0)) // erste Diagonale bis über die Kreuzung
        val first = m.update(north(360.0), east(360.0)).alongM
        assertEquals(Math.hypot(360.0, 360.0), first, 2.0)
        // Weiter um die Acht bis zur zweiten Diagonale, durch die Kreuzung.
        for (k in 36..50) m.update(north(k * 10.0), east(k * 10.0))
        for (k in 0..50) m.update(north(500.0), east(500.0 - k * 10.0))
        var r = m.update(north(500.0), east(0.0))
        for (k in 1..30) r = m.update(north(500.0 - k * 10.0), east(k * 10.0)) // über die Kreuzung bei k = 25
        val leg = Math.hypot(500.0, 500.0)
        assertEquals(leg + 500.0 + Math.hypot(300.0, 300.0), r.alongM, 3.0)
    }

    @Test
    fun offRouteKeepsLastPositionAndRejoinsLaterByShortcut() {
        val m = RouteMatcher(route(0.0 to 0.0, 1000.0 to 0.0, 1000.0 to 1000.0))
        m.update(north(200.0), east(0.0))
        val off = m.update(north(300.0), east(200.0))
        assertEquals(200.0, off.offRouteM, 1.0)
        // Abkürzung: wieder auf der Route bei (1000, 500) → 1500 m.
        val back = m.update(north(1000.0), east(500.0))
        assertEquals(1500.0, back.alongM, 1.0)
        assertEquals(0.0, back.offRouteM, 0.5)
    }

    @Test
    fun remainingClimbInterpolatesAlongSegments() {
        val m = RouteMatcher(route(0.0 to 0.0, 1000.0 to 0.0, 2000.0 to 0.0, ele = listOf(500.0, 600.0, 600.0)))
        assertEquals(100.0, m.update(north(0.0), east(0.0)).remainingClimbM!!, 0.1)
        assertEquals(50.0, m.update(north(500.0), east(0.0)).remainingClimbM!!, 0.5)
        assertEquals(0.0, m.update(north(1500.0), east(0.0)).remainingClimbM!!, 0.1)
    }

    @Test
    fun firstFixInTheMiddleOfTheRoute() {
        val m = RouteMatcher(route(0.0 to 0.0, 5000.0 to 0.0))
        assertEquals(3000.0, m.update(north(3000.0), east(5.0)).alongM, 1.0)
    }
}
