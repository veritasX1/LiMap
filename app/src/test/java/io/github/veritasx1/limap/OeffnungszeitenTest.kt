package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class OeffnungszeitenTest {
    // 26.10.2026 ist ein Montag
    private fun am(tag: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 10, 26, h, m).plusDays(tag.toLong())

    @Test
    fun werktageUndSamstag() {
        val o = Oeffnungszeiten.lesen("Mo-Fr 09:00-18:00; Sa 09:00-13:00")!!
        assertEquals(Oeffnungszeiten.Stand(true, "schließt um 18:00"), o.stand(am(0, 10)))
        assertEquals(Oeffnungszeiten.Stand(false, "öffnet morgen um 09:00"), o.stand(am(0, 19)))
        assertEquals(Oeffnungszeiten.Stand(false, "öffnet um 09:00"), o.stand(am(1, 7)))
        assertEquals(Oeffnungszeiten.Stand(false, "öffnet Mo um 09:00"), o.stand(am(5, 14)))
        assertEquals("geschlossen", o.woche()[6].second)
    }

    @Test
    fun rundUmDieUhrUndFeiertage() {
        assertTrue(Oeffnungszeiten.lesen("24/7")!!.stand(am(3, 3)).geoeffnet)
        val o = Oeffnungszeiten.lesen("Mo-Sa 09:00-20:00; Su,PH off")!!
        assertFalse(o.stand(am(6, 12)).geoeffnet)
        assertTrue(o.stand(am(5, 19, 59)).geoeffnet)
    }

    @Test
    fun ueberMitternachtUndMehrereSpannen() {
        val o = Oeffnungszeiten.lesen("Fr,Sa 18:00-02:00")!!
        assertTrue(o.stand(am(5, 1)).geoeffnet) // Samstag 01:00 aus Freitag
        val p = Oeffnungszeiten.lesen("Mo-Fr 08:00-12:00,14:00-18:00")!!
        assertEquals(Oeffnungszeiten.Stand(false, "öffnet um 14:00"), p.stand(am(2, 13)))
    }

    @Test
    fun kommentarAmRegelende() {
        val o = Oeffnungszeiten.lesen("Mo,Tu,Th 09:00-13:00,15:00-17:30; We 09:00-13:00; Fr 09:00-13:00, \"nach Vereinbarung\"")!!
        assertEquals(Oeffnungszeiten.Stand(true, "schließt um 13:00"), o.stand(am(0, 10, 40)))
        assertEquals("nach Vereinbarung", o.kommentar)
        assertEquals("09:00–13:00", o.woche()[4].second)
    }

    @Test
    fun unlesbarGibtNull() {
        assertNull(Oeffnungszeiten.lesen("\"nach Vereinbarung\""))
        assertNull(Oeffnungszeiten.lesen("sunrise-sunset"))
    }
}
