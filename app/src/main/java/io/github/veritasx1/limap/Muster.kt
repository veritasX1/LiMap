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
 * waagerechte Wasserschraffur wie im Kupferstich, Baumsignatur wie im Messtischblatt. Farben aus dem Farbsatz.
 */
object Muster {
    const val PAPIER = "muster-papier"
    const val SCHRAFFUR = "muster-schraffur"
    const val BAEUME = "muster-baeume"

    private fun farbe(hex: String) = android.graphics.Color.parseColor(hex)

    /** Die Muster, die [f] braucht. */
    fun bilder(f: Farbsatz, dichte: Float): Map<String, Bitmap> = buildMap {
        if (f.papier) put(PAPIER, papier(f, dichte))
        if (f.wasserSchraffur) put(SCHRAFFUR, schraffur(f, dichte))
        if (f.waldMuster) put(BAEUME, baeume(f, dichte))
    }

    /**
     * Stil-Bauer mit den Mustern für [org.maplibre.android.maps.MapLibreMap.setStyle]. Nicht für den MapSnapshotter:
     * Dort fügt MapLibre Builder-Bilder schon im Konstruktor ein, bevor das native Gegenstück steht – Absturz
     * „invalid native peer“ (0.1.33). Beim Snapshotter die Bilder nach dem Erzeugen mit addImage geben.
     */
    fun mitBildern(builder: Style.Builder, f: Farbsatz, dichte: Float): Style.Builder {
        bilder(f, dichte).forEach { (id, b) -> builder.withImage(id, b) }
        return builder
    }

    private fun papier(f: Farbsatz, d: Float): Bitmap {
        val n = (96 * d).toInt()
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(farbe(f.land))
        val zufall = Random(1849) // fest: das Muster soll bei jedem Start gleich aussehen
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // feine helle und dunkle Flecken
        repeat(n * n / 40) {
            p.color = if (zufall.nextBoolean()) 0x0F5A3A10 else 0x12FFFFFF
            c.drawCircle(zufall.nextFloat() * n, zufall.nextFloat() * n, (0.4f + zufall.nextFloat()) * d, p)
        }
        // Fasern
        p.strokeWidth = 0.6f * d
        repeat(n / 6) {
            p.color = 0x0C4A2E0E
            val x = zufall.nextFloat() * n; val y = zufall.nextFloat() * n
            c.drawLine(x, y, x + (zufall.nextFloat() - 0.5f) * 14 * d, y + (zufall.nextFloat() - 0.5f) * 4 * d, p)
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

    private fun baeume(f: Farbsatz, d: Float): Bitmap {
        val n = (22 * d).toInt()
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(farbe(f.wald))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = farbe(f.text); style = Paint.Style.STROKE; strokeWidth = 0.7f * d; alpha = 170
        }
        // Laubwald-Kringel versetzt wie in der Messtischblatt-Signatur
        val r = 2.2f * d
        c.drawCircle(n * 0.25f, n * 0.3f, r, p)
        c.drawCircle(n * 0.75f, n * 0.8f, r, p)
        return b
    }
}
