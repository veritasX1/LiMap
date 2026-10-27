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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader

/**
 * Papierstruktur der historischen Stile als Muster IM Kartenstil (51beacf9, Olaf 27.10.: „die papierstruktur wird
 * ständig neu berechnet und wandert nicht mit den elementen beim fahren“). Bis 0.1.73 lag sie als Compose-Ebene
 * über der Karte, die nur verschoben und gedreht wurde – ohne Zoom und ohne Neigung, und gedreht sprang das Muster
 * an der Kachelgrenze. Jetzt ist sie eine Fläche mit fill-pattern über den Flächen und Linien, unter der Schrift:
 * MapLibre zeichnet sie in der Kartenebene, also wandert sie beim Verschieben, Drehen, Zoomen und Neigen mit und
 * blendet zwischen ganzen Zoomstufen weich über.
 *
 * Das Muster: beide Asset-Kacheln (fein.png 512 px, fein2.png auf 1024 px gestreckt) in eine Kachel verrechnet,
 * abgelegt in halber Auflösung (512 px) und mit halber Gerätedichte auf 1024 Gerätepixel gezogen.
 */
const val PAPIER_MUSTER = "papier-muster"

fun papierMuster(context: Context): Bitmap {
    // Halbe Auflösung wie die frühere Compose-Lage (Michelle 0.1.74: volle 1024 px kosteten ≈ 9 Pp. späte Bilder);
    // über die halbe Dichte trotzdem 1024 Gerätepixel groß
    val seite = 512
    val b = Bitmap.createBitmap(seite, seite, Bitmap.Config.ARGB_8888)
    val leinwand = android.graphics.Canvas(b)
    for ((datei, kachel) in listOf("fein.png" to 512, "fein2.png" to 1024)) {
        val quelle = context.assets.open("papier/$datei").use { BitmapFactory.decodeStream(it) }
        val shader = BitmapShader(quelle, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(kachel / 1024f, kachel / 1024f) })
        }
        leinwand.drawRect(0f, 0f, seite.toFloat(), seite.toFloat(), Paint().apply { this.shader = shader; isFilterBitmap = true })
        quelle.recycle()
    }
    // MapLibre rechnet die Mustergröße über die Bitmap-Dichte: halbe Gerätedichte = 1 Bitmap-Pixel je 2 Gerätepixel
    b.density = context.resources.displayMetrics.densityDpi / 2
    return b
}
