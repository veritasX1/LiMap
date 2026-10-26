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
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Shader
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.random.Random

/**
 * Papier über der ganzen Karte als ein einziger Malvorgang (0.1.38): MapLibre kennt kein Multiplizieren, und je
 * Flächenart eine fill-pattern-Lage kostete an dichten Stellen bis 33 % zu späte Bilder (Michelle, Kiel z14,5).
 * Hier legt Compose die Struktur nach dem Kartenbild mit MULTIPLY darüber – zwei teilerfremde Kacheln (173 und
 * 523 dp: Sprenkel/Fasern und seltene große Flecken), die mit der Karte wandern und sich mitdrehen.
 */
@Stable
class PapierLage {
    /** Bildschirmlage eines festen Kartenpunkts und Kartenrichtung – das Papier hängt daran. */
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var drehung by mutableFloatStateOf(0f)

    private var dichte = 0f
    private var shader: ComposeShader? = null
    private var fein: BitmapShader? = null
    private var grob: BitmapShader? = null
    private val matrix = Matrix()
    private val pinsel = Paint().apply { isFilterBitmap = true }

    fun shader(d: Float): Paint {
        if (shader == null || dichte != d) {
            dichte = d
            fein = BitmapShader(feinBild(d), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            grob = BitmapShader(grobBild(d), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            shader = ComposeShader(fein!!, grob!!, PorterDuff.Mode.MULTIPLY)
            pinsel.shader = shader
            pinsel.blendMode = android.graphics.BlendMode.MULTIPLY
        }
        matrix.reset()
        matrix.setRotate(drehung)
        matrix.postTranslate(x, y)
        fein!!.setLocalMatrix(matrix)
        grob!!.setLocalMatrix(matrix)
        // ComposeShader übernimmt die Matrizen der Kinder nur beim Erzeugen (API 33+ live); neu zusammensetzen
        shader = ComposeShader(fein!!, grob!!, PorterDuff.Mode.MULTIPLY)
        pinsel.shader = shader
        return pinsel
    }

    private fun feinBild(d: Float): Bitmap {
        val n = (173 * d).toInt()
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(android.graphics.Color.WHITE)
        val zufall = Random(1900)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun kreis(x: Float, y: Float, r: Float) { for (dx in -1..1) for (dy in -1..1) c.drawCircle(x + dx * n, y + dy * n, r, p) }
        // weiche kleine Wolken, Sprenkel, Fasern – alles nur abdunkelnd (MULTIPLY)
        p.maskFilter = android.graphics.BlurMaskFilter(6 * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
        repeat(9) { p.color = 0x0C6A4A20; kreis(zufall.nextFloat() * n, zufall.nextFloat() * n, (4 + zufall.nextFloat() * 7) * d) }
        p.maskFilter = null
        repeat(n * n / 55) {
            p.color = if (zufall.nextBoolean()) 0x145A3A10 else 0x0A7A5A30
            kreis(zufall.nextFloat() * n, zufall.nextFloat() * n, (0.4f + zufall.nextFloat()) * d)
        }
        p.strokeWidth = 0.6f * d
        p.color = 0x124A2E0E
        repeat(n / 5) {
            val x = zufall.nextFloat() * n; val y = zufall.nextFloat() * n
            val ex = x + (zufall.nextFloat() - 0.5f) * 16 * d; val ey = y + (zufall.nextFloat() - 0.5f) * 4 * d
            for (dx in -1..1) for (dy in -1..1) c.drawLine(x + dx * n, y + dy * n, ex + dx * n, ey + dy * n, p)
        }
        return b
    }

    private fun grobBild(d: Float): Bitmap {
        val n = (523 * d).toInt()
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(android.graphics.Color.WHITE)
        val zufall = Random(1829)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.maskFilter = android.graphics.BlurMaskFilter(22 * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
        repeat(7) {
            val cx = zufall.nextFloat() * n; val cy = zufall.nextFloat() * n
            p.color = 0x146A4418
            repeat(3 + zufall.nextInt(4)) {
                val x = cx + (zufall.nextFloat() - 0.5f) * 60 * d
                val y = cy + (zufall.nextFloat() - 0.5f) * 40 * d
                val r = (12 + zufall.nextFloat() * 30) * d
                for (dx in -1..1) for (dy in -1..1) c.drawCircle(x + dx * n, y + dy * n, r, p)
            }
        }
        return b
    }
}

/** Zeichnet das Papier über den Inhalt (die Karte), wenn [an]. */
fun Modifier.papier(lage: PapierLage, an: Boolean): Modifier = if (!an) this else drawWithContent {
    drawContent()
    // Lage und Drehung lesen, damit beim Verschieben neu gezeichnet wird
    lage.x; lage.y; lage.drehung
    drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, lage.shader(density)) }
}
