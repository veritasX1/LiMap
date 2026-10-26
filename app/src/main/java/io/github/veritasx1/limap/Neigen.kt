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

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.View
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Neigen mit zwei Fingern wie Apple (74224616, Olaf: „äußerst mühsam“, mit MapLibres Shove auch nach Lockern
 * „nur bedingt leichter“). Eigene Erkennung vor MapLibre: Laufen beide Finger gleichsinnig überwiegend senkrecht
 * (|dy| > 1,5·|dx| je Finger) und ändert sich ihr Abstand um weniger als 10 %, gehört die Geste ab 4 dp dem
 * Neigen – MapLibre bekommt ein CANCEL, Zoom und Drehen ruhen bis zum Loslassen. Die Neigung folgt direkt dem
 * Finger nach der iPhone-Kurve ([neigungBei]). MapLibres eigenes Neigen ist aus, damit nichts doppelt wirkt.
 */
object Neigen {
    /** iPhone-Messung (Michelle 26.10.): 50 pt → 20–30°, 105 pt → 50–55°, 225 pt → 60° Anschlag. */
    private const val STEIL_GRAD_JE_DP = 0.5
    private const val KNICK_GRAD = 50.0
    private const val FLACH_GRAD_JE_DP = 0.08
    private const val SCHWELLE_DP = 4f
    private const val SENKRECHT = 1.5f
    private const val ABSTAND_TOLERANZ = 0.10f
    private const val MAX_NEIGUNG = 60.0
    private const val KNICK_DP = KNICK_GRAD / STEIL_GRAD_JE_DP

    /** Neigung nach [weg] dp Fingerweg aus der Draufsicht: 0,5°/dp bis 50°, dann langsamer bis 60°. */
    fun neigungBei(weg: Double): Double = when {
        weg <= 0.0 -> 0.0
        weg <= KNICK_DP -> weg * STEIL_GRAD_JE_DP
        else -> (KNICK_GRAD + (weg - KNICK_DP) * FLACH_GRAD_JE_DP).coerceAtMost(MAX_NEIGUNG)
    }

    /** Umkehrung von [neigungBei]: welcher Fingerweg entspricht [neigung]. */
    fun wegBei(neigung: Double): Double =
        if (neigung <= KNICK_GRAD) neigung / STEIL_GRAD_JE_DP else KNICK_DP + (neigung - KNICK_GRAD) / FLACH_GRAD_JE_DP

    @SuppressLint("ClickableViewAccessibility") // 3D/2D-Knopf ist der zugängliche Weg (DreiDKnopf)
    fun einrichten(context: Context, ansicht: MapView, karte: MapLibreMap) {
        karte.uiSettings.isTiltGesturesEnabled = false
        val dichte = context.resources.displayMetrics.density
        var verfolgt = false
        var neigt = false
        val start = FloatArray(4)
        var startAbstand = 0f
        var startNeigung = 0.0

        ansicht.setOnTouchListener(View.OnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { verfolgt = false; neigt = false }
                MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount == 2 && !neigt) {
                    for (i in 0..1) { start[2 * i] = e.getX(i); start[2 * i + 1] = e.getY(i) }
                    startAbstand = hypot(start[2] - start[0], start[3] - start[1])
                    startNeigung = karte.cameraPosition.tilt
                    verfolgt = true
                } else verfolgt = false
                MotionEvent.ACTION_MOVE -> if (e.pointerCount == 2 && (verfolgt || neigt)) {
                    val dx0 = e.getX(0) - start[0]; val dy0 = e.getY(0) - start[1]
                    val dx1 = e.getX(1) - start[2]; val dy1 = e.getY(1) - start[3]
                    val dy = (dy0 + dy1) / 2f
                    if (!neigt) {
                        val abstand = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0))
                        val gleichsinnig = dy0 * dy1 > 0f
                        val senkrecht = abs(dy0) > SENKRECHT * abs(dx0) && abs(dy1) > SENKRECHT * abs(dx1)
                        val haelt = startAbstand > 0f && abs(abstand - startAbstand) / startAbstand < ABSTAND_TOLERANZ
                        val weit = abs(dy0) / dichte > SCHWELLE_DP && abs(dy1) / dichte > SCHWELLE_DP
                        if (weit) {
                            if (gleichsinnig && senkrecht && haelt) {
                                neigt = true
                                // MapLibre beendet Zoom/Drehen/Verschieben dieser Geste
                                val abbruch = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                                ansicht.onTouchEvent(abbruch)
                                abbruch.recycle()
                                karte.cancelTransitions()
                            } else verfolgt = false
                        }
                    }
                    if (neigt) {
                        val neu = neigungBei(wegBei(startNeigung) - dy / dichte)
                        karte.moveCamera(CameraUpdateFactory.tiltTo(neu))
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val warNeigen = neigt
                    neigt = false; verfolgt = false
                    if (warNeigen) return@OnTouchListener true
                }
            }
            // Während des Neigens alles selbst behalten, bis der letzte Finger oben ist
            neigt
        })
    }
}
