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
import android.database.sqlite.SQLiteDatabase
import android.os.CancellationSignal
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot

/** Ein Suchtreffer aus dem Offline-Index (3f4fa0a6). */
data class Treffer(
    /** Zeilennummer im Index, eindeutig – Schlüssel der Trefferliste (b17a1852). */
    val id: Long,
    val art: String, val name: String, val zusatz: String, val ort: String,
    val lat: Double, val lon: Double, val rang: Int,
    /** Ausgewählte OSM-Tags für die Ortskarte (opening_hours, phone, website, wheelchair, addr:* …). */
    val details: Map<String, String> = emptyMap(),
    /** Deutsche Kategoriewörter aus dem Index („kirche gotteshaus“). */
    val kategorie: String = "",
) {
    val telefon get() = details["phone"] ?: details["contact:phone"]
    val web get() = details["website"] ?: details["contact:website"]
    val adresse: String?
        get() {
            val strasse = listOfNotNull(details["addr:street"], details["addr:housenumber"]).joinToString(" ")
            val ort = listOfNotNull(details["addr:postcode"], details["addr:city"]).joinToString(" ")
            return listOf(strasse, ort).filter { it.isNotBlank() }.joinToString(", ").ifBlank { null }
        }

    /** Zweite Zeile wie Apple: Art · Ort (bzw. Adresse bei Einrichtungen). */
    val unterzeile: String
        get() = when (art) {
            "ort" -> listOf(ORTSART[zusatz] ?: "Ort", "Schleswig-Holstein").joinToString(" · ")
            "strasse" -> listOf("Straße", ort).filter { it.isNotEmpty() }.joinToString(" · ")
            "adresse" -> listOf("Adresse", zusatz.ifEmpty { ort }).filter { it.isNotEmpty() }.joinToString(" · ")
            else -> {
                val teile = zusatz.split("|")
                // Unbekannte Werte nicht englisch zeigen („Pitch“, „Newspaper“), sondern die deutsche Gruppe
                val gruppe = teile[0].substringBefore('=')
                val kategorie = teile[0].substringAfter('=').let { KATEGORIE[it] ?: GRUPPE[gruppe] ?: "Ort" }
                // Ohne Ort/PLZ endete die Adresse mit Komma („Musterstraße 1, “)
                val wo = (teile.getOrNull(1) ?: ort).trim().trimEnd(',').trim()
                listOf(kategorie, wo).filter { it.isNotEmpty() }.joinToString(" · ")
            }
        }

    /** Zoom beim Anfliegen: Städte weit, Adressen nah. */
    val zoom: Double
        get() = when (art) {
            "ort" -> when (zusatz) { "city" -> 11.5; "town" -> 13.0; "village", "suburb" -> 14.0; else -> 15.0 }
            "strasse" -> 15.5
            else -> 16.0
        }

    companion object {
        private val ORTSART = mapOf(
            "city" to "Stadt", "town" to "Stadt", "village" to "Dorf", "suburb" to "Stadtteil", "quarter" to "Viertel",
            "hamlet" to "Weiler", "neighbourhood" to "Viertel", "isolated_dwelling" to "Einzelsiedlung",
            "locality" to "Flurname", "island" to "Insel", "borough" to "Bezirk",
        )
        private val KATEGORIE = mapOf(
            "restaurant" to "Restaurant", "cafe" to "Café", "fast_food" to "Imbiss", "bar" to "Bar", "pub" to "Kneipe",
            "supermarket" to "Supermarkt", "bakery" to "Bäckerei", "pharmacy" to "Apotheke", "hospital" to "Krankenhaus",
            "doctors" to "Arztpraxis", "dentist" to "Zahnarzt", "school" to "Schule", "kindergarten" to "Kindergarten",
            "fuel" to "Tankstelle", "parking" to "Parkplatz", "bank" to "Bank", "post_office" to "Post",
            "police" to "Polizei", "fire_station" to "Feuerwehr", "townhall" to "Rathaus", "library" to "Bücherei",
            "place_of_worship" to "Kirche", "hotel" to "Hotel", "guest_house" to "Pension", "museum" to "Museum",
            "attraction" to "Sehenswürdigkeit", "viewpoint" to "Aussichtspunkt", "station" to "Bahnhof",
            "halt" to "Haltepunkt", "stop_position" to "Haltestelle", "platform" to "Haltestelle", "bus_stop" to "Bushaltestelle",
            "playground" to "Spielplatz", "park" to "Park", "sports_centre" to "Sportzentrum", "swimming_pool" to "Schwimmbad",
            "beach" to "Strand", "camp_site" to "Campingplatz", "marina" to "Hafen", "aerodrome" to "Flugplatz",
            "pitch" to "Sportplatz", "newsagent" to "Zeitschriften", "newspaper" to "Zeitung", "kiosk" to "Kiosk",
            "clothes" to "Bekleidung", "hairdresser" to "Friseur", "butcher" to "Fleischerei", "florist" to "Blumen",
            "convenience" to "Laden", "department_store" to "Kaufhaus", "doityourself" to "Baumarkt",
            "car_repair" to "Autowerkstatt", "car" to "Autohaus", "bicycle" to "Fahrradladen", "optician" to "Optiker",
            "shoes" to "Schuhe", "books" to "Bücher", "chemist" to "Drogerie", "furniture" to "Möbel",
            "electronics" to "Elektronik", "beverages" to "Getränke", "ice_cream" to "Eiscafé", "biergarten" to "Biergarten",
            "theatre" to "Theater", "cinema" to "Kino", "community_centre" to "Gemeindehaus", "social_facility" to "Sozialeinrichtung",
            "nursing_home" to "Pflegeheim", "veterinary" to "Tierarzt", "toilets" to "Toiletten", "recycling" to "Wertstoffe",
            "charging_station" to "Ladesäule", "bicycle_parking" to "Fahrradstellplatz", "atm" to "Geldautomat",
            "university" to "Universität", "college" to "Hochschule", "nature_reserve" to "Naturschutzgebiet",
            "garden" to "Garten", "golf_course" to "Golfplatz", "stadium" to "Stadion", "fitness_centre" to "Fitness",
            "memorial" to "Gedenkstätte", "monument" to "Denkmal", "castle" to "Burg/Schloss", "church" to "Kirche",
            "ruins" to "Ruine", "archaeological_site" to "Bodendenkmal", "windmill" to "Mühle", "lighthouse" to "Leuchtturm",
            "tower" to "Turm", "water_tower" to "Wasserturm", "peak" to "Gipfel", "bay" to "Bucht", "lake" to "See",
            "picnic_site" to "Rastplatz", "information" to "Information", "artwork" to "Kunstwerk", "zoo" to "Zoo",
            "theme_park" to "Freizeitpark", "apartment" to "Ferienwohnung", "hostel" to "Herberge", "chalet" to "Ferienhaus",
            "ferry_terminal" to "Fähranleger", "taxi" to "Taxi", "car_rental" to "Autovermietung", "company" to "Firma",
            "government" to "Behörde", "insurance" to "Versicherung", "estate_agent" to "Makler", "lawyer" to "Anwalt",
            "physiotherapist" to "Physiotherapie", "clinic" to "Klinik",
            "toys" to "Spielwaren", "games" to "Spiele", "model" to "Modellbau", "hobby" to "Hobbybedarf",
            "sports" to "Sportgeschäft", "outdoor" to "Outdoor", "jewelry" to "Schmuck", "gift" to "Geschenke",
            "pet" to "Zoohandlung", "garden_centre" to "Gartencenter", "hardware" to "Eisenwaren", "mobile_phone" to "Handy",
            "computer" to "Computer", "music" to "Musik", "musical_instrument" to "Musikinstrumente", "art" to "Kunst",
            "craft" to "Bastelbedarf", "variety_store" to "Kaufhaus", "second_hand" to "Gebrauchtwaren", "tea" to "Tee",
            "coffee" to "Kaffee", "wine" to "Wein", "alcohol" to "Spirituosen", "confectionery" to "Süßwaren",
            "deli" to "Feinkost", "farm" to "Hofladen", "greengrocer" to "Obst und Gemüse", "seafood" to "Fisch",
        )
        /** Deutsche Gruppe, wenn der genaue Wert unbekannt ist. */
        private val GRUPPE = mapOf(
            "amenity" to "Einrichtung", "shop" to "Geschäft", "tourism" to "Tourismus", "leisure" to "Freizeit",
            "historic" to "Geschichte", "office" to "Büro", "craft" to "Handwerk", "healthcare" to "Gesundheit",
            "railway" to "Bahn", "public_transport" to "Nahverkehr", "aeroway" to "Luftfahrt", "natural" to "Natur",
            "man_made" to "Bauwerk", "sport" to "Sport",
        )
    }
}

