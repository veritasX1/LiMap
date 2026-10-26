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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import li.material.LiGlas
import li.material.LiGlasQuelle
import li.material.liBlattFlaeche
import li.material.liDruecken
import li.material.liGlasFlaeche
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.snapshotter.MapSnapshotter

/**
 * Ein Kartenmodus der Auswahl (c5c94920). [hell]/[dunkel] = null: noch nicht verfügbar (Kachel ausgegraut,
 * z. B. Satellit bis DOP20 SH, ad098e6d). Weitere Stilgruppen (Themen, Historisch, NATO …) kommen als
 * weitere Einträge mit eigenen Quellen dazu.
 */
data class Kartenmodus(val id: String, val name: String, val hell: Farbsatz?, val dunkel: Farbsatz?) {
    val verfuegbar get() = hell != null && dunkel != null
    fun farben(dunkelModus: Boolean) = (if (dunkelModus) dunkel else hell) ?: Stil.HELL
}

object Kartenmodi {
    val ALLE = listOf(
        Kartenmodus("erkunden", "Erkunden", Stil.HELL, Stil.DUNKEL),
        Kartenmodus("fahren", "Fahren", Stil.FAHREN_HELL, Stil.FAHREN_DUNKEL),
        Kartenmodus("oepnv", "ÖPNV", Stil.OEPNV_HELL, Stil.OEPNV_DUNKEL),
        Kartenmodus("satellit", "Satellit", null, null),
    )

    private const val SPEICHER = "limap"
    private const val SCHLUESSEL = "kartenmodus"

    fun gespeichert(context: Context): Kartenmodus {
        val id = context.getSharedPreferences(SPEICHER, Context.MODE_PRIVATE).getString(SCHLUESSEL, null)
        return ALLE.firstOrNull { it.id == id && it.verfuegbar } ?: ALLE.first()
    }

    fun speichern(context: Context, modus: Kartenmodus) {
        context.getSharedPreferences(SPEICHER, Context.MODE_PRIVATE).edit().putString(SCHLUESSEL, modus.id).apply()
    }
}

/** Maße nach der iPhone-Messung (Apple Karten iOS 27.0.1, Michelle 26.10.). */
private val BLATT_RAND = 7.5.dp
private val BLATT_UNTEN = 8.dp
private val BLATT_ECKE = 38.dp
private val SCHLIESSEN = 44.dp
private val SCHLIESSEN_RAND = 15.dp
private val KACHEL = 74.dp
private val KACHEL_ABSTAND = 10.dp
private val KACHEL_INNEN = 16.dp

/**
 * Schwebendes Glasblatt „Kartenmodi“ wie Apple: Titel, ✕, vier Vorschaukacheln (gewählte blau umrandet),
 * darunter die Quellennennung. Vorschauen rendert MapLibre offline aus denselben Kacheln (MapSnapshotter).
 */
