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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.launch
import androidx.compose.ui.zIndex
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import li.material.liDruecken
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Wegpunkt einer Route: eigener Standort oder ein gewählter Ort (Apple: „Von“ ist frei wählbar). */
data class Startpunkt(val name: String, val lat: Double, val lon: Double, val standort: Boolean = false)

/** Was die Suchkarte gerade für die Route sucht. */
enum class Wahl { START, STOPP }

/** Zeitplan wie Apple („Jetzt“, „Abfahrt um“, „Ankunft bis“) – geschätzt ohne Verkehrslage (Olaf 26.10.). */
enum class Zeitplan(val name_: String) { JETZT("Jetzt"), ABFAHRT("Abfahrt um"), ANKUNFT("Ankunft bis") }

/** Minuten seit Mitternacht → „14:05“ (über Mitternacht hinaus umgebrochen). */
fun uhr(minuten: Int): String = ((minuten % 1440 + 1440) % 1440).let { "%02d:%02d".format(it / 60, it % 60) }

/** Höchstzahl der Stopps zwischen Start und Ziel (Apple: 14, 31ce4f18). */
const val MAX_STOPPS = 14

/**
 * Zustand der Routenplanung (f7bec9d9, Stopps 31ce4f18). Aktiv, solange [ziel] gesetzt ist; die Ortskarte zeigt
 * dann die Routenkarte. Gerechnet wird in MainActivity (Kacheln, Standort), hier liegen nur Wegpunkte und Ergebnis.
 */
@Stable
class RoutenZustand {
    /** Ortskarte, aus der die Route geöffnet wurde (Ziel, solange nicht getauscht oder umsortiert). */
    var ziel by mutableStateOf<Treffer?>(null)
    /**
     * Start, beim Öffnen der Route festgehalten (Michelle 0.1.52: mit der Kartenmitte wanderte er bei jeder
     * Neuberechnung Richtung Ziel). null = kein Standort, der Start muss gewählt werden.
     */
    var start by mutableStateOf<Startpunkt?>(null)
    /** Stopps zwischen Start und Ziel, in Fahrtreihenfolge. */
    var stopps by mutableStateOf<List<Startpunkt>>(emptyList())
    /** Ziel nach Tauschen/Umsortieren; null = der Ort der Ortskarte. */
    var zielUeber by mutableStateOf<Startpunkt?>(null)
    /** Die Suchkarte sucht gerade einen Wegpunkt statt eines Ziels. */
    var wahl by mutableStateOf<Wahl?>(null)
    var startWahl: Boolean
        get() = wahl != null
        set(v) { wahl = if (v) Wahl.START else null }
    var mittel by mutableStateOf(Verkehrsmittel.AUTO)
    var routen by mutableStateOf<List<Route>>(emptyList())
    var gewaehlt by mutableIntStateOf(0)
    var rechnet by mutableStateOf(false)
    /** Fahrzeit mit dem Auto für den Routenknopf der Ortskarte (Apple), null = noch nicht/keine. */
    var vorschau by mutableStateOf<Route?>(null)
    /** Gewählte „Meiden“-Optionen (alle Verkehrsmittel, je nur die passenden wirken). */
    var meiden by mutableStateOf<Set<Meiden>>(emptySet())
    /** Hinweis in der Routenkarte (z. B. fehlende Ortung für „Los“), null = keiner. */
    var hinweis by mutableStateOf<String?>(null)
    /** „Los“ gedrückt: diese Route soll navigiert werden (MainActivity startet den Dienst). */
    var los by mutableStateOf<Route?>(null)
    /** Wegbeschreibung der gewählten Route aufgeklappt. */
    var schritte by mutableStateOf(false)
    var zeitplan by mutableStateOf(Zeitplan.JETZT)
    /** Uhrzeit für „Abfahrt um“/„Ankunft bis“ (Minuten seit Mitternacht, heute). */
    var uhrzeit by mutableIntStateOf(java.time.LocalTime.now().let { it.hour * 60 + it.minute })

    val zielpunkt: Startpunkt? get() = zielUeber ?: ziel?.let { Startpunkt(it.name, it.lat, it.lon) }

    /** Alle Wegpunkte in Fahrtreihenfolge, null wenn Start oder Ziel fehlt. */
    val wegpunkte: List<Startpunkt>? get() {
        val s = start ?: return null
        val z = zielpunkt ?: return null
        return listOf(s) + stopps + z
    }

    /** Neue Reihenfolge aller Wegpunkte (Ziehen, Tauschen): erster = Start, letzter = Ziel. */
    fun ordnen(neu: List<Startpunkt>) {
        if (neu.size < 2) return
        start = neu.first(); stopps = neu.subList(1, neu.size - 1).toList(); zielUeber = neu.last()
        gewaehlt = 0; schritte = false
    }

    /** Start und Ziel tauschen, Stopps rückwärts (Apple ⇅). */
    fun tauschen() { wegpunkte?.let { ordnen(it.reversed()) } }

