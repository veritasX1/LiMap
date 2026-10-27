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
import android.util.Log
import com.valhalla.valhalla.Valhalla
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Verkehrsmittel wie Apple (Auto, Gehen, Rad); [costing] = Valhalla-Profil. */
enum class Verkehrsmittel(val costing: String, val name_: String) {
    AUTO("auto", "Auto"), GEHEN("pedestrian", "Gehen"), RAD("bicycle", "Rad"),
}

/** „Meiden“-Optionen wie Apple, je Verkehrsmittel; [option]/[wert] = Valhalla-costing_options. */
enum class Meiden(val mittel: Verkehrsmittel, val name_: String, val option: String, val wert: Double) {
    MAUT(Verkehrsmittel.AUTO, "Maut", "use_tolls", 0.0),
    AUTOBAHN(Verkehrsmittel.AUTO, "Autobahnen", "use_highways", 0.0),
    FAEHRE(Verkehrsmittel.AUTO, "Fähren", "use_ferry", 0.0),
    TREPPEN(Verkehrsmittel.GEHEN, "Treppen", "step_penalty", 600.0),
    // Hügel/Steigungen (use_hills) erst mit Höhendaten in den Kacheln (326f39be), ohne sie wirkt die Option nicht
    HAUPTSTRASSEN(Verkehrsmittel.RAD, "Hauptstraßen", "use_roads", 0.0);

    /** Enthält [r] trotzdem, was gemieden werden sollte? (Treppen/Hauptstraßen meldet Valhalla nicht.) */
    fun verletzt(r: Route): Boolean = when (this) { MAUT -> r.maut; AUTOBAHN -> r.autobahn; FAEHRE -> r.faehre; else -> false }
}

/**
 * Ein Fahrmanöver der Wegbeschreibung (Valhalla „maneuver“), [art] = Valhalla-Typ (Abbiegen, Kreisverkehr …).
 * Für die Navigation (216a2dc7): [beginn] = Index in [Route.punkte], an dem das Manöver liegt, [abschnitt] = Etappe
 * (0 = bis zum ersten Stopp), Ansagen [ankuendigung] (früh), [ansage] (kurz davor), [danach] (nach dem Manöver).
 */
data class Manoever(
    val text: String, val meter: Double, val sekunden: Double, val art: Int, val strassen: List<String>,
    val beginn: Int = 0, val abschnitt: Int = 0,
    val ankuendigung: String? = null, val ansage: String? = null, val danach: String? = null,
)

/** Eine Route: Linie (Länge, Breite), Gesamtlänge/-zeit und die Manöver. */
data class Route(
    val punkte: List<DoubleArray>, val meter: Double, val sekunden: Double, val manoever: List<Manoever>,
    /** Valhalla-Zusammenfassung: führt über Maut, Fähre, Autobahn (für Hinweise wie Apple und „Meiden“). */
    val maut: Boolean = false, val faehre: Boolean = false, val autobahn: Boolean = false,
    /** Fahrzeit je Abschnitt (Start → Stopp 1 → … → Ziel) in Sekunden, für Ankunftszeiten an den Stopps. */
    val etappen: List<Double> = emptyList(),
) {
    /** Hauptstraße für „über …“ wie Apple: die Straße mit der längsten Strecke. */
    val ueber: String? get() = manoever.filter { it.strassen.isNotEmpty() }.maxByOrNull { it.meter }?.strassen?.first()
}

/**
 * Offline-Routing (f7bec9d9) mit Valhalla (MIT, über valhalla-mobile) auf vorgerechneten Kacheln für
 * Schleswig-Holstein: karten/sh-valhalla.tar neben sh.pmtiles, erzeugt mit werkzeuge/routing/kacheln.sh.
 * Kein Netz, kein Live-Verkehr (Olaf 26.10.). Ohne Datei liefert [verfuegbar] false und die Ortskarte keinen Routenknopf.
 */
class Routing(private val context: Context) {
    private val kacheln = File(context.getExternalFilesDir(null), "karten/sh-valhalla.tar")
    private var valhalla: Valhalla? = null

    val verfuegbar: Boolean get() = kacheln.isFile

