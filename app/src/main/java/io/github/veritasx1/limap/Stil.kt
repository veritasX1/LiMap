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

import org.json.JSONArray
import org.json.JSONObject

/**
 * Farben einer Kartendarstellung. Die Ebenen stehen nur einmal in [Stil.json]; eine neue Darstellung
 * ist ein weiterer Farbsatz. Vorläufige Werte nach Apple Karten „Standard“, bis Michelles Recherche
 * die gemessenen Farben liefert.
 */
data class Farbsatz(
    val name: String,
    val land: String,
    val wasser: String,
    val wald: String,
    val gruen: String,
    val acker: String,
    val sand: String,
    val wohngebiet: String,
    val gewerbe: String,
    val gebaeude: String,
    val gebaeudeRand: String,
    val autobahn: String,
    val autobahnRand: String,
    val hauptstrasse: String,
    val strasse: String,
    val strassenRand: String,
    val weg: String,
    val bahn: String,
    val grenze: String,
    val text: String,
    val textLeise: String,
    val textHalo: String,
    val wasserText: String,
    /** Breite der Bahnlinien als Vielfaches (ÖPNV hebt sie hervor). */
    val bahnBreite: Double = 1.0,
    /** Ohne Beschriftung (Schwarzplan). */
    val beschriftung: Boolean = true,
    /** Wohngebiete nur in der Übersicht zeigen und bis zu diesem Zoom ausblenden (Schwarzplan: Siedlungsflächen). */
    val wohngebietBisZoom: Double? = null,
    /** Bedienelemente immer dunkel, unabhängig vom System (Nacht). */
    val dunkleBedienung: Boolean = false,
    /** Glas kräftiger tönen: über reinem Weiß/dichtem Muster sonst kaum sichtbar und flimmernd (Schwarzplan). */
    val kraeftigesGlas: Boolean = false,
)

object Stil {
    val HELL = Farbsatz(
        name = "Standard hell",
        land = "#F5F2EB", wasser = "#A6D3F2", wald = "#CBE3BC", gruen = "#D3EAC4",
        acker = "#F1EEE4", sand = "#F3EBD3", wohngebiet = "#EFEBE3", gewerbe = "#EDE7E5",
        gebaeude = "#E6E2DA", gebaeudeRand = "#D9D4CB",
        autobahn = "#F8D477", autobahnRand = "#E3B95B",
        hauptstrasse = "#FFFFFF", strasse = "#FFFFFF", strassenRand = "#DCD8CF",
        weg = "#D6D1C6", bahn = "#C4C0B8", grenze = "#B9A9C9",
        text = "#3C3C43", textLeise = "#6E6E73", textHalo = "#FFFFFF", wasserText = "#3F7FB5",
    )

    val DUNKEL = Farbsatz(
        name = "Standard dunkel",
        land = "#2B2B2D", wasser = "#1F3346", wald = "#2D3A2C", gruen = "#2F3D2E",
        acker = "#2E2E2C", sand = "#36332B", wohngebiet = "#313133", gewerbe = "#343236",
        gebaeude = "#3A3A3D", gebaeudeRand = "#454549",
        autobahn = "#8A7444", autobahnRand = "#6B5A35",
        hauptstrasse = "#5B5B60", strasse = "#4A4A4F", strassenRand = "#3A3A3E",
        weg = "#47474B", bahn = "#55555A", grenze = "#6E5F80",
        text = "#EBEBF5", textLeise = "#A1A1A8", textHalo = "#1C1C1E", wasserText = "#7FB1DA",
    )

    /** ODbL (OpenStreetMap) und CC BY 4.0 (OpenMapTiles-Schema) verlangen eine sichtbare Nennung. */
    const val NAMENSNENNUNG = "© OpenMapTiles © OpenStreetMap"

