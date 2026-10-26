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

import android.hardware.GeomagneticField
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import li.material.LiGlas
import li.material.LiGlasQuelle
import li.material.liGlasFlaeche
import kotlin.math.atan
import kotlin.math.sin
import kotlin.math.tan

/** Nordrichtungen für einen Punkt (5afa410c): alles in Grad, östlich positiv. */
object Nordrichtung {
    /** Meridiankonvergenz: Winkel von Geographisch-Nord nach Gitter-Nord (UTM), östlich des Mittelmeridians positiv. */
    fun konvergenz(lat: Double, lon: Double): Double {
        val dl = Math.toRadians(lon - Utm.mittelmeridian(Utm.zone(lon)))
        return Math.toDegrees(atan(tan(dl) * sin(Math.toRadians(lat))))
    }

    /**
     * Missweisung (Deklination) nach WMM2025 aus eigener Rechnung ([Wmm]). Androids GeomagneticField lag auf dem
     * g84 in SH +0,2° neben NOAA (älteres Modell), deshalb nicht mehr verwendet.
     */
    fun missweisung(wmm: Wmm, lat: Double, lon: Double, zeit: Long = System.currentTimeMillis()): Double =
        wmm.feld(lat, lon, 0.0, Wmm.jahr(zeit)).missweisung

    /** Zum Vergleich im Log: was Android selbst rechnet. */
    fun missweisungAndroid(lat: Double, lon: Double, zeit: Long = System.currentTimeMillis()): Double =
        GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, zeit).declination.toDouble()

    /** NATO-Strich: Vollkreis = 6400. */
    fun strich(grad: Double) = grad * 6400.0 / 360.0

    fun text(grad: Double): String {
        val r = if (grad >= 0) "O" else "W"
        return "%.1f° %s = %.0f Strich".format(kotlin.math.abs(grad), r, kotlin.math.abs(strich(grad))).replace('.', ',')
    }
}

/**
 * Nordrichtungsdiagramm wie am Kartenrand: Stern = Geographisch-Nord, GN = Gitter-Nord (senkrecht, Bezug),
 * Halbpfeil = Magnetisch-Nord; Winkel übertrieben gezeichnet, Werte daneben in Grad und Strich.
 */
@Composable
fun NordDiagramm(lat: Double, lon: Double, dunkel: Boolean, glas: LiGlasQuelle, modifier: Modifier = Modifier) {
    val gamma = Nordrichtung.konvergenz(lat, lon)
    val wmm = Wmm.aus(androidx.compose.ui.platform.LocalContext.current)
    val delta = Nordrichtung.missweisung(wmm, lat, lon)
    val nadel = delta - gamma // Nadelabweichung gegen Gitter-Nord
    // Messpunkt für Michelle (logcat -s LiMapNord); Missweisung kommt aus GeomagneticField selbst
    androidx.compose.runtime.LaunchedEffect(Math.round(lat * 1e4), Math.round(lon * 1e4)) {
        android.util.Log.d("LiMapNord", "lat=%.5f lon=%.5f konvergenz=%.4f° missweisung=%.4f° (WMM2025 eigen; Android %.4f°) nadel=%.4f°".format(
            java.util.Locale.ROOT, lat, lon, gamma, delta, Nordrichtung.missweisungAndroid(lat, lon), nadel))
    }
    val farbe = Color(if (dunkel) 0xFFEBEBF5 else 0xFF000000)
    val grau = Color(if (dunkel) 0xFFA1A1A8 else 0xFF555555)
    val beschreibung = "Nordrichtungen: Missweisung ${Nordrichtung.text(delta)}, Meridiankonvergenz ${Nordrichtung.text(gamma)}, " +
        "Nadelabweichung ${Nordrichtung.text(nadel)}"
    Row(
        modifier
            .liGlasFlaeche(glas, RoundedCornerShape(16.dp), LiGlas.KLEIN, nennungToenung(dunkel), dunkel, frost = GLAS_FROST)
            .padding(10.dp)
            .semantics { contentDescription = beschreibung },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(52.dp, 64.dp)) {
            val unten = Offset(size.width / 2, size.height - 2.dp.toPx())
            val laenge = size.height - 10.dp.toPx()
            val b = 1.4.dp.toPx()
            // Winkel zur Lesbarkeit übertrieben (×4, höchstens 30°), Richtung wie in Wirklichkeit
            fun zeige(winkel: Double) = (winkel * 4).coerceIn(-30.0, 30.0).toFloat()
            // Gitter-Nord: senkrecht mit „GN“
            drawLine(farbe, unten, Offset(unten.x, unten.y - laenge), b)
            // Geographisch-Nord: Stern an der Spitze; Linie um −γ gegen GN gedreht
            rotate(-zeige(gamma), unten) {
                drawLine(farbe, unten, Offset(unten.x, unten.y - laenge * 0.92f), b)
                val spitze = Offset(unten.x, unten.y - laenge * 0.92f - 4.dp.toPx())
                val stern = Path()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) 4.dp.toPx() else 1.7.dp.toPx()
                    val w = Math.toRadians(i * 36.0 - 90)
                    val x = spitze.x + r * kotlin.math.cos(w).toFloat()
                    val y = spitze.y + r * kotlin.math.sin(w).toFloat()
                    if (i == 0) stern.moveTo(x, y) else stern.lineTo(x, y)
                }
                stern.close()
                drawPath(stern, farbe)
            }
            // Magnetisch-Nord: Halbpfeil, um die Nadelabweichung gegen GN gedreht
            rotate(zeige(nadel), unten) {
                val spitze = Offset(unten.x, unten.y - laenge * 0.85f)
                drawLine(farbe, unten, spitze, b)
                drawPath(Path().apply {
                    moveTo(spitze.x, spitze.y); lineTo(spitze.x + 4.dp.toPx(), spitze.y + 9.dp.toPx()); lineTo(spitze.x, spitze.y + 7.dp.toPx()); close()
                }, farbe)
            }
        }
        Column(Modifier.padding(start = 8.dp)) {
            val s = TextStyle(color = farbe, fontSize = 11.sp)
            val k = TextStyle(color = grau, fontSize = 10.sp)
            BasicText("Missweisung", style = k); BasicText(Nordrichtung.text(delta), style = s)
            BasicText("Meridiankonvergenz", style = k); BasicText(Nordrichtung.text(gamma), style = s)
            BasicText("Nadelabweichung (GN)", style = k); BasicText(Nordrichtung.text(nadel), style = s)
        }
    }
}
