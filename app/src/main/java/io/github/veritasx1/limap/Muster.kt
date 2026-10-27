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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import org.maplibre.android.maps.Style
import kotlin.random.Random

/**
 * Selbst erzeugte Muster für die historischen Stile (keine Fremdgrafik): Papier mit Fasern und Flecken,
 * waagerechte Wasserschraffur wie im Kupferstich, Baumsignatur wie im Messtischblatt, Strichbüschel fürs Grünland.
 * Auf Papier bekommen auch Wald, Wiese und Park dieselbe fleckige Struktur in ihrer Farbe (Olaf 26.10.: „die
 * grünflächen … zu einheitlich, während die orangenere fläche schön fleckig ist“). Alle Kacheln sind nahtlos:
 * Flecken über den Rand werden gegenüber wiederholt.
 */
object Muster {
    const val SCHRAFFUR = "muster-schraffur"
    const val WALD = "muster-wald"
    const val WIESE = "muster-wiese"
    const val PARK = "muster-park"
    const val ACKER = "muster-acker"

    /**
     * Kachelgrößen zueinander teilerfremd (Olaf 26.10.: „die dunklen flecken … wiederholen sich zu berechenbar“):
     * Flächen 97 dp nur feines Rauschen, Überlage 173 dp Sprenkel und Fasern, große weiche Flecken allein in der
     * 523-dp-Lage und dort selten – die Summe wiederholt sich erst nach 97·173·523 dp.
     */
    private const val KACHEL_DP = 97

    private fun farbe(hex: String) = android.graphics.Color.parseColor(hex)

    /** Braucht der Wald, die Wiese, der Park ein Muster (Struktur und/oder Signatur)? */
    // Papier liegt als Compose-Lage über der Karte (PapierUeberlage.kt, assets/papier); hier nur noch Signaturen,
    // weil jede fill-pattern-Lage an dichten Stellen teuer ist (Michelle 0.1.37: bis 33 % zu späte Bilder).
    fun waldMuster(f: Farbsatz) = f.waldMuster
    fun wieseMuster(f: Farbsatz) = f.wieseMuster
    fun parkMuster(f: Farbsatz) = (f.wieseMuster && f.park == null) || f.parkBaumschlag

    /** Die Muster, die [f] braucht. */
    fun bilder(f: Farbsatz, dichte: Float): Map<String, Bitmap> = buildMap {
        if (f.ackerStreifen) put(ACKER, acker(f, dichte))
        if (f.wasserSchraffur) put(SCHRAFFUR, schraffur(f, dichte))
        if (f.seezeichen) putAll(Seezeichen.bilder(dichte))
        if (waldMuster(f)) put(WALD, flaeche(f.wald, false, dichte).also { if (f.waldMuster) baeume(it, f, dichte) })
        if (wieseMuster(f)) put(WIESE, flaeche(f.gruen, false, dichte).also { if (f.wieseMuster) bueschel(it, f, dichte) })
        if (parkMuster(f)) put(PARK, flaeche(f.park ?: f.gruen, false, dichte)
            .also { if (f.parkBaumschlag) baeume(it, f, dichte) else if (f.wieseMuster && f.park == null) bueschel(it, f, dichte) })
    }

    /**
     * Stil-Bauer mit den Mustern für [org.maplibre.android.maps.MapLibreMap.setStyle]. Nicht für den MapSnapshotter:
     * Dort fügt MapLibre Builder-Bilder schon im Konstruktor ein, bevor das native Gegenstück steht – Absturz
     * „invalid native peer“ (0.1.33). Beim Snapshotter die Bilder nach dem Erzeugen mit addImage geben.
     */
    fun mitBildern(builder: Style.Builder, f: Farbsatz, dichte: Float, papier: Bitmap? = null): Style.Builder {
        bilder(f, dichte).forEach { (id, b) -> builder.withImage(id, b) }
        if (papier != null && (f.papier || f.papierUeber)) builder.withImage(PAPIER_MUSTER, papier)
        return builder
    }

