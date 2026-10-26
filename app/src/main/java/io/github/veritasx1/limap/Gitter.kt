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

import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.symbolPlacement
import org.maplibre.android.style.layers.PropertyFactory.symbolSpacing
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.ceil
import kotlin.math.floor

/**
 * UTM/MGRS-Gitter (fd5a746c), von der App für den sichtbaren Ausschnitt gerechnet: Linien in UTM-Metern, als
 * gebogene Linien in Länge/Breite zurückgerechnet, Beschriftung wie auf Militärkarten (zwei Ziffern der
 * Kilometer, an 100-km-Linien das Quadrat). Maschenweite nach Zoom: 100 km, 10 km, 1 km, 100 m.
 */
object Gitter {
    private const val QUELLE = "gitter"
    private const val LINIEN = "gitter-linien"
    private const val TEXT = "gitter-text"

    /** Linienfarben: kräftiges Blau wie das Gitter topographischer Karten. */
    data class Aussehen(val farbe: String, val halo: String)

    fun masche(zoom: Double) = when {
        zoom < 7.5 -> 100_000
        zoom < 10.5 -> 10_000
        zoom < 14.5 -> 1_000
        else -> 100
    }

    /** GeoJSON der Gitterlinien für [grenzen] beim [zoom]. */
    fun geojson(grenzen: LatLngBounds, zoom: Double): String {
        val mitteLon = (grenzen.longitudeWest + grenzen.longitudeEast) / 2
        val zone = Utm.zone(mitteLon)
        val ecken = listOf(
            grenzen.latitudeSouth to grenzen.longitudeWest, grenzen.latitudeSouth to grenzen.longitudeEast,
            grenzen.latitudeNorth to grenzen.longitudeWest, grenzen.latitudeNorth to grenzen.longitudeEast,
        ).map { (b, l) -> Utm.nachUtm(b, l, zone) }
        val schritt = masche(zoom).toDouble()
        val oMin = floor(ecken.minOf { it.ost } / schritt) * schritt - schritt
        val oMax = ceil(ecken.maxOf { it.ost } / schritt) * schritt + schritt
        val nMin = floor(ecken.minOf { it.nordwert } / schritt) * schritt - schritt
        val nMax = ceil(ecken.maxOf { it.nordwert } / schritt) * schritt + schritt
        val features = JSONArray()
        val nordHalb = grenzen.latitudeSouth >= 0
        fun linie(punkte: List<Pair<Double, Double>>, wert: Double, senkrecht: Boolean) {
            val koords = JSONArray()
            punkte.forEach { (o, n) ->
                val (b, l) = Utm.nachGeo(Utm.Punkt(zone, nordHalb, o, n))
                koords.put(JSONArray().put(l).put(b))
            }
            val hundert = wert % 100_000 == 0.0
            // Beschriftung: Kilometer zweistellig („73“), bei 100 m drei Stellen („733“), an 100-km-Linien die Kilometer ganz
            val km = (wert / 1000).toLong()
            val text = when {
                schritt >= 100_000 -> "${km}"
                schritt >= 1_000 -> "%02d".format(km % 100)
                else -> "%03d".format(((wert / 100).toLong()) % 1000)
            }
            features.put(JSONObject().put("type", "Feature")
                .put("properties", JSONObject().put("t", text).put("stark", hundert || (schritt < 1000 && wert % 1000 == 0.0)).put("senkrecht", senkrecht))
                .put("geometry", JSONObject().put("type", "LineString").put("coordinates", koords)))
        }
        val teile = 24
        var o = oMin
        var anzahl = 0
        while (o <= oMax && anzahl < 120) {
            linie((0..teile).map { i -> o to nMin + (nMax - nMin) * i / teile }, o, true)
            o += schritt; anzahl++
        }
        var n = nMin
        anzahl = 0
        while (n <= nMax && anzahl < 120) {
            linie((0..teile).map { i -> oMin + (oMax - oMin) * i / teile to n }, n, false)
            n += schritt; anzahl++
        }
        return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
    }

    fun zeigen(stil: Style, geojson: String?, aussehen: Aussehen) {
        if (!stil.isFullyLoaded) return
        if (geojson == null) {
            stil.getLayer(TEXT)?.let { stil.removeLayer(it) }
            stil.getLayer(LINIEN)?.let { stil.removeLayer(it) }
            stil.getSource(QUELLE)?.let { stil.removeSource(it) }
            return
        }
        val quelle = stil.getSourceAs<GeoJsonSource>(QUELLE) ?: GeoJsonSource(QUELLE).also { stil.addSource(it) }
        if (stil.getLayer(LINIEN) == null) {
            stil.addLayer(LineLayer(LINIEN, QUELLE).withProperties(
                lineColor(aussehen.farbe),
                lineWidth(Expression.switchCase(Expression.get("stark"), Expression.literal(1.6f), Expression.literal(0.8f))),
                lineOpacity(0.85f),
            ))
            stil.addLayer(SymbolLayer(TEXT, QUELLE).withProperties(
                symbolPlacement("line"), symbolSpacing(260f),
                textField(Expression.get("t")), textFont(arrayOf("Noto Sans Medium")), textSize(11f),
                textColor(aussehen.farbe), textHaloColor(aussehen.halo), textHaloWidth(1.5f),
            ))
        }
        quelle.setGeoJson(geojson)
    }
}
