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

import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** Markierung des gewählten Suchtreffers (roter Punkt mit weißem Rand); die Ortskarte folgt mit c59661d7. */
object Auswahl {
    private const val QUELLE = "auswahl"
    private const val EBENE = "auswahl-punkt"

    fun zeigen(stil: Style, treffer: Treffer?) {
        if (!stil.isFullyLoaded) return
        val quelle = stil.getSourceAs<GeoJsonSource>(QUELLE) ?: GeoJsonSource(QUELLE).also { stil.addSource(it) }
        if (stil.getLayer(EBENE) == null) {
            stil.addLayer(
                CircleLayer(EBENE, QUELLE).withProperties(
                    circleRadius(9f), circleColor("#FF3B30"), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f),
                )
            )
        }
        if (treffer == null) quelle.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        else quelle.setGeoJson(Point.fromLngLat(treffer.lon, treffer.lat))
    }
}
