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
    // Historische Stile (28c16dc1, 55a2ee06, 34c7b584): eigene Schriften (OFL, Glyphen aus werkzeuge/glyphen)
    /** Schrift für Orte (normal) bzw. Städte; null = Noto Sans. */
    val schriftOrt: String? = null,
    val schriftStadt: String? = null,
    /** Schrift für Gewässer und Straßen (kursiv). */
    val schriftKursiv: String? = null,
    /** Papierstruktur als Hintergrund, Wasserschraffur, Baummuster im Wald (Bilder aus [Muster]). */
    val papier: Boolean = false,
    val wasserSchraffur: Boolean = false,
    val waldMuster: Boolean = false,
    /** Uferlinie an Gewässerflächen (gestochene Küste); null = keine. */
    val uferLinie: String? = null,
    /** Nur Küsten und Namen (Portolan): keine Straßen, Gebäude, Landnutzung. */
    val nurKueste: Boolean = false,
    /**
     * Farbe der Routenlinie in diesem Stil (Olaf 26.10.: „jeder stil muss navigierbar sein“) – muss sich vom
     * Kolorit abheben, z. B. kein Rot auf Portolan-Rot. Navigation selbst folgt mit 216a2dc7.
     */
    val route: String = "#007AFF",
    /** Parks eigene Farbe (sonst wie [gruen]); Grünland mit Strichbüschel-Signatur (Muster.WIESE). */
    val park: String? = null,
    val wieseMuster: Boolean = false,
    /** Park mit Baumschlag (Kringel wie Wald), Reiseführer-Stadtplan. */
    val parkBaumschlag: Boolean = false,
    /** Grenzkolorit: breites, lasiertes Farbband an Kreis- und Landesgrenzen (Mercator). */
    val grenzBand: Boolean = false,
    /** Planquadrate (feines Netz zum Auffinden, Reiseführer-Pläne). */
    val planquadrate: Boolean = false,
    /** Nur die durchsichtige Papierstruktur über allem, ohne fleckige Flächen (Offsetdruck: TK25, Schulatlas, Autokarte). */
    val papierUeber: Boolean = false,
    /** Äcker als Streifen in wechselndem Ocker (Biedermeier-Plan). */
    val ackerStreifen: Boolean = false,
    /** Stadtteilnamen in gesperrten Versalien (Reiseführer), mit [gesperrt] auch Gewässer (Biedermeier). */
    val gesperrteStadtteile: Boolean = false,
    /** Tiefenzonen ab 0/2/5/10/20/30/50 m (Farben je Zone, aus sh-zusatz.pmtiles); null = keine. */
    val tiefenFarben: List<String>? = null,
    /** Tiefenlinien und Lotungen (Farbe), Seezeichen zeichnen, „nicht zur Navigation“ zeigen. */
    val tiefenLinie: String? = null,
    /** Flurstücksgrenzen und -nummern aus sh-kataster.pmtiles (ALKIS, 75b35de4). */
    val kataster: Boolean = false,
    /** Trockenfallende Flächen (Watt), INT 1 grün. */
    val wattFarbe: String? = null,
    val lotung: String? = null,
    val seezeichen: Boolean = false,
    val nichtZurNavigation: Boolean = false,
    /** Uferstaffel: Tiefenlinien 0/2/5/10 m in Uferfarbe, nach außen blasser (historische Stile, Olaf 26.10.). */
    val uferstaffel: Boolean = false,
    /** Öffentliche Gebäude (Kirche, Rathaus, Schloss) eigens färben, z. B. rot im Reiseführer; null = wie alle Gebäude. */
    val oeffentlich: String? = null,
    /** Rumbenlinien einer Windrose wie auf Portolanen (32 Striche, Haupt-/Halb-/Viertelwinde schwarz/rot/grün). */
    val rumben: Boolean = false,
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
        name = "Standard dunkel", route = "#0A84FF",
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
    const val KATASTER_NENNUNG = "Flurstücke © GeoBasis-DE/LVermGeo SH/CC BY 4.0"

    /** Namensnennung je Stil: Tiefen nennen BSH und EMODnet; Seekarten tragen „nicht zur Navigation“ (69d8fe79). */
    fun nennung(f: Farbsatz, zusatz: Boolean, kataster: Boolean = false): String {
        if (f.kataster && kataster) return "$NAMENSNENNUNG · $KATASTER_NENNUNG"
        if (!zusatz || (f.tiefenFarben == null && !f.uferstaffel)) return NAMENSNENNUNG
        return "$NAMENSNENNUNG · Tiefen © BSH, EMODnet" + if (f.nichtZurNavigation) " · nicht zur Navigation" else ""
    }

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
        name = "Fahren dunkel", route = "#0A84FF", land = "#242426", wald = "#283126", gruen = "#29332A",
        hauptstrasse = "#9C8441", strasse = "#55555B", autobahn = "#C2652E", autobahnRand = "#8E4A22",
    )

    /** „ÖPNV“: Straßen zurückgenommen, Bahnlinien kräftig rot; bunte Linienfarben je Linie folgen mit ee52f233. */
    val OEPNV_HELL = HELL.copy(
        name = "ÖPNV hell", autobahn = "#E4E1DA", autobahnRand = "#D2CEC5", strassenRand = "#E2DED6",
        bahn = "#D9453D", bahnBreite = 2.2,
    )
    val OEPNV_DUNKEL = DUNKEL.copy(
        name = "ÖPNV dunkel", route = "#0A84FF", autobahn = "#4A4A4F", autobahnRand = "#3D3D42", bahn = "#FF6B5E", bahnBreite = 2.2,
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
        name = "Schwarzplan dunkel", route = "#0A84FF", land = "#000000", wasser = "#1A1A1A", wald = "#000000", gruen = "#000000",
        acker = "#000000", sand = "#000000", wohngebiet = "#F2F2F2", gewerbe = "#000000", gebaeude = "#F2F2F2",
        gebaeudeRand = "#F2F2F2", autobahn = "#000000", autobahnRand = "#333333", hauptstrasse = "#000000",
        strasse = "#000000", strassenRand = "#262626", weg = "#1A1A1A", bahn = "#222222", grenze = "#333333",
        text = "#AAAAAA", textLeise = "#666666", textHalo = "#000000", wasserText = "#666666",
    )

    /** „Nacht“: sehr dunkel, rot-gedämpft für dunkel angepasste Augen (1199a10a). */
    val NACHT = DUNKEL.copy(
        name = "Nacht", route = "#3FA7D6", land = "#0A0505", wasser = "#140808", wald = "#120707", gruen = "#120707", acker = "#0C0606",
        // Gebäude heller gegen den Grund, geneigt sonst kaum zu unterscheiden (Michelle 0.1.38)
        sand = "#100707", wohngebiet = "#0E0606", gewerbe = "#0F0707", gebaeude = "#2C1210", gebaeudeRand = "#4A1C18",
        autobahn = "#5A1A14", autobahnRand = "#3A100C", hauptstrasse = "#3A1410", strasse = "#2A0E0B", strassenRand = "#1A0909",
        weg = "#2A0E0B", bahn = "#2E100C", grenze = "#3A1410", text = "#B8443A", textLeise = "#7A2C26",
        textHalo = "#0A0505", wasserText = "#7A2C26", dunkleBedienung = true,
    )

    /** „Hoher Kontrast“: kräftige Linien, dunkle Schrift, große Unterschiede (1199a10a). */
    val KONTRAST = HELL.copy(
        name = "Hoher Kontrast", route = "#0050C8", land = "#FFFFFF", wasser = "#5AA9E6", wald = "#7DBE6E", gruen = "#9CD38E",
        acker = "#F4F1E4", wohngebiet = "#ECECEC", gewerbe = "#E0DCE6", gebaeude = "#BDBDBD", gebaeudeRand = "#4D4D4D",
        autobahn = "#E6A100", autobahnRand = "#000000", hauptstrasse = "#FFD84D", strasse = "#FFFFFF", strassenRand = "#000000",
        weg = "#6B4F2A", bahn = "#000000", grenze = "#6A1B9A", text = "#000000", textLeise = "#1A1A1A",
        textHalo = "#FFFFFF", wasserText = "#00376B", bahnBreite = 1.5,
    )
    val KONTRAST_DUNKEL = KONTRAST.copy(
        name = "Hoher Kontrast dunkel", route = "#4DA3FF", land = "#000000", wasser = "#003D73", wald = "#0B3D0B", gruen = "#124A12",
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
        name = "MTK 50", route = "#FF6D00", land = "#FFFFFF", wasser = "#9FC8E8", wald = "#B9DDA0", gruen = "#D3EBC2", acker = "#FFFFFF",
        sand = "#F3E9C6", wohngebiet = "#F2C9C4", gewerbe = "#E8C7C9", gebaeude = "#2B2B2B", gebaeudeRand = "#000000",
        autobahn = "#E0362C", autobahnRand = "#000000", hauptstrasse = "#F7D23E", strasse = "#FFFFFF", strassenRand = "#000000",
        weg = "#000000", bahn = "#000000", grenze = "#7A3E9D", text = "#000000", textLeise = "#1A1A1A",
        textHalo = "#FFFFFF", wasserText = "#1D5FA8", bahnBreite = 1.6,
    )

    // Historisch nachgebaut (28c16dc1, 55a2ee06, 34c7b584): Farben nach Anschauung, Abgleich mit gemeinfreien
    // Blättern steht aus. Schriften OFL: IM FELL (Igino Marini), UnifrakturMaguntia, EB Garamond.
    private const val FELL = "IM FELL English Roman"
    private const val FELL_KURSIV = "IM FELL English Italic"
    private const val FRAKTUR = "UnifrakturMaguntia Book"
    private const val GARAMOND = "EB Garamond Regular"

    /** Portolan (14.–16. Jh.): Pergament, nur Küsten und Namen, rot und schwarz. */
    val PORTOLAN = HELL.copy(
        name = "Portolan", uferstaffel = true, route = "#1F5FBF", land = "#E9D6A8", wasser = "#EFE1BC", wald = "#E9D6A8", gruen = "#E9D6A8", acker = "#E9D6A8",
        sand = "#E9D6A8", grenze = "#9A2A1E", text = "#8E1B12", textLeise = "#5A3A1A", textHalo = "#EFE1BC", wasserText = "#3B2A18",
        papier = true, uferLinie = "#4A2E14", nurKueste = true, schriftOrt = FELL_KURSIV, schriftStadt = FELL_KURSIV, schriftKursiv = FELL_KURSIV,
        rumben = true,
    )

    /** Kupferstich (17./18. Jh.): einfarbig, Wasser waagerecht schraffiert, Wald gepunktet. */
    val KUPFERSTICH = HELL.copy(
        name = "Kupferstich", uferstaffel = true, route = "#C0392B", land = "#F2ECDD", wasser = "#F2ECDD", wald = "#ECE5D2", gruen = "#F2ECDD", acker = "#F2ECDD",
        sand = "#EEE6D0", wohngebiet = "#E7DFCB", gewerbe = "#E7DFCB", gebaeude = "#5A524A", gebaeudeRand = "#2F2A26",
        autobahn = "#F2ECDD", autobahnRand = "#2F2A26", hauptstrasse = "#F2ECDD", strasse = "#F2ECDD", strassenRand = "#2F2A26",
        weg = "#2F2A26", bahn = "#2F2A26", grenze = "#2F2A26", text = "#1E1A17", textLeise = "#3A332C", textHalo = "#F2ECDD",
        wasserText = "#1E1A17", papier = true, wasserSchraffur = true, waldMuster = true, uferLinie = "#2F2A26",
        schriftOrt = FELL, schriftStadt = FELL, schriftKursiv = FELL_KURSIV,
    )

    /** Mercator-Atlas (16. Jh.): handkoloriert, Grenzen als Farbbänder. */
    val MERCATOR = HELL.copy(
        name = "Mercator", uferstaffel = true, route = "#1F5FBF", grenzBand = true, land = "#F0E3BE", wasser = "#CFDFCF", wald = "#B9CF8A", gruen = "#E6E2AE", acker = "#F0E3BE",
        wohngebiet = "#E6CFA8", gewerbe = "#E6CFA8", gebaeude = "#B39672", gebaeudeRand = "#6B5034",
        autobahn = "#E6CFA8", autobahnRand = "#6B5034", hauptstrasse = "#F0E3BE", strasse = "#F0E3BE", strassenRand = "#8A6C4A",
        weg = "#8A6C4A", bahn = "#6B5034", grenze = "#B5527A", text = "#2B2118", textLeise = "#4A3A28", textHalo = "#F0E3BE",
        wasserText = "#2D4A3C", papier = true, wasserSchraffur = true, uferLinie = "#5E7E6C",
        schriftOrt = FELL, schriftStadt = FELL, schriftKursiv = FELL_KURSIV,
    )

    /** Preußische Generalstabskarte (19. Jh.): schwarzer Stich, Fraktur. */
    val GENERALSTAB = HELL.copy(
        name = "Generalstab", uferstaffel = true, route = "#D32F2F", land = "#F7F3EA", wasser = "#F7F3EA", wald = "#F7F3EA", gruen = "#F7F3EA", acker = "#F7F3EA", wieseMuster = true,
        sand = "#F2EDE0", wohngebiet = "#EDE7DA", gewerbe = "#EDE7DA", gebaeude = "#1B1B1B", gebaeudeRand = "#1B1B1B",
        autobahn = "#F7F3EA", autobahnRand = "#1B1B1B", hauptstrasse = "#F7F3EA", strasse = "#F7F3EA", strassenRand = "#1B1B1B",
        weg = "#1B1B1B", bahn = "#1B1B1B", grenze = "#1B1B1B", text = "#111111", textLeise = "#222222", textHalo = "#F7F3EA",
        wasserText = "#111111", papier = true, wasserSchraffur = true, waldMuster = true, uferLinie = "#1B1B1B",
        schriftOrt = FRAKTUR, schriftStadt = FRAKTUR, schriftKursiv = FELL_KURSIV,
    )

    /** Messtischblatt (TK25 um 1900): schwarze Zeichnung, Gewässer blau, Wald mit Baumsignatur. */
    val MESSTISCHBLATT = HELL.copy(
        name = "Messtischblatt", uferstaffel = true, route = "#D32F2F", land = "#FBF7EC", wasser = "#DCE9F2", wald = "#FBF7EC", gruen = "#FBF7EC", acker = "#FBF7EC", wieseMuster = true,
        sand = "#F6EFDC", wohngebiet = "#F1EBDD", gewerbe = "#F1EBDD", gebaeude = "#3A3A3A", gebaeudeRand = "#111111",
        autobahn = "#FBF7EC", autobahnRand = "#111111", hauptstrasse = "#FBF7EC", strasse = "#FBF7EC", strassenRand = "#111111",
        weg = "#111111", bahn = "#111111", grenze = "#111111", text = "#111111", textLeise = "#222222", textHalo = "#FBF7EC",
        wasserText = "#1F5E99", papier = true, waldMuster = true, uferLinie = "#2E6DA4",
        schriftOrt = GARAMOND, schriftStadt = FRAKTUR, schriftKursiv = GARAMOND,
    )

    /** TK25 der 1970er: Wald grün, Gewässer blau, Häuser rotbraun, Straßen rot/gelb mit schwarzem Rand. */
    val TK25_70 = HELL.copy(
        name = "TK25 70er", route = "#8E24AA", land = "#FFFFFF", wasser = "#A8D4F0", wald = "#9FD07C", gruen = "#F1F8EA", acker = "#FFFFFF", wieseMuster = true,
        sand = "#F4EBC9", wohngebiet = "#F4E0D8", gewerbe = "#EAD7D6", gebaeude = "#A5523C", gebaeudeRand = "#6E2E1F",
        autobahn = "#D9232A", autobahnRand = "#000000", hauptstrasse = "#F7C948", strasse = "#FFFFFF", strassenRand = "#333333",
        weg = "#333333", bahn = "#000000", grenze = "#7A3E9D", text = "#111111", textLeise = "#222222", textHalo = "#FFFFFF",
        wasserText = "#1D5FA8", uferLinie = "#2B78C2", papierUeber = true,
    )

    /** Schulatlas: physische Farben, Orte rot, kräftig. */
    val SCHULATLAS = HELL.copy(
        name = "Schulatlas", route = "#0040D0", land = "#BFDDA0", wasser = "#9CCBEB", wald = "#9FCB86", gruen = "#B5D896", acker = "#C7E1AA",
        sand = "#E9DCA5", wohngebiet = "#E07C6B", gewerbe = "#D9897A", gebaeude = "#B85A4B", gebaeudeRand = "#7E3A30",
        autobahn = "#C0392B", autobahnRand = "#7E2219", hauptstrasse = "#E67E22", strasse = "#FFFFFF", strassenRand = "#7A7A7A",
        weg = "#7A7A7A", bahn = "#333333", grenze = "#7A3E9D", text = "#1A1A1A", textLeise = "#333333", textHalo = "#FFFFFF",
        wasserText = "#1D4F86", uferLinie = "#3A7FBF", papierUeber = true,
    )

    /** Autokarte (60er/70er): Autobahn blau, Bundesstraßen rot, Landstraßen gelb. */
    val AUTOKARTE = HELL.copy(
        name = "Autokarte", route = "#8E24AA", land = "#FFFDF4", wasser = "#B7DDF5", wald = "#DDEFD2", gruen = "#FBFAF0", acker = "#FFFDF4",
        wohngebiet = "#F6E7D2", gewerbe = "#EFDDD0", gebaeude = "#E4D2BE", gebaeudeRand = "#C7B29A",
        autobahn = "#2A62B8", autobahnRand = "#123E7A", hauptstrasse = "#E2332B", strasse = "#F6D23B", strassenRand = "#6B5A20",
        weg = "#9A8A6A", bahn = "#444444", grenze = "#7A3E9D", text = "#222222", textLeise = "#333333", textHalo = "#FFFFFF",
        wasserText = "#1D5FA8", papierUeber = true,
    )

    /** Karte des Deutschen Reiches 1:100 000 (Reichsamt für Landesaufnahme, um 1930): Wald grün, Gewässer blau, Straßen braun/rot. */
    val REICHSAMT = HELL.copy(
        name = "Reichsamt", uferstaffel = true, route = "#7B1FA2", land = "#FAF6EA", wasser = "#BFDCEE", wald = "#B3D392", gruen = "#FAF6EA", acker = "#FAF6EA", wieseMuster = true,
        sand = "#F2E8C8", wohngebiet = "#F0E2D6", gewerbe = "#EADCD2", gebaeude = "#4A3A32", gebaeudeRand = "#2A1E18",
        autobahn = "#C0392B", autobahnRand = "#3A2A20", hauptstrasse = "#D9A35A", strasse = "#FAF6EA", strassenRand = "#3A2A20",
        weg = "#3A2A20", bahn = "#111111", grenze = "#7A3E9D", text = "#111111", textLeise = "#2A2A2A", textHalo = "#FAF6EA",
        wasserText = "#1F5E99", papier = true, uferLinie = "#2E6DA4", schriftOrt = GARAMOND, schriftStadt = FRAKTUR, schriftKursiv = GARAMOND,
    )

    /**
     * Reiseführer-Stadtplan um 1900 nach Olafs Vorbild (Bremen um 1900, ~/Team/Referenz/historische-karten):
     * gelbliches Papier, kräftig lachsrote Blöcke mit dunklerem Rand, Wasser hellblau mit Wellenschraffur,
     * Straßen papierfarben mit dunklem Doppelrand, Park mit Baumschlag, gesperrte Stadtteilnamen, Planquadrate.
     * Öffentliche Gebäude rot geht mit dem Kachelschema nicht (Gebäude ohne Art) – offen.
     */
    val REISEFUEHRER = HELL.copy(
        name = "Reiseführer 1900", route = "#1F5FBF", oeffentlich = "#C8302A", uferstaffel = true, land = "#F2ECC6", wasser = "#B5D0E3", wald = "#C9D9A8", gruen = "#F2ECC6",
        park = "#D2DDB0", acker = "#F2ECC6", sand = "#EFE5BE", wohngebiet = "#E9A28A", gewerbe = "#E39B86",
        gebaeude = "#DD8B74", gebaeudeRand = "#B4573F",
        autobahn = "#F2ECC6", autobahnRand = "#4A3A30", hauptstrasse = "#F2ECC6", strasse = "#F2ECC6", strassenRand = "#4A3A30",
        weg = "#4A3A30", bahn = "#222222", grenze = "#7A3E9D", text = "#1E1A17", textLeise = "#2A241E", textHalo = "#F2ECC6",
        wasserText = "#1F4E7A", papier = true, wasserSchraffur = true, uferLinie = "#3A6E9A", parkBaumschlag = true,
        planquadrate = true, gesperrteStadtteile = true,
        schriftOrt = GARAMOND, schriftStadt = GARAMOND, schriftKursiv = FELL_KURSIV,
    )

    /**
     * Stadtplan um 1830, Biedermeier, handkoloriert, nach Bornemanns Bremen-Plan 1829 (gemeinfrei, 39df2810):
     * gealtertes Papier, rosa Bebauung mit feinem Strich, Wallgrün dunkel mit Baumschlag, Fluss graublau mit
     * Uferschraffur, Äcker in Ockerstreifen, weit gesperrte Namen. Rote Kirchen brauchen die Zusatzschicht.
     */
    val BIEDERMEIER = HELL.copy(
        name = "Biedermeier 1830", uferstaffel = true, oeffentlich = "#C24A3A", route = "#1F5FBF", land = "#E6D7AC", wasser = "#A9B3B6", wald = "#6E7A3A", gruen = "#C9C48A",
        park = "#7E8A48", acker = "#D9C38A", sand = "#E3D3A2", wohngebiet = "#EAD0C0", gewerbe = "#E6CABA",
        gebaeude = "#E2B4A8", gebaeudeRand = "#8A5A4C",
        autobahn = "#E6D7AC", autobahnRand = "#3A2E26", hauptstrasse = "#E6D7AC", strasse = "#E6D7AC", strassenRand = "#3A2E26",
        weg = "#3A2E26", bahn = "#2A2018", grenze = "#8A3A3A", text = "#2A2018", textLeise = "#3A2E26", textHalo = "#E6D7AC",
        // Wasser ruhig graublau mit Schattenlinie am Ufer, ohne Schraffur (Michelle nach Bornemann)
        wasserText = "#2A2018", papier = true, uferLinie = "#5E686C", waldMuster = true,
        parkBaumschlag = true, ackerStreifen = true, gesperrteStadtteile = true,
        schriftOrt = FELL, schriftStadt = FELL, schriftKursiv = FELL,
    )

    /**
     * Seekarte in BSH-Optik nach INT 1 (69d8fe79): Land gelblich, Tiefen in Blaustufen nach S-52-Tagfarben (DEPVS,
     * DEPMS, DEPMD, DEPDW aus OpenCPN chartsymbols.xml, laut Michelles Recherche), Watt grün (DEPIT), Küste CSTLN,
     * Tiefenlinien und Lotungen, Seezeichen vereinfacht. Ohne Hoheitszeichen, Kartennummern, Amtsvermerke; „nicht zur
     * Navigation“ sichtbar. Wiesen, Wald und Parks in Landfarbe wie auf der amtlichen Karte (Michelle 26.10.: sonst
     * grün wie das Watt, die Küste verschwand).
     */
    val SEEKARTE_BSH = HELL.copy(
        name = "Seekarte (BSH-Art)", route = "#C8007F", land = "#F5E8B0", wasser = "#D4EAEE", wald = "#F5E8B0", gruen = "#F5E8B0", park = "#F5E8B0",
        acker = "#F5E8B0", sand = "#EFDDA0", wohngebiet = "#EAD7A0", gewerbe = "#E5D29A", gebaeude = "#C9B47A", gebaeudeRand = "#8A7A50",
        autobahn = "#C9B47A", autobahnRand = "#6A5A3A", hauptstrasse = "#F5E8B0", strasse = "#F5E8B0", strassenRand = "#8A7A50",
        weg = "#8A7A50", bahn = "#3A3A3A", grenze = "#7A3E9D", text = "#1A1A1A", textLeise = "#3A3A3A", textHalo = "#F5E8B0",
        wasserText = "#1D4F86", uferLinie = "#525A5C",
        tiefenFarben = listOf("#73B6EF", "#98C5F2", "#BAD5E1", "#D4EAEE", "#E4F2F4", "#EEF7F8", "#F6FBFC"),
        tiefenLinie = "#6A8A9A", wattFarbe = "#83B295", lotung = "#3A4A55", seezeichen = true, nichtZurNavigation = true,
    )

    /**
     * Katasterplan um 1820 (75b35de4) nach dem Erlanger Katasterplan 1821 (bayerische Uraufnahme, gemeinfrei): vergilbtes
     * Papier, feine schwarze Parzellenlinien aus ALKIS mit roter Flurnummer, Gebäude rosa bis karmin, öffentliche
     * Gebäude schwarz gefüllt, Gärten mit Baumschlag, Straßen und Wege nicht angelegt (Papier mit Randlinie).
     */
    val KATASTER = BIEDERMEIER.copy(
        name = "Katasterplan 1820", land = "#E9D8AE", wald = "#B9B47A", gruen = "#E9D8AE", park = "#E9D8AE",
        acker = "#E9D8AE", sand = "#E6D4A6", wohngebiet = "#E9D8AE", gewerbe = "#E9D8AE",
        gebaeude = "#D9907A", gebaeudeRand = "#7A2E22", oeffentlich = "#2A2420",
        autobahn = "#E9D8AE", hauptstrasse = "#E9D8AE", strasse = "#E9D8AE", textHalo = "#E9D8AE",
        ackerStreifen = false, gesperrteStadtteile = false, kataster = true, schriftKursiv = FELL_KURSIV,
    )

    /** Kamera und Kacheln auf die Testregion Schleswig-Holstein begrenzt (Olaf 26.10.). */
    const val SUED = 53.35
    const val NORD = 55.10
    const val WEST = 7.85
    const val OST = 11.35

    /** Stil-JSON für Kacheln im OpenMapTiles-Schema (Planetiler) aus [pmtiles] (Dateipfad). */
    /** [zusatz] = Pfad zu sh-zusatz.pmtiles (Seezeichen, Tiefen, Routen …), null wenn nicht vorhanden. */
    fun json(f: Farbsatz, pmtiles: String, zusatz: String? = null, kataster: String? = null): String {
        val quelle = JSONObject()
            .put("type", "vector")
            .put("url", "pmtiles://file://$pmtiles")
            .put("attribution", NAMENSNENNUNG)
        val ebenen = JSONArray()
        val quellen = JSONObject().put("omt", quelle)
        if (zusatz != null) quellen.put("zusatz", JSONObject().put("type", "vector").put("url", "pmtiles://file://$zusatz")
            .put("attribution", "Tiefen: BSH (DL-DE-BY-2.0, Daten geändert), EMODnet (CC BY 4.0)"))
        val katasterDa = f.kataster && kataster != null
        if (katasterDa) quellen.put("kataster", JSONObject().put("type", "vector").put("url", "pmtiles://file://$kataster")
            .put("attribution", KATASTER_NENNUNG))
        fun zusatzEbene(id: String, typ: String, schicht: String, paint: JSONObject, layout: JSONObject? = null, minzoom: Int? = null, filter: Any? = null) {
            if (zusatz == null) return
            val e = JSONObject().put("id", id).put("type", typ).put("source", "zusatz").put("source-layer", schicht).put("paint", paint)
            if (layout != null) e.put("layout", layout)
            if (minzoom != null) e.put("minzoom", minzoom)
            if (filter != null) e.put("filter", filter)
            ebenen.put(e)
        }
        fun ebene(id: String, typ: String, schicht: String?, filter: Any?, paint: JSONObject, layout: JSONObject? = null, minzoom: Int? = null) {
            val e = JSONObject().put("id", id).put("type", typ).put("paint", paint)
            if (schicht != null) e.put("source", "omt").put("source-layer", schicht)
            if (filter != null) e.put("filter", filter)
            if (layout != null) e.put("layout", layout)
            if (minzoom != null) e.put("minzoom", minzoom)
            ebenen.put(e)
        }

        // Papier: Musterfläche unter der Schrift (unten, papierMuster in PapierUeberlage.kt)
        ebene("hintergrund", "background", null, null, JSONObject().put("background-color", f.land))

        // Flächen von unten nach oben
        if (!f.nurKueste) ebene("landnutzung-wohnen", "fill", "landuse", klasse("residential", "suburb", "neighbourhood"),
            JSONObject().put("fill-color", f.wohngebiet).apply {
                f.wohngebietBisZoom?.let { put("fill-opacity", zoomLinear((it - 2).toInt() to 1.0, it.toInt() to 0.0)) }
            })
        if (!f.nurKueste) ebene("landnutzung-gewerbe", "fill", "landuse", klasse("commercial", "industrial", "retail", "railway"),
            JSONObject().put("fill-color", f.gewerbe))
        ebene("landbedeckung-acker", "fill", "landcover", klasse("farmland"),
            JSONObject().put("fill-color", f.acker).apply { if (f.ackerStreifen) put("fill-pattern", Muster.ACKER) })
        ebene("landbedeckung-sand", "fill", "landcover", klasse("sand", "beach"),
            JSONObject().put("fill-color", f.sand))
        ebene("landbedeckung-gruen", "fill", "landcover", klasse("grass", "wetland"),
            JSONObject().put("fill-color", f.gruen).apply { if (Muster.wieseMuster(f)) put("fill-pattern", Muster.WIESE) })
        ebene("landbedeckung-wald", "fill", "landcover", klasse("wood"),
            JSONObject().put("fill-color", f.wald).apply { if (Muster.waldMuster(f)) put("fill-pattern", Muster.WALD) })
        ebene("park", "fill", "park", null, JSONObject().put("fill-color", f.park ?: f.gruen)
            .apply { if (Muster.parkMuster(f)) put("fill-pattern", Muster.PARK) })
        ebene("wasser", "fill", "water", null, JSONObject().put("fill-color", f.wasser)
            .apply { if (f.wasserSchraffur) put("fill-pattern", Muster.SCHRAFFUR) })
        // Tiefenzonen über dem Wasser, von flach nach tief (Seekarte)
        f.tiefenFarben?.let { farben ->
            val ab = listOf(0, 2, 5, 10, 20, 30, 50)
            val match = JSONArray().put("match").put(JSONArray().put("get").put("ab"))
            // −3 = trockenfallend (Watt, INT 1 grün, ab sh-zusatz vom 26.10. abends)
            match.put(-3).put(f.wattFarbe ?: farben.first())
            ab.forEachIndexed { i, t -> match.put(t).put(farben[minOf(i, farben.size - 1)]) }
            match.put(farben.last())
            zusatzEbene("tiefenzonen", "fill", "tiefenzonen", JSONObject().put("fill-color", match).put("fill-antialias", false))
        }
        f.tiefenLinie?.let {
            zusatzEbene("tiefenlinien", "line", "tiefenlinien", JSONObject().put("line-color", it)
                .put("line-width", JSONArray("""["match", ["get", "tiefe"], [2, 5, 10, 20], 0.9, 0.5]""")), minzoom = 9)
        }
        // Uferstaffel: echte Tiefenlinien 0/2/5/10 m statt Versatz, nach außen blasser (gestochene Küste)
        if (f.uferstaffel && f.uferLinie != null) zusatzEbene("uferstaffel", "line", "tiefenlinien", JSONObject()
            .put("line-color", f.uferLinie)
            .put("line-opacity", JSONArray("""["match", ["get", "tiefe"], 0, 0.9, 2, 0.55, 5, 0.35, 10, 0.2, 0]"""))
            .put("line-width", JSONArray("""["match", ["get", "tiefe"], 0, 1.4, 0.7]""")), filter = JSONArray("""["<=", ["get", "tiefe"], 10]"""))
        f.uferLinie?.let {
            ebene("ufer", "line", "water", null, JSONObject().put("line-color", it).put("line-width", zoomLinear(6 to 0.8, 14 to 1.6)))
        }
        ebene("gewaesser", "line", "waterway", null, JSONObject()
            .put("line-color", f.wasser)
            .put("line-width", zoomLinear(10 to 0.5, 18 to 6.0)))

        if (!f.nurKueste) ebene("gebaeude", "fill", "building", null, JSONObject()
            .put("fill-color", f.gebaeude)
            .put("fill-outline-color", f.gebaeudeRand), minzoom = 14)

        f.oeffentlich?.let {
            zusatzEbene("oeffentlich", "fill", "oeffentlich", JSONObject().put("fill-color", it).put("fill-outline-color", f.gebaeudeRand), minzoom = 13)
        }

        // Straßen: erst alle Ränder, dann alle Füllungen, damit Kreuzungen ohne Naht bleiben
        if (!f.nurKueste) strassen(f, ::ebene)

        // Seezeichen (vereinfacht nach INT 1): Tonnen und Baken als Kreis in ihrer Farbe, Feuer magenta; Name ab z13
        // Seezeichen nach INT 1 (Seezeichen.kt): Tonnen, Baken, Festmacher, Felsen, Wracks als Bild; Feuer magenta;
        // Hafen, Seegrund, Liegeplätze u. Ä. nicht als Punkt (Michelle 26.10.: violette Punkte ohne Bedeutung)
        if (f.seezeichen) {
            val feuer = JSONArray("""["any", ["==", ["slice", ["get", "typ"], 0, 5], "light"], ["has", "light:character"], ["has", "light:1:character"]]""")
            val punkt = JSONArray("""["==", ["geometry-type"], "Point"]""")
            val arten = JSONArray().put("match").put(JSONArray().put("get").put("typ")).put(JSONArray(Seezeichen.ARTEN)).put(true).put(false)
            zusatzEbene("feuer", "circle", "seezeichen", JSONObject().put("circle-color", "#C8007F").put("circle-opacity", 0.55)
                .put("circle-radius", zoomLinear(8 to 3.0, 14 to 9.0)), minzoom = 8, filter = JSONArray().put("all").put(punkt).put(feuer))
            // Felsen, Wracks, Festmacher erst ab z13 (in der Kieler Förde über hundert); Fahrwasserzeichen ab z10
            val klein = JSONArray("""["match", ["get", "typ"], ["rock", "wreck", "obstruction", "mooring"], true, false]""")
            fun bilder(id: String, minzoom: Int, auswahl: JSONArray) = zusatzEbene(id, "symbol", "seezeichen", JSONObject(),
                JSONObject().put("icon-image", Seezeichen.bildAusdruck()).put("icon-allow-overlap", true).put("icon-ignore-placement", true)
                    .put("icon-size", zoomLinear(10 to 0.6, 15 to 1.0)),
                minzoom = minzoom, filter = JSONArray().put("all").put(punkt).put(arten).put(auswahl))
            // Sonderzeichen (gelb, meist Sport- und Regattatonnen) erst ab z14: in der Fördeeinfahrt sonst eine dichte Kette (Michelle 26.10.)
            val sonder = JSONArray("""["match", ["get", "typ"], ["buoy_special_purpose", "beacon_special_purpose"], true, false]""")
            val fahrwasser = JSONArray().put("all").put(JSONArray().put("!").put(klein)).put(JSONArray().put("!").put(sonder))
            bilder("seezeichen-sonder", 14, sonder)
            bilder("seezeichen-klein", 13, klein)
            bilder("seezeichen", 10, fahrwasser)
            zusatzEbene("seezeichen-name", "symbol", "seezeichen", JSONObject().put("text-color", f.text).put("text-halo-color", f.textHalo).put("text-halo-width", 1.2),
                JSONObject().put("text-field", JSONArray().put("get").put("name")).put("text-font", JSONArray().put("Noto Sans Italic"))
                    .put("text-size", 10).put("text-offset", JSONArray("[0, 1.0]")).put("text-anchor", "top"),
                minzoom = 13, filter = JSONArray().put("all").put(punkt).put(arten).put(fahrwasser))
        }
        f.lotung?.let {
            zusatzEbene("lotungen", "symbol", "lotungen", JSONObject().put("text-color", it),
                JSONObject().put("text-field", JSONArray("""["number-format", ["get", "tiefe"], {"max-fraction-digits": 0}]"""))
                    .put("text-font", JSONArray().put("Noto Sans Italic")).put("text-size", 10), minzoom = 11)
        }

        ebene("grenze", "line", "boundary", JSONArray("""["<=", ["get", "admin_level"], 4]"""), JSONObject()
            .put("line-color", f.grenze)
            .put("line-dasharray", JSONArray("[3, 2]"))
            .put("line-width", zoomLinear(5 to 0.8, 12 to 2.0)))

        if (f.grenzBand) ebene("grenzband", "line", "boundary", JSONArray("""["<=", ["get", "admin_level"], 6]"""), JSONObject()
            .put("line-color", f.grenze).put("line-opacity", 0.35)
            .put("line-width", zoomLinear(6 to 3.0, 10 to 7.0, 14 to 12.0)), null, null)
        if (f.planquadrate) ebenen.put(planquadrate(quellen, f))
        if (f.rumben) ebenen.put(rumben(quellen))
        // Papier: Compose-Lage mit SrcOver über der Karte (PapierUeberlage.kt); als Rasterlage hier kostete es ≈ 30 %


        // Beschriftung: Glyphen liegen in assets/schrift (Noto Sans, OFL), nichts aus dem Netz
        // Flurstücke über den Straßen (Straßen sind im Kataster selbst Flurstücke), Nummern unter den Ortsnamen
        if (katasterDa) {
            fun katasterEbene(id: String, typ: String, schicht: String, paint: JSONObject, layout: JSONObject? = null) =
                ebenen.put(JSONObject().put("id", id).put("type", typ).put("source", "kataster").put("source-layer", schicht)
                    .put("minzoom", 14).put("paint", paint).apply { if (layout != null) put("layout", layout) })
            katasterEbene("flurstuecke", "line", "flurstuecke", JSONObject().put("line-color", "#2E2418")
                .put("line-width", zoomLinear(14 to 0.4, 18 to 1.2)).put("line-opacity", zoomLinear(14 to 0.5, 15 to 1.0)))
            // rote Flurnummern in Feder-Kursive wie im Vorbild
            katasterEbene("flurnummern", "symbol", "flurnummern", JSONObject().put("text-color", "#B8322A")
                .put("text-halo-color", f.land).put("text-halo-width", 0.8),
                JSONObject().put("text-field", JSONArray().put("get").put("nummer")).put("text-font", JSONArray().put(f.schriftKursiv ?: "Noto Sans Italic"))
                    .put("text-size", zoomLinear(15 to 9.0, 18 to 13.0)))
        }
        // Papier über Flächen und Linien, unter der Schrift (51beacf9): eine Fläche über SH mit dem Papiermuster
        if (f.papier || f.papierUeber) {
            quellen.put("papier", JSONObject().put("type", "geojson").put("data", JSONObject()
                .put("type", "Polygon").put("coordinates", JSONArray().put(JSONArray()
                    .put(JSONArray().put(5.0).put(52.5)).put(JSONArray().put(13.0).put(52.5))
                    .put(JSONArray().put(13.0).put(56.0)).put(JSONArray().put(5.0).put(56.0)).put(JSONArray().put(5.0).put(52.5))))))
            ebenen.put(JSONObject().put("id", "papier").put("type", "fill").put("source", "papier")
                .put("paint", JSONObject().put("fill-pattern", PAPIER_MUSTER).put("fill-antialias", false)))
        }
        if (f.beschriftung) beschriften(f, ::ebene)

        return JSONObject()
            .put("version", 8)
            .put("glyphs", "asset://schrift/{fontstack}/{range}.pbf")
            .put("name", f.name)
            .put("sources", quellen)
            .put("layers", ebenen)
            .toString()
    }

    /** Planquadrate: Netz aus Breiten- und Längenlinien (≈ 1,1 km), ab Stadtzoom, als eingebettete GeoJSON-Quelle. */
    private fun planquadrate(quellen: JSONObject, f: Farbsatz): JSONObject {
        val features = JSONArray()
        fun linie(a: Pair<Double, Double>, b: Pair<Double, Double>) = features.put(JSONObject().put("type", "Feature")
            .put("properties", JSONObject())
            .put("geometry", JSONObject().put("type", "LineString").put("coordinates",
                JSONArray().put(JSONArray().put(a.second).put(a.first)).put(JSONArray().put(b.second).put(b.first)))))
        var lat = SUED
        while (lat <= NORD) { linie(lat to WEST, lat to OST); lat += 0.01 }
        var lon = WEST
        while (lon <= OST) { linie(SUED to lon, NORD to lon); lon += 0.016 }
        quellen.put("planquadrate", JSONObject().put("type", "geojson").put("data", JSONObject().put("type", "FeatureCollection").put("features", features)))
        return JSONObject().put("id", "planquadrate").put("type", "line").put("source", "planquadrate").put("minzoom", 12)
            .put("paint", JSONObject().put("line-color", f.text).put("line-width", 0.6).put("line-opacity", 0.5))
    }

    /** Windrose über der Kieler Förde, 32 Rumben bis über SH hinaus, als eingebettete GeoJSON-Quelle. */
    private fun rumben(quellen: JSONObject): JSONObject {
        val mitte = 54.45 to 10.0
        val features = JSONArray()
        for (i in 0 until 32) {
            val w = Math.toRadians(i * 11.25)
            // Länge ≈ 3° in Breite; Längengrade mit cos φ gestreckt
            val ende = (mitte.first + 3.0 * kotlin.math.cos(w)) to (mitte.second + 3.0 * kotlin.math.sin(w) / kotlin.math.cos(Math.toRadians(mitte.first)))
            val art = if (i % 4 == 0) "haupt" else if (i % 2 == 0) "halb" else "viertel"
            features.put(JSONObject().put("type", "Feature").put("properties", JSONObject().put("art", art))
                .put("geometry", JSONObject().put("type", "LineString").put("coordinates",
                    JSONArray().put(JSONArray().put(mitte.second).put(mitte.first)).put(JSONArray().put(ende.second).put(ende.first)))))
        }
        quellen.put("rumben", JSONObject().put("type", "geojson").put("data", JSONObject().put("type", "FeatureCollection").put("features", features)))
        return JSONObject().put("id", "rumben").put("type", "line").put("source", "rumben")
            .put("paint", JSONObject()
                .put("line-color", JSONArray("""["match", ["get", "art"], "haupt", "#2A1A0E", "halb", "#9A2A1E", "#2E6B3A"]"""))
                .put("line-width", JSONArray("""["match", ["get", "art"], "haupt", 1.0, 0.7]"""))
                .put("line-opacity", 0.55))
    }

    private fun strassen(
        f: Farbsatz,
        ebene: (String, String, String?, Any?, JSONObject, JSONObject?, Int?) -> Unit,
    ) {
        val tunnelNicht = JSONArray("""["!=", ["get", "brunnel"], "tunnel"]""")
        ebene("wege", "line", "transportation", alle(klasse("path", "track"), tunnelNicht), JSONObject()
            .put("line-color", f.weg)
            .put("line-dasharray", JSONArray("[2, 1]"))
            .put("line-width", zoomLinear(14 to 0.5, 18 to 2.0)), null, 14)
        ebene("bahn", "line", "transportation", alle(klasse("rail", "transit"), tunnelNicht), JSONObject()
            .put("line-color", f.bahn)
            .put("line-width", zoomLinear(10 to 0.6 * f.bahnBreite, 18 to 2.5 * f.bahnBreite)), null, null)
        for ((stufe, klassen, breite) in STRASSEN) {
            ebene("strasse-$stufe-rand", "line", "transportation", alle(klasse(*klassen), tunnelNicht), JSONObject()
                .put("line-color", if (stufe == "autobahn") f.autobahnRand else f.strassenRand)
                .put("line-width", zoomExp(breite.map { (z, b) -> z to b + 1.5 })), RUNDE_ENDEN, null)
        }
        for ((stufe, klassen, breite) in STRASSEN) {
            val farbe = when (stufe) {
                "autobahn" -> f.autobahn
                "haupt" -> f.hauptstrasse
                else -> f.strasse
            }
            ebene("strasse-$stufe", "line", "transportation", alle(klasse(*klassen), tunnelNicht), JSONObject()
                .put("line-color", farbe)
                .put("line-width", zoomExp(breite)), RUNDE_ENDEN, null)
        }
    }

    private fun beschriften(
        f: Farbsatz,
        ebene: (String, String, String?, Any?, JSONObject, JSONObject?, Int?) -> Unit,
    ) {
        val name = JSONArray("""["coalesce", ["get", "name:de"], ["get", "name_de"], ["get", "name"]]""")
        fun schrift(farbe: String, groesse: Any, schnitt: String = "Regular") = Pair(
            JSONObject()
                .put("text-field", name)
                .put("text-font", JSONArray().put(when (schnitt) {
                    "Italic" -> f.schriftKursiv ?: "Noto Sans Italic"
                    "Medium" -> f.schriftStadt ?: f.schriftOrt ?: "Noto Sans Medium"
                    else -> f.schriftOrt ?: "Noto Sans Regular"
                }))
                .put("text-size", groesse),
            JSONObject().put("text-color", farbe).put("text-halo-color", f.textHalo).put("text-halo-width", 1.5),
        )
        schrift(f.wasserText, zoomLinear(8 to 11.0, 16 to 15.0), "Italic").let { (l, p) ->
            if (f.gesperrteStadtteile && f.ackerStreifen) l.put("text-transform", "uppercase").put("text-letter-spacing", 0.8)
            ebene("name-wasser", "symbol", "water_name", null, p, l, null)
        }
        schrift(f.textLeise, zoomLinear(13 to 10.0, 18 to 14.0)).let { (l, p) ->
            l.put("symbol-placement", "line").put("text-max-angle", 30)
            ebene("name-strasse", "symbol", "transportation_name", null, p, l, 13)
        }
        for ((klassen, groesse, schnitt) in ORTE) {
            schrift(f.text, groesse, schnitt).let { (l, p) ->
                if (f.gesperrteStadtteile && klassen.contains("suburb")) l.put("text-transform", "uppercase").put("text-letter-spacing", 0.35)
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