    /**
     * „Fahren“: ruhiger Grund, Autobahnen orange-rot, Hauptstraßen gelb wie Apple (Michelle: „Fahren gelb-rot“);
     * vorläufig bis zu den iPhone-Farben (5ab45181).
     */
    val FAHREN_HELL = HELL.copy(
        name = "Fahren hell", land = "#EFEDE8", wald = "#DCE6D3", gruen = "#DFE9D6", acker = "#ECEAE3",
        wohngebiet = "#E9E7E1", gewerbe = "#E7E4E2", gebaeude = "#E2DFD9", strassenRand = "#C9C5BC",
        autobahn = "#F08A3C", autobahnRand = "#C9652A", hauptstrasse = "#F9D776",
    )
    val FAHREN_DUNKEL = DUNKEL.copy(
        name = "Fahren dunkel", land = "#242426", wald = "#283126", gruen = "#29332A",
        hauptstrasse = "#9C8441", strasse = "#55555B", autobahn = "#C2652E", autobahnRand = "#8E4A22",
    )

    /** „ÖPNV“: Straßen zurückgenommen, Bahnlinien kräftig rot; bunte Linienfarben je Linie folgen mit ee52f233. */
    val OEPNV_HELL = HELL.copy(
        name = "ÖPNV hell", autobahn = "#E4E1DA", autobahnRand = "#D2CEC5", strassenRand = "#E2DED6",
        bahn = "#D9453D", bahnBreite = 2.2,
    )
    val OEPNV_DUNKEL = DUNKEL.copy(
        name = "ÖPNV dunkel", autobahn = "#4A4A4F", autobahnRand = "#3D3D42", bahn = "#FF6B5E", bahnBreite = 2.2,
    )

    /** „Schwarzplan“: Gebäude schwarz auf Weiß, alles andere fast weg (b10d210a). */
    val SCHWARZPLAN = HELL.copy(
        name = "Schwarzplan", land = "#FFFFFF", wasser = "#E6E6E6", wald = "#FFFFFF", gruen = "#FFFFFF", acker = "#FFFFFF",
        sand = "#FFFFFF", wohngebiet = "#FFFFFF", gewerbe = "#FFFFFF", gebaeude = "#111111", gebaeudeRand = "#111111",
        autobahn = "#FFFFFF", autobahnRand = "#D0D0D0", hauptstrasse = "#FFFFFF", strasse = "#FFFFFF", strassenRand = "#E0E0E0",
        weg = "#EEEEEE", bahn = "#DDDDDD", grenze = "#CCCCCC", text = "#555555", textLeise = "#999999",
        textHalo = "#FFFFFF", wasserText = "#999999",
        // Ohne Schrift; in der Übersicht Siedlungsflächen schwarz, ab Stadtzoom nur Gebäude (Michelle 0.1.22)
        beschriftung = false, wohngebietBisZoom = 14.0, kraeftigesGlas = true,
    ).let { it.copy(wohngebiet = "#111111") }
    val SCHWARZPLAN_DUNKEL = SCHWARZPLAN.copy(
        name = "Schwarzplan dunkel", land = "#000000", wasser = "#1A1A1A", wald = "#000000", gruen = "#000000",
        acker = "#000000", sand = "#000000", wohngebiet = "#F2F2F2", gewerbe = "#000000", gebaeude = "#F2F2F2",
        gebaeudeRand = "#F2F2F2", autobahn = "#000000", autobahnRand = "#333333", hauptstrasse = "#000000",
        strasse = "#000000", strassenRand = "#262626", weg = "#1A1A1A", bahn = "#222222", grenze = "#333333",
        text = "#AAAAAA", textLeise = "#666666", textHalo = "#000000", wasserText = "#666666",
    )

    /** „Nacht“: sehr dunkel, rot-gedämpft für dunkel angepasste Augen (1199a10a). */
    val NACHT = DUNKEL.copy(
        name = "Nacht", land = "#0A0505", wasser = "#140808", wald = "#120707", gruen = "#120707", acker = "#0C0606",
        sand = "#100707", wohngebiet = "#0E0606", gewerbe = "#0F0707", gebaeude = "#1A0A0A", gebaeudeRand = "#220C0C",
        autobahn = "#5A1A14", autobahnRand = "#3A100C", hauptstrasse = "#3A1410", strasse = "#2A0E0B", strassenRand = "#1A0909",
        weg = "#2A0E0B", bahn = "#2E100C", grenze = "#3A1410", text = "#B8443A", textLeise = "#7A2C26",
        textHalo = "#0A0505", wasserText = "#7A2C26", dunkleBedienung = true,
    )

