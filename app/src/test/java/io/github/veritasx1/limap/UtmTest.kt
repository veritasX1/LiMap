package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UtmTest {
    @Test
    fun aequatorAmMittelmeridian() {
        val p = Utm.nachUtm(0.0, 9.0)
        assertEquals(32, p.zone)
        assertEquals(500000.0, p.ost, 0.001)
        assertEquals(0.0, p.nordwert, 0.001)
    }

    @Test
    fun hinUndZurueck() {
        for ((lat, lon) in listOf(54.3233 to 10.1228, 53.4 to 8.0, 55.05 to 11.3, -33.9 to 18.4, 48.1 to 11.5)) {
            val (b, l) = Utm.nachGeo(Utm.nachUtm(lat, lon))
            assertEquals(lat, b, 1e-8)
            assertEquals(lon, l, 1e-8)
        }
    }

    @Test
    fun kielLiegtIn32UNF() {
        val m = Utm.mgrs(54.3233, 10.1228)
        assertTrue(m, m.startsWith("32U NF "))
        assertEquals(5 + 1 + 5, m.substringAfter("NF ").length)
    }

    @Test
    fun bekannterPunkt() {
        // Brandenburger Tor; Gegenrechnung unabhängig nach USGS/Snyder (Reihe in A): E 389918,04 / N 5819699,13
        val p = Utm.nachUtm(52.516275, 13.377704)
        assertEquals(389918.04, p.ost, 0.05)
        assertEquals(5819699.13, p.nordwert, 0.05)
        assertEquals("33U UU 8991 1969", Utm.mgrs(52.516275, 13.377704, 4))
    }
}
