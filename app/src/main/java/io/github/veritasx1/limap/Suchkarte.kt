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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.withFrameNanos
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import android.os.CancellationSignal
import android.os.OperationCanceledException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
    /** Gewählter Treffer: Die Karte zeigt dann die Ortskarte statt der Suche (c59661d7, Grundform). */
    var gewaehlt by androidx.compose.runtime.mutableStateOf<Treffer?>(null)
    /** Zeitpunkt des letzten Tastendrucks (uptimeMillis), für die Messkette im logcat. */
    var tippZeit = 0L
    /** Eingegebener Suchtext. */
    var anfrage by androidx.compose.runtime.mutableStateOf("")
    internal val hoehe = Animatable(0f)
    /** Oberkante der Karte über dem unteren Systemrand (dp), für Elemente darüber. */
    var oberkante by androidx.compose.runtime.mutableStateOf(FLACH_UNTEN + FLACH_HOEHE)
    /** Abstand der Knopfspalten über der Karte: 18 dp flach, 16 dp ab mittel (iPhone). */
    var knopfAbstand by androidx.compose.runtime.mutableStateOf(18.dp)
    /** Sichtbarkeit der Knopfspalten: 1 bis mittel, über mittel ausgeblendet (iPhone-Video 26.10.). */
    var knoepfeSichtbar by androidx.compose.runtime.mutableStateOf(1f)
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
private val FLACH_INNEN_OBEN = 13.5.dp
private val BLATT_SEITE = 7.dp
/** In „groß“ fast randlos (iPhone-Video: ≈ 1 pt). */
private val GROSS_SEITE = 1.dp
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
    suche: Suche,
    nahe: () -> Pair<Double, Double>?,
    /** Eigener Standort für die Entfernung in der Ortskarte; null = Zeile weglassen (wie Apple). */
    standort: () -> Pair<Double, Double>?,
    /** Treffer gewählt; [untenFrei] = Höhe der Ortskarte, damit die Kamera den Ort darüber mittig setzt. */
    waehlen: (Treffer, Dp) -> Unit,
    /** Routenplanung (f7bec9d9); [routing] = Kacheln vorhanden, sonst kein Routenknopf. */
    routen: RoutenZustand,
    routing: Boolean,
    /** Quellen des Stils (Stil.nennung); ab mittel im Blatt statt über der Karte (2596eded). */
    nennung: String = "© OpenStreetMap",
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
    // 0 = mittel, 1 = groß: Rand läuft stetig weiter bis fast randlos, das Glas wird deckend
    val u = if (quer) 0f else ((h - mittelPx) / (grossPx - mittelPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val seite = if (u > 0f) mische(BLATT_SEITE, GROSS_SEITE, u) else mische(FLACH_SEITE, BLATT_SEITE, t)
    val abstandUnten = if (u > 0f) mische(blattUnten, GROSS_SEITE, u) else mische(flachUnten, blattUnten, t)
    val feld = mische(FLACH_FELD, BLATT_FELD, t)
    val innen = mische(FLACH_INNEN, BLATT_INNEN, t)
    val grabberOben = mische(FLACH_GRABBER_OBEN, BLATT_GRABBER_OBEN, t)
    zustand.oberkante = (abstandUnten + with(dichte) { h.toDp() } - unten).coerceAtLeast(0.dp)
    zustand.knopfAbstand = mische(18.dp, 16.dp, t)
    // Knopfspalten blenden über mittel auf dem ersten Zehntel des Wegs nach groß aus
    zustand.knoepfeSichtbar = (1f - u * 10f).coerceIn(0f, 1f)
    // Groß deckend (iPhone: Karte scheint nicht durch), bis mittel getöntes Glas wie die Nennung
    // Routenkarte fast deckend (Michelle 0.1.52/0.1.53: Kartennamen schienen durch, auch mit Blatt-Tönung 0xF0)
    val toenung = if (routen.ziel != null && !routen.startWahl) (blattToenung(dunkel) and 0xFFFFFF) or (0xFA shl 24) else run {
        val basis = nennungToenung(dunkel)
        val alpha = ((basis ushr 24) + ((0xFF - (basis ushr 24)) * u)).toInt().coerceIn(0, 255)
        (alpha shl 24) or (basis and 0xFFFFFF)
    }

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
            .liGlasFlaeche(glas, form, LiGlas.GROSS, toenung, dunkel, frost = GLAS_FROST)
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
        // Startwahl öffnet die Suche groß mit Tastatur
        LaunchedEffect(routen.wahl) {
            if (routen.startWahl) { einrasten(Stufe.GROSS); runCatching { fokus.requestFocus() } }
        }
        val gewaehlt = zustand.gewaehlt
        // Während der Startwahl zeigt die Karte die Suche, die Route bleibt im Hintergrund erhalten
        if (gewaehlt != null && !routen.startWahl) {
            OrtskarteInhalt(gewaehlt, standort(), dunkel, glas, routen, routing, nennung,
                routeOeffnen = { routen.ziel = gewaehlt; if (zustand.stufe == Stufe.FLACH) einrasten(Stufe.MITTEL) },
            ) {
                // Erst die Route schließen (zurück zur Ortskarte), dann die Ortskarte
                if (routen.ziel != null) routen.beenden()
                else {
                    zustand.gewaehlt = null
                    einrasten(Stufe.FLACH)
                }
            }
            return@Column
        }
        // Flach rundum ≈ 13,5 dp Rand, der Grabber liegt im oberen Rand (iPhone; 0.1.21 war oben 18 dp, Olaf:
        // „ungleichmäßig dicker rahmen“); ab mittel 6 dp unter dem Grabber
        Box(Modifier.height(mische(FLACH_INNEN_OBEN - (FLACH_GRABBER_OBEN + GRABBER_H + 3.dp), 6.dp, t)))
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
                    { zustand.tippZeit = SystemClock.uptimeMillis(); zustand.anfrage = it },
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
            // ✕ rechts neben dem Feld nur bei aktiver Suche (iPhone; sonst steht dort Apples Profilbild, bei uns
            // nichts): Suche leeren, Tastatur zu, zurück auf flach
            if (zustand.stufe == Stufe.GROSS && (hatFokus || zustand.anfrage.isNotEmpty())) {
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

        // Treffer der Offline-Suche (3f4fa0a6) unter dem Feld, sobald etwas eingegeben ist
        var treffer by remember { mutableStateOf<List<Treffer>>(emptyList()) }
        LaunchedEffect(zustand.anfrage) {
            if (zustand.anfrage.isBlank()) { treffer = emptyList(); return@LaunchedEffect }
            delay(50) // beim schnellen Tippen nicht jede Taste suchen
            val ort = nahe()
            // Eine ältere Abfrage abbrechen, sobald weitergetippt wird; sonst warten neue auf sie (0.1.20)
            val abbruch = CancellationSignal()
            currentCoroutineContext()[Job]?.invokeOnCompletion { if (it != null) abbruch.cancel() }
            val neu = try {
                withContext(Dispatchers.IO) { suche.suchen(zustand.anfrage, ort, abbruch = abbruch) }
            } catch (e: OperationCanceledException) {
                Log.d("LiMapSuche", "„${zustand.anfrage}“ abgebrochen nach ${SystemClock.uptimeMillis() - zustand.tippZeit} ms")
                return@LaunchedEffect
            }
            // Messkette für Michelle: Taste → Abfrage fertig → Liste im Bild (logcat -s LiMapSuche)
            val fertig = SystemClock.uptimeMillis() - zustand.tippZeit
            treffer = neu
            withFrameNanos { }
            withFrameNanos { }
            Log.d("LiMapSuche", "„${zustand.anfrage}“ Taste→Abfrage ${fertig} ms, Taste→Bild ${SystemClock.uptimeMillis() - zustand.tippZeit} ms")
        }
        // Startwahl der Route: Hinweis, „Mein Standort“ (falls bekannt) und Abbrechen über der Trefferliste
        if (routen.startWahl) {
            val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
            val grau = Color(if (dunkel) 0xFF98989F else 0xFF6E6E73)
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(if (routen.wahl == Wahl.STOPP) "Stopp hinzufügen" else "Start wählen", Modifier.weight(1f), style = TextStyle(color = grau, fontSize = 15.sp))
                standort()?.let { (lat, lon) ->
                    BasicText("Mein Standort", Modifier.padding(end = 16.dp).clickable {
                        fokusVerwalter.clearFocus(); zustand.anfrage = ""
                        routen.uebernehmen(Startpunkt("Mein Standort", lat, lon, standort = true)); einrasten(Stufe.MITTEL)
                    }, style = TextStyle(color = blau, fontSize = 15.sp))
                }
                BasicText("Abbrechen", Modifier.clickable {
                    fokusVerwalter.clearFocus(); zustand.anfrage = ""
                    routen.startWahl = false; einrasten(Stufe.MITTEL)
                }, style = TextStyle(color = blau, fontSize = 15.sp))
            }
        }
        if (zustand.stufe != Stufe.FLACH && zustand.anfrage.isNotBlank()) {
            val text = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
            val grau = Color(if (dunkel) 0xFF98989F else 0xFF6E6E73)
            val linie = Color(if (dunkel) 0x33FFFFFF else 0x1F000000)
            if (!suche.vorhanden) {
                BasicText(
                    "Suchdaten fehlen (karten/sh-suche.sqlite).",
                    Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    style = TextStyle(color = grau, fontSize = 15.sp),
                )
            } else if (treffer.isEmpty()) {
                // Hinweis auf den Umfang (Michelle: Hamburg Hbf nicht erreichbar)
                BasicText(
                    "Keine Treffer. LiMap enthält bisher nur Schleswig-Holstein.",
                    Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    style = TextStyle(color = grau, fontSize = 15.sp),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
                items(treffer, key = { it.id }) { t ->
                    val ort = nahe()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                fokusVerwalter.clearFocus()
                                zustand.anfrage = ""
                                if (routen.startWahl) {
                                    // Treffer wird Start oder Stopp der Route, zurück zur Routenkarte
                                    routen.uebernehmen(Startpunkt(t.name, t.lat, t.lon))
                                    einrasten(Stufe.MITTEL)
                                    return@clickable
                                }
                                // Wie Apple: Ortskarte statt Suchtext, Karte auf mittel, Ort darüber mittig
                                zustand.gewaehlt = t
                                einrasten(Stufe.MITTEL)
                                waehlen(t, with(dichte) { mittelPx.toDp() } + blattUnten)
                            }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrefferSymbol(t, dunkel)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            BasicText(t.name, style = TextStyle(color = text, fontSize = 17.sp), maxLines = 1)
                            BasicText(t.unterzeile, style = TextStyle(color = grau, fontSize = 13.sp), maxLines = 1)
                        }
                        if (ort != null) {
                            val km = Suche.abstandKm(ort.first, ort.second, t.lat, t.lon)
                            BasicText(
                                if (km < 1) "${(km * 1000).toInt() / 10 * 10} m" else if (km < 10) "%.1f km".format(km) else "${km.toInt()} km",
                                Modifier.padding(start = 8.dp),
                                style = TextStyle(color = grau, fontSize = 13.sp),
                            )
                        }
                    }
                    Box(Modifier.padding(start = 64.dp).fillMaxWidth().height(0.5.dp).background(linie))
                }
                // Quelle im Blatt statt über der Karte (2596eded)
                if (treffer.isNotEmpty()) item(key = "nennung") {
                    BasicText(nennung, Modifier.padding(20.dp), style = TextStyle(color = grau, fontSize = 11.sp))
                }
            }
        }
    }
}