    /** „Hoher Kontrast“: kräftige Linien, dunkle Schrift, große Unterschiede (1199a10a). */
    val KONTRAST = HELL.copy(
        name = "Hoher Kontrast", land = "#FFFFFF", wasser = "#5AA9E6", wald = "#7DBE6E", gruen = "#9CD38E",
        acker = "#F4F1E4", wohngebiet = "#ECECEC", gewerbe = "#E0DCE6", gebaeude = "#BDBDBD", gebaeudeRand = "#4D4D4D",
        autobahn = "#E6A100", autobahnRand = "#000000", hauptstrasse = "#FFD84D", strasse = "#FFFFFF", strassenRand = "#000000",
        weg = "#6B4F2A", bahn = "#000000", grenze = "#6A1B9A", text = "#000000", textLeise = "#1A1A1A",
        textHalo = "#FFFFFF", wasserText = "#00376B", bahnBreite = 1.5,
    )
    val KONTRAST_DUNKEL = KONTRAST.copy(
        name = "Hoher Kontrast dunkel", land = "#000000", wasser = "#003D73", wald = "#0B3D0B", gruen = "#124A12",
        acker = "#141414", wohngebiet = "#1A1A1A", gewerbe = "#1E1A24", gebaeude = "#4A4A4A", gebaeudeRand = "#D0D0D0",
        autobahn = "#FFB300", autobahnRand = "#FFFFFF", hauptstrasse = "#FFE066", strasse = "#BDBDBD", strassenRand = "#FFFFFF",
        weg = "#C8A46A", bahn = "#FFFFFF", grenze = "#CE93D8", text = "#FFFFFF", textLeise = "#E6E6E6",
        textHalo = "#000000", wasserText = "#9AD0FF",
    )

    /**
     * „MTK 50“: Optik der militärischen TK50 (Serie M745) – weißer Grund, Wald grün, Gewässer blau mit dunkler
     * Uferlinie, Autobahn rot, Bundes-/Landesstraßen gelb mit schwarzem Rand, Gebäude schwarz, Ortslagen rosa
     * (5afa410c). Werte nach Anschauung, Abgleich mit einem gemeinfreien Blatt steht aus.
     */
    val MTK50 = HELL.copy(
        name = "MTK 50", land = "#FFFFFF", wasser = "#9FC8E8", wald = "#B9DDA0", gruen = "#D3EBC2", acker = "#FFFFFF",
        sand = "#F3E9C6", wohngebiet = "#F2C9C4", gewerbe = "#E8C7C9", gebaeude = "#2B2B2B", gebaeudeRand = "#000000",
        autobahn = "#E0362C", autobahnRand = "#000000", hauptstrasse = "#F7D23E", strasse = "#FFFFFF", strassenRand = "#000000",
        weg = "#000000", bahn = "#000000", grenze = "#7A3E9D", text = "#000000", textLeise = "#1A1A1A",
        textHalo = "#FFFFFF", wasserText = "#1D5FA8", bahnBreite = 1.6,
    )

    /** Kamera und Kacheln auf die Testregion Schleswig-Holstein begrenzt (Olaf 26.10.). */
    const val SUED = 53.35
    const val NORD = 55.10
    const val WEST = 7.85
    const val OST = 11.35

