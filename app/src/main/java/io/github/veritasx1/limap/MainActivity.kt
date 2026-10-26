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

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import li.material.LiEckeShape
import li.material.LiGlas
import li.material.LiMaterial
import li.material.liMaterial
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MapLibre.getInstance(this)
        setContent { LiMapOberflaeche() }
    }
}

/** Kartendaten liegen nur im App-Speicher; Michelle legt sie per adb ab, später lädt LiMap sie vom Pi. */
fun kartenDatei(context: android.content.Context) = File(context.getExternalFilesDir(null), "karten/sh.pmtiles")

@Composable
private fun LiMapOberflaeche() {
    val context = LocalContext.current
    val dunkel = isSystemInDarkTheme()
    val datei = remember { kartenDatei(context) }
    val vorhanden = remember { datei.isFile }
    var karte by remember { mutableStateOf<MapLibreMap?>(null) }
    // Breite, Länge, Zoom, Richtung, Neigung – übersteht Neuaufbau und Prozessende (355fc1f3)
    val kamera = rememberSaveable { doubleArrayOf(54.3233, 10.1228, 11.0, 0.0, 0.0) }

    Box(Modifier.fillMaxSize()) {
        KartenAnsicht(kamera) { karte = it }

        LaunchedEffect(karte, dunkel) {
            val k = karte ?: return@LaunchedEffect
            val farben = if (dunkel) Stil.DUNKEL else Stil.HELL
            k.setStyle(Style.Builder().fromJson(Stil.json(farben, datei.absolutePath)))
        }

        if (!vorhanden) {
            BasicText(
                stringResource(R.string.keine_karte, datei.parent ?: ""),
                Modifier.align(Alignment.Center).padding(32.dp),
                style = TextStyle(color = if (dunkel) Color.White else Color.Black, fontSize = 15.sp),
            )
        }

        // Namensnennung fest an der Karte, 7 dp seitlich, 10 dp über dem Suchfeld (HIG maps, e0eb70a8);
        // Tipp öffnet später die Quellenseite (554c0a8b)
        BasicText(
            Stil.NAMENSNENNUNG,
            Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 7.dp, bottom = 12.dp + 52.dp + 10.dp),
            style = TextStyle(
                color = Color(if (dunkel) 0xFFA1A1A8 else 0xFF6E6E73),
                fontSize = 11.sp,
                shadow = Shadow(Color(if (dunkel) 0xCC000000 else 0xCCFFFFFF), blurRadius = 4f),
            ),
        )

        // Suchfeld unten wie Apple Karten; Suche und Blatt folgen auf eigenen Karten.
        // Mit Lichtkante und Rand, damit es sich auch über der dunklen Karte abhebt (e52e0a32)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
                .height(52.dp)
                .liMaterial(LiMaterial.REGULAR, LiEckeShape(26.dp), glas = LiGlas.REGULAR),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                stringResource(R.string.suchen),
                Modifier.padding(horizontal = 20.dp),
                style = TextStyle(color = Color(if (dunkel) 0x99EBEBF5 else 0x993C3C43), fontSize = 17.sp),
            )
        }
    }
}

@Composable
private fun KartenAnsicht(kamera: DoubleArray, bereit: (MapLibreMap) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ansicht = remember {
        // TextureView, damit Glasflächen die Karte später als Bild abgreifen können
        val optionen = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .camera(
                CameraPosition.Builder().target(LatLng(kamera[0], kamera[1]))
                    .zoom(kamera[2]).bearing(kamera[3]).tilt(kamera[4]).build()
            )
        MapView(context, optionen).apply {
            onCreate(null)
            getMapAsync { k ->
                k.setLatLngBoundsForCameraTarget(
                    LatLngBounds.from(Stil.NORD, Stil.OST, Stil.SUED, Stil.WEST)
                )
                k.setMinZoomPreference(6.0)
                k.uiSettings.isCompassEnabled = true
                k.uiSettings.isLogoEnabled = false
                // Eigene Namensnennung statt MapLibres (i), das unter Suchfeld und Gestenleiste lag
                k.uiSettings.isAttributionEnabled = false
                k.addOnCameraIdleListener {
                    val p = k.cameraPosition
                    p.target?.let { kamera[0] = it.latitude; kamera[1] = it.longitude }
                    kamera[2] = p.zoom; kamera[3] = p.bearing; kamera[4] = p.tilt
                }
                bereit(k)
            }
        }
    }
    DisposableEffect(lifecycle) {
        val beobachter = LifecycleEventObserver { _, ereignis ->
            when (ereignis) {
                Lifecycle.Event.ON_START -> ansicht.onStart()
                Lifecycle.Event.ON_RESUME -> ansicht.onResume()
                Lifecycle.Event.ON_PAUSE -> ansicht.onPause()
                Lifecycle.Event.ON_STOP -> ansicht.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(beobachter)
        onDispose {
            lifecycle.removeObserver(beobachter)
            ansicht.onDestroy()
        }
    }
    AndroidView({ ansicht }, Modifier.fillMaxSize())
}
