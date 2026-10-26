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
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

/**
 * Papier über der Karte (0.1.43). Verlauf: 0.1.38 Compose mit MULTIPLY ≈ 22 % zu späte Bilder, 0.1.41 MapLibre-
 * Rasterlage ≈ 30 % (Michelle, Kiel z14,5). MULTIPLY ist eine erweiterte Mischung, die das Zielbild lesen muss –
 * auf der Adreno des g84 eine Bildpuffer-Kopie je Bild. Jetzt normales Alpha (SrcOver) mit den Asset-Kacheln, die
 * schon „dunkel und hell auf durchsichtig“ sind; zwei Lagen mit teilerfremder Größe (512 und 662 px), verankert an
 * einem festen Kartenpunkt, drehen mit.
 */
@Stable
class PapierLage(context: Context) {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var drehung by mutableFloatStateOf(0f)

    private fun shader(context: Context, datei: String) = BitmapShader(
        context.assets.open("papier/$datei").use { BitmapFactory.decodeStream(it) },
        Shader.TileMode.REPEAT, Shader.TileMode.REPEAT,
    )

    private val lagen = listOf(shader(context, "fein.png") to 1f, shader(context, "fein2.png") to 662f / 512f)
    private val pinsel = Paint().apply { isFilterBitmap = true }
    private val matrix = Matrix()

    fun zeichnen(canvas: android.graphics.Canvas, b: Float, h: Float) {
        for ((s, groesse) in lagen) {
            matrix.reset()
            matrix.setScale(groesse, groesse)
            matrix.postRotate(drehung)
            matrix.postTranslate(x, y)
            s.setLocalMatrix(matrix)
            pinsel.shader = s
            canvas.drawRect(0f, 0f, b, h, pinsel)
        }
    }
}

/** Zeichnet das Papier über den Inhalt (die Karte), wenn [an]. */
fun Modifier.papier(lage: PapierLage, an: Boolean): Modifier = if (!an) this else drawWithContent {
    drawContent()
    lage.x; lage.y; lage.drehung // gelesen: beim Verschieben neu zeichnen
    drawIntoCanvas { lage.zeichnen(it.nativeCanvas, size.width, size.height) }
}