    /** Stil-JSON für Kacheln im OpenMapTiles-Schema (Planetiler) aus [pmtiles] (Dateipfad). */
    fun json(f: Farbsatz, pmtiles: String): String {
        val quelle = JSONObject()
            .put("type", "vector")
            .put("url", "pmtiles://file://$pmtiles")
            .put("attribution", NAMENSNENNUNG)
        val ebenen = JSONArray()
        fun ebene(id: String, typ: String, schicht: String?, filter: Any?, paint: JSONObject, layout: JSONObject? = null, minzoom: Int? = null) {
            val e = JSONObject().put("id", id).put("type", typ).put("paint", paint)
            if (schicht != null) e.put("source", "omt").put("source-layer", schicht)
            if (filter != null) e.put("filter", filter)
            if (layout != null) e.put("layout", layout)
            if (minzoom != null) e.put("minzoom", minzoom)
            ebenen.put(e)
        }

        ebene("hintergrund", "background", null, null, JSONObject().put("background-color", f.land))

        // Flächen von unten nach oben
        ebene("landnutzung-wohnen", "fill", "landuse", klasse("residential", "suburb", "neighbourhood"),
            JSONObject().put("fill-color", f.wohngebiet).apply {
                f.wohngebietBisZoom?.let { put("fill-opacity", zoomLinear((it - 2).toInt() to 1.0, it.toInt() to 0.0)) }
            })
        ebene("landnutzung-gewerbe", "fill", "landuse", klasse("commercial", "industrial", "retail", "railway"),
            JSONObject().put("fill-color", f.gewerbe))
        ebene("landbedeckung-acker", "fill", "landcover", klasse("farmland"),
            JSONObject().put("fill-color", f.acker))
        ebene("landbedeckung-sand", "fill", "landcover", klasse("sand", "beach"),
            JSONObject().put("fill-color", f.sand))
        ebene("landbedeckung-gruen", "fill", "landcover", klasse("grass", "wetland"),
            JSONObject().put("fill-color", f.gruen))
        ebene("landbedeckung-wald", "fill", "landcover", klasse("wood"),
            JSONObject().put("fill-color", f.wald))
        ebene("park", "fill", "park", null, JSONObject().put("fill-color", f.gruen))
        ebene("wasser", "fill", "water", null, JSONObject().put("fill-color", f.wasser))
        ebene("gewaesser", "line", "waterway", null, JSONObject()
            .put("line-color", f.wasser)
            .put("line-width", zoomLinear(10 to 0.5, 18 to 6.0)))

        ebene("gebaeude", "fill", "building", null, JSONObject()
            .put("fill-color", f.gebaeude)
            .put("fill-outline-color", f.gebaeudeRand), minzoom = 14)

        // Straßen: erst alle Ränder, dann alle Füllungen, damit Kreuzungen ohne Naht bleiben
        val tunnelNicht = JSONArray("""["!=", ["get", "brunnel"], "tunnel"]""")
        ebene("wege", "line", "transportation", alle(klasse("path", "track"), tunnelNicht), JSONObject()
            .put("line-color", f.weg)
            .put("line-dasharray", JSONArray("[2, 1]"))
            .put("line-width", zoomLinear(14 to 0.5, 18 to 2.0)), minzoom = 14)
        ebene("bahn", "line", "transportation", alle(klasse("rail", "transit"), tunnelNicht), JSONObject()
            .put("line-color", f.bahn)
            .put("line-width", zoomLinear(10 to 0.6 * f.bahnBreite, 18 to 2.5 * f.bahnBreite)))
        for ((stufe, klassen, breite) in STRASSEN) {
            ebene("strasse-$stufe-rand", "line", "transportation", alle(klasse(*klassen), tunnelNicht), JSONObject()
                .put("line-color", if (stufe == "autobahn") f.autobahnRand else f.strassenRand)
                .put("line-width", zoomExp(breite.map { (z, b) -> z to b + 1.5 })), RUNDE_ENDEN)
        }
        for ((stufe, klassen, breite) in STRASSEN) {
            val farbe = when (stufe) {
                "autobahn" -> f.autobahn
                "haupt" -> f.hauptstrasse
                else -> f.strasse
            }
            ebene("strasse-$stufe", "line", "transportation", alle(klasse(*klassen), tunnelNicht), JSONObject()
                .put("line-color", farbe)
                .put("line-width", zoomExp(breite)), RUNDE_ENDEN)
        }

        ebene("grenze", "line", "boundary", JSONArray("""["<=", ["get", "admin_level"], 4]"""), JSONObject()
            .put("line-color", f.grenze)
            .put("line-dasharray", JSONArray("[3, 2]"))
            .put("line-width", zoomLinear(5 to 0.8, 12 to 2.0)))

        // Beschriftung: Glyphen liegen in assets/schrift (Noto Sans, OFL), nichts aus dem Netz
        if (f.beschriftung) beschriften(f, ::ebene)

        return JSONObject()
            .put("version", 8)
            .put("glyphs", "asset://schrift/{fontstack}/{range}.pbf")
            .put("name", f.name)
            .put("sources", JSONObject().put("omt", quelle))
            .put("layers", ebenen)
            .toString()
    }

