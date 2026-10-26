/*
 * Copyright 2026, LiSoftware
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.veritasx1.limap

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * World Magnetic Model WMM2025 (gemeinfrei, NOAA/NCEI + BGS), eigene Kugelfunktionsreihe bis Grad 12 nach dem
 * WMM-Bericht. Ersetzt android.hardware.GeomagneticField, das auf dem g84 ein älteres Modell rechnet (Missweisung
 * in SH +0,2° zu hoch, Michelle gegen NOAA 26.10.). Gültig 2025.0–2030.0; Koeffizienten aus [cof] (WMM.COF-Text).
 */
class Wmm(cof: String) {
    data class Feld(val x: Double, val y: Double, val z: Double) {
        val h get() = hypot(x, y)
        /** Missweisung (Deklination) in Grad, östlich positiv. */
        val missweisung get() = Math.toDegrees(atan2(y, x))
        val inklination get() = Math.toDegrees(atan2(z, h))
    }

    val epoche: Double
    private val g = Array(N + 1) { DoubleArray(N + 1) }
    private val h = Array(N + 1) { DoubleArray(N + 1) }
    private val gPunkt = Array(N + 1) { DoubleArray(N + 1) }
    private val hPunkt = Array(N + 1) { DoubleArray(N + 1) }

    init {
        val zeilen = cof.lines().map { it.trim() }.filter { it.isNotEmpty() }
        epoche = zeilen.first().split(Regex("\\s+"))[0].toDouble()
        for (z in zeilen.drop(1)) {
            if (z.startsWith("9999")) break
            val t = z.split(Regex("\\s+"))
            val n = t[0].toInt(); val m = t[1].toInt()
            g[n][m] = t[2].toDouble(); h[n][m] = t[3].toDouble()
            gPunkt[n][m] = t[4].toDouble(); hPunkt[n][m] = t[5].toDouble()
        }
    }

    /** Feld in nT bei geodätischer Breite/Länge (Grad), Höhe über dem WGS84-Ellipsoid (km), Dezimaljahr. */
    fun feld(lat: Double, lon: Double, hoeheKm: Double, jahr: Double): Feld {
        val dt = jahr - epoche
        val phi = Math.toRadians(lat)
        val lam = Math.toRadians(lon)
        // Geodätisch → geozentrisch
        val e2 = F * (2 - F)
        val rc = A / sqrt(1 - e2 * sin(phi) * sin(phi))
        val p = (rc + hoeheKm) * cos(phi)
        val zz = (rc * (1 - e2) + hoeheKm) * sin(phi)
        val r = hypot(p, zz)
        val phiS = asin(zz / r)
        // Schmidt-quasinormierte Legendre-Funktionen in cos θ (θ = geozentrische Kobreite) und ihre Ableitung nach θ
        val theta = Math.PI / 2 - phiS
        val ct = cos(theta); val st = sin(theta)
        val pnm = Array(N + 1) { DoubleArray(N + 1) }
        val dp = Array(N + 1) { DoubleArray(N + 1) }
        pnm[0][0] = 1.0
        for (m in 1..N) pnm[m][m] = (if (m == 1) 1.0 else sqrt((2.0 * m - 1) / (2.0 * m))) * st * pnm[m - 1][m - 1]
        for (m in 0..N) for (n in m + 1..N) {
            val vor2 = if (n - 2 >= m) pnm[n - 2][m] else 0.0
            pnm[n][m] = ((2.0 * n - 1) * ct * pnm[n - 1][m] - sqrt(((n - 1.0) * (n - 1) - m * m)) * vor2) / sqrt((n * n - m * m).toDouble())
        }
        for (n in 1..N) for (m in 0..n) {
            val vor = if (n - 1 >= m) pnm[n - 1][m] else 0.0
            dp[n][m] = (n * ct * pnm[n][m] - sqrt((n * n - m * m).toDouble()) * vor) / st
        }
        var xs = 0.0; var ys = 0.0; var zs = 0.0
        for (n in 1..N) {
            val f = (RE / r).pow(n + 2)
            for (m in 0..n) {
                val gt = g[n][m] + dt * gPunkt[n][m]
                val ht = h[n][m] + dt * hPunkt[n][m]
                val cm = cos(m * lam); val sm = sin(m * lam)
                xs += f * (gt * cm + ht * sm) * dp[n][m]
                ys += f * m * (gt * sm - ht * cm) * pnm[n][m] / st
                zs -= f * (n + 1) * (gt * cm + ht * sm) * pnm[n][m]
            }
        }
        // Geozentrisch → geodätisch drehen
        val psi = phiS - phi
        return Feld(xs * cos(psi) - zs * sin(psi), ys, xs * sin(psi) + zs * cos(psi))
    }

    companion object {
        const val N = 12
        private const val A = 6378.137
        private const val F = 1 / 298.257223563
        private const val RE = 6371.2

        @Volatile private var geladen: Wmm? = null

        /** Aus assets/wmm/WMM2025.COF, einmal je Prozess. */
        fun aus(context: android.content.Context): Wmm =
            geladen ?: Wmm(context.assets.open("wmm/WMM2025.COF").bufferedReader().readText()).also { geladen = it }

        /** Dezimaljahr für [zeit] (Millisekunden). */
        fun jahr(zeit: Long): Double {
            val d = java.time.Instant.ofEpochMilli(zeit).atZone(java.time.ZoneOffset.UTC).toLocalDate()
            return d.year + (d.dayOfYear - 1) / (if (d.isLeapYear) 366.0 else 365.0)
        }
    }
}
