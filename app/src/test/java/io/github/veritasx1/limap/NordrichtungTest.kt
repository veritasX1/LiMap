package io.github.veritasx1.limap

import org.junit.Assert.assertEquals
import org.junit.Test

class NordrichtungTest {
    @Test
    fun konvergenzNullAmMittelmeridianUndVorzeichen() {
        assertEquals(0.0, Nordrichtung.konvergenz(54.0, 9.0), 1e-12)
        // Kiel 10,12° O liegt östlich des Mittelmeridians 9° → positiv; ≈ atan(tan 1,12° · sin 54,32°) ≈ 0,91°
        assertEquals(0.911, Nordrichtung.konvergenz(54.3233, 10.1228), 0.005)
        assertEquals(-Nordrichtung.konvergenz(54.0, 10.0), Nordrichtung.konvergenz(54.0, 8.0), 1e-12)
    }

    @Test
    fun strich() {
        assertEquals(6400.0, Nordrichtung.strich(360.0), 1e-9)
        assertEquals(17.78, Nordrichtung.strich(1.0), 0.01)
    }
}
