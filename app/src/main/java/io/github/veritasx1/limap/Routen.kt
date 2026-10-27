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
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * Zustand der Routenplanung (f7bec9d9). Aktiv, solange [ziel] gesetzt ist; die Ortskarte zeigt dann die Routenkarte.
 * Gerechnet wird in MainActivity (Kacheln, Standort), hier liegen nur Ergebnis und Auswahl.
 */
/** Startpunkt einer Route: eigener Standort oder ein gewählter Ort (Apple: „Von“ ist frei wählbar). */
data class Startpunkt(val name: String, val lat: Double, val lon: Double, val standort: Boolean = false)

@Stable
class RoutenZustand {
    var ziel by mutableStateOf<Treffer?>(null)
    /**
     * Start, beim Öffnen der Route festgehalten (Michelle 0.1.52: mit der Kartenmitte wanderte er bei jeder
     * Neuberechnung Richtung Ziel). null = kein Standort, der Start muss gewählt werden.
     */
    var start by mutableStateOf<Startpunkt?>(null)
    /** Die Suchkarte sucht gerade einen Start statt eines Ziels. */
    var startWahl by mutableStateOf(false)
    var mittel by mutableStateOf(Verkehrsmittel.AUTO)
    var routen by mutableStateOf<List<Route>>(emptyList())
    var gewaehlt by mutableIntStateOf(0)
    var rechnet by mutableStateOf(false)
    /** Fahrzeit mit dem Auto für den Routenknopf der Ortskarte (Apple), null = noch nicht/keine. */
    var vorschau by mutableStateOf<Route?>(null)
    /** Gewählte „Meiden“-Optionen (alle Verkehrsmittel, je nur die passenden wirken). */
    var meiden by mutableStateOf<Set<Meiden>>(emptySet())
    /** Wegbeschreibung der gewählten Route aufgeklappt. */
    var schritte by mutableStateOf(false)

    fun beenden() { ziel = null; start = null; startWahl = false; routen = emptyList(); gewaehlt = 0; schritte = false }
}

/** Routenlinien auf der Karte: Alternativen blass darunter, gewählte Route in der Routenfarbe des Stils mit Rand. */
object RoutenLinie {
    private const val QUELLE = "route"
    private const val ALTERNATIVE = "route-alternative"
    private const val RAND = "route-rand"
    private const val LINIE = "route-linie"
    private const val START = "route-start"

    fun zeigen(stil: Style, routen: List<Route>, gewaehlt: Int, farbe: String, dunkel: Boolean, start: Startpunkt?) {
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
        // Eigener Standort hat schon den blauen Punkt
        stil.getSourceAs<GeoJsonSource>(START)?.setGeoJson(
            if (start == null || start.standort || routen.isEmpty()) FeatureCollection.fromFeatures(emptyList())
            else FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(start.lon, start.lat)))
        )
        // Farben bei jedem Aufruf, weil sie vom Stil abhängen (Olaf 26.10.: „jeder stil muss navigierbar sein“)
        stil.getLayer(LINIE)?.setProperties(lineColor(farbe))
        stil.getLayer(RAND)?.setProperties(lineColor(if (dunkel) "#0B2A4A" else "#FFFFFF"))
        stil.getLayer(ALTERNATIVE)?.setProperties(lineColor(if (dunkel) "#5A7FA8" else "#9DBCE0"))
        // Gewählte zuletzt, damit sie über den Alternativen liegt
        val reihenfolge = routen.indices.sortedBy { it == gewaehlt }
        quelle.setGeoJson(FeatureCollection.fromFeatures(reihenfolge.map { i ->
            Feature.fromGeometry(LineString.fromLngLats(routen[i].punkte.map { Point.fromLngLat(it[1], it[0]) }))
                .apply { addBooleanProperty("gewaehlt", i == gewaehlt) }
        }))
    }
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
fun RoutenInhalt(z: RoutenZustand, ziel: Treffer, dunkel: Boolean, schliessen: @Composable () -> Unit) {
    val text = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
    val grau = Color(if (dunkel) 0xFF98989F else 0xFF6E6E73)
    val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
    val feld = Color(if (dunkel) 0x33767680 else 0x1F767680)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 4.dp)) {
                BasicText("Route", style = TextStyle(color = text, fontSize = 26.sp, fontWeight = FontWeight.Bold))
                // „Von“ antippen wählt den Start über die Suche (Apple)
                Row(Modifier.padding(top = 2.dp)) {
                    BasicText(
                        "Von ${z.start?.name ?: "…"}",
                        Modifier.semantics { role = Role.Button; contentDescription = "Start ändern, jetzt ${z.start?.name ?: "keiner"}" }
                            .clickable { z.startWahl = true },
                        style = TextStyle(color = blau, fontSize = 15.sp),
                    )
                    BasicText(" · Nach ${ziel.name}", style = TextStyle(color = grau, fontSize = 15.sp), maxLines = 1)
                }
            }
            schliessen()
        }
        // Verkehrsmittel als Segment wie Apple
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().background(feld, RoundedCornerShape(9.dp)).padding(2.dp)) {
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
                BasicText(Routing.dauer(r.sekunden), style = TextStyle(color = text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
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
            "Ohne Verkehrslage · Daten: © OpenStreetMap-Mitwirkende · Routing: Valhalla",
            Modifier.padding(top = 20.dp, bottom = 24.dp), style = TextStyle(color = grau, fontSize = 11.sp),
        )
    }
}
