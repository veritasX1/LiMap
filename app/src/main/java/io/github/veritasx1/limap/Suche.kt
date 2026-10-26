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
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot

/** Ein Suchtreffer aus dem Offline-Index (3f4fa0a6). */
data class Treffer(
    val art: String, val name: String, val zusatz: String, val ort: String,
    val lat: Double, val lon: Double, val rang: Int,
) {
    /** Zweite Zeile wie Apple: Art · Ort (bzw. Adresse bei Einrichtungen). */
    val unterzeile: String
        get() = when (art) {
            "ort" -> listOf(ORTSART[zusatz] ?: "Ort", "Schleswig-Holstein").joinToString(" · ")
            "strasse" -> listOf("Straße", ort).filter { it.isNotEmpty() }.joinToString(" · ")
            "adresse" -> listOf("Adresse", zusatz.ifEmpty { ort }).filter { it.isNotEmpty() }.joinToString(" · ")
            else -> {
                val teile = zusatz.split("|")
                val kategorie = teile[0].substringAfter('=').let { KATEGORIE[it] ?: it.replace('_', ' ').replaceFirstChar(Char::uppercase) }
                listOf(kategorie, teile.getOrNull(1) ?: ort).filter { it.isNotEmpty() }.joinToString(" · ")
            }
        }

    /** Zoom beim Anfliegen: Städte weit, Adressen nah. */
    val zoom: Double
        get() = when (art) {
            "ort" -> when (zusatz) { "city" -> 11.5; "town" -> 13.0; "village", "suburb" -> 14.0; else -> 15.0 }
            "strasse" -> 16.0
            else -> 17.0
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
        )
    }
}

/** Offline-Suche über `karten/sh-suche.sqlite` (FTS4, gebaut mit werkzeuge/suchindex). Kein Netz. */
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
    fun suchen(anfrage: String, nahe: Pair<Double, Double>?, anzahl: Int = 30): List<Treffer> {
        val d = db ?: return emptyList()
        val woerter = anfrage.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (woerter.isEmpty()) return emptyList()
        val ausdruck = woerter.joinToString(" ") { "$it*" }
        // Bei 1–2 Zeichen nur die kleine Ortstabelle (sonst sortiert „k*“ Hunderttausende Zeilen, 450 ms)
        val kurz = woerter.sumOf { it.length } <= 2 && kurzVorhanden(d)
        val tabelle = if (kurz) "suche_kurz" else "suche"
        val liste = ArrayList<Treffer>()
        d.rawQuery(
            "SELECT t.art, t.name, t.zusatz, t.ort, t.lat, t.lon, t.rang FROM $tabelle s JOIN treffer t ON t.id = s.docid " +
                "WHERE $tabelle MATCH ? ORDER BY t.rang DESC LIMIT 400",
            arrayOf(ausdruck),
        ).use { c ->
            while (c.moveToNext()) liste += Treffer(
                c.getString(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "",
                c.getDouble(4), c.getDouble(5), c.getInt(6),
            )
        }
        // Rang zuerst, innerhalb gleichen Rangs der nähere Treffer; genauer Namensanfang hebt leicht
        return liste.sortedWith(
            compareByDescending<Treffer> { it.rang + if (it.name.lowercase().startsWith(woerter[0])) 5 else 0 }
                .thenBy { t -> nahe?.let { abstandKm(it.first, it.second, t.lat, t.lon) } ?: 0.0 }
        ).take(anzahl)
    }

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