    private fun beschriften(
        f: Farbsatz,
        ebene: (String, String, String?, Any?, JSONObject, JSONObject?, Int?) -> Unit,
    ) {
        val name = JSONArray("""["coalesce", ["get", "name:de"], ["get", "name_de"], ["get", "name"]]""")
        fun schrift(farbe: String, groesse: Any, schnitt: String = "Regular") = Pair(
            JSONObject()
                .put("text-field", name)
                .put("text-font", JSONArray().put("Noto Sans $schnitt"))
                .put("text-size", groesse),
            JSONObject().put("text-color", farbe).put("text-halo-color", f.textHalo).put("text-halo-width", 1.5),
        )
        schrift(f.wasserText, zoomLinear(8 to 11.0, 16 to 15.0), "Italic").let { (l, p) ->
            ebene("name-wasser", "symbol", "water_name", null, p, l, null)
        }
        schrift(f.textLeise, zoomLinear(13 to 10.0, 18 to 14.0)).let { (l, p) ->
            l.put("symbol-placement", "line").put("text-max-angle", 30)
            ebene("name-strasse", "symbol", "transportation_name", null, p, l, 13)
        }
        for ((klassen, groesse, schnitt) in ORTE) {
            schrift(f.text, groesse, schnitt).let { (l, p) ->
                ebene("name-ort-${klassen.first()}", "symbol", "place", klasse(*klassen), p, l, null)
            }
        }
    }

    private val RUNDE_ENDEN = JSONObject().put("line-cap", "round").put("line-join", "round")

    /** Klassen und Breite (Zoom → Pixel) je Straßenstufe, von unten nach oben gezeichnet. */
    private val STRASSEN = listOf(
        Triple("klein", arrayOf("minor", "service"), listOf(13 to 0.5, 18 to 12.0)),
        Triple("mittel", arrayOf("secondary", "tertiary"), listOf(10 to 0.8, 18 to 16.0)),
        Triple("haupt", arrayOf("primary", "trunk"), listOf(8 to 0.8, 18 to 20.0)),
        Triple("autobahn", arrayOf("motorway"), listOf(6 to 1.0, 18 to 22.0)),
    )

    /** Ortsklassen von klein nach groß, damit Städte zuletzt (oben) platziert werden. */
    private val ORTE = listOf(
        Triple(arrayOf("hamlet", "isolated_dwelling", "neighbourhood"), zoomLinear(13 to 11.0, 17 to 14.0), "Regular"),
        Triple(arrayOf("village", "suburb", "quarter"), zoomLinear(10 to 11.0, 16 to 16.0), "Regular"),
        Triple(arrayOf("town"), zoomLinear(8 to 12.0, 14 to 18.0), "Medium"),
        Triple(arrayOf("city"), zoomLinear(6 to 13.0, 14 to 22.0), "Medium"),
    )

    private fun klasse(vararg klassen: String) =
        JSONArray().put("match").put(JSONArray().put("get").put("class"))
            .put(JSONArray(klassen.toList())).put(true).put(false)

    private fun alle(vararg teile: JSONArray) = JSONArray().put("all").apply { teile.forEach { put(it) } }

    private fun zoomLinear(vararg stufen: Pair<Int, Double>) = zoom(JSONArray().put("linear"), stufen.toList())

    private fun zoomExp(stufen: List<Pair<Int, Double>>) =
        zoom(JSONArray().put("exponential").put(1.5), stufen)

    private fun zoom(art: JSONArray, stufen: List<Pair<Int, Double>>) =
        JSONArray().put("interpolate").put(art).put(JSONArray().put("zoom")).apply {
            stufen.forEach { (z, w) -> put(z).put(w) }
        }
}
