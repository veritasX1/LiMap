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
    /** Wegweiser bei Ausfahrten wie Apple („Ausfahrt 12 · B 206 · Lübeck“), null = keiner. */
    val schild: String? = null,
    /** Fahrspuren an diesem Manöver (9d9e208d), leer = keine Angabe in OSM. */
    val spuren: List<Spur> = emptyList(),
)

/** Straßenname vor der Nummer (Michelle 0.1.64: Banner zeigte „L 194“ statt „Ziegelteich“). */
val Manoever.strasse: String? get() =
    strassen.firstOrNull { !Regex("^(?:[ABKLE]|St|Kr) ?[0-9]+[a-z]?$").matches(it) } ?: strassen.firstOrNull()

/** Eine Fahrspur aus turn:lanes: Pfeilrichtungen („left“, „straight“ …) und ob sie zur Route passt. */
data class Spur(val richtungen: List<String>, val passend: Boolean, val passendeRichtung: String? = null)

/** Tempolimit (km/h aus maxspeed) von Punkt [von] bis [bis] der Routenlinie; [kmh] = -1 heißt unbegrenzt. */
data class Tempo(val von: Int, val bis: Int, val kmh: Int)

/** Eine Route: Linie (Länge, Breite), Gesamtlänge/-zeit und die Manöver. */
data class Route(
    val punkte: List<DoubleArray>, val meter: Double, val sekunden: Double, val manoever: List<Manoever>,
    /** Valhalla-Zusammenfassung: führt über Maut, Fähre, Autobahn (für Hinweise wie Apple und „Meiden“). */
    val maut: Boolean = false, val faehre: Boolean = false, val autobahn: Boolean = false,
    /** Fahrzeit je Abschnitt (Start → Stopp 1 → … → Ziel) in Sekunden, für Ankunftszeiten an den Stopps. */
    val etappen: List<Double> = emptyList(),
    /** Valhalla-Linie je Abschnitt (Polyline6), für das Nachladen von Spuren und Tempolimits. */
    val linien: List<String> = emptyList(),
    /** Tempolimits entlang der Linie (9d9e208d); leer bis [Routing.anreichern]. */
    val tempo: List<Tempo> = emptyList(),
) {
    /** Tempolimit am Punkt [segment] der Linie, null = nicht bekannt (dann nichts anzeigen). */
    fun tempoBei(segment: Int): Int? = tempo.firstOrNull { segment >= it.von && segment < it.bis }?.kmh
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
    fun rechnen(
        punkte: List<Pair<Double, Double>>, mittel: Verkehrsmittel, meiden: Set<Meiden> = emptySet(),
        /** Gesperrte Stellen („Hindernis“, bf2fd8da): Valhalla meidet die Kanten daran (exclude_locations). */
        sperren: List<Pair<Double, Double>> = emptyList(),
    ): List<Route> {
        val optionen = JSONObject().apply { meiden.filter { it.mittel == mittel }.forEach { put(it.option, it.wert) } }
        val orte = JSONArray().apply { punkte.forEach { put(JSONObject().put("lat", it.first).put("lon", it.second)) } }
        val anfrage = JSONObject()
            .put("locations", orte)
            .put("costing", mittel.costing)
            .put("costing_options", JSONObject().put(mittel.costing, optionen))
            .put("alternates", if (punkte.size == 2) 2 else 0)
            .apply { if (sperren.isNotEmpty()) put("exclude_locations", JSONArray().apply {
                sperren.forEach { put(JSONObject().put("lat", it.first).put("lon", it.second)) }
            }) }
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

    /**
     * Spuren und Tempolimits für die Navigation nachladen (9d9e208d), auf denselben Kacheln: trace_attributes
     * (edge.speed_limit je Kante, Linie unverändert bei edge_walk) und für Spuren trace_route im OSRM-Format
     * (intersections[0].lanes am Manöverort). Nur gesetzte maxspeed/turn:lanes – Valhalla rät nichts dazu
     * (default speeds aus). Fehler lassen die Route unverändert.
     */
    @Synchronized
    fun anreichern(route: Route, mittel: Verkehrsmittel): Route = try {
        val tempo = ArrayList<Tempo>()
        val spurenBei = HashMap<Int, List<Spur>>() // Punktindex → Spuren
        var versatz = 0
        for (linie in route.linien) {
            val n = polyline6(linie).size
            val attr = JSONObject(motor().traceAttributesRaw(JSONObject()
                .put("encoded_polyline", linie).put("costing", mittel.costing).put("shape_match", "edge_walk")
                .put("filters", JSONObject().put("action", "include").put("attributes",
                    JSONArray().put("edge.speed_limit").put("edge.begin_shape_index").put("edge.end_shape_index")))
                .toString()))
            attr.optJSONArray("edges")?.let { kanten ->
                for (i in 0 until kanten.length()) {
                    val k = kanten.getJSONObject(i)
                    val roh = k.opt("speed_limit")
                    val kmh = when { roh == "unlimited" -> -1; roh is Number && roh.toInt() > 0 -> roh.toInt(); else -> null } ?: continue
                    tempo += Tempo(versatz + k.optInt("begin_shape_index"), versatz + k.optInt("end_shape_index"), kmh)
                }
            }
            if (mittel == Verkehrsmittel.AUTO) {
                val osrm = JSONObject(motor().traceRouteRaw(JSONObject()
                    .put("encoded_polyline", linie).put("costing", mittel.costing).put("shape_match", "edge_walk")
                    .put("format", "osrm").toString()))
                val teil = polyline6(linie)
                val routes = osrm.optJSONArray("matchings") ?: osrm.optJSONArray("routes")
                val schritte = routes?.optJSONObject(0)?.optJSONArray("legs")?.optJSONObject(0)?.optJSONArray("steps")
                if (schritte != null) for (i in 0 until schritte.length()) {
                    val st = schritte.getJSONObject(i)
                    val spuren = st.optJSONArray("intersections")?.optJSONObject(0)?.optJSONArray("lanes") ?: continue
                    val ort = st.getJSONObject("maneuver").getJSONArray("location") // [lon, lat]
                    val naechster = teil.indices.minByOrNull {
                        val d0 = teil[it][0] - ort.getDouble(1); val d1 = teil[it][1] - ort.getDouble(0); d0 * d0 + d1 * d1
                    } ?: continue
                    spurenBei[versatz + naechster] = List(spuren.length()) { j ->
                        val s = spuren.getJSONObject(j)
                        val r = s.getJSONArray("indications")
                        Spur(List(r.length()) { r.getString(it) }, s.optBoolean("valid"), s.optString("valid_indication").ifBlank { null })
                    }
                }
            }
            versatz += n
        }
        // Spuren dem Manöver mit dem nächsten Beginn-Punkt (höchstens 3 Punkte daneben) zuordnen
        val manoever = route.manoever.map { m ->
            val treffer = spurenBei.entries.filter { kotlin.math.abs(it.key - m.beginn) <= 3 }.minByOrNull { kotlin.math.abs(it.key - m.beginn) }
            if (treffer != null) m.copy(spuren = treffer.value) else m
        }
        Log.i(TAG, "angereichert: ${tempo.size} Tempoabschnitte, ${manoever.count { it.spuren.isNotEmpty() }} Manöver mit Spuren")
        route.copy(manoever = manoever, tempo = tempo)
    } catch (e: Exception) {
        Log.w(TAG, "anreichern: ${e.message}"); route
    }

    private fun lesen(trip: JSONObject): Route {
        val punkte = ArrayList<DoubleArray>()
        val manoever = ArrayList<Manoever>()
        val legs = trip.getJSONArray("legs")
        val etappen = ArrayList<Double>()
        val linien = ArrayList<String>()
        for (i in 0 until legs.length()) {
            val leg = legs.getJSONObject(i)
            etappen += leg.getJSONObject("summary").getDouble("time")
            // Shape-Indizes zählen je Etappe ab 0; aneinandergehängt verschieben sie sich
            val versatz = punkte.size
            linien += leg.getString("shape")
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
                    schild = x.optJSONObject("sign")?.let(::schild),
                )
            }
        }
        val s = trip.getJSONObject("summary")
        return Route(
            punkte, s.getDouble("length") * 1000, s.getDouble("time"), manoever,
            maut = s.optBoolean("has_toll"), faehre = s.optBoolean("has_ferry"), autobahn = s.optBoolean("has_highway"),
            etappen = etappen, linien = linien,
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

        /** Valhalla-„sign“ → „Ausfahrt 12 · B 206 · Lübeck“ (Nummer, Zweig, Richtung, sonst Name). */
        fun schild(sign: JSONObject): String? {
            fun texte(name: String) = sign.optJSONArray(name)?.let { a -> List(a.length()) { a.getJSONObject(it).optString("text") } }
                ?.filter { it.isNotBlank() } ?: emptyList()
            val teile = buildList {
                texte("exit_number_elements").firstOrNull()?.let { add("Ausfahrt $it") }
                addAll(texte("exit_branch_elements").take(1))
                addAll(texte("exit_toward_elements").take(2).ifEmpty { texte("exit_name_elements").take(1) })
            }
            return teile.distinct().joinToString(" · ").ifBlank { null }
        }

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