    /** Gewählten Treffer der Suche übernehmen: als Start oder als neuen Stopp vor dem Ziel. */
    fun uebernehmen(p: Startpunkt) {
        when (wahl) {
            Wahl.START -> start = p
            Wahl.STOPP -> if (stopps.size < MAX_STOPPS) stopps = stopps + p
            null -> return
        }
        wahl = null; gewaehlt = 0; schritte = false
    }

    /** Uhrzeit der Abfahrt in Minuten seit Mitternacht für eine Fahrt von [sekunden]. */
    fun abfahrt(sekunden: Double): Int = when (zeitplan) {
        Zeitplan.JETZT -> java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        Zeitplan.ABFAHRT -> uhrzeit
        Zeitplan.ANKUNFT -> uhrzeit - Math.round(sekunden / 60).toInt()
    }

    /** „Ankunft 14:32“ bzw. bei „Ankunft bis“ „Abfahrt 13:20“ (Apple). */
    fun zeitHinweis(sekunden: Double): String =
        if (zeitplan == Zeitplan.ANKUNFT) "Abfahrt ${uhr(abfahrt(sekunden))}"
        else "Ankunft ${uhr(abfahrt(sekunden) + Math.round(sekunden / 60).toInt())}"

    fun beenden() {
        ziel = null; start = null; stopps = emptyList(); zielUeber = null; wahl = null
        routen = emptyList(); gewaehlt = 0; schritte = false; zeitplan = Zeitplan.JETZT; hinweis = null
    }
}

/** Routenlinien auf der Karte: Alternativen blass darunter, gewählte Route in der Routenfarbe des Stils mit Rand. */
object RoutenLinie {
    private const val QUELLE = "route"
    private const val ALTERNATIVE = "route-alternative"
    private const val RAND = "route-rand"
    private const val LINIE = "route-linie"
    private const val START = "route-start"

    fun zeigen(stil: Style, routen: List<Route>, gewaehlt: Int, farbe: String, dunkel: Boolean, marken: List<Startpunkt>, nav: NavStand? = null) {
        if (!stil.isFullyLoaded) return
        val quelle = stil.getSourceAs<GeoJsonSource>(QUELLE) ?: GeoJsonSource(QUELLE).also { stil.addSource(it) }
        if (stil.getLayer(LINIE) == null) {
            val gewaehltFilter = Expression.eq(Expression.get("gewaehlt"), Expression.literal(true))
            val breite = Expression.interpolate(Expression.linear(), Expression.zoom(),
                Expression.stop(8, 3.0), Expression.stop(14, 7.0), Expression.stop(18, 14.0))
            val randBreite = Expression.interpolate(Expression.linear(), Expression.zoom(),
                Expression.stop(8, 5.0), Expression.stop(14, 10.0), Expression.stop(18, 18.0))
            val rund = arrayOf(lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND))
            // Unter der Nadel des Ziels, damit sie lesbar bleibt
            val unter = "auswahl-nadel".takeIf { stil.getLayer(it) != null }
            fun dazu(ebene: org.maplibre.android.style.layers.Layer) = if (unter != null) stil.addLayerBelow(ebene, unter) else stil.addLayer(ebene)
            dazu(LineLayer(ALTERNATIVE, QUELLE).withFilter(Expression.not(gewaehltFilter)).withProperties(*rund, lineWidth(breite)))
            dazu(LineLayer(RAND, QUELLE).withFilter(gewaehltFilter).withProperties(*rund, lineWidth(randBreite)))
            dazu(LineLayer(LINIE, QUELLE).withFilter(gewaehltFilter).withProperties(*rund, lineWidth(breite)))
            // Startmarke wie Apple: weißer Punkt mit dunklem Rand (Michelle 0.1.52: Start fehlte)
            stil.addSource(GeoJsonSource(START))
            dazu(CircleLayer(START, START).withProperties(
                circleRadius(6f), circleColor("#FFFFFF"), circleStrokeWidth(3f), circleStrokeColor(farbe),
            ))
        }
        stil.getLayer(START)?.setProperties(circleStrokeColor(farbe))
        // Start und Stopps als Punkte (31ce4f18); der eigene Standort hat schon den blauen Punkt
        stil.getSourceAs<GeoJsonSource>(START)?.setGeoJson(FeatureCollection.fromFeatures(
            if (routen.isEmpty()) emptyList()
            else marken.filter { !it.standort }.map { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) }
        ))
        // Farben bei jedem Aufruf, weil sie vom Stil abhängen (Olaf 26.10.: „jeder stil muss navigierbar sein“)
        stil.getLayer(LINIE)?.setProperties(lineColor(farbe))
        stil.getLayer(RAND)?.setProperties(lineColor(if (dunkel) "#0B2A4A" else "#FFFFFF"))
        // Alternativen in der Routenfarbe des Stils, blass (Michelle 0.1.56: blieben in allen Stilen hellblau)
        stil.getLayer(ALTERNATIVE)?.setProperties(lineColor(farbe), lineOpacity(0.45f))
        // Gewählte zuletzt, damit sie über den Alternativen liegt
        val reihenfolge = routen.indices.sortedBy { it == gewaehlt }
        fun linie(punkte: List<DoubleArray>) = LineString.fromLngLats(punkte.map { Point.fromLngLat(it[1], it[0]) })
        if (nav != null && routen.size == 1) {
            // Während der Navigation: gefahrener Teil grau (als „Alternative“-Ebene), Rest in der Routenfarbe (Apple)
            val p = routen[0].punkte
            val hier = doubleArrayOf(nav.lat, nav.lon)
            val k = nav.segment.coerceIn(0, (p.size - 2).coerceAtLeast(0))
            val gefahren = p.subList(0, k + 1) + listOf(hier)
            val rest = listOf(hier) + p.subList((k + 1).coerceAtMost(p.size), p.size)
            quelle.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(
                Feature.fromGeometry(linie(gefahren)).apply { addBooleanProperty("gewaehlt", false) }.takeIf { gefahren.size >= 2 },
                Feature.fromGeometry(linie(rest)).apply { addBooleanProperty("gewaehlt", true) }.takeIf { rest.size >= 2 },
            )))
            stil.getLayer(ALTERNATIVE)?.setProperties(lineColor(if (dunkel) "#636366" else "#AEAEB2"), lineOpacity(0.9f))
        } else quelle.setGeoJson(FeatureCollection.fromFeatures(reihenfolge.map { i ->
            Feature.fromGeometry(linie(routen[i].punkte)).apply { addBooleanProperty("gewaehlt", i == gewaehlt) }
        }))
        pfeil(stil, nav)
        sperrenZeigen(stil, nav?.sperren.orEmpty())
    }
}

