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

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import org.maplibre.android.camera.CameraUpdateFactory
import kotlin.math.abs
import androidx.core.content.ContextCompat
import li.material.LiGlas
import li.material.LiGlasQuelle
import li.material.liGlasFlaeche
import li.material.liDruecken
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.OnCameraTrackingChangedListener
import org.maplibre.android.location.engine.LocationEngineRequest
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style

/** Zustände des Standortknopfs wie Apple Karten: aus → folgen → folgen mit Blickrichtung → aus. */
private const val AUS = 0
private const val FOLGEN = 1
private const val RICHTUNG = 2

private fun hatGps(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

/** Schaltet die Standortanzeige mit [StandortGps] ein; nur einmal je Karte, MapLibre folgt Stilwechseln selbst. */
fun standortAktivieren(context: Context, karte: MapLibreMap, stil: Style) {
    val komponente = karte.locationComponent
    if (komponente.isLocationComponentActivated || !hatGps(context)) return
    komponente.activateLocationComponent(
        LocationComponentActivationOptions.Builder(context, stil)
            .locationEngine(StandortGps(context))
            .locationEngineRequest(
                LocationEngineRequest.Builder(1000)
                    .setPriority(LocationEngineRequest.PRIORITY_HIGH_ACCURACY)
                    .setFastestInterval(500)
                    .build()
            )
            .locationComponentOptions(LocationComponentOptions.builder(context).pulseEnabled(true).build())
            .useDefaultLocationEngine(false)
            .build()
    )
    @Suppress("MissingPermission")
    komponente.isLocationComponentEnabled = true
    komponente.renderMode = RenderMode.COMPASS
}

/** Runder Glasknopf oben rechts; fragt beim ersten Tipp nach „Genauer Standort“ (nur während der Nutzung). */
@Composable
fun StandortKnopf(karte: MapLibreMap?, stil: Style?, dunkel: Boolean, glas: LiGlasQuelle, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var zustand by remember { mutableIntStateOf(AUS) }

    // Verschieben der Karte beendet das Folgen; der Knopf zeigt es an. Erst nach der Aktivierung
    // anmeldbar, die auch später per Knopf kommen kann – daher hier und nicht in einem Effekt
    val hoerer = remember {
        object : OnCameraTrackingChangedListener {
            override fun onCameraTrackingDismissed() { zustand = AUS }
            override fun onCameraTrackingChanged(mode: Int) {}
        }
    }
    var angemeldet by remember { mutableStateOf<MapLibreMap?>(null) }
    DisposableEffect(karte) {
        onDispose { if (angemeldet != null) angemeldet?.locationComponent?.removeOnCameraTrackingChangedListener(hoerer) }
    }

    fun setzen(neu: Int) {
        val k = karte ?: return
        if (!k.locationComponent.isLocationComponentActivated) return
        if (angemeldet !== k) {
            k.locationComponent.addOnCameraTrackingChangedListener(hoerer)
            angemeldet = k
        }
        zustand = neu
        k.locationComponent.cameraMode = when (neu) {
            FOLGEN -> CameraMode.TRACKING
            RICHTUNG -> CameraMode.TRACKING_COMPASS
            else -> CameraMode.NONE
        }
    }

    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        val k = karte ?: return@rememberLauncherForActivityResult
        if (stil != null && hatGps(context)) {
            standortAktivieren(context, k, stil)
            setzen(FOLGEN)
        }
    }

    val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
    // rund wie Apples Glasknöpfe (Michelle 0.1.2, Hinweis 4); Feinmaß nach iPhone-Messung (0c9698bb)
    val form = CircleShape
    Box(
        modifier
            .size(44.dp)
            .liGlasFlaeche(glas, form, LiGlas.KLEIN, glasToenung(dunkel), dunkel, frost = GLAS_FROST)
            .liDruecken(form)
            .semantics { contentDescription = "Mein Standort" }
            .clickable {
                when {
                    !hatGps(context) -> anfrage.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                    karte != null && stil != null && !karte.locationComponent.isLocationComponentActivated -> {
                        standortAktivieren(context, karte, stil)
                        setzen(FOLGEN)
                    }
                    else -> setzen((zustand + 1) % 3)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Pfeil wie SF Symbols „location“: hohl = aus, gefüllt = folgen, nach oben gedreht = Blickrichtung
        Canvas(Modifier.size(20.dp).rotate(if (zustand == RICHTUNG) -45f else 0f)) {
            val s = size.minDimension / 24f
            val pfeil = Path().apply {
                moveTo(20f * s, 4f * s)
                lineTo(4f * s, 11f * s)
                lineTo(11f * s, 13f * s)
                lineTo(13f * s, 20f * s)
                close()
            }
            if (zustand == AUS) drawPath(pfeil, blau, style = Stroke(width = 1.8f * s, join = StrokeJoin.Round))
            else drawPath(pfeil, blau)
        }
    }
}

/**
 * Kompass wie Apple Karten unter dem Standortknopf (91b6931c): nur sichtbar, wenn die Karte gedreht ist,
 * Tipp dreht nach Norden. Nur Nadel, ohne „N“ (Olaf 26.10.). Ersetzt MapLibres Kompass, der über der Statusleiste lag.
 */
@Composable
fun KompassKnopf(
    karte: MapLibreMap?, richtung: Double, neigung: Double, dunkel: Boolean, glas: LiGlasQuelle, modifier: Modifier = Modifier,
) {
    val gedreht = abs(richtung) >= 0.5 && abs(richtung - 360) >= 0.5
    if (karte == null || (!gedreht && neigung < 0.5)) return
    val form = CircleShape
    val rot = Color(if (dunkel) 0xFFFF453A else 0xFFFF3B30)
    val grau = Color(0xFF8E8E93)
    Box(
        modifier
            .size(44.dp)
            // Die ganze Glasscheibe kippt mit der Kartenneigung wie bei Apple, Nadel inklusive (f80e1020, Olaf)
            .graphicsLayer {
                rotationX = neigung.toFloat()
                cameraDistance = 8f * density
            }
            .liGlasFlaeche(glas, form, LiGlas.KLEIN, glasToenung(dunkel), dunkel, frost = GLAS_FROST)
            .liDruecken(form)
            .semantics { contentDescription = "Kompass, nach Norden drehen" }
            .clickable { karte.animateCamera(CameraUpdateFactory.bearingTo(0.0), 300) },
    ) {
        Canvas(Modifier.size(44.dp).rotate(-richtung.toFloat())) {
            val m = center
            val l = size.minDimension * 0.30f
            val b = size.minDimension * 0.07f
            drawPath(Path().apply { moveTo(m.x, m.y - l); lineTo(m.x + b, m.y); lineTo(m.x - b, m.y); close() }, rot)
            drawPath(Path().apply { moveTo(m.x, m.y + l); lineTo(m.x + b, m.y); lineTo(m.x - b, m.y); close() }, grau)
        }
    }
}

/**
 * 3D/2D-Knopf wie Apple ab Straßenzoom: neigt die Karte auf 3D bzw. zurück auf 0° – Alternative zur
 * Zweifingergeste, auch für Bedienungshilfen (Fehler „Neigen mit zwei Fingern äußerst mühsam“).
 */
@Composable
fun DreiDKnopf(karte: MapLibreMap?, zoom: Double, neigung: Double, dunkel: Boolean, glas: LiGlasQuelle, modifier: Modifier = Modifier) {
    if (karte == null || zoom < DREI_D_AB_ZOOM) return
    val geneigt = neigung >= 1.0
    val form = CircleShape
    Box(
        modifier
            .size(44.dp)
            .liGlasFlaeche(glas, form, LiGlas.KLEIN, glasToenung(dunkel), dunkel, frost = GLAS_FROST)
            .liDruecken(form)
            .semantics { contentDescription = if (geneigt) "Karte flach (2D)" else "Karte in 3D neigen" }
            .clickable { karte.animateCamera(CameraUpdateFactory.tiltTo(if (geneigt) 0.0 else DREI_D_NEIGUNG), 400) },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            if (geneigt) "2D" else "3D",
            style = androidx.compose.ui.text.TextStyle(
                color = Color(if (dunkel) 0xFFEBEBF5 else 0xFF1C1C1E),
                fontSize = androidx.compose.ui.unit.TextUnit(15f, androidx.compose.ui.unit.TextUnitType.Sp),
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            ),
        )
    }
}

/** Ab diesem Zoom (Straßen) zeigt Apple den 3D-Knopf; Neigung wie Apples 3D-Ansicht, Messung steht aus. */
const val DREI_D_AB_ZOOM = 15.0
const val DREI_D_NEIGUNG = 55.0