    /** Kachel in [grund]; mit [papier] leicht fleckig (Sprenkel, Fasern). Seit 0.1.38 nur noch ohne – das Papier ist eine eigene Rasterlage. */
    private fun flaeche(grund: String, papier: Boolean, d: Float): Bitmap {
        val n = (KACHEL_DP * d).toInt()
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(farbe(grund))
        if (!papier) return b
        val zufall = Random(grund.hashCode() xor 1849) // fest je Farbe: bei jedem Start gleich, je Fläche anders
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // nahtlos: was über den Rand ragt, gegenüber noch einmal
        fun kreis(x: Float, y: Float, r: Float) {
            for (dx in -1..1) for (dy in -1..1) c.drawCircle(x + dx * n, y + dy * n, r, p)
        }
        // Nur kleinere, sehr weiche Wolken je Fläche; die großen Flecken liegen in der 523-dp-Lage
        p.maskFilter = android.graphics.BlurMaskFilter(6 * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
        repeat(5) {
            p.color = if (it % 2 == 0) 0x0A603A10 else 0x0EFFFFFF
            kreis(zufall.nextFloat() * n, zufall.nextFloat() * n, (4 + zufall.nextFloat() * 6) * d)
        }
        p.maskFilter = null
        // feine Sprenkel
        repeat(n * n / 40) {
            p.color = if (zufall.nextBoolean()) 0x0F5A3A10 else 0x12FFFFFF
            kreis(zufall.nextFloat() * n, zufall.nextFloat() * n, (0.4f + zufall.nextFloat()) * d)
        }
        // Fasern
        p.strokeWidth = 0.6f * d
        p.color = 0x0C4A2E0E
        repeat(n / 6) {
            val x = zufall.nextFloat() * n; val y = zufall.nextFloat() * n
            val ex = x + (zufall.nextFloat() - 0.5f) * 14 * d; val ey = y + (zufall.nextFloat() - 0.5f) * 4 * d
            for (dx in -1..1) for (dy in -1..1) c.drawLine(x + dx * n, y + dy * n, ex + dx * n, ey + dy * n, p)
        }
        return b
    }

    /** Ackerstreifen: drei Ockertöne in ungleich breiten Bändern, leicht schräg, auf Papierstruktur. */
    private fun acker(f: Farbsatz, d: Float): Bitmap {
        val b = flaeche(f.acker, false, d)
        val c = Canvas(b)
        val n = b.width.toFloat()
        val toene = intArrayOf(0x22B08A3A, 0x00000000, 0x1A6A5A20, 0x14FFFFFF)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var y = 0f
        var i = 0
        val breiten = floatArrayOf(10f, 7f, 13f, 6f, 9f, 11f)
        while (y < n) {
            val h = breiten[i % breiten.size] * d
            p.color = toene[i % toene.size]
            c.drawRect(0f, y, n, (y + h).coerceAtMost(n), p)
            y += h; i++
        }
        return b
    }

    private fun schraffur(f: Farbsatz, d: Float): Bitmap {
        val w = (16 * d).toInt(); val h = (4 * d).toInt().coerceAtLeast(3)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(farbe(f.wasser))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = farbe(f.uferLinie ?: f.wasserText); strokeWidth = 0.55f * d; alpha = 150 }
        c.drawLine(0f, h / 2f, w.toFloat(), h / 2f, p)
        return b
    }

    /** Grünland-Signatur: Strichbüschel im 24-dp-Raster versetzt; schwarz bei Stichen, sonst im Waldgrün (TK25). */
    private fun bueschel(b: Bitmap, f: Farbsatz, d: Float) {
        val c = Canvas(b)
        val stich = f.wald.equals(f.gruen, true) || f.text == "#111111"
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = farbe(if (stich) f.text else f.wald); strokeWidth = 0.6f * d; alpha = if (stich) 170 else 255 }
        val raster = 24 * d
        val h = 2.6f * d
        var y = 0
        while (y * raster < b.height) {
            var x = 0
            while (x * raster < b.width) {
                val px = x * raster + raster * (if (y % 2 == 0) 0.25f else 0.75f)
                val py = y * raster + raster * 0.6f
                c.drawLine(px, py, px - 1.1f * d, py - h * 0.8f, p)
                c.drawLine(px, py, px, py - h, p)
                c.drawLine(px, py, px + 1.1f * d, py - h * 0.8f, p)
                x++
            }
            y++
        }
    }

    /** Laubwald-Kringel im 22-dp-Raster versetzt wie in der Messtischblatt-Signatur. */
    private fun baeume(b: Bitmap, f: Farbsatz, d: Float) {
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = farbe(f.text); style = Paint.Style.STROKE; strokeWidth = 0.7f * d; alpha = 170 }
        val raster = b.width / 4f
        for (y in 0 until 4) for (x in 0 until 4) {
            c.drawCircle(x * raster + raster * (if (y % 2 == 0) 0.3f else 0.8f), y * raster + raster * 0.5f, 2.2f * d, p)
        }
    }
}
