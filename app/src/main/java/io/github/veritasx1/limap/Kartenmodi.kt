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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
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
data class Kartenmodus(
    val id: String, val name: String, val hell: Farbsatz?, val dunkel: Farbsatz?,
    /** UTM/MGRS-Gitter mit Planzeiger darüber (fd5a746c). */
    val gitter: Boolean = false,
    /** Nordrichtungsdiagramm (Geographisch-, Gitter-, Magnetisch-Nord) wie am Rand militärischer Karten (5afa410c). */
    val nordDiagramm: Boolean = false,
) {
    val verfuegbar get() = hell != null && dunkel != null
    fun farben(dunkelModus: Boolean) = (if (dunkelModus) dunkel else hell) ?: Stil.HELL
}

/** Eine Zeile im Kartenmodi-Blatt: Überschrift und waagerecht wischbare Stile (Olaf 26.10.). */
data class Kategorie(val titel: String?, val modi: List<Kartenmodus>)

object Kartenmodi {
    /** Die Apple-Reihe oben, ohne Überschrift. */
    val APPLE = listOf(
        Kartenmodus("erkunden", "Erkunden", Stil.HELL, Stil.DUNKEL),
        Kartenmodus("fahren", "Fahren", Stil.FAHREN_HELL, Stil.FAHREN_DUNKEL),
        Kartenmodus("oepnv", "ÖPNV", Stil.OEPNV_HELL, Stil.OEPNV_DUNKEL),
        Kartenmodus("satellit", "Satellit", null, null),
    )

    private fun folgt(id: String, name: String) = Kartenmodus(id, name, null, null)

    /**
     * Kategorien darunter (Olaf 26.10.: „nach unten blättern durch die kategorien und dann den entsprechenden stil
     * nach rechts hin auswählen“). Ausgegraut = braucht noch Daten oder eigene Kachelschichten (Board-Karten).
     */
    val KATEGORIEN = listOf(
        Kategorie(null, APPLE),
        Kategorie("Themen", listOf(
            Kartenmodus("schwarzplan", "Schwarzplan", Stil.SCHWARZPLAN, Stil.SCHWARZPLAN_DUNKEL),
            Kartenmodus("nacht", "Nacht", Stil.NACHT, Stil.NACHT),
            Kartenmodus("kontrast", "Kontrast", Stil.KONTRAST, Stil.KONTRAST_DUNKEL),
            folgt("rad", "Rad"), folgt("wandern", "Wandern"), folgt("bahn", "Eisenbahn"),
            folgt("gelaende", "Gelände"), folgt("ski", "Reiten & Co."),
        )),
        Kategorie("Wissenschaft", listOf(
            folgt("geologie", "Geologie"), folgt("boden", "Boden"), folgt("watt", "Watt & Gezeiten"),
            folgt("bevoelkerung", "Bevölkerung"), folgt("atlas", "Atlas"),
        )),
        Kategorie("Historisch", listOf(
            Kartenmodus("portolan", "Portolan", Stil.PORTOLAN, Stil.PORTOLAN),
            Kartenmodus("kupferstich", "Kupfer\u00ADstich", Stil.KUPFERSTICH, Stil.KUPFERSTICH),
            Kartenmodus("mercator", "Mercator", Stil.MERCATOR, Stil.MERCATOR),
            Kartenmodus("generalstab", "General\u00ADstab", Stil.GENERALSTAB, Stil.GENERALSTAB),
            Kartenmodus("messtisch", "Mess\u00ADtisch\u00ADblatt", Stil.MESSTISCHBLATT, Stil.MESSTISCHBLATT),
            Kartenmodus("biedermeier", "Bieder\u00ADmeier 1830", Stil.BIEDERMEIER, Stil.BIEDERMEIER),
            Kartenmodus("kataster", "Kataster\u00ADplan 1820", Stil.KATASTER, Stil.KATASTER),
            Kartenmodus("reichsamt", "Reichsamt", Stil.REICHSAMT, Stil.REICHSAMT),
            Kartenmodus("reisefuehrer", "Reise\u00ADführer 1900", Stil.REISEFUEHRER, Stil.REISEFUEHRER),
            Kartenmodus("tk25", "TK25 70er", Stil.TK25_70, Stil.TK25_70),
            Kartenmodus("schulatlas", "Schulatlas", Stil.SCHULATLAS, Stil.SCHULATLAS),
            Kartenmodus("autokarte", "Autokarte", Stil.AUTOKARTE, Stil.AUTOKARTE),
            folgt("zeitreise", "Zeitreise"),
        )),
        Kategorie("Militärisch", listOf(
            Kartenmodus("mgrs", "MGRS-Gitter", Stil.HELL, Stil.DUNKEL, gitter = true),
            Kartenmodus("mtk50", "MTK 50", Stil.MTK50, Stil.MTK50, gitter = true, nordDiagramm = true),
        )),
        Kategorie("Seekarte", listOf(Kartenmodus("int1", "BSH (INT 1)", Stil.SEEKARTE_BSH, Stil.SEEKARTE_BSH))),
        Kategorie("Nachladen", listOf(folgt("nc", "Eigene Quellen"))),
    )

