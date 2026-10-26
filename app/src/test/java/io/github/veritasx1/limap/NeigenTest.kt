package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NeigenTest {
    @Test
    fun iphoneKurve() {
        assertTrue(Neigen.neigungBei(50.0) in 20.0..30.0)
        assertTrue(Neigen.neigungBei(105.0) in 50.0..55.0)
        assertEquals(60.0, Neigen.neigungBei(225.0), 0.01)
        assertEquals(60.0, Neigen.neigungBei(400.0), 0.0)
        assertEquals(0.0, Neigen.neigungBei(-10.0), 0.0)
    }

    @Test
    fun umkehrung() {
        for (n in listOf(0.0, 12.5, 50.0, 55.0, 60.0)) assertEquals(n, Neigen.neigungBei(Neigen.wegBei(n)), 1e-9)
    }
}
