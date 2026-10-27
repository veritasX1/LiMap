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

    /** Michelle 0.1.59: „Rechts“ groß mitten im Satz, „In 40 Meter“. Beispiele aus echten Valhalla-Ansagen. */
    @Test
    fun deutscheAnsagen() {
        assertEquals("Rechts auf Kaistraße abbiegen. Dann rechts abbiegen.", Routing.deutsch("Rechts auf Kaistraße abbiegen. Dann Rechts abbiegen."))
        assertEquals("Dann nach links eine Kehrtwende machen.", Routing.deutsch("Dann Nach links eine Kehrtwende machen."))
        assertEquals("Bei der Gabelung nach rechts abbiegen.", Routing.deutsch("Bei der Gabelung nach Rechts abbiegen."))
        assertEquals("In 400 Metern rechts abbiegen.", Routing.deutsch("In 400 Meter, Rechts abbiegen."))
        assertEquals("In einem Kilometer links abbiegen.", Routing.deutsch("In 1 Kilometer, Links abbiegen."))
        assertEquals("Links der Au folgen.", Routing.deutsch("Links der Au folgen."))
        // Michelle 0.1.60
        assertEquals("Dann in 40 Metern rechts auf Kaistraße abbiegen.", Routing.deutsch("Dann, in 40 Meter, Rechts auf Kaistraße abbiegen."))
        assertEquals("Links auf Ringstraße (K 29) abbiegen.", Routing.deutsch("Links auf Ringstraße, K 29 abbiegen."))
    }

    /** Michelle 0.1.66: Banner bei Ausfahrten nur Wegweiser (echte Valhalla-Schilder Kiel → Lübeck). */
    @Test
    fun wegweiser() {
        val b206 = org.json.JSONObject("""{"exit_branch_elements":[{"text":"B 206"}],"exit_toward_elements":[{"text":"Lübeck"},{"text":"Bad Segeberg"}]}""")
        assertEquals("B 206 · Lübeck · Bad Segeberg", Routing.schild(b206))
        val nr = org.json.JSONObject("""{"exit_number_elements":[{"text":"12"}],"exit_toward_elements":[{"text":"Lübeck"}]}""")
        assertEquals("Ausfahrt 12 · Lübeck", Routing.schild(nr))
        assertEquals(null, Routing.schild(org.json.JSONObject("{}")))
    }
}
