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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import org.json.JSONArray

/**
 * Seezeichen nach INT 1 (Teil Q, K), selbst gezeichnet (69d8fe79, Michelle 26.10.: „Tonnen nur als Punkte“):
 * Lateral System A – Backbord rot und stumpf, Steuerbord grün und spitz; Kardinaltonnen schwarz-gelb mit
 * Doppelkegel-Toppzeichen; Ansteuerung rot-weiß mit Ball, Einzelgefahr schwarz-rot-schwarz mit zwei Bällen,
 * Sonderzeichen gelb mit liegendem Kreuz; Baken als Stange mit Toppzeichen; Festmacher, Felsen, Wracks und
 * Hindernisse. Alles andere (Hafen, Liegeplätze, Seegrund …) zeichnet die Seekarte nicht als Punkt.
 *
 * Jede Bitmap hat den Ortspunkt (Kreis an der Wasserlinie) genau in der Mitte, damit icon-anchor „center“ für
 * Tonnen wie für Felsen gilt.
 */
object Seezeichen {
    private const val ROT = 0xFFD3202A.toInt()
    private const val GRUEN = 0xFF2E8B3E.toInt()
    private const val GELB = 0xFFF2C918.toInt()
    private const val SCHWARZ = 0xFF1A1A1A.toInt()
    private const val WEISS = 0xFFFFFFFF.toInt()

    /** Breite und halbe Höhe der Bitmaps in dp. */
    private const val B = 20f
    private const val H = 26f

    private enum class Form { STUMPF, SPITZ, SPIERE, KUGEL }
    private enum class Topp { KEINS, ZYLINDER, KEGEL, BALL, ZWEI_BAELLE, KREUZ, NORD, OST, SUED, WEST }

    /** Die Bilder für die Seekarte, nach [dichte] in Pixeln. */
    fun bilder(dichte: Float): Map<String, Bitmap> = buildMap {
        put("sz-lat-rot", tonne(dichte, Form.STUMPF, listOf(ROT), Topp.KEINS))
        put("sz-lat-gruen", tonne(dichte, Form.SPITZ, listOf(GRUEN), Topp.KEINS))
        put("sz-lat-rot-spiere", tonne(dichte, Form.SPIERE, listOf(ROT), Topp.ZYLINDER))
        put("sz-lat-gruen-spiere", tonne(dichte, Form.SPIERE, listOf(GRUEN), Topp.KEGEL))
        put("sz-bake-rot", bake(dichte, ROT, Topp.ZYLINDER, ROT))
        put("sz-bake-gruen", bake(dichte, GRUEN, Topp.KEGEL, GRUEN))
        // Kardinal: Farben von oben nach unten, Toppzeichen zeigen dorthin, wo das Schwarz sitzt
        put("sz-kard-n", tonne(dichte, Form.SPIERE, listOf(SCHWARZ, GELB), Topp.NORD))
        put("sz-kard-o", tonne(dichte, Form.SPIERE, listOf(SCHWARZ, GELB, SCHWARZ), Topp.OST))
        put("sz-kard-s", tonne(dichte, Form.SPIERE, listOf(GELB, SCHWARZ), Topp.SUED))
        put("sz-kard-w", tonne(dichte, Form.SPIERE, listOf(GELB, SCHWARZ, GELB), Topp.WEST))
        put("sz-kardbake-n", bake(dichte, SCHWARZ, Topp.NORD, SCHWARZ))
        put("sz-kardbake-o", bake(dichte, SCHWARZ, Topp.OST, SCHWARZ))
        put("sz-kardbake-s", bake(dichte, SCHWARZ, Topp.SUED, SCHWARZ))
        put("sz-kardbake-w", bake(dichte, SCHWARZ, Topp.WEST, SCHWARZ))
        put("sz-sicher", tonne(dichte, Form.KUGEL, listOf(ROT, WEISS), Topp.BALL, toppFarbe = ROT, senkrecht = true))
        put("sz-einzel", tonne(dichte, Form.SPIERE, listOf(SCHWARZ, ROT, SCHWARZ), Topp.ZWEI_BAELLE))
        put("sz-sonder", tonne(dichte, Form.STUMPF, listOf(GELB), Topp.KREUZ, toppFarbe = GELB))
        put("sz-sonderbake", bake(dichte, GELB, Topp.KREUZ, GELB))
        put("sz-festmacher", festmacher(dichte))
        put("sz-fels", fels(dichte))
        put("sz-wrack", wrack(dichte))
        put("sz-hindernis", hindernis(dichte))
    }

    /** Seezeichen-Arten, die als Bild erscheinen (Filter der Symbolebene). */
    val ARTEN = listOf(
        "buoy_lateral", "beacon_lateral", "buoy_cardinal", "beacon_cardinal", "buoy_safe_water", "buoy_isolated_danger",
        "beacon_isolated_danger", "buoy_special_purpose", "beacon_special_purpose", "mooring", "rock", "wreck", "obstruction",
    )

