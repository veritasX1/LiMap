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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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

/**
 * Standort, untere Hälfte der Kartenkapsel ([KartenKapsel]); ohne eigenes Glas. Fragt beim ersten Tipp nach
 * „Genauer Standort“ (nur während der Nutzung).
 */
@Composable
fun StandortKnopf(karte: MapLibreMap?, stil: Style?, dunkel: Boolean, modifier: Modifier = Modifier) {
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
    Box(
        modifier
            .size(KNOPF)
            .liDruecken(CircleShape)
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
 * Kompass wie Apple Karten iOS 27 (91b6931c, iPhone-Messung 26.10., Olaf: „wie am iPhone, mit N und ohne kippen“):
 * Glasscheibe mit aufrechtem Buchstaben der Richtung, in die die Bildschirmoberkante zeigt (N/O/S/W, je 90°,
 * iPhone: bearing ≈ 115° → „O“), Strichkranz und rotem Dreieck am Rand zum Kartennorden; Kranz und Dreieck
 * drehen mit −bearing. Nur sichtbar, wenn die Karte gedreht ist; Tipp dreht nach Norden.
 */
@Composable
fun KompassKnopf(karte: MapLibreMap?, richtung: Double, dunkel: Boolean, glas: LiGlasQuelle, modifier: Modifier = Modifier) {
    val gedreht = abs(richtung) >= 0.5 && abs(richtung - 360) >= 0.5
    if (karte == null || !gedreht) return
    val form = CircleShape
    val rot = Color(if (dunkel) 0xFFFF453A else 0xFFFF3B30)
    val strichHell = Color(if (dunkel) 0x66FFFFFF else 0x553C3C43)
    val strichDunkel = Color(if (dunkel) 0xCCFFFFFF else 0xCC3C3C43)
    val schrift = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
    Box(
        modifier
            .size(KNOPF)
            .liGlasFlaeche(glas, form, LiGlas.KLEIN, glasToenung(dunkel), dunkel, frost = GLAS_FROST)
            .liDruecken(form)
            .semantics { contentDescription = "Kompass, nach Norden drehen" }
            .clickable { karte.animateCamera(CameraUpdateFactory.bearingTo(0.0), 300) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(KNOPF).rotate(-richtung.toFloat())) {
            val m = center
            val r = size.minDimension / 2f
            // Strichkranz: 36 Striche, alle 90° dunkler
            for (i in 0 until 36) {
                val w = Math.toRadians(i * 10.0)
                val dx = kotlin.math.sin(w).toFloat()
                val dy = -kotlin.math.cos(w).toFloat()
                val aussen = r * 0.86f
                val innen = r * (if (i % 9 == 0) 0.70f else 0.76f)
                drawLine(
                    if (i % 9 == 0) strichDunkel else strichHell,
                    androidx.compose.ui.geometry.Offset(m.x + dx * innen, m.y + dy * innen),
                    androidx.compose.ui.geometry.Offset(m.x + dx * aussen, m.y + dy * aussen),
                    strokeWidth = r * 0.04f,
                )
            }
            // Rotes Dreieck außen am Kranz, Spitze zum Kartennorden
            val b = r * 0.12f
            drawPath(Path().apply {
                moveTo(m.x, m.y - r * 0.98f); lineTo(m.x + b, m.y - r * 0.80f); lineTo(m.x - b, m.y - r * 0.80f); close()
            }, rot)
        }
        androidx.compose.foundation.text.BasicText(
            himmelsrichtung(richtung),
            style = androidx.compose.ui.text.TextStyle(
                color = schrift,
                fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp),
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            ),
        )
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
            .size(KNOPF)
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

/** Himmelsrichtung der Bildschirmoberkante: N 315–45°, O 45–135°, S 135–225°, W 225–315°. */
fun himmelsrichtung(bearing: Double): String {
    val b = ((bearing % 360.0) + 360.0) % 360.0
    return arrayOf("N", "O", "S", "W")[((b + 45.0) / 90.0).toInt() % 4]
}

/** Maße nach der iPhone-Messung (Apple Karten iOS 27.0.1, Michelle 26.10., 0c9698bb). */
val KNOPF = 48.dp
val KNOPF_ABSTAND = 7.5.dp
val KNOPF_RAND = 22.dp
val KNOPF_UEBER_KARTE = 16.dp
/** Kapsel rechts: Kartenmodus oben, Standort unten, Symbolmitten 57 dp auseinander. */
val KAPSEL_HOEHE = 104.5.dp

/**
 * Glaskapsel rechts unten wie Apple: oben Kartenmodus, unten Standort. Kartenmodus öffnet den Dialog aus
 * c5c94920, sobald er gebaut ist ([kartenmodus] = null: Knopf sichtbar, aber ohne Aktion).
 */
@Composable
fun KartenKapsel(
    karte: MapLibreMap?, stil: Style?, dunkel: Boolean, glas: LiGlasQuelle,
    kartenmodus: (() -> Unit)?, modifier: Modifier = Modifier,
) {
    val farbe = Color(if (dunkel) 0xFFEBEBF5 else 0xFF1C1C1E)
    Box(
        modifier
            .size(KNOPF, KAPSEL_HOEHE)
            .liGlasFlaeche(glas, RoundedCornerShape(KNOPF / 2), LiGlas.KLEIN, glasToenung(dunkel), dunkel, frost = GLAS_FROST),
    ) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(KNOPF)
                .liDruecken(CircleShape)
                .semantics { contentDescription = "Kartenmodus" }
                .then(if (kartenmodus != null) Modifier.clickable { kartenmodus() } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            // Gefaltete Karte wie SF Symbols „map“
            Canvas(Modifier.size(22.dp)) {
                val s = size.minDimension / 24f
                val umriss = Path().apply {
                    moveTo(3f * s, 6f * s); lineTo(9f * s, 3.5f * s); lineTo(15f * s, 6f * s); lineTo(21f * s, 3.5f * s)
                    lineTo(21f * s, 18f * s); lineTo(15f * s, 20.5f * s); lineTo(9f * s, 18f * s); lineTo(3f * s, 20.5f * s); close()
                }
                val strich = Stroke(width = 1.7f * s, join = StrokeJoin.Round)
                drawPath(umriss, farbe, style = strich)
                drawLine(farbe, androidx.compose.ui.geometry.Offset(9f * s, 3.5f * s), androidx.compose.ui.geometry.Offset(9f * s, 18f * s), 1.7f * s)
                drawLine(farbe, androidx.compose.ui.geometry.Offset(15f * s, 6f * s), androidx.compose.ui.geometry.Offset(15f * s, 20.5f * s), 1.7f * s)
            }
        }
        StandortKnopf(karte, stil, dunkel, Modifier.align(Alignment.BottomCenter))
    }
}