/** Runder Kreis mit Farbe je Art wie Apples Ortssymbole (vorläufig ohne Piktogramme). */
@Composable
private fun TrefferSymbol(t: Treffer, dunkel: Boolean) {
    val farbe = when (t.art) {
        "ort" -> Color(0xFF8E8E93)
        "strasse", "adresse" -> Color(0xFF8E8E93)
        else -> when (t.zusatz.substringBefore('|').substringBefore('=')) {
            "amenity" -> Color(0xFFFF9500)
            "shop" -> Color(0xFFFFCC00)
            "tourism", "historic" -> Color(0xFFAF52DE)
            "leisure", "natural", "sport" -> Color(0xFF34C759)
            "railway", "public_transport", "aeroway" -> Color(0xFF007AFF)
            "healthcare" -> Color(0xFFFF3B30)
            else -> Color(0xFF8E8E93)
        }
    }
    Box(Modifier.size(32.dp).background(farbe, CircleShape), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(12.dp)) {
            if (t.art == "strasse" || t.art == "adresse") {
                drawLine(Color.White, Offset(size.width * 0.3f, 0f), Offset(size.width * 0.1f, size.height), 2.dp.toPx())
                drawLine(Color.White, Offset(size.width * 0.7f, 0f), Offset(size.width * 0.9f, size.height), 2.dp.toPx())
            } else drawCircle(Color.White, size.minDimension / 2.6f)
        }
    }
}