    /** MapLibre-Ausdruck: Bildname je Seezeichen aus typ, Farbe, Kategorie und Form. */
    fun bildAusdruck(): JSONArray {
        // System A: Farbe vor Kategorie; „preferred_channel_port“ trägt Rot oben und gilt als Backbord
        fun lateral(art: String) = """["match", ["slice", ["coalesce", ["get", "$art:colour"], ""], 0, 3], "red", "rot", "gre", "gruen",
            ["match", ["get", "$art:category"], ["starboard", "preferred_channel_port"], "gruen", "rot"]]"""
        fun kardinal(art: String) = """["match", ["get", "$art:category"], "north", "n", "east", "o", "south", "s", "west", "w", "n"]"""
        return JSONArray(
            """["match", ["get", "typ"],
            "buoy_lateral", ["concat", "sz-lat-", ${lateral("buoy_lateral")},
                ["match", ["get", "buoy_lateral:shape"], ["spar", "pillar"], "-spiere", ""]],
            "beacon_lateral", ["concat", "sz-bake-", ${lateral("beacon_lateral")}],
            "buoy_cardinal", ["concat", "sz-kard-", ${kardinal("buoy_cardinal")}],
            "beacon_cardinal", ["concat", "sz-kardbake-", ${kardinal("beacon_cardinal")}],
            "buoy_safe_water", "sz-sicher",
            ["buoy_isolated_danger", "beacon_isolated_danger"], "sz-einzel",
            "buoy_special_purpose", "sz-sonder",
            "beacon_special_purpose", "sz-sonderbake",
            "mooring", "sz-festmacher", "rock", "sz-fels", "wreck", "sz-wrack", "obstruction", "sz-hindernis",
            "sz-hindernis"]"""
        )
    }

