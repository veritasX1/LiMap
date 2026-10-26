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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.foundation.shape.CircleShape
import li.material.liDruecken
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import li.material.LiBewegung
import li.material.LiGlas
import li.material.LiGlasQuelle
import li.material.liGlasFlaeche
import li.material.spec

/** Höhenstufen der Suchkarte (bf5cf778, HIG sheets): flach (nur Suchfeld), mittel, groß. */
enum class Stufe(val name_: String) { FLACH("flach"), MITTEL("mittel"), GROSS("groß") }

/**
 * Zustand der Suchkarte: aktuelle Stufe und die gezeichnete Höhe (px, folgt Finger und Feder). Die Knopfspalten
 * und die Nennung richten sich nach [oberkante], damit sie 16 dp über der Karte bleiben.
 */
@Stable
class SuchkartenZustand(stufe: Stufe) {
    var stufe by androidx.compose.runtime.mutableStateOf(stufe)
    /** Eingegebener Suchtext. */
    var anfrage by androidx.compose.runtime.mutableStateOf("")
    internal val hoehe = Animatable(0f)
    /** Oberkante der Karte über dem unteren Systemrand (dp), für Elemente darüber. */
    var oberkante by androidx.compose.runtime.mutableStateOf(FLACH_UNTEN + FLACH_HOEHE)
    /** Abstand der Knopfspalten über der Karte: 18 dp flach, 16 dp ab mittel (iPhone). */
    var knopfAbstand by androidx.compose.runtime.mutableStateOf(18.dp)
}

@Composable
fun rememberSuchkartenZustand(): SuchkartenZustand {
    var gespeichert by rememberSaveable { mutableIntStateOf(Stufe.FLACH.ordinal) }
    val z = remember { SuchkartenZustand(Stufe.entries[gespeichert]) }
    LaunchedEffect(z.stufe) { gespeichert = z.stufe.ordinal }
    return z
}

/**
 * Maße nach Kit 27 und iPhone-Messung (Michelle 26.10., messung-2610.md). Flach ist eine schmale Leiste (Rand 28,
 * 28 über dem Rand, Feld 34), ab mittel ein Blatt (Rand 7,5, unten 8, Feld 40); dazwischen wird übergeblendet.
 */
private val BLATT_ECKE = 38.dp
private val GRABBER_B = 60.dp
private val GRABBER_H = 4.dp
private val FLACH_SEITE = 28.dp
private val FLACH_UNTEN = 28.dp
private val FLACH_HOEHE = 61.dp
private val FLACH_GRABBER_OBEN = 3.5.dp
private val FLACH_FELD = 34.dp
private val FLACH_INNEN = 13.dp
private val BLATT_SEITE = 7.5.dp
private val BLATT_UNTEN = 8.dp
private val BLATT_GRABBER_OBEN = 5.dp
private val BLATT_FELD = 40.dp
private val BLATT_INNEN = 16.dp
private val SCHLIESSEN = 44.dp
private const val MITTEL_ANTEIL = 0.43f
/** Querformat: Karte links wie Apple, feste Breite. */
private val QUER_BREITE = 380.dp

private fun mische(a: Dp, b: Dp, t: Float) = a + (b - a) * t

/**
 * Nicht modale Suchkarte unten (bf5cf778): Glas mit Grabber und Suchfeld (graue Lupe, Olaf), drei Höhenstufen.
 * Ziehen folgt dem Finger und rastet mit Schwung auf die nächste Stufe; Tipp auf den Grabber = nächste Stufe,
 * für Bedienungshilfen als Aktion „Größe ändern“. In „groß“ schließt ✕ die Suche. Die Karte bleibt bedienbar.
 * [gesamt] = Fensterhöhe, [oben]/[unten] = System-Ränder; [quer] setzt die Karte links.
 */
