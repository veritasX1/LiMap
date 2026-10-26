package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Test

class HimmelsrichtungTest {
    @Test
    fun grenzenUndBeispiele() {
        assertEquals("N", himmelsrichtung(0.0))
        assertEquals("N", himmelsrichtung(44.9))
        assertEquals("O", himmelsrichtung(45.0))
        assertEquals("O", himmelsrichtung(115.0)) // iPhone-Messung 26.10.
        assertEquals("S", himmelsrichtung(180.0))
        assertEquals("W", himmelsrichtung(270.0))
        assertEquals("N", himmelsrichtung(315.0))
        assertEquals("N", himmelsrichtung(359.9))
        assertEquals("W", himmelsrichtung(-60.0))
    }
}
