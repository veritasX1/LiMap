package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {
    // Gerade nach Norden (1 km), dann rechts nach Osten (1 km); Manöver: Start, rechts abbiegen, Ziel
    private val route = Route(
        punkte = listOf(doubleArrayOf(54.0, 10.0), doubleArrayOf(54.00898, 10.0), doubleArrayOf(54.00898, 10.01528)),
        meter = 2000.0, sekunden = 120.0,
        manoever = listOf(
            Manoever("Start", 1000.0, 60.0, 1, emptyList(), beginn = 0),
            Manoever("Rechts abbiegen", 1000.0, 60.0, 10, emptyList(), beginn = 1),
            Manoever("Ziel", 0.0, 0.0, 4, emptyList(), beginn = 2),
        ),
    )
    private val s = NavStrecke(route)

    @Test
    fun laengeUndLage() {
        assertEquals(2000.0, s.laenge, 15.0)
        // 500 m nördlich vom Start, 20 m östlich daneben
        val l = s.lage(54.0045, 10.0003)
        assertEquals(0, l.segment)
        assertEquals(500.0, l.entlang, 10.0)
        assertEquals(20.0, l.seitlich, 3.0)
    }

    @Test
    fun naechstesManoever() {
        val (i, bis) = s.naechstes(600.0)
        assertEquals(1, i)
        assertEquals(400.0, bis, 10.0)
        val (j, _) = s.naechstes(1500.0)
        assertEquals(2, j)
    }

    @Test
    fun simulationFaehrtEntlang() {
        val (lat, lon, richtung) = s.punktBei(1500.0)
        assertEquals(54.00898, lat, 1e-5)
        assertTrue(lon > 10.007 && lon < 10.008)
        assertEquals(90f, richtung, 1f)
    }

    @Test
    fun ansagenEntfernung() {
        assertEquals("In 300 Metern", Ansagen.entfernung(310.0))
        assertEquals("In einem Kilometer", Ansagen.entfernung(1000.0))
        assertEquals("In 2 Kilometern", Ansagen.entfernung(2040.0))
        assertEquals("In 1,5 Kilometern", Ansagen.entfernung(1480.0))
    }

    /** 9d9e208d: Tempolimit nur, wo maxspeed bekannt ist; unbegrenzt = -1. */
    @Test
    fun tempolimitNurBekannt() {
        val r = route.copy(tempo = listOf(Tempo(0, 1, 50), Tempo(1, 2, -1)))
        assertEquals(50, r.tempoBei(0))
        assertEquals(-1, r.tempoBei(1))
        assertEquals(null, r.tempoBei(5))
        assertEquals(null, route.tempoBei(0))
    }
}
