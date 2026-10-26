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
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.gestures.ShoveGestureDetector
import org.maplibre.android.maps.MapLibreMap

/**
 * Neigen mit zwei Fingern wie Apple (Olaf 26.10.: „äußerst mühsam“). MapLibre kippt nur 0,1° je Pixel
 * (auf dem g84 240 dp Weg für 60°), startet erst nach großer Bewegung und nur bei fast waagerecht
 * liegenden Fingern. Eigener Hörer mit 0,4° je dp, kleinerer Schwelle und weiterem Fingerwinkel;
 * Verschieben ist währenddessen gesperrt wie bei MapLibre, Zoomen und Drehen schließt MapLibre schon aus.
 */
object Neigen {
    private const val GRAD_JE_DP = 0.4f
    private const val SCHWELLE_DP = 8f
    private const val MAX_FINGERWINKEL = 40f

    fun einrichten(context: Context, karte: MapLibreMap) {
        val dichte = context.resources.displayMetrics.density
        val gesten = karte.gesturesManager
        gesten.shoveGestureDetector.pixelDeltaThreshold = SCHWELLE_DP * dichte
        gesten.shoveGestureDetector.maxShoveAngle = MAX_FINGERWINKEL
        gesten.setShoveGestureListener(object : ShoveGestureDetector.OnShoveGestureListener {
            override fun onShoveBegin(detector: ShoveGestureDetector): Boolean {
                if (!karte.uiSettings.isTiltGesturesEnabled) return false
                karte.cancelTransitions()
                gesten.moveGestureDetector.isEnabled = false
                return true
            }

            override fun onShove(detector: ShoveGestureDetector, deltaPixelsSinceLast: Float, deltaPixelsSinceStart: Float): Boolean {
                val neu = (karte.cameraPosition.tilt - deltaPixelsSinceLast / dichte * GRAD_JE_DP).coerceIn(0.0, 60.0)
                karte.moveCamera(CameraUpdateFactory.tiltTo(neu))
                return true
            }

            override fun onShoveEnd(detector: ShoveGestureDetector, velocityX: Float, velocityY: Float) {
                gesten.moveGestureDetector.isEnabled = true
            }
        })
    }
}
