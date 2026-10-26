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

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/**
 * UTM und MGRS auf WGS84 (fd5a746c), Krüger-Reihen nach Karney (6. Ordnung, Fehler < 1 mm im Streifen).
 * Ohne Sonderzonen Norwegen/Spitzbergen – für Schleswig-Holstein und Mitteleuropa nicht nötig.
 */
object Utm {
    data class Punkt(val zone: Int, val nord: Boolean, val ost: Double, val nordwert: Double)

    private const val A = 6378137.0
    private const val F = 1 / 298.257223563
    private const val K0 = 0.9996
    private const val FALSCH_OST = 500000.0
    private const val FALSCH_NORD_SUED = 10000000.0
    private val N = F / (2 - F)
    private val A_GROSS = A / (1 + N) * (1 + N * N / 4 + N * N * N * N / 64)
    private val ALPHA = doubleArrayOf(
        N / 2 - 2 * N * N / 3 + 5 * N * N * N / 16,
        13 * N * N / 48 - 3 * N * N * N / 5,
        61 * N * N * N / 240,
    )
    private val BETA = doubleArrayOf(
        N / 2 - 2 * N * N / 3 + 37 * N * N * N / 96,
        N * N / 48 + N * N * N / 15,
        17 * N * N * N / 480,
    )
    private val DELTA = doubleArrayOf(
        2 * N - 2 * N * N / 3 - 2 * N * N * N,
        7 * N * N / 3 - 8 * N * N * N / 5,
        56 * N * N * N / 15,
    )

    fun zone(lon: Double) = (floor((lon + 180) / 6).toInt() % 60) + 1
    fun mittelmeridian(zone: Int) = (zone - 1) * 6 - 180 + 3.0

    fun nachUtm(lat: Double, lon: Double, zoneFest: Int? = null): Punkt {
        val z = zoneFest ?: zone(lon)
        val phi = Math.toRadians(lat)
        val dl = Math.toRadians(lon - mittelmeridian(z))
        val e = 2 * sqrt(N) / (1 + N)
        val t = sinh(atanh(sin(phi)) - e * atanh(e * sin(phi)))
        val xi = atan(t / cos(dl))
        val eta = atanh(sin(dl) / sqrt(1 + t * t))
        var x = eta
        var y = xi
        for (j in 1..3) {
            x += ALPHA[j - 1] * cos(2 * j * xi) * sinh(2 * j * eta)
            y += ALPHA[j - 1] * sin(2 * j * xi) * cosh(2 * j * eta)
        }
        val ost = FALSCH_OST + K0 * A_GROSS * x
        var nordwert = K0 * A_GROSS * y
        if (lat < 0) nordwert += FALSCH_NORD_SUED
        return Punkt(z, lat >= 0, ost, nordwert)
    }

    fun nachGeo(p: Punkt): Pair<Double, Double> {
        val xi = (if (p.nord) p.nordwert else p.nordwert - FALSCH_NORD_SUED) / (K0 * A_GROSS)
        val eta = (p.ost - FALSCH_OST) / (K0 * A_GROSS)
        var xi2 = xi
        var eta2 = eta
        for (j in 1..3) {
            xi2 -= BETA[j - 1] * sin(2 * j * xi) * cosh(2 * j * eta)
            eta2 -= BETA[j - 1] * cos(2 * j * xi) * sinh(2 * j * eta)
        }
        val chi = kotlin.math.asin(sin(xi2) / cosh(eta2))
        var phi = chi
        for (j in 1..3) phi += DELTA[j - 1] * sin(2 * j * chi)
        val lon = mittelmeridian(p.zone) + Math.toDegrees(atan(sinh(eta2) / cos(xi2)))
        return Math.toDegrees(phi) to lon
    }

    private fun atanh(x: Double) = 0.5 * kotlin.math.ln((1 + x) / (1 - x))

    // MGRS
    private const val BAENDER = "CDEFGHJKLMNPQRSTUVWX"
    private val SPALTEN = arrayOf("STUVWXYZ", "ABCDEFGH", "JKLMNPQR")
    private const val ZEILEN = "ABCDEFGHJKLMNPQRSTUV"

    fun band(lat: Double): Char = BAENDER[((lat.coerceIn(-80.0, 83.99) + 80) / 8).toInt().coerceAtMost(19)]

    /** 100-km-Quadrat, z. B. „NF“ (Kiel in 32U). */
    fun quadrat(zone: Int, ost: Double, nordwert: Double): String {
        val spalte = SPALTEN[zone % 3][(floor(ost / 100000).toInt() - 1).coerceIn(0, 7)]
        val versatz = if (zone % 2 == 0) 5 else 0
        val zeile = ZEILEN[((floor(nordwert / 100000).toInt() + versatz) % 20 + 20) % 20]
        return "$spalte$zeile"
    }

    /** MGRS mit [stellen] Ziffern je Achse (5 = 1 m, 4 = 10 m, 3 = 100 m), z. B. „32U NF 73366 19821“. */
    fun mgrs(lat: Double, lon: Double, stellen: Int = 5): String {
        val p = nachUtm(lat, lon)
        val teiler = Math.pow(10.0, (5 - stellen).toDouble())
        val o = (floor(p.ost % 100000 / teiler)).toInt()
        val n = (floor(p.nordwert % 100000 / teiler)).toInt()
        return "${p.zone}${band(lat)} ${quadrat(p.zone, p.ost, p.nordwert)} %0${stellen}d %0${stellen}d".format(o, n)
    }
}
