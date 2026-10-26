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
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Papier über der Karte (0.1.44), statisch: Verlauf der Messungen (Michelle, Kiel z14,5, zu späte Bilder) –
 * Compose MULTIPLY ≈ 22 %, MapLibre-Raster ≈ 30 %, Compose SrcOver ≈ 20 %, ohne Papier ≤ 1,2 %. Die Last war das
 * Neuzeichnen der bildschirmgroßen Lage in jedem Bild (und in jeder Glasfläche, solange sie in der Glasquelle lag).
 * Jetzt wird jede Lage einmal in eine Bitmap gerendert (in halber Auflösung, als Ebene doppelt so groß, damit sie
 * gedreht noch den Schirm deckt) und liegt als eigene Ebene über der Karte, außerhalb der Glasquelle. Beim
 * Verschieben ändern sich nur translation (modulo Kachel) und rotationZ – kein Neuzeichnen.
 */
@Stable
class PapierLage {
    /** Bildschirmlage eines festen Kartenpunkts und Kartenrichtung – das Papier hängt daran. */
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var drehung by mutableFloatStateOf(0f)
}

/** Kachelgrößen der beiden Lagen in Bildschirmpixeln (teilerfremd, wie die Asset-Kacheln 512 px). */
private val LAGEN = listOf("fein.png" to 512, "fein2.png" to 662)

@Composable
fun PapierAnsicht(lage: PapierLage, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dichte = LocalDensity.current
    val konfig = LocalConfiguration.current
    val breite = with(dichte) { konfig.screenWidthDp.dp.toPx() }
    val hoehe = with(dichte) { konfig.screenHeightDp.dp.toPx() }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        for ((datei, kachel) in LAGEN) {
            // deckt gedreht den Schirm: Diagonale plus eine Kachel zum Verschieben
            val seite = ceil(hypot(breite, hoehe) + 2 * kachel).toInt()
            val bild = remember(datei, seite) { kacheln(context, datei, kachel, seite) }
            Image(
                bild, null,
                Modifier
                    .requiredSize(with(dichte) { seite.toDp() })
                    .graphicsLayer {
                        // nur Ebenen-Eigenschaften: verschieben (modulo Kachel) und drehen, ohne neu zu zeichnen
                        translationX = ((lage.x % kachel) + kachel) % kachel - kachel / 2f
                        translationY = ((lage.y % kachel) + kachel) % kachel - kachel / 2f
                        rotationZ = lage.drehung
                    },
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}

/** Füllt eine Bitmap der Kantenlänge [seite]/2 mit der Kachel (halbe Auflösung; als Ebene doppelt so groß). */
private fun kacheln(context: Context, datei: String, kachel: Int, seite: Int): androidx.compose.ui.graphics.ImageBitmap {
    val quelle = context.assets.open("papier/$datei").use { BitmapFactory.decodeStream(it) }
    val halb = seite / 2
    val b = android.graphics.Bitmap.createBitmap(halb, halb, android.graphics.Bitmap.Config.ARGB_8888)
    val shader = BitmapShader(quelle, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
        // Asset-Kachel ist 512 px; auf [kachel] Bildschirmpixel gestreckt, in halber Auflösung abgelegt
        setLocalMatrix(Matrix().apply { setScale(kachel / 512f / 2f, kachel / 512f / 2f) })
    }
    android.graphics.Canvas(b).drawRect(0f, 0f, halb.toFloat(), halb.toFloat(), Paint().apply { this.shader = shader; isFilterBitmap = true })
    return b.asImageBitmap()
}
