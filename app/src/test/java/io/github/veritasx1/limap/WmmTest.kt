package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class WmmTest {
    private val wmm = Wmm(File("src/main/assets/wmm/WMM2025.COF").readText())

    /** Alle 100 NOAA-Testwerte (WMM2025_TestValues.txt): X, Y, Z auf 0,1 nT, Missweisung auf 0,01°. */
    @Test
    fun noaaTestwerte() {
        val zeilen = javaClass.getResource("/WMM2025_TestValues.txt")!!.readText().lines().filter { it.isNotBlank() }
        assertEquals(100, zeilen.size)
        for (z in zeilen) {
            val t = z.trim().split(Regex("\\s+")).map { it.toDouble() }
            val f = wmm.feld(t[2], t[3], t[1], t[0])
            assertEquals("X $z", t[7], f.x, 0.1)
            assertEquals("Y $z", t[8], f.y, 0.1)
            assertEquals("Z $z", t[9], f.z, 0.1)
            assertEquals("D $z", t[4], f.missweisung, 0.01)
        }
    }

    @Test
    fun schleswigHolstein() {
        // Michelle 26.10. gegen NOAA online (WMM2025): Kiel 4,40°, Helgoland 3,70°, Fehmarnsund 4,71° (Orte gerundet)
        val j = Wmm.jahr(java.time.Instant.parse("2026-10-26T12:00:00Z").toEpochMilli())
        println("Kiel %.2f  Helgoland %.2f  Fehmarnsund %.2f".format(
            wmm.feld(54.3233, 10.1228, 0.0, j).missweisung, wmm.feld(54.1817, 7.8858, 0.0, j).missweisung,
            wmm.feld(54.4000, 11.1100, 0.0, j).missweisung))
        assertEquals(4.40, wmm.feld(54.3233, 10.1228, 0.0, j).missweisung, 0.05)
        assertEquals(3.70, wmm.feld(54.1817, 7.8858, 0.0, j).missweisung, 0.05)
        assertEquals(4.71, wmm.feld(54.4000, 11.1100, 0.0, j).missweisung, 0.05)
    }

    @Test
    fun dezimaljahr() {
        assertEquals(2025.0, Wmm.jahr(java.time.Instant.parse("2025-01-01T00:00:00Z").toEpochMilli()), 1e-9)
    }
}