@Composable
fun KartenmodiBlatt(
    gewaehlt: Kartenmodus,
    dunkel: Boolean,
    glas: LiGlasQuelle,
    kartenDatei: String,
    kamera: CameraPosition,
    waehlen: (Kartenmodus) -> Unit,
    schliessen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
    val grau = Color(if (dunkel) 0xFF98989F else 0xFF8A8A8E)
    val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
    val vorschauen = Vorschauen(kartenDatei, kamera, dunkel)
    Column(
        modifier
            .padding(start = BLATT_RAND, end = BLATT_RAND, bottom = BLATT_UNTEN)
            .fillMaxWidth()
            .liBlattFlaeche()
            // Kräftig getönt wie die Nennungskapsel, damit Namen darunter nicht scharf durchscheinen (Kleinhavighorst, 0.1.12)
            .liGlasFlaeche(glas, RoundedCornerShape(BLATT_ECKE), LiGlas.GROSS, nennungToenung(dunkel), dunkel, frost = GLAS_FROST)
            // Tipps auf das Blatt nicht an die Karte darunter durchreichen
            .clickable(interactionSource = null, indication = null) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(SCHLIESSEN + SCHLIESSEN_RAND)) {
            BasicText(
                "Kartenmodi",
                Modifier.align(Alignment.BottomCenter).padding(bottom = 11.dp),
                style = TextStyle(color = text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            )
            SchliessenKnopf(dunkel, glas, schliessen, Modifier.align(Alignment.BottomEnd).padding(end = SCHLIESSEN_RAND))
        }
        Row(
            Modifier.padding(start = KACHEL_INNEN, end = KACHEL_INNEN, top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(KACHEL_ABSTAND),
        ) {
            Kartenmodi.ALLE.forEach { modus ->
                Kachel(modus, modus.id == gewaehlt.id, vorschauen[modus.id], text, grau, blau) {
                    if (modus.verfuegbar) waehlen(modus)
                }
            }
        }
        BasicText(
            "© OpenStreetMap-Mitwirkende, © OpenMapTiles und andere Datenanbieter",
            Modifier.padding(start = KACHEL_INNEN, end = KACHEL_INNEN, top = 14.dp, bottom = 16.dp),
            style = TextStyle(color = grau, fontSize = 11.sp, textAlign = TextAlign.Center),
        )
    }
}

@Composable
private fun Kachel(
    modus: Kartenmodus, gewaehlt: Boolean, bild: Bitmap?, text: Color, grau: Color, blau: Color, tippen: () -> Unit,
) {
    val form = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .width(KACHEL)
            .semantics {
                role = Role.RadioButton
                selected = gewaehlt
                contentDescription = if (modus.verfuegbar) modus.name else "${modus.name}, noch nicht verfügbar"
            }
            .clickable(enabled = modus.verfuegbar, onClick = tippen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(KACHEL)
                .liDruecken(form)
                .clip(form)
                .background(Color(0xFFD9D6CF)),
        ) {
            if (bild != null) {
                Image(bild.asImageBitmap(), null, Modifier.size(KACHEL), contentScale = ContentScale.Crop,
                    alpha = if (modus.verfuegbar) 1f else 0.35f)
            }
            if (gewaehlt) Box(Modifier.size(KACHEL).border(2.5.dp, blau, form))
        }
        BasicText(
            modus.name,
            Modifier.padding(top = 6.dp),
            style = TextStyle(
                color = if (modus.verfuegbar) text else grau,
                fontSize = 13.sp,
                fontWeight = if (gewaehlt) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
private fun SchliessenKnopf(dunkel: Boolean, glas: LiGlasQuelle, schliessen: () -> Unit, modifier: Modifier) {
    val farbe = Color(if (dunkel) 0xFFEBEBF5 else 0xFF3C3C43)
    Box(
        modifier
            .size(SCHLIESSEN)
            .liGlasFlaeche(glas, CircleShape, LiGlas.KLEIN, glasToenung(dunkel), dunkel, frost = GLAS_FROST)
            .liDruecken(CircleShape)
            .semantics { contentDescription = "Schließen" }
            .clickable(onClick = schliessen),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val b = 2.dp.toPx()
            drawLine(farbe, Offset(0f, 0f), Offset(size.width, size.height), b, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(farbe, Offset(size.width, 0f), Offset(0f, size.height), b, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/** Vorschaubilder je Modus aus den eigenen Kacheln am aktuellen Ausschnitt, einmal je Öffnen. */
@Composable
private fun Vorschauen(kartenDatei: String, kamera: CameraPosition, dunkel: Boolean): Map<String, Bitmap> {
    val context = LocalContext.current
    val dichte = LocalDensity.current.density
    val bilder = remember(dunkel) { mutableStateMapOf<String, Bitmap>() }
    DisposableEffect(dunkel) {
        val flach = CameraPosition.Builder().target(kamera.target ?: LatLng(54.3233, 10.1228))
            .zoom((kamera.zoom - 1.0).coerceAtLeast(6.0)).build()
        val laeufe = Kartenmodi.ALLE.map { modus ->
            // Ausgegraute Modi zeigen die Karte im passenden Erscheinungsbild (Satellit stach dunkel hell heraus)
            val farben = if (modus.verfuegbar) modus.farben(dunkel) else if (dunkel) Stil.DUNKEL else Stil.HELL
            MapSnapshotter(
                context,
                MapSnapshotter.Options(KACHEL.value.toInt(), KACHEL.value.toInt())
                    .withStyleJson(Stil.json(farben, kartenDatei))
                    .withCameraPosition(flach)
                    .withPixelRatio(dichte)
                    .apply { showLogo = false; showAttribution = false },
            ).also { s -> s.start({ bild -> bilder[modus.id] = bild.bitmap }) }
        }
        onDispose { laeufe.forEach { it.cancel() } }
    }
    return bilder
}
