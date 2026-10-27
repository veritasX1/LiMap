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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.cos
import kotlin.math.hypot

/** Was für eine Navigation gebraucht wird: Route, Wegpunkte (für die Neuberechnung), Verkehrsmittel, Meiden. */
data class NavPlan(val route: Route, val wegpunkte: List<Startpunkt>, val mittel: Verkehrsmittel, val meiden: Set<Meiden>)

/** Lage auf der Route: nächstes Segment, seitlicher Abstand und zurückgelegte Strecke entlang der Linie. */
data class Lage(val segment: Int, val seitlich: Double, val entlang: Double)

/**
 * Laufender Stand der Navigation (216a2dc7) für Banner, Fahrtkarte und Mitteilung. [manoever] = Index des nächsten
 * Manövers in [NavPlan.route], [bisManoever] = Meter bis dorthin.
 */
data class NavStand(
    val plan: NavPlan,
    val lat: Double, val lon: Double, val richtung: Float,
    val manoever: Int, val bisManoever: Double,
    /** Lage auf der Linie für den abgesetzten, schon gefahrenen Teil. */
    val segment: Int = 0,
    val restMeter: Double, val restSekunden: Double,
    val neuBerechnung: Boolean = false,
    val angekommen: Boolean = false,
    val simuliert: Boolean = false,
    /** Gesperrte Stellen dieser Fahrt („Hindernis“, bf2fd8da), als (Breite, Länge). */
    val sperren: List<DoubleArray> = emptyList(),
    /** Zeitpunkt (uptimeMillis) der letzten Sperre – „Rückgängig“ wird 15 s lang angeboten. */
    val sperreSeit: Long = 0L,
    /** Kurzer Hinweis in der Fahrtkarte („Keine Umfahrung gefunden“), null = keiner. */
    val meldung: String? = null,
    /** Bis zu diesem Zeitpunkt (uptimeMillis) zeigt die Kamera die Übersicht mit Sperre statt zu folgen. */
    val ueberblickBis: Long = 0L,
) {
    val naechstes: Manoever? get() = plan.route.manoever.getOrNull(manoever)
    /** Tempolimit hier (km/h, -1 = unbegrenzt), null = nicht bekannt – dann nichts anzeigen (9d9e208d). */
    val tempolimit: Int? get() = plan.route.tempoBei(segment)
}

/**
 * Geometrie der Navigation, ohne Android (Unit-Tests): Fortschritt entlang der Routenlinie in einer örtlichen
 * Ebene (Meter, Länge mit cos(Breite) gestaucht – auf Routenlänge genau genug).
 */
class NavStrecke(val route: Route) {
    private val p = route.punkte
    /** Zurückgelegte Meter bis zu jedem Punkt der Linie. */
    val bis: DoubleArray = DoubleArray(p.size).also { a -> for (i in 1 until p.size) a[i] = a[i - 1] + meter(p[i - 1], p[i]) }
    val laenge: Double get() = bis.lastOrNull() ?: 0.0

    /**
     * Nächste Lage zu (lat, lon). Gesucht wird ab [ab] ein Stück voraus (Kreuzungen und Schleifen sollen nicht zurück
     * auf einen schon gefahrenen Abschnitt springen), bei großem Abstand über die ganze Linie.
     */
    fun lage(lat: Double, lon: Double, ab: Int = 0): Lage {
        fun suche(von: Int, bis_: Int): Lage {
            var beste = Lage(von, Double.MAX_VALUE, 0.0)
            val k = cos(Math.toRadians(lat)) * GRAD
            for (i in von until bis_.coerceAtMost(p.size - 1)) {
                val ax = p[i][1] * k; val ay = p[i][0] * GRAD
                val bx = p[i + 1][1] * k; val by = p[i + 1][0] * GRAD
                val x = lon * k; val y = lat * GRAD
                val dx = bx - ax; val dy = by - ay
                val l2 = dx * dx + dy * dy
                val t = if (l2 == 0.0) 0.0 else (((x - ax) * dx + (y - ay) * dy) / l2).coerceIn(0.0, 1.0)
                val d = hypot(x - (ax + t * dx), y - (ay + t * dy))
                if (d < beste.seitlich) beste = Lage(i, d, bis[i] + t * hypot(dx, dy))
            }
            return beste
        }
        if (p.size < 2) return Lage(0, 0.0, 0.0)
        val nah = suche(ab.coerceIn(0, p.size - 2), ab + VORAUS)
        return if (nah.seitlich <= 60.0) nah else suche(0, p.size - 1).let { if (it.seitlich < nah.seitlich) it else nah }
    }