/** Offline-Suche über `karten/sh-suche.sqlite` (FTS4, gebaut mit werkzeuge/suchindex). Kein Netz. */
/** Für Vergleiche wie im Index: klein, ß = ss, Umlaute gefaltet (ä → a). */
internal fun falten(s: String) = s.lowercase().replace("ß", "ss").replace('ä', 'a').replace('ö', 'o').replace('ü', 'u')

/** Getippte Umschreibung „ae/oe/ue“ ebenfalls gefaltet („baeckerei“ → „backerei“). */
internal fun umschrieben(w: String) = w.replace("ae", "a").replace("oe", "o").replace("ue", "u")

class Suche(context: Context) {
    private val datei = File(context.getExternalFilesDir(null), "karten/sh-suche.sqlite")
    private val db: SQLiteDatabase? by lazy {
        if (datei.isFile) SQLiteDatabase.openDatabase(datei.path, null, SQLiteDatabase.OPEN_READONLY) else null
    }

    val vorhanden get() = datei.isFile

    /**
     * Treffer für [anfrage]: jedes Wort als Präfix (Tippfehler-Toleranz folgt), sortiert nach Rang, dann Nähe zu
     * [nahe] (Kartenmitte). Höchstens [anzahl].
     */
    /** Öffnet die Datei und lädt die ersten Seiten vorab, damit der erste Buchstabe nicht warten muss. */
    fun aufwaermen() {
        val d = db ?: return
        d.rawQuery("SELECT docid FROM suche WHERE suche MATCH 'k*' LIMIT 1", null).use { it.moveToFirst() }
    }