@Composable
fun Suchkarte(
    zustand: SuchkartenZustand,
    gesamt: Dp,
    oben: Dp,
    unten: Dp,
    quer: Boolean,
    dunkel: Boolean,
    glas: LiGlasQuelle,
    modifier: Modifier = Modifier,
) {
    val dichte = LocalDensity.current
    val bereich = rememberCoroutineScope()
    // Bei Dreitasten-Leiste (> 32 dp) nicht darunter; bei Gestenleiste liegt das Blatt wie am iPhone darüber
    val blattUnten = if (unten > 32.dp) unten + BLATT_UNTEN else BLATT_UNTEN
    val flachUnten = maxOf(FLACH_UNTEN, unten + 4.dp)
    val flachPx = with(dichte) { FLACH_HOEHE.toPx() }
    val grossPx = with(dichte) { (gesamt - oben - 7.dp - blattUnten).toPx() }.coerceAtLeast(flachPx)
    val mittelPx = (with(dichte) { gesamt.toPx() } * MITTEL_ANTEIL).coerceIn(flachPx, grossPx)
    fun ziel(s: Stufe) = when (s) { Stufe.FLACH -> flachPx; Stufe.MITTEL -> mittelPx; Stufe.GROSS -> grossPx }

    // Grenzen, damit eine Feder mit viel Schwung nicht unter die flache Stufe schießt (a2200c42: Höhe negativ)
    zustand.hoehe.updateBounds(flachPx * 0.9f, grossPx * 1.03f)

    fun einrasten(s: Stufe, tempo: Float = 0f) {
        zustand.stufe = s
        val begrenzt = tempo.coerceIn(-6000f, 6000f)
        bereich.launch {
            val ende = zustand.hoehe.animateTo(ziel(s), LiBewegung.KNAPP.spec(), initialVelocity = begrenzt)
            // An die Grenze gestoßen (Schwung über groß hinaus / unter flach): ohne Schwung zurückfedern
            if (ende.endReason == AnimationEndReason.BoundReached) zustand.hoehe.animateTo(ziel(s), LiBewegung.KNAPP.spec())
        }
    }

    // Erster Aufbau und geänderte Fenstergröße (Drehen): ohne Bewegung auf die Stufe
    LaunchedEffect(flachPx, mittelPx, grossPx) { zustand.hoehe.snapTo(ziel(zustand.stufe)) }
    val h = zustand.hoehe.value.coerceAtLeast(0f)
    // 0 = flache Leiste, 1 = Blatt ab mittel
    val t = if (quer) 1f else ((h - flachPx) / (mittelPx - flachPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val seite = mische(FLACH_SEITE, BLATT_SEITE, t)
    val abstandUnten = mische(flachUnten, blattUnten, t)
    val feld = mische(FLACH_FELD, BLATT_FELD, t)
    val innen = mische(FLACH_INNEN, BLATT_INNEN, t)
    val grabberOben = mische(FLACH_GRABBER_OBEN, BLATT_GRABBER_OBEN, t)
    zustand.oberkante = (abstandUnten + with(dichte) { h.toDp() } - unten).coerceAtLeast(0.dp)
    zustand.knopfAbstand = mische(18.dp, 16.dp, t)

    val ziehen = rememberDraggableState { d ->
        bereich.launch { zustand.hoehe.snapTo((zustand.hoehe.value - d).coerceIn(flachPx * 0.9f, grossPx * 1.03f)) }
    }
    val grabberFarbe = Color(if (dunkel) 0xFF333333 else 0xFFCCCCCC)
    val lupe = Color(if (dunkel) 0x99EBEBF5 else 0x993C3C43)
    val form = RoundedCornerShape(BLATT_ECKE)

    val fokus = remember { FocusRequester() }
    val fokusVerwalter = LocalFocusManager.current
    var hatFokus by remember { mutableStateOf(false) }
    LaunchedEffect(zustand.stufe) { if (zustand.stufe == Stufe.FLACH && hatFokus) fokusVerwalter.clearFocus() }

    Column(
        modifier
            .padding(start = seite, end = if (quer) 0.dp else seite, bottom = abstandUnten)
            .then(if (quer) Modifier.width(QUER_BREITE) else Modifier.fillMaxWidth())
            .height(with(dichte) { h.toDp() })
            .liGlasFlaeche(glas, form, LiGlas.GROSS, nennungToenung(dunkel), dunkel, frost = GLAS_FROST)
            .draggable(
                ziehen, Orientation.Vertical,
                onDragStopped = { v ->
                    // Mit Schwung zur nächsten Stufe in Wischrichtung, sonst zur nächstgelegenen
                    val jetzt = zustand.hoehe.value
                    val stufen = Stufe.entries
                    val naechste = when {
                        v < -800f -> stufen.firstOrNull { ziel(it) > jetzt + 1f } ?: Stufe.GROSS
                        v > 800f -> stufen.lastOrNull { ziel(it) < jetzt - 1f } ?: Stufe.FLACH
                        else -> stufen.minBy { kotlin.math.abs(ziel(it) - jetzt) }
                    }
                    einrasten(naechste, -v)
                },
            ),
    ) {
        // Grabber: Tipp = nächste Stufe (HIG sheets), großzügige Tippfläche
        Box(
            Modifier
                .fillMaxWidth()
                .height(grabberOben + GRABBER_H + 3.dp)
                .semantics {
                    contentDescription = "Größe ändern"
                    stateDescription = zustand.stufe.name_
                    customActions = listOf(CustomAccessibilityAction("Größe ändern") {
                        einrasten(Stufe.entries[(zustand.stufe.ordinal + 1) % Stufe.entries.size]); true
                    })
                }
                .clickable(interactionSource = null, indication = null) {
                    einrasten(Stufe.entries[(zustand.stufe.ordinal + 1) % Stufe.entries.size])
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier
                    .padding(top = grabberOben)
                    .size(GRABBER_B, GRABBER_H)
                    .background(grabberFarbe, RoundedCornerShape(GRABBER_H / 2))
            )
        }
        // Flach: Feld mittig im Rest der Leiste; ab mittel oben unter dem Grabber
        val rest = FLACH_HOEHE - (grabberOben + GRABBER_H + 3.dp) - feld
        Box(Modifier.height(mische(rest / 2, 6.dp, t)))
        Row(
            Modifier.padding(horizontal = innen).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Suchfeld: graue Lupe ohne Platzhalter (Olaf 26.10.), echte Eingabe mit Tastatur. Antippen öffnet groß;
            // zurück auf flach schließt die Tastatur. Treffer folgen mit der Offline-Suche (3f4fa0a6)
            Row(
                Modifier
                    .weight(1f)
                    .height(feld)
                    .background(Color(if (dunkel) 0x1FFFFFFF else 0x14000000), RoundedCornerShape(feld / 2))
                    .clickable(interactionSource = null, indication = null) { fokus.requestFocus() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(Modifier.padding(start = 12.dp, end = 8.dp).size(18.dp)) {
                    val r = size.minDimension * 0.34f
                    val m = Offset(r + 1.5.dp.toPx(), r + 1.5.dp.toPx())
                    val b = 2.dp.toPx()
                    drawCircle(lupe, r, m, style = Stroke(b))
                    val d = r * 0.7071f
                    drawLine(lupe, Offset(m.x + d, m.y + d), Offset(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()), b, StrokeCap.Round)
                }
                BasicTextField(
                    zustand.anfrage,
                    { zustand.anfrage = it },
                    Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                        .focusRequester(fokus)
                        .onFocusChanged { f ->
                            hatFokus = f.isFocused
                            if (f.isFocused && zustand.stufe != Stufe.GROSS) einrasten(Stufe.GROSS)
                        }
                        .semantics { contentDescription = "Suchen" },
                    singleLine = true,
                    textStyle = TextStyle(color = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000), fontSize = 17.sp),
                    cursorBrush = SolidColor(Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { fokusVerwalter.clearFocus() }),
                )
            }
            // ✕ rechts neben dem Feld in „groß“ (iPhone): Suche leeren, Tastatur zu, zurück auf flach
            if (zustand.stufe == Stufe.GROSS) {
                Box(
                    Modifier
                        .padding(start = 8.dp)
                        .size(SCHLIESSEN)
                        .liGlasFlaeche(glas, CircleShape, LiGlas.KLEIN, glasToenung(dunkel), dunkel, frost = GLAS_FROST)
                        .liDruecken(CircleShape)
                        .semantics { contentDescription = "Suche schließen" }
                        .clickable {
                            zustand.anfrage = ""
                            fokusVerwalter.clearFocus()
                            einrasten(Stufe.FLACH)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val farbe = Color(if (dunkel) 0xFFEBEBF5 else 0xFF3C3C43)
                    Canvas(Modifier.size(14.dp)) {
                        val b = 2.dp.toPx()
                        drawLine(farbe, Offset(0f, 0f), Offset(size.width, size.height), b, StrokeCap.Round)
                        drawLine(farbe, Offset(size.width, 0f), Offset(0f, size.height), b, StrokeCap.Round)
                    }
                }
            }
        }
    }
}