    val ALLE = KATEGORIEN.flatMap { it.modi }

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
    /** Erscheinungsbild der Karte (System), nicht der Bedienung – siehe [Vorschauen]. */
    kartenDunkel: Boolean,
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
    val vorschauen = Vorschauen(kartenDatei, kamera, kartenDunkel)
    Column(
        modifier
            .padding(start = BLATT_RAND, end = BLATT_RAND, bottom = BLATT_UNTEN)
            .fillMaxWidth()
            .liBlattFlaeche()
            // Kräftig getönt wie die Nennungskapsel, damit Namen darunter nicht scharf durchscheinen (Kleinhavighorst, 0.1.12)
            // Fast deckend: über bunten Stilen (Nacht) liefen sonst Kartennamen zwischen den Kacheln durch (0.1.22)
            .liGlasFlaeche(glas, RoundedCornerShape(BLATT_ECKE), LiGlas.GROSS, blattToenung(dunkel), dunkel, frost = GLAS_FROST)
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
        // Senkrecht durch die Kategorien, waagerecht durch die Stile einer Kategorie; die letzte Kachel ist
        // angeschnitten als Hinweis aufs Wischen (Olaf 26.10.)
        Column(
            Modifier
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.62f).dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Kartenmodi.KATEGORIEN.forEach { kategorie ->
                if (kategorie.titel != null) {
                    BasicText(
                        kategorie.titel,
                        Modifier.padding(start = KACHEL_INNEN + 4.dp, top = 18.dp, bottom = 2.dp),
                        style = TextStyle(color = text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
                LazyRow(
                    Modifier.fillMaxWidth().padding(top = if (kategorie.titel == null) 12.dp else 6.dp),
                    contentPadding = PaddingValues(start = KACHEL_INNEN, end = KACHEL_INNEN),
                    horizontalArrangement = Arrangement.spacedBy(KACHEL_ABSTAND),
                ) {
                    items(kategorie.modi, key = { it.id }) { modus ->
                        Kachel(modus, modus.id == gewaehlt.id, vorschauen[modus.id], text, grau, blau, dunkel) {
                            if (modus.verfuegbar) waehlen(modus)
                        }
                    }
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
    modus: Kartenmodus, gewaehlt: Boolean, bild: Bitmap?, text: Color, grau: Color, blau: Color, dunkel: Boolean,
    tippen: () -> Unit,
) {
    val form = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .width(KACHEL)
            .semantics {
                role = Role.RadioButton
                selected = gewaehlt
                // Ohne weiche Trennzeichen, sonst lesen Sprachausgaben „Kupfer-stich“ (Michelle)
                val name = modus.name.replace("\u00AD", "")
                contentDescription = if (modus.verfuegbar) name else "$name, noch nicht verfügbar"
            }
            .clickable(enabled = modus.verfuegbar, onClick = tippen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(KACHEL)
                .liDruecken(form)
                .clip(form)
                // Leere Kacheln undurchsichtig grau (systemGray5)
                .background(Color(if (modus.verfuegbar) 0xFFD9D6CF else if (dunkel) 0xFF2C2C2E else 0xFFE5E5EA)),
        ) {
            if (bild != null) {
                // Ausgegraut (Satellit) nur schwach über dem grauen Grund, im Dunkeln dunkel (Michelle 0.1.24)
                Image(bild.asImageBitmap(), null, Modifier.size(KACHEL), contentScale = ContentScale.Crop,
                    alpha = if (modus.verfuegbar) 1f else 0.2f)
            }
            if (gewaehlt) Box(Modifier.size(KACHEL).border(2.5.dp, blau, form))
        }
        BasicText(
            modus.name,
            Modifier.padding(top = 6.dp),
            maxLines = 2,
            // Nur an weichen Trennstellen umbrechen („Mess-tisch-blatt“), nicht mitten im Wort
            style = TextStyle(
                hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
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

/**
 * Vorschaubilder je Modus aus den eigenen Kacheln am aktuellen Ausschnitt, einmal je Öffnen.
 *
 * ANR/Speicher 0.1.75–0.1.77 (Michelle 17.12.): Der Schlüssel war die Bedienungs-Helligkeit. Die kippt bei
 * Nacht ↔ hellen Modi, und jeder Tipp startete alle Vorschauen neu – je eine MapLibre-Instanz mit eigenem
 * GL-Kontext, alle gleichzeitig. Das kostete Sekunden auf dem Hauptthread und Gigabytes (LMK tötete Olafs Apps).
 * Jetzt: Schlüssel nur das Karten-Erscheinungsbild (System) und die Vorschauen strikt nacheinander, immer nur eine.
 */
@Composable
private fun Vorschauen(kartenDatei: String, kamera: CameraPosition, dunkel: Boolean): Map<String, Bitmap> {
    val context = LocalContext.current
    val dichte = LocalDensity.current.density
    val bilder = remember(dunkel) { mutableStateMapOf<String, Bitmap>() }
    DisposableEffect(dunkel) {
        val flach = CameraPosition.Builder().target(kamera.target ?: LatLng(54.3233, 10.1228))
            .zoom((kamera.zoom - 1.0).coerceAtLeast(6.0)).build()
        // Vorschauen nur für verfügbare Modi und Satellit (Apple-Reihe); die übrigen ausgegrauten bleiben leer
        val offen = Kartenmodi.ALLE.filter { it.verfuegbar || it in Kartenmodi.APPLE }.toMutableList()
        var laufend: MapSnapshotter? = null
        var aus = false
        fun naechste() {
            if (aus) return
            val modus = offen.removeFirstOrNull() ?: run { laufend = null; return }
            // Ausgegraute Modi zeigen die Karte im passenden Erscheinungsbild (Satellit stach dunkel hell heraus)
            val farben = if (modus.verfuegbar) modus.farben(dunkel) else if (dunkel) Stil.DUNKEL else Stil.HELL
            laufend = MapSnapshotter(
                context,
                MapSnapshotter.Options(KACHEL.value.toInt(), KACHEL.value.toInt())
                    .withStyleJson(Stil.json(farben, kartenDatei, zusatzDatei(kartenDatei), katasterDatei(kartenDatei)))
                    .withCameraPosition(flach)
                    .withPixelRatio(dichte)
                    .apply { showLogo = false; showAttribution = false },
            ).also { s ->
                // Muster erst nach dem Erzeugen geben (siehe Muster.mitBildern)
                Muster.bilder(farben, dichte).forEach { (id, b) -> s.addImage(id, b, false) }
                s.start({ bild -> if (!aus) { bilder[modus.id] = bild.bitmap; naechste() } }, { _ -> naechste() })
            }
        }
        if (bilder.isEmpty()) naechste()
        onDispose { aus = true; laufend?.cancel(); laufend = null }
    }
    return bilder
}
