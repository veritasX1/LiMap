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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import li.material.liDruecken

/**
 * Abbiegebanner oben wie Apple (216a2dc7): dunkle Karte mit Pfeil, Entfernung groß, darunter Straße bzw.
 * Anweisung. Eigene App-Schicht über jedem Stil, daher feste Farben mit hohem Kontrast. Liest sich für
 * Bedienungshilfen als Live-Bereich vor.
 */
@Composable
fun NavBanner(st: NavStand, modifier: Modifier = Modifier, spurenZeigen: Boolean = true) {
    val m = st.naechstes
    val ziel = st.angekommen
    val gross = when {
        ziel -> "Angekommen"
        st.neuBerechnung -> "Neue Route …"
        else -> Routing.strecke(st.bisManoever)
    }
    val klein = when {
        ziel -> st.plan.wegpunkte.last().name
        m == null -> ""
        // Ausfahrten: Wegweiser statt Ansagesatz (Michelle 0.1.66, wie Apple); sonst Straße, zuletzt der Text
        m.art in ZIEL -> m.text
        else -> m.schild ?: m.strasse ?: m.text
    }
    // Spurpfeile unter dem Banner wie Apple, erst im letzten Kilometer vor dem Manöver (9d9e208d)
    val spuren = m?.spuren?.takeIf { spurenZeigen && it.isNotEmpty() && !ziel && st.bisManoever < 1000 }
    Column(
        modifier
            .fillMaxWidth()
            .background(Color(0xF21C1C1E), RoundedCornerShape(22.dp))
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "$gross, ${m?.text ?: klein}" + (spuren?.let { sp ->
                    ", passende Spuren: " + sp.withIndex().filter { it.value.passend }.joinToString { "${it.index + 1}" } + " von ${sp.size}"
                } ?: "")
            },
    ) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ManoeverPfeil(if (ziel) 4 else m?.art ?: 8, Modifier.size(52.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            BasicText(gross, style = TextStyle(color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold))
            if (klein.isNotEmpty()) BasicText(klein, maxLines = 2, style = TextStyle(color = Color(0xFFEBEBF5), fontSize = 19.sp, fontWeight = FontWeight.SemiBold))
        }
    }
    if (spuren != null) Row(
        Modifier.fillMaxWidth().background(Color(0xFF2C2C2E), RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
            .padding(vertical = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        spuren.forEach { sp -> SpurPfeil(sp, Modifier.padding(horizontal = 4.dp).size(30.dp)) }
    }
    }
}

/** Ein Spurpfeil: alle Richtungen der Spur, weiß wenn sie zur Route passt, sonst grau. */
@Composable
private fun SpurPfeil(sp: Spur, modifier: Modifier) {
    // Valhalla schreibt „slight right“ mit Leerzeichen, OSM turn:lanes „slight_right“
    fun winkel(r: String) = when (r.replace(' ', '_')) {
        "slight_right" -> 45f; "right" -> 90f; "sharp_right" -> 135f
        "slight_left" -> -45f; "left" -> -90f; "sharp_left" -> -135f
        "uturn" -> -180f; else -> 0f
    }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val b = w * 0.1f
        val mitte = Offset(w / 2, h * 0.55f)
        val richtungen = sp.richtungen.filter { it != "none" }.ifEmpty { listOf("straight") }
        // Unpassende Richtungen zuerst (grau), die passende darüber (weiß)
        for (r in richtungen.sortedBy { sp.passend && (sp.passendeRichtung == null || it == sp.passendeRichtung) }) {
            val an = sp.passend && (sp.passendeRichtung == null || r == sp.passendeRichtung)
            val farbe = if (an) Color.White else Color(0x66FFFFFF)
            drawLine(farbe, Offset(w / 2, h * 0.95f), mitte, b, StrokeCap.Round)
            val g = Math.toRadians(winkel(r).toDouble())
            val l = h * 0.32f
            val ende = Offset(mitte.x + (kotlin.math.sin(g) * l).toFloat(), mitte.y - (kotlin.math.cos(g) * l).toFloat())
            drawLine(farbe, mitte, ende, b, StrokeCap.Round)
            pfeilspitze(ende, winkel(r), w * 0.26f, farbe)
        }
    }
}

