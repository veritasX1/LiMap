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

import java.time.LocalDateTime

/**
 * OSM-`opening_hours` in der häufigen Form (Ortskarte c59661d7): „24/7“, Regeln „Mo-Fr 09:00-18:00; Sa 09:00-13:00“,
 * Tageslisten mit Komma, mehrere Zeitspannen, „off“/„closed“, Zeiten über Mitternacht. Spätere Regeln ersetzen frühere
 * für ihre Tage. Feiertage (PH/SH) und alles Ungewöhnliche bleiben unberücksichtigt; ist eine Regel nicht lesbar,
 * gibt [lesen] null zurück und die Ortskarte zeigt den Rohtext.
 */
class Oeffnungszeiten private constructor(
    /** Je Wochentag (Mo = 0) die Spannen in Minuten ab Tagesbeginn; Ende kann > 1440 sein (über Mitternacht). */
    private val tage: Array<List<IntRange>>,
    val immer: Boolean,
    /** Kommentare in Anführungszeichen („nach Vereinbarung“), ohne die Zeichen. */
    val kommentar: String? = null,
) {
    /** Stand jetzt: geöffnet? und wann ändert es sich (Text wie Apple). */
    data class Stand(val geoeffnet: Boolean, val hinweis: String)

    fun stand(jetzt: LocalDateTime): Stand {
        if (immer) return Stand(true, "rund um die Uhr")
        val tag = jetzt.dayOfWeek.value - 1
        val minute = jetzt.hour * 60 + jetzt.minute
        // Heute offen, oder noch in der Spanne von gestern über Mitternacht
        tage[tag].firstOrNull { minute in it }?.let { return Stand(true, "schließt um ${uhr(it.last + 1)}") }
        tage[(tag + 6) % 7].firstOrNull { it.last >= 1440 && minute + 1440 in it }
            ?.let { return Stand(true, "schließt um ${uhr(it.last + 1)}") }
        // Nächste Öffnung in den kommenden 7 Tagen
        for (d in 0..7) {
            val t = (tag + d) % 7
            val naechste = tage[t].filter { d > 0 || it.first > minute }.minByOrNull { it.first } ?: continue
            val wann = when (d) { 0 -> "um"; 1 -> "morgen um"; else -> "${KURZ[t]} um" }
            return Stand(false, "öffnet $wann ${uhr(naechste.first)}")
        }
        return Stand(false, "")
    }

    /** Wochenübersicht Mo–So für die Ortskarte. */
    fun woche(): List<Pair<String, String>> = (0..6).map { t ->
        KURZ[t] to if (immer) "24 Stunden" else if (tage[t].isEmpty()) "geschlossen"
        else tage[t].joinToString(", ") { "${uhr(it.first)}–${uhr(it.last + 1)}" }
    }

    companion object {
        private val KURZ = arrayOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
        private val OSM_TAGE = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")

        private fun uhr(min: Int): String {
            val m = ((min % 1440) + 1440) % 1440
            return "%02d:%02d".format(if (min == 1440) 24 else m / 60, m % 60)
        }

        fun lesen(roh: String?): Oeffnungszeiten? {
            val text = roh?.trim() ?: return null
            if (text.isEmpty()) return null
            // Kommentare "…" herauslösen (HUK Kiel: „Fr 09:00-13:00, "nach Vereinbarung"“); nur Kommentar → null
            val kommentare = Regex("\"([^\"]*)\"").findAll(text).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
            val ohne = text.replace(Regex("\"[^\"]*\""), "").trim()
            val kommentar = kommentare.joinToString(", ").ifEmpty { null }
            if (ohne.isEmpty()) return null
            if (ohne == "24/7") return Oeffnungszeiten(Array(7) { listOf(0 until 1440) }, true, kommentar)
            val tage = Array<List<IntRange>>(7) { emptyList() }
            for (regel in ohne.split(';').map { it.trim().trimEnd(',').trim() }.filter { it.isNotEmpty() }) {
                val teile = regel.split(Regex("\\s+"), limit = 2)
                val tagTeil: String
                val zeitTeil: String
                if (teile.size == 2 && teile[0].first().isLetter()) { tagTeil = teile[0]; zeitTeil = teile[1] }
                else if (teile[0].first().isDigit()) { tagTeil = "Mo-Su"; zeitTeil = regel }
                else if (teile.size == 1 && (teile[0] == "PH" || teile[0].startsWith("PH,"))) continue
                else return null
                // Feiertage aus der Tagesliste streichen; nur Feiertage → Regel überspringen
                val tagListe = tagTeil.split(',').filter { it != "PH" && it != "SH" }
                if (tagListe.isEmpty()) continue
                val betroffen = mutableSetOf<Int>()
                for (stueck in tagListe) {
                    val ab = stueck.split('-')
                    val a = OSM_TAGE.indexOf(ab[0]); if (a < 0) return null
                    if (ab.size == 1) betroffen += a
                    else {
                        val b = OSM_TAGE.indexOf(ab[1]); if (b < 0) return null
                        var i = a
                        while (true) { betroffen += i; if (i == b) break; i = (i + 1) % 7 }
                    }
                }
                val spannen = if (zeitTeil == "off" || zeitTeil == "closed") emptyList()
                else zeitTeil.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { s ->
                    val m = Regex("(\\d{1,2}):(\\d{2})-(\\d{1,2}):(\\d{2})").matchEntire(s.trim()) ?: return null
                    val (h1, m1, h2, m2) = m.destructured
                    val von = h1.toInt() * 60 + m1.toInt()
                    var bis = h2.toInt() * 60 + m2.toInt()
                    if (bis <= von) bis += 1440
                    von until bis
                }
                betroffen.forEach { tage[it] = spannen }
            }
            return Oeffnungszeiten(tage, false, kommentar)
        }
    }
}