/** Navigationspfeil (216a2dc7): blauer Kreis mit weißem Pfeil in Fahrtrichtung, flach auf der Karte. */
private const val PFEIL = "nav-pfeil"

private fun pfeil(stil: Style, nav: NavStand?) {
    val quelle = stil.getSourceAs<GeoJsonSource>(PFEIL) ?: GeoJsonSource(PFEIL).also { stil.addSource(it) }
    if (stil.getImage(PFEIL) == null) stil.addImage(PFEIL, pfeilBild())
    if (stil.getLayer(PFEIL) == null) stil.addLayer(
        org.maplibre.android.style.layers.SymbolLayer(PFEIL, PFEIL).withProperties(
            org.maplibre.android.style.layers.PropertyFactory.iconImage(PFEIL),
            org.maplibre.android.style.layers.PropertyFactory.iconRotate(Expression.get("richtung")),
            org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            org.maplibre.android.style.layers.PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap(true),
            org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement(true),
        )
    )
    quelle.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(nav?.let {
        Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)).apply { addNumberProperty("richtung", it.richtung) }
    })))
}

/** Gesperrte Stellen („Hindernis“, bf2fd8da) als rote Punkte mit weißem Balken wie das Einfahrt-verboten-Schild. */
private const val SPERRE = "nav-sperre"

private fun sperrenZeigen(stil: Style, sperren: List<DoubleArray>) {
    val quelle = stil.getSourceAs<GeoJsonSource>(SPERRE) ?: GeoJsonSource(SPERRE).also { stil.addSource(it) }
    if (stil.getImage(SPERRE) == null) stil.addImage(SPERRE, android.graphics.Bitmap.createBitmap(56, 56, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
        val c = android.graphics.Canvas(b)
        val f = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        f.color = 0xFFFFFFFF.toInt(); c.drawCircle(28f, 28f, 27f, f)
        f.color = 0xFFE30613.toInt(); c.drawCircle(28f, 28f, 24f, f)
        f.color = 0xFFFFFFFF.toInt(); c.drawRect(12f, 23f, 44f, 33f, f)
    })
    if (stil.getLayer(SPERRE) == null) stil.addLayer(
        org.maplibre.android.style.layers.SymbolLayer(SPERRE, SPERRE).withProperties(
            org.maplibre.android.style.layers.PropertyFactory.iconImage(SPERRE),
            org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap(true),
            org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement(true),
        )
    )
    quelle.setGeoJson(FeatureCollection.fromFeatures(sperren.map { Feature.fromGeometry(Point.fromLngLat(it[1], it[0])) }))
}