    fun suchen(anfrage: String, nahe: Pair<Double, Double>?, anzahl: Int = 30, abbruch: CancellationSignal? = null): List<Treffer> {
        val d = db ?: return emptyList()
        // ß = ss wie im Index (datenbank.py)
        val woerter = anfrage.lowercase().replace("ß", "ss").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (woerter.isEmpty()) return emptyList()
        val beginn = android.os.SystemClock.elapsedRealtime()
        // ae/oe/ue auch als ä/ö/ü („baeckerei“); im Index sind Umlaute gefaltet, also a/o/u. OR bindet in FTS4
        // stärker als das UND zwischen den Wörtern, Klammern braucht es nicht
        val ausdruck = woerter.joinToString(" ") { w ->
            val umlaut = w.replace("ae", "a").replace("oe", "o").replace("ue", "u")
            if (umlaut != w) "$w* OR $umlaut*" else "$w*"
        }
        // Bei 1–2 Zeichen nur die kleine Ortstabelle (sonst sortiert „k*“ Hunderttausende Zeilen, 450 ms)
        val kurz = woerter.sumOf { it.length } <= 2 && kurzVorhanden(d)
        val tabelle = if (kurz) "suche_kurz" else "suche"
        // Ältere Suchdateien (vor 0.1.25) haben keine Spalte details
        val detailSpalte = if (detailsVorhanden(d)) "t.details" else "NULL"
        // Kategoriewörter stehen nur in der großen Tabelle (ab 0.1.29)
        val kategorieSpalte = if (!kurz) "s.kategorie" else "NULL"
        val liste = ArrayList<Treffer>()
        d.rawQuery(
            "SELECT t.art, t.name, t.zusatz, t.ort, t.lat, t.lon, t.rang, $detailSpalte, t.id, $kategorieSpalte FROM $tabelle s JOIN treffer t ON t.id = s.docid " +
                // docid ist nach Rang absteigend vergeben (datenbank.py): die ersten Zeilen sind die wichtigsten,
                // ohne ORDER BY hört SQLite nach LIMIT auf statt alle Treffer zu sortieren
                "WHERE $tabelle MATCH ? LIMIT 200",
            arrayOf(ausdruck), abbruch,
        ).use { c ->
            while (c.moveToNext()) liste += Treffer(
                c.getLong(8),
                c.getString(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "",
                c.getDouble(4), c.getDouble(5), c.getInt(6),
                c.getString(7)?.split('\u001F')?.mapNotNull { kv ->
                    kv.indexOf('=').takeIf { it > 0 }?.let { kv.substring(0, it) to kv.substring(it + 1) }
                }?.toMap() ?: emptyMap(),
                c.getString(9) ?: "",
            )
        }
        // Zusätzlich die Treffer im Umkreis (≈ 30 km): sonst liefert ein reines Kategoriewort („zahnarzt“) nur die
        // 200 ranghöchsten aus ganz SH, und die Praxis um die Ecke fehlt (Michelle 0.1.30)
        if (nahe != null && !kurz) d.rawQuery(
            "SELECT t.art, t.name, t.zusatz, t.ort, t.lat, t.lon, t.rang, $detailSpalte, t.id, $kategorieSpalte FROM $tabelle s JOIN treffer t ON t.id = s.docid " +
                // Nächste zuerst, sonst schneidet LIMIT beliebige 200 ab (Michelle: „baeckerei“, erste 4,7 km entfernt)
                "WHERE $tabelle MATCH ? AND t.lat BETWEEN ? AND ? AND t.lon BETWEEN ? AND ? " +
                "ORDER BY (t.lat - ?) * (t.lat - ?) + (t.lon - ?) * (t.lon - ?) * 0.35 LIMIT 200",
            arrayOf(ausdruck, "${nahe.first - 0.27}", "${nahe.first + 0.27}", "${nahe.second - 0.45}", "${nahe.second + 0.45}",
                "${nahe.first}", "${nahe.first}", "${nahe.second}", "${nahe.second}"),
            abbruch,
        ).use { c ->
            val schon = liste.mapTo(HashSet()) { it.id }
            while (c.moveToNext()) if (c.getLong(8) !in schon) liste += Treffer(
                c.getLong(8),
                c.getString(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "",
                c.getDouble(4), c.getDouble(5), c.getInt(6),
                c.getString(7)?.split('\u001F')?.mapNotNull { kv ->
                    kv.indexOf('=').takeIf { it > 0 }?.let { kv.substring(0, it) to kv.substring(it + 1) }
                }?.toMap() ?: emptyMap(),
                c.getString(9) ?: "",
            )
        }
        // Getrennt Getipptes zusammengeschrieben nochmal („speedy bricks“ → Speedybricks, Olaf 27.10.)
        if (liste.isEmpty() && woerter.size > 1) return suchen(woerter.joinToString(""), nahe, anzahl, abbruch)
        // Messpunkt für Michelle: logcat -s LiMapSuche
        android.util.Log.d("LiMapSuche", "„$anfrage“ ${liste.size} Treffer in ${android.os.SystemClock.elapsedRealtime() - beginn} ms")
        // Rang zuerst, innerhalb gleichen Rangs der nähere Treffer; genauer Namensanfang hebt leicht
        val gefaltet = woerter.map { falten(it) }
        fun passt(k: String, w: String) = k.startsWith(w) || k.startsWith(umschrieben(w))
        return liste.sortedWith(
            compareByDescending<Treffer> {
                // Gefaltet vergleichen (Michelle 0.1.72: „baeckerei“ passte nicht zu „bäckerei“, Kategoriesuche griff nie)
                val name = falten(it.name)
                // Voller Name gewinnt vor Nähe (holstentor → Holstentor), Namensanfang hebt leicht
                // Ein Kategoriewort („kirche plön“) bevorzugt echte Treffer dieser Art vor Namensähnlichem
                val kat = falten(it.kategorie).split(' ')
                val artPasst = gefaltet.any { w -> kat.any { k -> passt(k, w) } && !name.contains(w) && !name.contains(umschrieben(w)) }
                // Nur Kategoriewörter („zahnarzt“): dann zählt die Nähe, nicht der Rang (+ 1000 − km)
                val nurArt = gefaltet.all { w -> kat.any { k -> passt(k, w) } }
                if (nurArt && nahe != null) 1000 - abstandKm(nahe.first, nahe.second, it.lat, it.lon).toInt()
                else {
                    // Ohne die Kategoriewörter vergleichen: „bahnhof niebüll“ → Name „Niebüll“ ist genau (vor „Niebüll neg“)
                    val rest = gefaltet.filter { w -> !(kat.any { k -> passt(k, w) } && !name.contains(w) && !name.contains(umschrieben(w))) }.ifEmpty { gefaltet }
                    val genau = name == gefaltet.joinToString(" ") || name == rest.joinToString(" ")
                    val alleWoerter = gefaltet.all { w -> Regex("\\b" + Regex.escape(w)).containsMatchIn(name) }
                    it.rang + (if (genau) 50 else if (alleWoerter) 20 else 0) + (if (name.startsWith(rest[0])) 5 else 0) +
                        (if (artPasst) 40 else 0)
                }
            }
                .thenBy { t -> nahe?.let { abstandKm(it.first, it.second, t.lat, t.lon) } ?: 0.0 }
        // Doppelte Zeilen älterer Suchdateien nur einmal zeigen
        ).distinctBy { listOf(it.art, it.name, Math.round(it.lat * 1e5), Math.round(it.lon * 1e5)) }.take(anzahl)
    }

    private var detailsSpalte: Boolean? = null
    private fun detailsVorhanden(d: SQLiteDatabase): Boolean = detailsSpalte ?: d.rawQuery(
        "SELECT 1 FROM pragma_table_info('treffer') WHERE name = 'details'", null,
    ).use { it.moveToFirst() }.also { detailsSpalte = it }

    private var kurzTabelle: Boolean? = null
    private fun kurzVorhanden(d: SQLiteDatabase): Boolean = kurzTabelle ?: d.rawQuery(
        "SELECT 1 FROM sqlite_master WHERE name = 'suche_kurz'", null,
    ).use { it.moveToFirst() }.also { kurzTabelle = it }

    companion object {
        fun abstandKm(a: Double, b: Double, c: Double, d: Double): Double {
            val x = Math.toRadians(d - b) * cos(Math.toRadians((a + c) / 2))
            val y = Math.toRadians(c - a)
            return 6371.0 * hypot(x, y)
        }
    }
}
