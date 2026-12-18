package io.github.ailnard.bikecomputer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BRouterTest {
    private fun resource(name: String) =
        javaClass.getResourceAsStream("/brouter/$name")!!.bufferedReader().readText()

    @Test
    fun anfrageEnthaeltPunkteAlsLonLat() {
        val p = BRouterRequest(listOf(48.137 to 11.575, 48.1391234567 to 11.578), BRouterRequest.PROFILE_GRAVEL).toParams()
        assertEquals("11.575000,48.137000|11.578000,48.139123", p["lonlats"])
        assertEquals("gravel", p["profile"])
        assertEquals("json", p["trackFormat"])
        assertEquals("2", p["timode"])
        assertEquals("15", p["maxRunningTime"])
    }

    @Test
    fun anfrageBrauchtZweiPunkte() {
        assertThrows(IllegalArgumentException::class.java) { BRouterRequest(listOf(48.0 to 11.0)) }
    }

    @Test
    fun liestRouteUndHinweise() {
        val r = BRouterResponse.parse(resource("kurz.json"))
        assertEquals(4, r.route.points.size)
        assertEquals(48.1385, r.route.points[2].lat, 1e-9)
        assertEquals(11.577, r.route.points[2].lon, 1e-9)
        assertEquals(522.75, r.route.points[2].eleM!!, 1e-9)
        assertEquals(148.0 + 167.0 + 94.0, r.route.lengthM, 5.0)
        assertEquals("brouter_fastbike_0", r.route.name)
        assertEquals(listOf(BRouterHint(1, 5, 0, 180.0, 88.0), BRouterHint(2, 13, 2, 120.0, -15.0)), r.hints)
    }

    @Test
    fun ohneHoeheUndOhneHinweise() {
        val json = """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},
            "geometry":{"type":"LineString","coordinates":[[11.0,48.0],[11.001,48.0]]}}]}"""
        val r = BRouterResponse.parse(json)
        assertNull(r.route.points[0].eleM)
        assertNull(r.route.climbM)
        assertEquals(0, r.hints.size)
    }

    @Test
    fun fehlertextWirdWeitergereicht() {
        val e = assertThrows(BRouterException::class.java) {
            BRouterResponse.parse("datafile E10_N45.rd5 not found")
        }
        assertEquals("Kachel E10_N45.rd5 fehlt, in der BRouter-App laden", e.message)
        assertEquals("Profil gravel fehlt in BRouter", BRouterResponse.germanError("Profile gravel does not exists"))
        assertEquals(
            "Start, Ziel oder Wegpunkt liegt nicht an einem Weg in den geladenen Kacheln",
            BRouterResponse.germanError("from-position not mapped in existing datafile"),
        )
        assertEquals("unbekannt", BRouterResponse.germanError("unbekannt"))
        assertThrows(BRouterException::class.java) { BRouterResponse.parse(null) }
        assertThrows(BRouterException::class.java) { BRouterResponse.parse("  ") }
    }

    @Test
    fun kaputteAntwort() {
        assertThrows(BRouterException::class.java) { BRouterResponse.parse("{\"features\": [") }
        assertThrows(BRouterException::class.java) { BRouterResponse.parse("{\"features\": []}") }
        assertThrows(BRouterException::class.java) {
            BRouterResponse.parse("""{"features":[{"properties":{"voicehints":[[9,1,0,1,0]]},
                "geometry":{"coordinates":[[11.0,48.0],[11.001,48.0]]}}]}""")
        }
    }
}