    /** Erste Anfrage öffnet die Kacheln (einmalig ≈ 100 ms); muss außerhalb des Hauptthreads laufen. */
    @Synchronized
    private fun motor(): Valhalla = valhalla ?: run {
        val vorlage = context.assets.open("routing/valhalla.json").bufferedReader().readText()
        val konfig = File(context.filesDir, "valhalla.json")
        konfig.writeText(vorlage.replace("@KACHELN@", kacheln.absolutePath))
        Valhalla(konfig.absolutePath).also { valhalla = it }
    }

    /**
     * Bis zu drei Vorschläge (Apple) von [von] nach [nach] (je Breite, Länge). Leer, wenn kein Weg gefunden wurde
     * (z. B. Ziel auf einer Insel ohne Fähre im Profil). Wirft bei fehlenden Kacheln.
     */
    fun rechnen(von: Pair<Double, Double>, nach: Pair<Double, Double>, mittel: Verkehrsmittel, meiden: Set<Meiden> = emptySet()): List<Route> =
        rechnen(listOf(von, nach), mittel, meiden)

    /**
     * Route über alle [punkte] der Reihe nach (Start, Stopps, Ziel; 31ce4f18). Alternativen gibt Valhalla nur für
     * zwei Punkte; mit Stopps kommt ein Vorschlag mit einer Etappe je Abschnitt.
     */
    @Synchronized
    fun rechnen(punkte: List<Pair<Double, Double>>, mittel: Verkehrsmittel, meiden: Set<Meiden> = emptySet()): List<Route> {
        val optionen = JSONObject().apply { meiden.filter { it.mittel == mittel }.forEach { put(it.option, it.wert) } }
        val orte = JSONArray().apply { punkte.forEach { put(JSONObject().put("lat", it.first).put("lon", it.second)) } }
        val anfrage = JSONObject()
            .put("locations", orte)
            .put("costing", mittel.costing)
            .put("costing_options", JSONObject().put(mittel.costing, optionen))
            .put("alternates", if (punkte.size == 2) 2 else 0)
            .put("directions_options", JSONObject().put("language", "de-DE").put("units", "kilometers"))
        val start = android.os.SystemClock.uptimeMillis()
        val antwort = try {
            JSONObject(motor().routeRaw(anfrage.toString()))
        } catch (e: Exception) {
            // „No path could be found“ u. ä. kommt als Ausnahme mit Valhalla-Fehlertext
            Log.w(TAG, "keine Route: ${e.message}")
            return emptyList()
        }
        // Routen ohne Gemiedenes vor, darunter die schnellste zuerst (Michelle 0.1.52: „Schnellste“ stand an 1:06, die
        // Alternative hatte 1:05; 0.1.54: Valhalla liefert trotz „Maut meiden“ die Mautroute als schnellere Alternative)
        val gemieden = meiden.filter { it.mittel == mittel }
        val routen = buildList {
            antwort.optJSONObject("trip")?.let { add(lesen(it)) }
            antwort.optJSONArray("alternates")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).optJSONObject("trip")?.let { add(lesen(it)) } }
        }.sortedWith(compareBy<Route> { r -> gemieden.count { it.verletzt(r) } }.thenBy { it.sekunden })
        Log.i(TAG, "${mittel.costing}: ${routen.size} Routen in ${android.os.SystemClock.uptimeMillis() - start} ms")
        return routen
    }

    private fun lesen(trip: JSONObject): Route {
        val punkte = ArrayList<DoubleArray>()
        val manoever = ArrayList<Manoever>()
        val legs = trip.getJSONArray("legs")
        val etappen = ArrayList<Double>()
        for (i in 0 until legs.length()) {
            val leg = legs.getJSONObject(i)
            etappen += leg.getJSONObject("summary").getDouble("time")
            // Shape-Indizes zählen je Etappe ab 0; aneinandergehängt verschieben sie sich
            val versatz = punkte.size
            punkte += polyline6(leg.getString("shape"))
            val m = leg.getJSONArray("maneuvers")
            for (j in 0 until m.length()) {
                val x = m.getJSONObject(j)
                val namen = x.optJSONArray("street_names")?.let { n -> List(n.length()) { n.getString(it) } } ?: emptyList()
                manoever += Manoever(
                    deutsch(x.getString("instruction")), x.optDouble("length") * 1000, x.optDouble("time"), x.optInt("type"), namen,
                    beginn = versatz + x.optInt("begin_shape_index"), abschnitt = i,
                    ankuendigung = x.optString("verbal_transition_alert_instruction").ifBlank { null }?.let(::deutsch),
                    ansage = x.optString("verbal_pre_transition_instruction").ifBlank { null }?.let(::deutsch),
                    danach = x.optString("verbal_post_transition_instruction").ifBlank { null }?.let(::deutsch),
                )
            }
        }
        val s = trip.getJSONObject("summary")
        return Route(
            punkte, s.getDouble("length") * 1000, s.getDouble("time"), manoever,
            maut = s.optBoolean("has_toll"), faehre = s.optBoolean("has_ferry"), autobahn = s.optBoolean("has_highway"),
            etappen = etappen,
        )
    }

    companion object {
        private const val TAG = "LiMapRouting"

        /** Valhalla-Linie (Polyline mit 6 Nachkommastellen) → Liste aus (Breite, Länge). */
        fun polyline6(kodiert: String): List<DoubleArray> {
            val aus = ArrayList<DoubleArray>()
            var i = 0; var lat = 0L; var lon = 0L
            fun wert(): Long {
                var ergebnis = 0L; var shift = 0
                while (true) {
                    val b = kodiert[i++].code - 63
                    ergebnis = ergebnis or ((b and 0x1f).toLong() shl shift)
                    shift += 5
                    if (b < 0x20) break
                }
                return if (ergebnis and 1L != 0L) (ergebnis shr 1).inv() else ergebnis shr 1
            }
            while (i < kodiert.length) {
                lat += wert(); lon += wert()
                aus += doubleArrayOf(lat / 1e6, lon / 1e6)
            }
            return aus
        }

        /**
         * Valhallas deutsche Texte glätten (Michelle 0.1.59): „Dann Rechts abbiegen“, „nach Links“ → klein;
         * „In 400 Meter, Rechts abbiegen“ → „In 400 Metern rechts abbiegen“; „In 1 Kilometer“ → „In einem Kilometer“.
         */
        fun deutsch(text: String): String = text
            .replace(Regex("(?<=(?:Dann|dann|nach|Nach|,) )(Rechts|Links|Nach|Geradeaus|Halb|Scharf|Leicht)\\b")) { it.value.lowercase() }
            // „Dann, in 40 Meter, rechts“ → „Dann in 40 Metern rechts“ (Michelle 0.1.60)
            .replace(Regex("\\b(Dann|dann), (?=[Ii]n )")) { it.groupValues[1] + " " }
            .replace(Regex("\\b([Ii]n) 1 Kilometer\\b,?")) { "${it.groupValues[1]} einem Kilometer" }
            .replace(Regex("\\b([Ii]n) ([0-9]+(?:[,.][0-9]+)?) (Meter|Kilometer)\\b,?")) { "${it.groupValues[1]} ${it.groupValues[2]} ${it.groupValues[3]}n" }
            // „auf Ringstraße, K 29“ → „auf Ringstraße (K 29)“; gesprochen ohne Klammer (NavDienst)
            .replace(Regex("(?<= auf [^,.()]{2,60}), ((?:[ABKL]|St|B|E) [0-9]+[a-z]?)\\b")) { " (${it.groupValues[1]})" }
            .replace(Regex("(?<=\\b(?:Metern|Kilometern|Kilometer)) (Rechts|Links|Geradeaus|Halb|Scharf|Leicht)\\b")) { " " + it.groupValues[1].lowercase() }

        /** „1 Std. 5 Min.“ / „12 Min.“ wie Apple. */
        fun dauer(sekunden: Double): String {
            val min = Math.round(sekunden / 60).toInt().coerceAtLeast(1)
            return if (min < 60) "$min Min." else "${min / 60} Std.${if (min % 60 != 0) " ${min % 60} Min." else ""}"
        }

        /** „850 m“ / „12,4 km“. */
        fun strecke(meter: Double): String =
            if (meter < 1000) "${(Math.round(meter / 10) * 10)} m"
            else if (meter < 10_000) "%.1f km".format(meter / 1000).replace('.', ',')
            else "${Math.round(meter / 1000)} km"
    }
}
