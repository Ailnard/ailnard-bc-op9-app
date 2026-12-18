package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GpxRouteTest {

    private fun parse(xml: String) = GpxParser.parse(xml.byteInputStream())

    private fun fails(xml: String): String {
        try {
            parse(xml)
        } catch (e: GpxException) {
            return e.message!!
        }
        fail("GpxException erwartet")
        error("")
    }

    @Test
    fun readsTrackOver2SegmentsWithNameAndElevation() {
        val r = parse(
            """<?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
              <metadata><name>Runde Ammersee</name></metadata>
              <wpt lat="1" lon="1"><name>Wegpunkt</name></wpt>
              <trk><name>Track</name>
                <trkseg>
                  <trkpt lat="48.0" lon="11.0"><ele>500</ele><time>2026-01-01T00:00:00Z</time></trkpt>
                  <trkpt lat="48.001" lon="11.0"><ele>510</ele></trkpt>
                </trkseg>
                <trkseg>
                  <trkpt lat="48.002" lon="11.0"><ele>505</ele></trkpt>
                </trkseg>
              </trk>
            </gpx>""",
        )
        assertEquals("Runde Ammersee", r.name)
        assertEquals(3, r.points.size)
        assertEquals(510.0, r.points[1].eleM!!, 0.0)
        // 0,001° Breite ≈ 111,2 m
        assertEquals(111.2, r.points[1].distM, 0.2)
        assertEquals(222.4, r.lengthM, 0.4)
        assertEquals(10.0, r.climbM!!, 0.0)
        assertEquals(0.0, r.points[0].distM, 0.0)
        assertEquals(0.0, r.points[0].climbM!!, 0.0)
    }

    @Test
    fun readsGpx10RoutePointsWithPrefixWhenNoTrack() {
        val r = parse(
            """<g:gpx version="1.0" xmlns:g="http://www.topografix.com/GPX/1/0">
              <g:rte><g:name>Route</g:name>
                <g:rtept lat="47.5" lon="10.5"/>
                <g:rtept lat="47.5" lon="10.501"/>
              </g:rte>
            </g:gpx>""",
        )
        assertEquals("Route", r.name)
        assertEquals(2, r.points.size)
        assertNull(r.climbM)
        assertNull(r.points[1].eleM)
    }

    @Test
    fun trackWinsOverRoute() {
        val r = parse(
            """<gpx><rte><rtept lat="0" lon="0"/><rtept lat="0" lon="1"/></rte>
              <trk><trkseg><trkpt lat="10" lon="10"/><trkpt lat="10" lon="10.01"/><trkpt lat="10" lon="10.02"/></trkseg></trk></gpx>""",
        )
        assertEquals(3, r.points.size)
        assertEquals(10.0, r.points[0].lat, 0.0)
    }

    @Test
    fun skipsInvalidPoints() {
        val r = parse(
            """<gpx><trk><trkseg>
              <trkpt lat="48" lon="11"/><trkpt lat="abc" lon="11"/><trkpt lat="95" lon="11"/><trkpt lon="11"/>
              <trkpt lat="48.001" lon="11"/></trkseg></trk></gpx>""",
        )
        assertEquals(2, r.points.size)
    }

    @Test
    fun climbIgnoresNoiseBelowThreshold() {
        // Ständiges Auf und Ab um 2 m zählt nicht, ein echter Anstieg von 20 m schon.
        val eles = listOf(500.0, 502.0, 500.0, 502.0, 500.0, 505.0, 510.0, 515.0, 520.0, 518.0, 520.0)
        val r = GpxRoute.of(null, eles.mapIndexed { i, e -> Triple(48.0 + i * 0.0001, 11.0, e) })
        assertEquals(20.0, r.climbM!!, 0.0)
        assertTrue(r.points.zipWithNext().all { (a, b) -> b.climbM!! >= a.climbM!! })
    }

    @Test
    fun partialElevationKeepsMissingAsNull() {
        val r = parse(
            """<gpx><trk><trkseg><trkpt lat="48" lon="11"><ele>500</ele></trkpt>
              <trkpt lat="48.001" lon="11"/><trkpt lat="48.002" lon="11"><ele>520</ele></trkpt></trkseg></trk></gpx>""",
        )
        assertNull(r.points[1].eleM)
        assertEquals(20.0, r.climbM!!, 0.0)
    }

    @Test
    fun rejectsBadFiles() {
        assertEquals("Die Datei ist keine GPX-Datei", fails("<kml><Document/></kml>"))
        assertEquals("Die Datei ist keine lesbare GPX-Datei", fails("das ist kein XML"))
        assertEquals("Die GPX-Datei enthält keine Route oder keinen Track", fails("<gpx><wpt lat=\"1\" lon=\"1\"/></gpx>"))
        assertEquals(
            "Die GPX-Datei enthält keine Route oder keinen Track",
            fails("<gpx><trk><trkseg><trkpt lat=\"1\" lon=\"1\"/></trkseg></trk></gpx>"),
        )
    }

    @Test
    fun rejectsDoctypeAndExternalEntities() {
        val xxe = """<?xml version="1.0"?><!DOCTYPE gpx [<!ENTITY x SYSTEM "file:///etc/passwd">]>
            <gpx><trk><name>&x;</name><trkseg><trkpt lat="1" lon="1"/><trkpt lat="1" lon="2"/></trkseg></trk></gpx>"""
        fails(xxe)
    }
}
