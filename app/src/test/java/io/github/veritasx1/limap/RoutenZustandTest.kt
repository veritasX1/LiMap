package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Test

class RoutenZustandTest {
    private val kiel = Startpunkt("Kiel", 54.31, 10.13)
    private val ploen = Startpunkt("Plön", 54.16, 10.42)
    private val eutin = Startpunkt("Eutin", 54.14, 10.62)
    private val luebeck = Treffer(id = 1, art = "ort", name = "Lübeck", zusatz = "", ort = "", lat = 53.87, lon = 10.68, rang = 0)

    private fun zustand() = RoutenZustand().apply { ziel = luebeck; start = kiel }

    @Test
    fun stoppKommtVorDasZiel() {
        val z = zustand()
        z.wahl = Wahl.STOPP; z.uebernehmen(ploen)
        z.wahl = Wahl.STOPP; z.uebernehmen(eutin)
        assertEquals(listOf("Kiel", "Plön", "Eutin", "Lübeck"), z.wegpunkte!!.map { it.name })
        assertEquals(null, z.wahl)
    }

    @Test
    fun tauschenDrehtAllesUm() {
        val z = zustand()
        z.wahl = Wahl.STOPP; z.uebernehmen(ploen)
        z.tauschen()
        assertEquals(listOf("Lübeck", "Plön", "Kiel"), z.wegpunkte!!.map { it.name })
    }

    @Test
    fun hoechstensVierzehnStopps() {
        val z = zustand()
        repeat(MAX_STOPPS + 3) { z.wahl = Wahl.STOPP; z.uebernehmen(ploen.copy(name = "S$it")) }
        assertEquals(MAX_STOPPS, z.stopps.size)
    }

    @Test
    fun ankunftUndAbfahrt() {
        val z = zustand()
        z.zeitplan = Zeitplan.ABFAHRT; z.uhrzeit = 13 * 60 + 20
        assertEquals("Ankunft 14:32", z.zeitHinweis(72 * 60.0))
        z.zeitplan = Zeitplan.ANKUNFT; z.uhrzeit = 0 * 60 + 30
        assertEquals("Abfahrt 23:30", z.zeitHinweis(60 * 60.0))
    }
}
