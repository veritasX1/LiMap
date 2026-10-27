package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SucheTest {
    /** Michelle 0.1.72: „baeckerei“ passte nicht zur Kategorie „bäckerei“. */
    @Test
    fun umlauteGefaltet() {
        assertEquals("backerei backen", falten("Bäckerei backen"))
        assertEquals("strasse", falten("Straße"))
        assertTrue(falten("bäckerei").startsWith(umschrieben("baeckerei")))
        assertTrue(falten("Lübeck").startsWith(umschrieben(falten("luebeck"))))
    }
}
