package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Test

class RoutingTest {
    /** Kiel → 50 m weiter → Lübeck, kodiert mit Valhallas Polyline6 (Prüfwert aus einem eigenen Python-Kodierer). */
    @Test
    fun polyline6() {
        val p = Routing.polyline6("gesrfB_bzhRcBcLrf}Zkwka@")
        assertEquals(3, p.size)
        assertEquals(54.3233, p[0][0], 1e-6); assertEquals(10.1228, p[0][1], 1e-6)
        assertEquals(54.32335, p[1][0], 1e-6); assertEquals(10.12301, p[1][1], 1e-6)
        assertEquals(53.8655, p[2][0], 1e-6); assertEquals(10.6866, p[2][1], 1e-6)
    }

    @Test
    fun dauerWieApple() {
        assertEquals("1 Min.", Routing.dauer(10.0))
        assertEquals("12 Min.", Routing.dauer(12 * 60.0))
        assertEquals("1 Std.", Routing.dauer(3600.0))
        assertEquals("1 Std. 1 Min.", Routing.dauer(3660.0))
    }

    @Test
    fun strecke() {
        assertEquals("850 m", Routing.strecke(848.0))
        assertEquals("4,2 km", Routing.strecke(4200.0))
        assertEquals("82 km", Routing.strecke(82_200.0))
    }
}