/** Tempolimit-Schild wie Apple (weiß, roter Ring, Zahl); unbegrenzt oder unbekannt: nichts (9d9e208d). */
@Composable
fun TempoSchild(kmh: Int?, modifier: Modifier = Modifier) {
    if (kmh == null || kmh <= 0) return
    Box(
        modifier.size(56.dp).background(Color.White, CircleShape)
            .semantics { contentDescription = "Tempolimit $kmh" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(56.dp)) { drawCircle(Color(0xFFE30613), size.minDimension / 2 - 4.dp.toPx(), style = Stroke(6.dp.toPx())) }
        BasicText("$kmh", style = TextStyle(color = Color.Black, fontSize = if (kmh >= 100) 18.sp else 22.sp, fontWeight = FontWeight.Bold))
    }
}

/** Fahrtkarte unten: Ankunft, Restzeit und -strecke, Ton an/aus, „Beenden“ (rot) wie Apple. */
@Composable
fun NavKarte(
    st: NavStand, ton: Boolean, dunkel: Boolean, tonUmschalten: () -> Unit, beenden: () -> Unit, modifier: Modifier = Modifier,
    hinweis: String? = null, hindernis: () -> Unit = {}, rueckgaengig: () -> Unit = {},
) {
    val text = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
    val grau = Color(if (dunkel) 0xFF98989F else 0xFF6E6E73)
    val ankunft = java.time.LocalTime.now().plusSeconds(st.restSekunden.toLong()).let { "%02d:%02d".format(it.hour, it.minute) }
    Row(
        modifier.fillMaxWidth()
            .background(Color(if (dunkel) 0xFA1C1C1E.toInt() else 0xFAF7F7F9.toInt()), RoundedCornerShape(26.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(ankunft, style = TextStyle(color = text, fontSize = 26.sp, fontWeight = FontWeight.Bold))
            BasicText(
                "Ankunft · ${Routing.dauer(st.restSekunden)} · ${Routing.strecke(st.restMeter)}" + if (st.simuliert) " · Simulation" else "",
                style = TextStyle(color = grau, fontSize = 15.sp),
            )
            (st.meldung ?: hinweis)?.let { BasicText(it, style = TextStyle(color = Color(if (dunkel) 0xFFFF9F0A else 0xFFC93400), fontSize = 13.sp)) }
            // „Hindernis“ (Olaf 27.10., bf2fd8da): Strecke voraus sperren und umfahren; 15 s lang „Rückgängig“
            val rueck = st.sperren.isNotEmpty() && android.os.SystemClock.uptimeMillis() - st.sperreSeit < 15_000
            BasicText(
                if (rueck) "Rückgängig" else if (st.neuBerechnung) "Rechnet …" else "Hindernis",
                Modifier.padding(top = 6.dp)
                    .height(36.dp)
                    .background(Color(if (rueck) (if (dunkel) 0xFF3A3A3C else 0xFFE5E5EA) else 0xFFFF9500), RoundedCornerShape(18.dp))
                    .liDruecken(RoundedCornerShape(18.dp))
                    .semantics {
                        role = Role.Button
                        contentDescription = if (rueck) "Letzte Sperre aufheben" else "Hindernis – hier geht es nicht weiter, Route umfahren"
                    }
                    .clickable(enabled = !st.neuBerechnung) { if (rueck) rueckgaengig() else hindernis() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                style = TextStyle(color = if (rueck) text else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            )
        }
        // Ton an/aus
        Box(
            Modifier.padding(end = 10.dp).size(44.dp)
                .background(Color(if (dunkel) 0xFF2C2C2E else 0xFFE5E5EA), CircleShape)
                .liDruecken(CircleShape)
                .semantics { role = Role.Switch; contentDescription = if (ton) "Sprachansagen an" else "Sprachansagen aus" }
                .clickable(onClick = tonUmschalten),
            contentAlignment = Alignment.Center,
        ) { Lautsprecher(ton, text, Modifier.size(22.dp)) }
        BasicText(
            "Beenden",
            Modifier
                .height(44.dp)
                .background(Color(0xFFFF3B30), RoundedCornerShape(22.dp))
                .liDruecken(RoundedCornerShape(22.dp))
                .semantics { role = Role.Button }
                .clickable(onClick = beenden)
                .padding(horizontal = 18.dp, vertical = 11.dp),
            style = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

/** Valhalla-Manövertypen für Ankunft (Ziel geradeaus/rechts/links). */
private val ZIEL = setOf(4, 5, 6)

/**
 * Pfeil zum Manöver (Valhalla-Typ): gerade, leicht/normal/scharf links oder rechts, Wenden, Kreisverkehr,
 * Ziel (Kreis mit Punkt), Fähre. Weiß auf dem dunklen Banner.
 */
@Composable
fun ManoeverPfeil(art: Int, modifier: Modifier = Modifier) {
    val winkel = when (art) {
        9, 23, 18, 20, 37 -> 45f; 10, 2 -> 90f; 11 -> 135f
        16, 24, 19, 21, 38 -> -45f; 15, 3 -> -90f; 14 -> -135f
        12, 13 -> 180f
        else -> 0f
    }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val b = w * 0.11f
        val strich = Stroke(width = b, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val weiss = Color.White
        when (art) {
            in ZIEL -> {
                drawCircle(weiss, w * 0.32f, style = Stroke(b))
                drawCircle(weiss, w * 0.12f)
            }
            26, 27 -> {
                // Kreisverkehr: Ring, Ausfahrt nach oben
                drawCircle(weiss, w * 0.2f, Offset(w / 2, h * 0.62f), style = Stroke(b))
                drawLine(weiss, Offset(w / 2, h * 0.42f), Offset(w / 2, h * 0.12f), b, StrokeCap.Round)
                pfeilspitze(Offset(w / 2, h * 0.08f), 0f, w * 0.18f, weiss)
            }
            28, 29 -> {
                // Fähre: Wellenlinien
                for (k in 0..1) {
                    val y = h * (0.45f + k * 0.22f)
                    val p = Path().apply {
                        moveTo(w * 0.12f, y)
                        cubicTo(w * 0.3f, y - h * 0.12f, w * 0.4f, y + h * 0.12f, w * 0.5f, y)
                        cubicTo(w * 0.6f, y - h * 0.12f, w * 0.7f, y + h * 0.12f, w * 0.88f, y)
                    }
                    drawPath(p, weiss, style = strich)
                }
            }
            12, 13 -> {
                // Wenden: hoch, Bogen, runter
                val links = art == 13
                val x0 = if (links) w * 0.68f else w * 0.32f
                val x1 = if (links) w * 0.32f else w * 0.68f
                val p = Path().apply {
                    moveTo(x0, h * 0.92f); lineTo(x0, h * 0.4f)
                    cubicTo(x0, h * 0.1f, x1, h * 0.1f, x1, h * 0.4f); lineTo(x1, h * 0.62f)
                }
                drawPath(p, weiss, style = strich)
                pfeilspitze(Offset(x1, h * 0.7f), 180f, w * 0.2f, weiss)
            }
            else -> {
                // Stamm von unten zur Mitte, dann im Winkel abknicken
                val mitte = Offset(w / 2, h * 0.5f)
                drawLine(weiss, Offset(w / 2, h * 0.94f), mitte, b, StrokeCap.Round)
                val r = Math.toRadians(winkel.toDouble())
                val laenge = h * 0.36f
                val ende = Offset(mitte.x + (kotlin.math.sin(r) * laenge).toFloat(), mitte.y - (kotlin.math.cos(r) * laenge).toFloat())
                drawLine(weiss, mitte, ende, b, StrokeCap.Round)
                pfeilspitze(ende, winkel, w * 0.2f, weiss)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.pfeilspitze(spitze: Offset, winkel: Float, groesse: Float, farbe: Color) {
    rotate(winkel, spitze) {
        val p = Path().apply {
            moveTo(spitze.x, spitze.y - groesse * 0.35f)
            lineTo(spitze.x - groesse * 0.6f, spitze.y + groesse * 0.45f)
            lineTo(spitze.x + groesse * 0.6f, spitze.y + groesse * 0.45f)
            close()
        }
        drawPath(p, farbe)
    }
}

/** Lautsprecher mit Wellen (an) oder Strich (aus). */
@Composable
private fun Lautsprecher(an: Boolean, farbe: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val p = Path().apply {
            moveTo(w * 0.1f, h * 0.38f); lineTo(w * 0.3f, h * 0.38f); lineTo(w * 0.55f, h * 0.15f)
            lineTo(w * 0.55f, h * 0.85f); lineTo(w * 0.3f, h * 0.62f); lineTo(w * 0.1f, h * 0.62f); close()
        }
        drawPath(p, farbe)
        val b = w * 0.08f
        if (an) {
            drawArc(farbe, -45f, 90f, false, Offset(w * 0.45f, h * 0.3f), androidx.compose.ui.geometry.Size(w * 0.3f, h * 0.4f), style = Stroke(b, cap = StrokeCap.Round))
            drawArc(farbe, -45f, 90f, false, Offset(w * 0.45f, h * 0.15f), androidx.compose.ui.geometry.Size(w * 0.5f, h * 0.7f), style = Stroke(b, cap = StrokeCap.Round))
        } else drawLine(farbe, Offset(w * 0.68f, h * 0.35f), Offset(w * 0.95f, h * 0.65f), b, StrokeCap.Round)
    }
}