    private fun leinwand(d: Float): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap((B * d).toInt(), (2 * H * d).toInt(), Bitmap.Config.ARGB_8888)
        return b to Canvas(b).apply { scale(d, d) }
    }

    private fun stift(farbe: Int, breite: Float, gefuellt: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = farbe; strokeWidth = breite; style = if (gefuellt) Paint.Style.FILL else Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }

    /** Wasserlinie mit Ortskreis (INT 1 Q1). */
    private fun wasserlinie(c: Canvas) {
        val x = B / 2
        c.drawLine(x - 7f, H, x - 2f, H, stift(SCHWARZ, 0.8f))
        c.drawLine(x + 2f, H, x + 7f, H, stift(SCHWARZ, 0.8f))
        c.drawCircle(x, H, 1.4f, stift(SCHWARZ, 0.8f))
    }

    private fun tonne(d: Float, form: Form, farben: List<Int>, topp: Topp, toppFarbe: Int = SCHWARZ, senkrecht: Boolean = false): Bitmap {
        val (b, c) = leinwand(d)
        val x = B / 2
        val unten = H - 1.6f
        val (koerper, oben) = when (form) {
            Form.STUMPF -> Path().apply { moveTo(x - 4.5f, unten); lineTo(x + 4.5f, unten); lineTo(x + 3.5f, unten - 9f); lineTo(x - 3.5f, unten - 9f); close() } to unten - 9f
            Form.SPITZ -> Path().apply { moveTo(x - 5f, unten); lineTo(x + 5f, unten); lineTo(x, unten - 11f); close() } to unten - 11f
            Form.SPIERE -> Path().apply { moveTo(x - 4f, unten); lineTo(x + 4f, unten); lineTo(x + 1.8f, unten - 14f); lineTo(x - 1.8f, unten - 14f); close() } to unten - 14f
            Form.KUGEL -> Path().apply { addCircle(x, unten - 4.8f, 4.8f, Path.Direction.CW) } to unten - 9.6f
        }
        // Farbbänder: waagerecht von oben nach unten, bei der Ansteuerungstonne senkrechte Streifen
        c.save()
        c.clipPath(koerper)
        val n = farben.size
        if (senkrecht) {
            c.drawRect(x - 6f, oben, x + 6f, unten, stift(farben[1], 0f, true))
            for (i in 0..3) c.drawRect(x - 5f + 2.5f * i, oben, x - 5f + 2.5f * i + 1.25f, unten, stift(farben[0], 0f, true))
        } else for ((i, f) in farben.withIndex()) {
            c.drawRect(x - 6f, oben + (unten - oben) * i / n, x + 6f, oben + (unten - oben) * (i + 1) / n, stift(f, 0f, true))
        }
        c.restore()
        c.drawPath(koerper, stift(SCHWARZ, 0.7f))
        toppzeichen(c, x, oben, topp, toppFarbe)
        wasserlinie(c)
        return b
    }

    private fun bake(d: Float, stange: Int, topp: Topp, toppFarbe: Int): Bitmap {
        val (b, c) = leinwand(d)
        val x = B / 2
        val oben = H - 13f
        c.drawLine(x, H, x, oben, stift(stange, 1.8f))
        if (stange != SCHWARZ) c.drawLine(x, H, x, oben, stift(SCHWARZ, 0.4f))
        toppzeichen(c, x, oben, topp, toppFarbe)
        c.drawCircle(x, H, 1.4f, stift(SCHWARZ, 0.8f))
        return b
    }

    /** Toppzeichen über [oben] auf einer kurzen Stange. */
    private fun toppzeichen(c: Canvas, x: Float, oben: Float, topp: Topp, farbe: Int) {
        if (topp == Topp.KEINS) return
        val rand = stift(SCHWARZ, 0.6f)
        val fuell = stift(farbe, 0f, true)
        c.drawLine(x, oben, x, oben - 2f, stift(SCHWARZ, 0.7f))
        val y = oben - 2f // Fuß des Toppzeichens
        fun kegel(spitzeOben: Boolean, fuss: Float) {
            val p = Path().apply {
                if (spitzeOben) { moveTo(x - 2.6f, fuss); lineTo(x + 2.6f, fuss); lineTo(x, fuss - 3.6f) }
                else { moveTo(x - 2.6f, fuss - 3.6f); lineTo(x + 2.6f, fuss - 3.6f); lineTo(x, fuss) }
                close()
            }
            c.drawPath(p, fuell); c.drawPath(p, rand)
        }
        when (topp) {
            Topp.ZYLINDER -> { val r = RectF(x - 2.2f, y - 4f, x + 2.2f, y); c.drawRect(r, fuell); c.drawRect(r, rand) }
            Topp.KEGEL -> kegel(true, y)
            Topp.BALL -> { c.drawCircle(x, y - 2.2f, 2.2f, fuell); c.drawCircle(x, y - 2.2f, 2.2f, rand) }
            Topp.ZWEI_BAELLE -> for (k in 0..1) { val m = y - 2f - k * 4.4f; c.drawCircle(x, m, 1.9f, fuell); c.drawCircle(x, m, 1.9f, rand) }
            Topp.KREUZ -> { val s = stift(SCHWARZ, 1.6f); c.drawLine(x - 2.4f, y - 4.8f, x + 2.4f, y, s); c.drawLine(x - 2.4f, y, x + 2.4f, y - 4.8f, s)
                val f = stift(farbe, 0.9f); c.drawLine(x - 2.4f, y - 4.8f, x + 2.4f, y, f); c.drawLine(x - 2.4f, y, x + 2.4f, y - 4.8f, f) }
            // Kardinal: N beide Spitzen oben, S beide unten, O Füße aneinander (Raute), W Spitzen aneinander (Sanduhr)
            Topp.NORD -> { kegel(true, y); kegel(true, y - 4.4f) }
            Topp.SUED -> { kegel(false, y); kegel(false, y - 4.4f) }
            Topp.OST -> { kegel(false, y); kegel(true, y - 4f) }
            Topp.WEST -> { kegel(true, y); kegel(false, y - 4.4f) }
            Topp.KEINS -> { }
        }
    }

    /** Festmachertonne (Q40): schwarzer Tonnenkörper mit Ring. */
    private fun festmacher(d: Float): Bitmap {
        val (b, c) = leinwand(d)
        val x = B / 2
        val unten = H - 1.6f
        val p = Path().apply { moveTo(x - 4f, unten); lineTo(x + 4f, unten); lineTo(x + 3f, unten - 4.5f); lineTo(x - 3f, unten - 4.5f); close() }
        c.drawPath(p, stift(SCHWARZ, 0f, true))
        c.drawCircle(x, unten - 6.3f, 1.6f, stift(SCHWARZ, 0.8f))
        wasserlinie(c)
        return b
    }

    private fun punktiert(breite: Float) = stift(SCHWARZ, breite).apply { pathEffect = DashPathEffect(floatArrayOf(0.1f, 1.6f), 0f) }

    /** Unterwasserfelsen, gefährlich (K14): Kreuz im punktierten Kreis. */
    private fun fels(d: Float): Bitmap {
        val (b, c) = leinwand(d)
        val x = B / 2
        val s = stift(SCHWARZ, 1.1f)
        c.drawLine(x - 3.2f, H, x + 3.2f, H, s); c.drawLine(x, H - 3.2f, x, H + 3.2f, s)
        c.drawCircle(x, H, 5.8f, punktiert(1.2f))
        return b
    }

    /** Gefährliches Wrack (K28): Rumpflinie mit drei Masten im punktierten Oval. */
    private fun wrack(d: Float): Bitmap {
        val (b, c) = leinwand(d)
        val x = B / 2
        val s = stift(SCHWARZ, 1.0f)
        c.drawLine(x - 5f, H, x + 5f, H, s)
        c.drawLine(x, H - 2.6f, x, H + 2.6f, s)
        c.drawLine(x - 2.6f, H - 1.8f, x - 2.6f, H + 1.8f, s)
        c.drawLine(x + 2.6f, H - 1.8f, x + 2.6f, H + 1.8f, s)
        c.drawOval(RectF(x - 8f, H - 4.6f, x + 8f, H + 4.6f), punktiert(1.2f))
        return b
    }

    /** Hindernis (K40): punktierter Kreis. */
    private fun hindernis(d: Float): Bitmap {
        val (b, c) = leinwand(d)
        c.drawCircle(B / 2, H, 4.2f, punktiert(1.2f))
        return b
    }
}