/** Grundform der Ortskarte (c59661d7): Name, Art · Ort, Koordinaten, Entfernung; ✕ schließt. Details folgen. */
@Composable
private fun OrtskarteInhalt(
    t: Treffer, nahe: Pair<Double, Double>?, dunkel: Boolean, glas: LiGlasQuelle,
    routen: RoutenZustand, routing: Boolean, nennung: String, routeOeffnen: () -> Unit, schliessen: () -> Unit,
) {
    if (routen.ziel == t) {
        RoutenInhalt(routen, t, dunkel, nennung) { SchliessenKnopf(dunkel, glas, "Route schließen", schliessen) }
        return
    }
    val text = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000)
    val grau = Color(if (dunkel) 0xFF98989F else 0xFF6E6E73)
    Column(Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 4.dp)) {
                BasicText(t.name, style = TextStyle(color = text, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                BasicText(t.unterzeile, Modifier.padding(top = 2.dp), style = TextStyle(color = grau, fontSize = 15.sp))
            }
            SchliessenKnopf(dunkel, glas, "Ortskarte schließen", schliessen)
        }
        if (routing) RoutenKnopf(routen.vorschau, dunkel, routeOeffnen)
        // Öffnungszeiten wie Apple: „Geöffnet“ grün / „Geschlossen“ rot, Tipp klappt die Woche auf
        val oh = t.details["opening_hours"]
        if (oh != null) {
            val zeiten = remember(oh) { Oeffnungszeiten.lesen(oh) }
            var offen by remember(t) { mutableStateOf(false) }
            Abschnitt("Öffnungszeiten", grau)
            if (zeiten == null) {
                BasicText(oh.replace("\"", "").ifBlank { oh }, style = TextStyle(color = text, fontSize = 17.sp))
            } else {
                val stand = zeiten.stand(java.time.LocalDateTime.now())
                Row(
                    Modifier.clickable(interactionSource = null, indication = null) { offen = !offen }
                        .semantics { stateDescription = if (offen) "Woche aufgeklappt" else "Woche zugeklappt" },
                ) {
                    BasicText(
                        if (stand.geoeffnet) "Geöffnet" else "Geschlossen",
                        style = TextStyle(
                            color = Color(if (stand.geoeffnet) (if (dunkel) 0xFF30D158 else 0xFF248A3D) else (if (dunkel) 0xFFFF453A else 0xFFD70015)),
                            fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        ),
                    )
                    if (stand.hinweis.isNotEmpty()) BasicText(" · ${stand.hinweis}", style = TextStyle(color = text, fontSize = 17.sp))
                }
                zeiten.kommentar?.let { BasicText(it, style = TextStyle(color = grau, fontSize = 15.sp)) }
                // Heute fett (Michelle 0.1.25)
                val heute = java.time.LocalDate.now().dayOfWeek.value - 1
                if (offen) zeiten.woche().forEachIndexed { i, (tag, z) ->
                    val gewicht = if (i == heute) androidx.compose.ui.text.font.FontWeight.SemiBold else null
                    Row(Modifier.padding(top = 4.dp)) {
                        BasicText(tag, Modifier.width(40.dp), style = TextStyle(color = if (i == heute) text else grau, fontSize = 15.sp, fontWeight = gewicht))
                        BasicText(z, style = TextStyle(color = text, fontSize = 15.sp, fontWeight = gewicht))
                    }
                }
            }
        }
        t.adresse?.let { Abschnitt("Adresse", grau); BasicText(it, style = TextStyle(color = text, fontSize = 17.sp)) }
        val kontext = androidx.compose.ui.platform.LocalContext.current
        val blau = Color(if (dunkel) 0xFF0A84FF else 0xFF007AFF)
        t.telefon?.let { nummer ->
            Abschnitt("Telefon", grau)
            // Wählt nur vor (ACTION_DIAL, keine Berechtigung); anrufen tut erst die Telefon-App
            BasicText(nummer, Modifier.clickable {
                kontext.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + nummer.replace(" ", ""))))
            }, style = TextStyle(color = blau, fontSize = 17.sp))
        }
        t.web?.let { adresse ->
            Abschnitt("Website", grau)
            // Öffnet nur auf Tipp den Browser; LiMap selbst geht nicht ins Netz
            // Nur die Domain, dekodiert („%C3%9F“ → „ß“)
            val anzeige = runCatching { java.net.URLDecoder.decode(adresse, "UTF-8") }.getOrDefault(adresse)
                .removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/')
            BasicText(anzeige, Modifier.clickable {
                val ziel = if (adresse.startsWith("http")) adresse else "https://$adresse"
                runCatching { kontext.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(ziel))) }
            }, style = TextStyle(color = blau, fontSize = 17.sp), maxLines = 1)
        }
        t.details["wheelchair"]?.let { w ->
            val text2 = when (w) { "yes" -> "Rollstuhlgerecht"; "limited" -> "Teilweise rollstuhlgerecht"; "no" -> "Nicht rollstuhlgerecht"; else -> null }
            if (text2 != null) { Abschnitt("Barrierefreiheit", grau); BasicText(text2, style = TextStyle(color = text, fontSize = 17.sp)) }
        }
        val breite = "%.5f° %s".format(kotlin.math.abs(t.lat), if (t.lat >= 0) "N" else "S").replace('.', ',')
        val laenge = "%.5f° %s".format(kotlin.math.abs(t.lon), if (t.lon >= 0) "O" else "W").replace('.', ',')
        Abschnitt("Koordinaten", grau)
        BasicText("$breite, $laenge", style = TextStyle(color = text, fontSize = 17.sp))
        if (nahe != null) {
            // Vom eigenen Standort aus (Apple), nicht von der Kartenmitte
            val km = Suche.abstandKm(nahe.first, nahe.second, t.lat, t.lon)
            Abschnitt("Entfernung", grau)
            BasicText(if (km < 1) "${(km * 1000).toInt()} m" else "%.1f km".format(km).replace('.', ','), style = TextStyle(color = text, fontSize = 17.sp))
        }
        BasicText(nennung, Modifier.padding(top = 20.dp, bottom = 24.dp), style = TextStyle(color = grau, fontSize = 11.sp))
    }
}

@Composable
private fun Abschnitt(titel: String, grau: Color) =
    BasicText(titel, Modifier.padding(top = 16.dp), style = TextStyle(color = grau, fontSize = 13.sp))

/** Runder ✕-Glasknopf oben rechts in Orts- und Routenkarte. */
@Composable
private fun SchliessenKnopf(dunkel: Boolean, glas: LiGlasQuelle, beschreibung: String, schliessen: () -> Unit) {
    Box(
        Modifier
            .padding(start = 8.dp)
            .size(SCHLIESSEN)
            .liGlasFlaeche(glas, CircleShape, LiGlas.KLEIN, glasToenung(dunkel), dunkel, frost = GLAS_FROST)
            .liDruecken(CircleShape)
            .semantics { contentDescription = beschreibung }
            .clickable(onClick = schliessen),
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
