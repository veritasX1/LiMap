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
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * Nadel des gewählten Suchtreffers wie Apple (rote Nadel über dem Ort statt Punkt auf dem Namen): Symbol mit
 * Spitze unten; es selbst darf überlappen, Beschriftungen der Karte weichen ihm aus (iconIgnorePlacement aus).
 */
object Auswahl {
    private const val QUELLE = "auswahl"
    private const val EBENE = "auswahl-nadel"
    private const val BILD = "auswahl-nadel"

    fun zeigen(context: Context, stil: Style, treffer: Treffer?) {
        if (!stil.isFullyLoaded) return
        if (stil.getImage(BILD) == null) stil.addImage(BILD, nadel(context))
        val quelle = stil.getSourceAs<GeoJsonSource>(QUELLE) ?: GeoJsonSource(QUELLE).also { stil.addSource(it) }
        if (stil.getLayer(EBENE) == null) {
            stil.addLayer(
                SymbolLayer(EBENE, QUELLE).withProperties(
                    iconImage(BILD), iconAnchor("bottom"), iconAllowOverlap(true), iconIgnorePlacement(false),
                )
            )
        }
        if (treffer == null) quelle.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        else quelle.setGeoJson(Point.fromLngLat(treffer.lon, treffer.lat))
    }

    /** Rote Nadel 30×42 dp: Kreis mit weißem Punkt, darunter die Spitze. */
    private fun nadel(context: Context): Bitmap {
        val d = context.resources.displayMetrics.density
        val b = Bitmap.createBitmap((30 * d).toInt(), (42 * d).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val rot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF3B30.toInt() }
        val weiss = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val schatten = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40000000 }
        val r = 14 * d
        val mx = 15 * d
        c.drawOval(mx - 4 * d, 39 * d, mx + 4 * d, 42 * d, schatten)
        c.drawPath(Path().apply { moveTo(mx - 6 * d, 25 * d); lineTo(mx, 41 * d); lineTo(mx + 6 * d, 25 * d); close() }, rot)
        c.drawCircle(mx, 15 * d, r, weiss)
        c.drawCircle(mx, 15 * d, r - 2 * d, rot)
        c.drawCircle(mx, 15 * d, 4.5f * d, weiss)
        return b
    }
}