private fun pfeilBild(): android.graphics.Bitmap {
    val g = 96
    val b = android.graphics.Bitmap.createBitmap(g, g, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val m = g / 2f
    val farbe = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    farbe.color = 0x40000000; c.drawCircle(m, m + 2, m - 4, farbe)
    farbe.color = 0xFFFFFFFF.toInt(); c.drawCircle(m, m, m - 6, farbe)
    farbe.color = 0xFF007AFF.toInt(); c.drawCircle(m, m, m - 12, farbe)
    farbe.color = 0xFFFFFFFF.toInt()
    c.drawPath(android.graphics.Path().apply {
        moveTo(m, m - 22); lineTo(m + 16, m + 18); lineTo(m, m + 9); lineTo(m - 16, m + 18); close()
    }, farbe)
    return b
}

/** Blauer Routenknopf der Ortskarte wie Apple: Verkehrsmittel und Fahrzeit, sonst nur „Route“. */
@Composable
fun RoutenKnopf(vorschau: Route?, dunkel: Boolean, oeffnen: () -> Unit) {
    val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
    Box(
        Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .height(50.dp)
            .background(blau, RoundedCornerShape(14.dp))
            .liDruecken(RoundedCornerShape(14.dp))
            .semantics { role = Role.Button; contentDescription = "Route" + (vorschau?.let { ", mit dem Auto ${Routing.dauer(it.sekunden)}" } ?: "") }
            .clickable(onClick = oeffnen),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("Route", style = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
            if (vorschau != null) BasicText("Auto · ${Routing.dauer(vorschau.sekunden)}", style = TextStyle(color = Color(0xD9FFFFFF), fontSize = 12.sp))
        }
    }
}

/**
 * Routenkarte (Apple: „Von / Nach“, Verkehrsmittel, bis zu drei Vorschläge mit Zeit, Länge und „über …“).
 * Starten der Navigation folgt mit 216a2dc7; bis dahin klappt ein Tipp auf die gewählte Route die Wegbeschreibung auf.
 */
@Composable
fun RoutenInhalt(z: RoutenZustand, ziel: Treffer, dunkel: Boolean, nennung: String, schliessen: @Composable () -> Unit) {
    val text = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
    val grau = Color(if (dunkel) 0xFF98989F else 0xFF6E6E73)
    val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
    val feld = Color(if (dunkel) 0x33767680 else 0x1F767680)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 4.dp)) {
                BasicText("Route", style = TextStyle(color = text, fontSize = 26.sp, fontWeight = FontWeight.Bold))
            }
            schliessen()
        }
        // Reihenfolge wie Apple (Olaf 27.10.): Von/Nach oben, dann Verkehrsmittel, Optionen eingeklappt, Vorschläge
        WegpunktListe(z, ziel, dunkel)
        // Verkehrsmittel als Segment wie Apple
        Row(Modifier.padding(top = 10.dp).fillMaxWidth().background(feld, RoundedCornerShape(9.dp)).padding(2.dp)) {
            Verkehrsmittel.entries.forEach { m ->
                val an = m == z.mittel
                Box(
                    Modifier.weight(1f).height(32.dp)
                        .background(if (an) Color(if (dunkel) 0xFF636366 else 0xFFFFFFFF) else Color.Transparent, RoundedCornerShape(7.dp))
                        .semantics { role = Role.Tab; selected = an }
                        .clickable { if (!an) { z.mittel = m; z.gewaehlt = 0; z.schritte = false } },
                    contentAlignment = Alignment.Center,
                ) { BasicText(m.name_, style = TextStyle(color = text, fontSize = 13.sp, fontWeight = if (an) FontWeight.SemiBold else null)) }
            }
        }
        // Zeit, Meiden, Unterwegs als einklappbare Kapseln, damit „Los“ der ersten Route in mittel sichtbar bleibt
        var offen by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val meidenZahl = z.meiden.count { it.mittel == z.mittel }
            listOfNotNull(
                "zeit" to (if (z.zeitplan == Zeitplan.JETZT) "Jetzt" else "${z.zeitplan.name_} ${uhr(z.uhrzeit)}"),
                "meiden" to (if (meidenZahl == 0) "Meiden" else "Meiden ($meidenZahl)"),
                ("unterwegs" to "Unterwegs").takeIf { z.mittel == Verkehrsmittel.AUTO },
            ).forEach { (schluessel, name) ->
                val an = offen == schluessel
                BasicText(
                    "$name ${if (an) "⌄" else "›"}",
                    Modifier.padding(end = 6.dp)
                        .background(feld, RoundedCornerShape(50))
                        .semantics { role = Role.Button; stateDescription = if (an) "aufgeklappt" else "zugeklappt" }
                        .clickable { offen = if (an) null else schluessel }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    style = TextStyle(color = text, fontSize = 13.sp),
                )
            }
        }
        if (offen == "zeit") ZeitplanZeile(z, dunkel)
        if (offen == "meiden") {
            // „Meiden“ wie Apple als Schalter-Kapseln unter dem Segment
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText("Meiden", Modifier.padding(end = 8.dp), style = TextStyle(color = grau, fontSize = 13.sp))
                Meiden.entries.filter { it.mittel == z.mittel }.forEach { m ->
                    val an = m in z.meiden
                    BasicText(
                        m.name_,
                        Modifier.padding(end = 6.dp)
                            .background(if (an) blau else feld, RoundedCornerShape(50))
                            .semantics { role = Role.Checkbox; selected = an }
                            .clickable { z.meiden = if (an) z.meiden - m else z.meiden + m; z.gewaehlt = 0; z.schritte = false }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        style = TextStyle(color = if (an) Color.White else text, fontSize = 13.sp),
                    )
                }
            }
        }
        if (offen == "unterwegs") {
            // Unterwegs zeigen (9d9e208d): Spurpfeile und Tempolimit einzeln abschaltbar, nur beim Auto
            if (z.mittel == Verkehrsmittel.AUTO) {
                val kontext = androidx.compose.ui.platform.LocalContext.current
                val spurenAn by Navigation.spuren.collectAsState()
                val tempoAn by Navigation.tempo.collectAsState()
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Unterwegs", Modifier.padding(end = 8.dp), style = TextStyle(color = grau, fontSize = 13.sp))
                    listOf("Spurpfeile" to Navigation.spuren, "Tempolimit" to Navigation.tempo).forEach { (name, schalter) ->
                        val an = if (schalter === Navigation.spuren) spurenAn else tempoAn
                        BasicText(
                            name,
                            Modifier.padding(end = 6.dp)
                                .background(if (an) blau else feld, RoundedCornerShape(50))
                                .semantics { role = Role.Switch; selected = an }
                                .clickable { schalter.value = !an; Navigation.speichern(kontext) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            style = TextStyle(color = if (an) Color.White else text, fontSize = 13.sp),
                        )
                    }
                }
            }
        }
        when {
            z.start == null -> BasicText(
                "Kein Standort bekannt. Tippe auf „Von“, um den Start zu wählen.",
                Modifier.padding(top = 18.dp), style = TextStyle(color = text, fontSize = 17.sp),
            )
            z.rechnet && z.routen.isEmpty() -> BasicText("Route wird berechnet …", Modifier.padding(top = 18.dp), style = TextStyle(color = grau, fontSize = 17.sp))
            !z.rechnet && z.routen.isEmpty() && z.start != null -> BasicText(
                "Keine Route gefunden.", Modifier.padding(top = 18.dp), style = TextStyle(color = text, fontSize = 17.sp),
            )
        }
        z.hinweis?.let {
            BasicText(it, Modifier.padding(top = 12.dp), style = TextStyle(color = Color(if (dunkel) 0xFFFF9F0A else 0xFFC93400), fontSize = 15.sp))
        }
        // Apple: „Keine Route ohne Fähren gefunden“, wenn alle Vorschläge das Gemiedene enthalten (Michelle 0.1.53: Niebüll → Wyk)
        z.meiden.filter { m -> m.mittel == z.mittel && z.routen.isNotEmpty() && z.routen.all { m.verletzt(it) } }.forEach { m ->
            BasicText(
                "Keine Route ohne ${m.name_} gefunden.",
                Modifier.padding(top = 12.dp), style = TextStyle(color = Color(if (dunkel) 0xFFFF9F0A else 0xFFC93400), fontSize = 15.sp),
            )
        }
        z.routen.forEachIndexed { i, r ->
            val an = i == z.gewaehlt
            Column(
                Modifier.padding(top = 12.dp).fillMaxWidth()
                    .background(if (an) blau.copy(alpha = 0.14f) else feld, RoundedCornerShape(12.dp))
                    .semantics { selected = an }
                    .clickable { if (an) z.schritte = !z.schritte else { z.gewaehlt = i; z.schritte = false } }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                        BasicText(Routing.dauer(r.sekunden), style = TextStyle(color = text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
                        BasicText(
                            "  " + z.zeitHinweis(r.sekunden),
                            Modifier.padding(bottom = 2.dp), style = TextStyle(color = grau, fontSize = 15.sp),
                        )
                    }
                    // „Los“ grün an jeder Route wie Apple, immer sichtbar (Michelle 0.1.66: rutschte aus dem Bild)
                    if (z.start != null) BasicText(
                        "Los",
                        Modifier
                            .background(Color(0xFF34C759), RoundedCornerShape(50))
                            .liDruecken(RoundedCornerShape(50))
                            .semantics { role = Role.Button; contentDescription = "Navigation starten, ${Routing.dauer(r.sekunden)}" }
                            .clickable { z.gewaehlt = i; z.los = r }
                            .padding(horizontal = 22.dp, vertical = 8.dp),
                        style = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
                // Hinweise wie Apple („Maut“, „Fähre“); orange, wenn es gemieden werden sollte und nicht ging
                val hinweise = listOfNotNull("Maut".takeIf { r.maut }, "Fähre".takeIf { r.faehre })
                if (hinweise.isNotEmpty()) {
                    // „ohne nicht möglich“ nur, wenn kein Vorschlag das Gemiedene vermeidet (Michelle 0.1.54)
                    val trotz = z.meiden.any { m -> m.mittel == z.mittel && m.verletzt(r) && z.routen.all { m.verletzt(it) } }
                    BasicText(
                        hinweise.joinToString(" · ") + if (trotz) " – ohne nicht möglich" else "",
                        style = TextStyle(color = if (trotz) Color(if (dunkel) 0xFFFF9F0A else 0xFFC93400) else grau, fontSize = 13.sp,
                            fontWeight = if (trotz) FontWeight.SemiBold else null),
                    )
                }
                BasicText(
                    Routing.strecke(r.meter) + (r.ueber?.let { " · über $it" } ?: "") + if (r.sekunden <= z.routen.minOf { it.sekunden }) " · Schnellste" else "",
                    style = TextStyle(color = grau, fontSize = 15.sp),
                )
                if (an && z.schritte) r.manoever.forEach { m ->
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 6.dp).size(6.dp).background(blau, CircleShape))
                        Column(Modifier.padding(start = 10.dp)) {
                            BasicText(m.text, style = TextStyle(color = text, fontSize = 15.sp))
                            if (m.meter > 0) BasicText(Routing.strecke(m.meter), style = TextStyle(color = grau, fontSize = 13.sp))
                        }
                    }
                }
                if (an && !z.schritte) BasicText("Wegbeschreibung", Modifier.padding(top = 4.dp), style = TextStyle(color = blau, fontSize = 15.sp))
            }
        }
        BasicText(
            "Zeiten geschätzt ohne Verkehrslage · Routing: Valhalla · $nennung",
            Modifier.padding(top = 20.dp, bottom = 24.dp), style = TextStyle(color = grau, fontSize = 11.sp),
        )
    }
}