    /** Nächstes Manöver nach [entlang] Metern: Index und Meter bis dorthin. Hinter dem letzten: letztes, 0 m. */
    fun naechstes(entlang: Double): Pair<Int, Double> {
        val m = route.manoever
        for (i in m.indices) {
            val bei = bis[m[i].beginn.coerceIn(0, bis.size - 1)]
            if (bei > entlang + 1.0) return i to (bei - entlang)
        }
        return m.lastIndex to 0.0
    }

    /** Restzeit grob anteilig: Fahrzeit der noch offenen Strecke wie im Plan. */
    fun restSekunden(entlang: Double): Double =
        if (laenge <= 0) 0.0 else route.sekunden * ((laenge - entlang) / laenge).coerceIn(0.0, 1.0)

    /** Punkt [meter] entlang der Linie (für die Fahrsimulation) samt Fahrtrichtung in Grad. */
    fun punktBei(meter: Double): Triple<Double, Double, Float> {
        val m = meter.coerceIn(0.0, laenge)
        var i = bis.indexOfFirst { it >= m }.coerceAtLeast(1)
        if (i >= p.size) i = p.size - 1
        val a = p[i - 1]; val b = p[i]
        val l = bis[i] - bis[i - 1]
        val t = if (l <= 0) 0.0 else (m - bis[i - 1]) / l
        val lat = a[0] + (b[0] - a[0]) * t
        val lon = a[1] + (b[1] - a[1]) * t
        val richtung = Math.toDegrees(kotlin.math.atan2((b[1] - a[1]) * cos(Math.toRadians(lat)), b[0] - a[0])).toFloat()
        return Triple(lat, lon, (richtung + 360f) % 360f)
    }

    companion object {
        private const val GRAD = 111_320.0
        private const val VORAUS = 400

        fun meter(a: DoubleArray, b: DoubleArray): Double {
            val k = cos(Math.toRadians((a[0] + b[0]) / 2)) * GRAD
            return hypot((b[1] - a[1]) * k, (b[0] - a[0]) * GRAD)
        }
    }
}

/**
 * Wann was gesagt wird (Apple-artig): früh die Ankündigung mit Entfernung, kurz vor dem Manöver die Ansage.
 * Abstände je Verkehrsmittel; beim Auto wächst der späte Abstand mit dem Tempo (5 s Vorlauf).
 */
object Ansagen {
    fun frueh(mittel: Verkehrsmittel, tempo: Float): Double = when (mittel) {
        Verkehrsmittel.AUTO -> if (tempo > 20f) 1000.0 else 400.0
        Verkehrsmittel.RAD -> 200.0
        Verkehrsmittel.GEHEN -> 80.0
    }

    fun spaet(mittel: Verkehrsmittel, tempo: Float): Double = when (mittel) {
        Verkehrsmittel.AUTO -> 60.0 + tempo * 5.0
        Verkehrsmittel.RAD -> 40.0
        Verkehrsmittel.GEHEN -> 20.0
    }

    /** „In 300 Metern“ / „In 1,5 Kilometern“ – gerundet wie gesprochen. */
    fun entfernung(meter: Double): String = when {
        meter < 1000 -> "In ${(Math.round(meter / 50) * 50).coerceAtLeast(50)} Metern"
        else -> (Math.round(meter / 100) / 10.0).let { km ->
            if (km == 1.0) "In einem Kilometer" else "In ${"%.1f".format(java.util.Locale.ROOT, km).removeSuffix(".0").replace('.', ',')} Kilometern"
        }
    }
}

/** Prozessweiter Navigationsstand; der [NavDienst] schreibt, die Oberfläche liest. */
object Navigation {
    internal val _stand = MutableStateFlow<NavStand?>(null)
    val stand: StateFlow<NavStand?> = _stand
    /** Sprachausgabe an/aus (Apple: Lautsprecher-Knopf). */
    val ton = MutableStateFlow(true)
    /** Spurpfeile und Tempolimit einzeln abschaltbar (9d9e208d); gespeichert in den App-Einstellungen. */
    val spuren = MutableStateFlow(true)
    val tempo = MutableStateFlow(true)

    fun laden(context: android.content.Context) {
        val e = context.getSharedPreferences("navigation", android.content.Context.MODE_PRIVATE)
        spuren.value = e.getBoolean("spuren", true); tempo.value = e.getBoolean("tempo", true)
    }

    fun speichern(context: android.content.Context) {
        context.getSharedPreferences("navigation", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("spuren", spuren.value).putBoolean("tempo", tempo.value).apply()
    }

    /** Hinweis zur Sprachausgabe für die Fahrtkarte; null = alles gut. */
    val sprache = MutableStateFlow<String?>(null)
}