/**
 * Wegpunkte wie Apple (31ce4f18): Start, Stopps, Ziel untereinander; lang drücken und ziehen ordnet um, ⇅ tauscht
 * Start und Ziel, ✕ entfernt einen Stopp, „Stopp hinzufügen“ sucht einen Ort. An Stopps und Ziel die geschätzte
 * Ankunft der gewählten Route. Für Bedienungshilfen: Aktionen „Nach oben“/„Nach unten“ statt Ziehen.
 */
@Composable
private fun WegpunktListe(z: RoutenZustand, ziel: Treffer, dunkel: Boolean) {
    val text = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
    val grau = Color(if (dunkel) 0xFF98989F else 0xFF6E6E73)
    val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
    val feld = Color(if (dunkel) 0x33767680 else 0x1F767680)
    val punkte: List<Startpunkt?> = z.wegpunkte ?: listOf(z.start, z.zielpunkt ?: Startpunkt(ziel.name, ziel.lat, ziel.lon))
    val route = z.routen.getOrNull(z.gewaehlt)
    val zeile = 44.dp
    val zeilePx = with(androidx.compose.ui.platform.LocalDensity.current) { zeile.toPx() }
    var ziehen by androidx.compose.runtime.remember { mutableStateOf<Int?>(null) }
    var versatz by androidx.compose.runtime.remember { mutableStateOf(0f) }
    // Ab zwei Stopps zusammengefasst, damit „Los“ in der mittleren Stufe sichtbar bleibt (Michelle 0.1.69); Tipp klappt auf
    var stoppsOffen by androidx.compose.runtime.remember { mutableStateOf(false) }
    val zu = z.stopps.size >= 2 && !stoppsOffen
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().background(feld, RoundedCornerShape(12.dp))) {
        Column {
            punkte.forEachIndexed { i, p ->
                val erster = i == 0
                val letzter = i == punkte.lastIndex
                if (zu && !erster && !letzter) {
                    if (i == 1) BasicText(
                        "${z.stopps.size} Stopps: ${z.stopps.joinToString(" · ") { it.name }} ›",
                        Modifier.fillMaxWidth().height(zeile)
                            .semantics { role = Role.Button; stateDescription = "zugeklappt" }
                            .clickable { stoppsOffen = true }
                            .padding(start = 36.dp, end = 12.dp, top = 12.dp),
                        maxLines = 1, style = TextStyle(color = blau, fontSize = 15.sp),
                    )
                    return@forEachIndexed
                }
                val beschriftung = when { erster -> "Von"; letzter -> "Nach"; else -> "Stopp $i" }
                val ankunft = if (!erster && route != null && route.etappen.size >= i)
                    z.abfahrt(route.sekunden).let { ab -> uhr(ab + Math.round(route.etappen.take(i).sum() / 60).toInt()) } else null
                fun schieben(nach: Int) {
                    val alle = z.wegpunkte ?: return
                    val ziel2 = nach.coerceIn(0, alle.lastIndex)
                    if (ziel2 == i) return
                    z.ordnen(alle.toMutableList().apply { add(ziel2, removeAt(i)) })
                }
                Row(
                    Modifier
                        .fillMaxWidth().height(zeile)
                        .zIndex(if (ziehen == i) 1f else 0f)
                        .graphicsLayer { if (ziehen == i) translationY = versatz }
                        // Ganze Zeile greifbar wie Apple (Michelle 0.1.56: nur der ≡-Griff, 12×27 dp)
                        .then(if (z.wegpunkte != null) Modifier.pointerInput(punkte.size, i) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { ziehen = i; versatz = 0f },
                                onDrag = { aenderung, d -> aenderung.consume(); versatz += d.y },
                                onDragEnd = { schieben(i + Math.round(versatz / zeilePx)); ziehen = null; versatz = 0f },
                                onDragCancel = { ziehen = null; versatz = 0f },
                            )
                        } else Modifier)
                        .semantics {
                            contentDescription = "$beschriftung ${p?.name ?: "nicht gewählt"}" + (ankunft?.let { ", Ankunft $it" } ?: "")
                            if (z.wegpunkte != null) customActions = listOfNotNull(
                                CustomAccessibilityAction("Nach oben") { schieben(i - 1); true }.takeIf { i > 0 },
                                CustomAccessibilityAction("Nach unten") { schieben(i + 1); true }.takeIf { i < punkte.lastIndex },
                            )
                        }
                        .padding(start = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Punkt: Start hohl, Stopps und Ziel gefüllt (Ziel rot wie die Nadel)
                    Box(
                        Modifier.size(12.dp).background(
                            when { erster -> Color.Transparent; letzter -> Color(0xFFFF3B30); else -> blau }, CircleShape,
                        ).then(if (erster) Modifier.border(2.dp, grau, CircleShape) else Modifier)
                    )
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        BasicText(beschriftung, style = TextStyle(color = grau, fontSize = 11.sp))
                        BasicText(
                            p?.name ?: "Start wählen", maxLines = 1,
                            modifier = Modifier.clickable(enabled = erster) { z.wahl = Wahl.START },
                            style = TextStyle(color = if (p == null || erster) blau else text, fontSize = 15.sp),
                        )
                    }
                    if (ankunft != null) BasicText(ankunft, Modifier.padding(horizontal = 6.dp), style = TextStyle(color = grau, fontSize = 13.sp))
                    if (!erster && !letzter) BasicText(
                        "✕",
                        Modifier.semantics { contentDescription = "Stopp $i entfernen" }
                            .clickable { z.stopps = z.stopps.toMutableList().apply { removeAt(i - 1) }; z.gewaehlt = 0 }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        style = TextStyle(color = grau, fontSize = 15.sp),
                    )
                    // Griff nur als Zeichen; gezogen wird die ganze Zeile
                    if (z.wegpunkte != null) BasicText(
                        "≡", Modifier.padding(horizontal = 8.dp, vertical = 6.dp), style = TextStyle(color = grau, fontSize = 20.sp),
                    )
                }
            }
            if (z.stopps.size >= 2 && stoppsOffen) BasicText(
                "Stopps zuklappen",
                Modifier.padding(start = 36.dp, top = 8.dp).clickable { stoppsOffen = false },
                style = TextStyle(color = grau, fontSize = 13.sp),
            )
            // Stopp hinzufügen (bis 14)
            if (z.stopps.size < MAX_STOPPS) BasicText(
                "+ Stopp hinzufügen",
                Modifier.fillMaxWidth().height(zeile)
                    .semantics { role = Role.Button }
                    .clickable { z.wahl = Wahl.STOPP }
                    .padding(start = 36.dp, top = 12.dp),
                style = TextStyle(color = blau, fontSize = 15.sp),
            ) else BasicText(
                "Höchstens $MAX_STOPPS Stopps", Modifier.padding(start = 36.dp, top = 12.dp, bottom = 12.dp),
                style = TextStyle(color = grau, fontSize = 13.sp),
            )
        }
        // ⇅ Start und Ziel tauschen
        if (z.wegpunkte != null) BasicText(
            "⇅",
            Modifier.align(Alignment.TopEnd).padding(top = (zeile - 30.dp) / 2 + zeile / 2, end = 44.dp)
                .size(30.dp)
                .background(Color(if (dunkel) 0xFF2C2C2E else 0xFFFFFFFF), CircleShape)
                .semantics { role = Role.Button; contentDescription = "Start und Ziel tauschen" }
                .clickable { z.tauschen() }
                .padding(top = 3.dp),
            style = TextStyle(color = blau, fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        )
    }
}

/** „Jetzt · Abfahrt um · Ankunft bis“ mit Uhrzeit (System-Uhrzeitwahl), Hinweis ohne Verkehrslage (31ce4f18). */
@Composable
private fun ZeitplanZeile(z: RoutenZustand, dunkel: Boolean) {
    val text = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
    val grau = Color(if (dunkel) 0xFF98989F else 0xFF6E6E73)
    val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
    val feld = Color(if (dunkel) 0x33767680 else 0x1F767680)
    var uhrOffen by androidx.compose.runtime.remember { mutableStateOf(false) }
    Row(Modifier.padding(top = 10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Zeitplan.entries.forEach { plan ->
            val an = plan == z.zeitplan
            BasicText(
                plan.name_,
                Modifier.padding(end = 6.dp)
                    .background(if (an) blau else feld, RoundedCornerShape(50))
                    .semantics { role = Role.RadioButton; selected = an }
                    .clickable {
                        // Uhrzeit beim ersten Wechsel weg von „Jetzt“ auf jetzt setzen (Michelle 0.1.56: stand 4 Min. zurück)
                        if (z.zeitplan == Zeitplan.JETZT && plan != Zeitplan.JETZT) {
                            z.uhrzeit = java.time.LocalTime.now().let { it.hour * 60 + it.minute }; uhrOffen = true
                        }
                        z.zeitplan = plan
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                style = TextStyle(color = if (an) Color.White else text, fontSize = 13.sp),
            )
        }
        if (z.zeitplan != Zeitplan.JETZT) BasicText(
            uhr(z.uhrzeit),
            Modifier
                .semantics { role = Role.Button; contentDescription = "Uhrzeit ${uhr(z.uhrzeit)} ändern" }
                .clickable { uhrOffen = !uhrOffen }
                .padding(horizontal = 6.dp, vertical = 5.dp),
            style = TextStyle(color = blau, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        )
    }
    // Zeitwähler direkt im Blatt wie Apple (Michelle 0.1.56: Android-Zifferblatt mit ABBRECHEN/OK)
    // Aufgeklappt ins Bild scrollen (Michelle 0.1.57: lag in der mittleren Stufe in der Gestenzone)
    val sicht = androidx.compose.runtime.remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    androidx.compose.runtime.LaunchedEffect(uhrOffen, z.zeitplan) {
        if (uhrOffen && z.zeitplan != Zeitplan.JETZT) { kotlinx.coroutines.delay(50); sicht.bringIntoView() }
    }
    if (z.zeitplan != Zeitplan.JETZT && uhrOffen) Box(
        Modifier.padding(top = 8.dp, bottom = 48.dp).fillMaxWidth()
            .bringIntoViewRequester(sicht)
            .background(feld, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // Graues Auswahlband hinter der mittleren Zeile wie iOS
        Box(Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(34.dp).background(feld, RoundedCornerShape(8.dp)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Uhrrad(24, z.uhrzeit / 60, "Stunde", text, grau) { z.uhrzeit = it * 60 + z.uhrzeit % 60 }
            BasicText(":", style = TextStyle(color = text, fontSize = 22.sp))
            Uhrrad(60, z.uhrzeit % 60, "Minute", text, grau) { z.uhrzeit = z.uhrzeit / 60 * 60 + it }
        }
    }
    if (z.zeitplan != Zeitplan.JETZT) BasicText(
        "Geschätzt ohne Verkehrslage.", Modifier.padding(top = 4.dp), style = TextStyle(color = grau, fontSize = 13.sp),
    )
}

/**
 * Drehrad wie Apples Zeitwähler: fünf Zeilen, die mittlere ist der Wert, rastet beim Loslassen ein. Für
 * Bedienungshilfen ein Schieberegler (setProgress).
 */
@Composable
private fun Uhrrad(anzahl: Int, wert: Int, name: String, text: Color, grau: Color, setzen: (Int) -> Unit) {
    val zeile = 34.dp
    val zustand = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = wert)
    val einrasten = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(zustand)
    val bereich = androidx.compose.runtime.rememberCoroutineScope()
    val aktuell by androidx.compose.runtime.rememberUpdatedState(wert)
    // Wert übernehmen, sobald das Rad steht
    androidx.compose.runtime.LaunchedEffect(zustand) {
        androidx.compose.runtime.snapshotFlow { zustand.isScrollInProgress to zustand.firstVisibleItemIndex }
            .collect { (dreht, i) -> if (!dreht && zustand.firstVisibleItemScrollOffset == 0 && i != aktuell) setzen(i.coerceIn(0, anzahl - 1)) }
    }
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.size(64.dp, zeile * 5)
            .semantics {
                contentDescription = name
                stateDescription = "%02d".format(wert)
                progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(wert.toFloat(), 0f..(anzahl - 1).toFloat(), anzahl - 2)
                setProgress { neu ->
                    val n = Math.round(neu).coerceIn(0, anzahl - 1)
                    setzen(n); bereich.launch { zustand.scrollToItem(n) }; true
                }
            },
        state = zustand,
        flingBehavior = einrasten,
    ) {
        items(anzahl + 4) { k ->
            val n = k - 2
            Box(Modifier.size(64.dp, zeile), contentAlignment = Alignment.Center) {
                if (n in 0 until anzahl) BasicText(
                    "%02d".format(n),
                    style = TextStyle(color = if (n == wert) text else grau, fontSize = if (n == wert) 22.sp else 17.sp),
                )
            }
        }
    }
}
