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

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.conflate
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import li.material.LiErscheinen
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import li.material.LiGlas
import li.material.LiGlasQuelle
import li.material.liGlasFlaeche
import li.material.liGlasQuelle
import li.material.rememberLiGlasQuelle
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MapLibre.getInstance(this)
        // Fest „offline“: MapLibre fragt dann nie den Netzstatus ab (ACCESS_NETWORK_STATE entfernt)
        MapLibre.setConnected(false)
        sprung.value = kameraAus(intent)
        messen.value = messschalter(intent, messen.value)
        setContent { LiMapOberflaeche(sprung, messen) }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        sprung.value = kameraAus(intent)
        messen.value = messschalter(intent, messen.value)
    }

    /**
     * Messschalter für Michelles Tempo-Eingrenzung (0.1.39), auch im Release: `--ez overlay false` (Papierlage),
     * `--ez signaturen false` (Baum, Büschel, Schraffur, Acker), `--ez schrift false` (Noto statt historischer Schriften),
     * `--ez navsim true` (Navigation simuliert).
     */
    private val messen = androidx.compose.runtime.mutableStateOf(Messschalter())

    private fun messschalter(i: android.content.Intent?, alt: Messschalter): Messschalter {
        if (i == null) return alt
        return Messschalter(
            overlay = i.getBooleanExtra("overlay", alt.overlay),
            signaturen = i.getBooleanExtra("signaturen", alt.signaturen),
            schrift = i.getBooleanExtra("schrift", alt.schrift),
            navsim = i.getBooleanExtra("navsim", alt.navsim),
        ).also { android.util.Log.d("LiMapMessen", "$it") }
    }

    /** Ziel aus dem Aufruf, für Tests (Michelle 0.1.34): `am start … --ef lat 54.3 --ef lon 10.1 --ef zoom 8`. */
    private val sprung = androidx.compose.runtime.mutableStateOf<DoubleArray?>(null)

    private fun kameraAus(i: android.content.Intent?): DoubleArray? {
        if (i == null || !i.hasExtra("lat") || !i.hasExtra("lon")) return null
        return doubleArrayOf(
            i.getFloatExtra("lat", 0f).toDouble(), i.getFloatExtra("lon", 0f).toDouble(),
            i.getFloatExtra("zoom", 11f).toDouble(), 0.0, 0.0,
        )
    }
}

/** Zusatzkacheln (Seezeichen, Tiefen, Routen …) neben sh.pmtiles, falls vorhanden. */
fun zusatzDatei(karte: String): String? = File(File(karte).parentFile, "sh-zusatz.pmtiles").takeIf { it.isFile }?.absolutePath

/** Katasterkacheln (ALKIS-Flurstücke) neben sh.pmtiles, falls vorhanden. */
fun katasterDatei(karte: String): String? = File(File(karte).parentFile, "sh-kataster.pmtiles").takeIf { it.isFile }?.absolutePath

/** Kartendaten liegen nur im App-Speicher; Michelle legt sie per adb ab, später lädt LiMap sie vom Pi. */
fun kartenDatei(context: android.content.Context) = File(context.getExternalFilesDir(null), "karten/sh.pmtiles")

@Composable
private fun LiMapOberflaeche(sprung: androidx.compose.runtime.State<DoubleArray?>, messen: androidx.compose.runtime.State<Messschalter>) {
    val context = LocalContext.current
    val systemDunkel = isSystemInDarkTheme()
    val datei = remember { kartenDatei(context) }
    val vorhanden = remember { datei.isFile }
    val zusatz = remember { zusatzDatei(datei.absolutePath) }
    val kataster = remember { katasterDatei(datei.absolutePath) }
    var karte by remember { mutableStateOf<MapLibreMap?>(null) }
    var stil by remember { mutableStateOf<Style?>(null) }
    var richtung by remember { mutableStateOf(0.0) }
    var neigung by remember { mutableStateOf(0.0) }
    // Alle Glasflächen brechen die lebende Karte (Olaf 26.10.: „liquid glass, genau wie bei allen anderen elementen“)
    val glas = rememberLiGlasQuelle()
    var modus by remember { mutableStateOf(Kartenmodi.gespeichert(context)) }
    // Kartenfarben folgen dem System; Bedienelemente bei „Nacht“ immer dunkel (1199a10a: helles Glas blendete)
    val dunkel = systemDunkel || modus.farben(systemDunkel).dunkleBedienung
    // Statussymbole hell auf dem dunklen Glas, auch wenn das System hell ist (Nacht, Olaf 26.10.)
    val ansichtFuerLeiste = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(dunkel) {
        val fenster = (context as? android.app.Activity)?.window ?: return@LaunchedEffect
        androidx.core.view.WindowCompat.getInsetsController(fenster, ansichtFuerLeiste).apply {
            isAppearanceLightStatusBars = !dunkel
            isAppearanceLightNavigationBars = !dunkel
        }
    }
    var modiOffen by rememberSaveable { mutableStateOf(false) }
    val toenung = glasToenung(dunkel)
    // Papier über der Karte (historische Stile), hängt an einem festen Kartenpunkt
    val papierBild = remember { papierMuster(context) }
    // Breite, Länge, Zoom, Richtung, Neigung – übersteht Neuaufbau und Prozessende (355fc1f3)
    val kamera = rememberSaveable { sprung.value?.copyOf() ?: doubleArrayOf(54.3233, 10.1228, 11.0, 0.0, 0.0) }
    var zoom by remember { mutableStateOf(kamera[2]) }
    var mitte by remember { mutableStateOf<LatLng?>(null) }

    val suche = rememberSuchkartenZustand()
    val dichte = androidx.compose.ui.platform.LocalDensity.current
    val suchIndex = remember { Suche(context) }
    // Offline-Routing (f7bec9d9): nur mit karten/sh-valhalla.tar
    val routing = remember { Routing(context) }
    val routingDa = remember { routing.verfuegbar }
    val routen = remember { RoutenZustand() }
    // Höhe der Ortskarte in px, damit Routen über ihr eingepasst werden
    var kartePolster by remember { mutableStateOf(0.0) }
    // Navigation (216a2dc7), geschrieben vom NavDienst
    val nav by Navigation.stand.collectAsState()
    val ton by Navigation.ton.collectAsState()
    val sprachHinweis by Navigation.sprache.collectAsState()
    val spurenAn by Navigation.spuren.collectAsState()
    val tempoAn by Navigation.tempo.collectAsState()
    LaunchedEffect(Unit) { Navigation.laden(context) }
    var navKarteHoehe by remember { mutableStateOf(NAV_KARTE_HOEHE) }
    LaunchedEffect(suchIndex) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { suchIndex.aufwaermen() } }

    androidx.compose.runtime.CompositionLocalProvider(LocalKraeftigesGlas provides modus.farben(systemDunkel).kraeftigesGlas) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        KartenAnsicht(
            kamera,
            Modifier.fillMaxSize().liGlasQuelle(glas),
        ) { karte = it }
        // Papier als eigene, statische Ebene über der Karte, außerhalb der Glasquelle (0.1.44)
        // Papier ist seit 0.1.74 Teil des Kartenstils (51beacf9), keine eigene Ebene mehr

        // Statusleiste auf Glas statt mitten in der Beschriftung (c40e0725): Leistenhöhe plus 6 dp
        StatusleistenGlas(glas, toenung, dunkel, Modifier.align(Alignment.TopCenter))

        // UTM/MGRS-Gitter (fd5a746c): nach jedem Stillstand der Kamera für den sichtbaren Ausschnitt neu rechnen
        var gitterStand by remember { mutableStateOf(0) }
        DisposableEffect(karte) {
            val k = karte
            val ruhe = MapLibreMap.OnCameraIdleListener { gitterStand++ }
            k?.addOnCameraIdleListener(ruhe)
            onDispose { k?.removeOnCameraIdleListener(ruhe) }
        }
        LaunchedEffect(stil, modus, gitterStand, dunkel) {
            val k = karte ?: return@LaunchedEffect
            val s = stil ?: return@LaunchedEffect
            if (!modus.gitter) { Gitter.zeigen(s, null, GITTER_HELL); return@LaunchedEffect }
            val grenzen = k.projection.visibleRegion.latLngBounds
            val z = k.cameraPosition.zoom
            val json = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Gitter.geojson(grenzen, z) }
            Gitter.zeigen(s, json, if (systemDunkel) GITTER_DUNKEL else GITTER_HELL)
        }

        // Sprung aus dem Aufruf (am start --ef lat/lon/zoom), auch bei schon laufender App
        LaunchedEffect(karte, sprung.value) {
            val z = sprung.value ?: return@LaunchedEffect
            karte?.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(z[0], z[1]), z[2]))
        }

        // Gewählter Suchtreffer als roter Punkt (Ortskarte folgt mit c59661d7); nach jedem Stilwechsel neu
        LaunchedEffect(stil, suche.gewaehlt) { stil?.let { Auswahl.zeigen(context, it, suche.gewaehlt) } }
        // Routen (f7bec9d9): Startpunkt eigener Standort, sonst Kartenmitte; Ortskartenwechsel beendet die Route
        fun startpunkt(): Pair<Double, Double>? =
            karte?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation?.let { it.latitude to it.longitude }
        LaunchedEffect(suche.gewaehlt) {
            routen.beenden(); routen.vorschau = null
            val ziel = suche.gewaehlt ?: return@LaunchedEffect
            if (!routingDa) return@LaunchedEffect
            val von = startpunkt() ?: return@LaunchedEffect // Fahrzeit im Knopf nur vom echten Standort (Apple)
            routen.vorschau = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { routing.rechnen(von, ziel.lat to ziel.lon, Verkehrsmittel.AUTO).firstOrNull() }.getOrNull()
            }
        }
        // Start beim Öffnen der Route festhalten: eigener Standort, sonst wählt man ihn über „Von“ (Michelle 0.1.52)
        LaunchedEffect(routen.ziel) {
            if (routen.ziel != null && routen.start == null)
                routen.start = startpunkt()?.let { Startpunkt("Mein Standort", it.first, it.second, standort = true) }
        }
        LaunchedEffect(routen.ziel, routen.start, routen.stopps, routen.zielUeber, routen.mittel, routen.meiden) {
            if (routen.ziel == null) return@LaunchedEffect
            val punkte = routen.wegpunkte?.map { it.lat to it.lon } ?: run { routen.routen = emptyList(); return@LaunchedEffect }
            routen.rechnet = true
            routen.routen = emptyList()
            routen.routen = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { routing.rechnen(punkte, routen.mittel, routen.meiden) }.getOrDefault(emptyList())
            }
            routen.rechnet = false
            // Alle Vorschläge über der Karte einpassen
            val linie = routen.routen.flatMap { it.punkte }
            if (linie.size >= 2) {
                val grenzen = org.maplibre.android.geometry.LatLngBounds.Builder().includes(linie.map { LatLng(it[0], it[1]) }).build()
                val rand = with(dichte) { 48.dp.toPx() }.toInt()
                karte?.animateCamera(CameraUpdateFactory.newLatLngBounds(grenzen, rand, rand * 2, rand, kartePolster.toInt() + rand), 700)
            }
        }
        LaunchedEffect(stil, routen.routen, routen.gewaehlt, routen.start, routen.stopps, dunkel, modus, nav) {
            val s = stil ?: return@LaunchedEffect
            val n = nav
            if (n != null) RoutenLinie.zeigen(s, listOf(n.plan.route), 0, modus.farben(systemDunkel).route, dunkel, n.plan.wegpunkte.drop(1).dropLast(1), n)
            else RoutenLinie.zeigen(s, routen.routen, routen.gewaehlt, modus.farben(systemDunkel).route, dunkel,
                listOfNotNull(routen.start) + routen.stopps)
        }
        // Navigation (216a2dc7): „Los“ startet den Dienst; solange er läuft, folgt die Kamera dem Standort
        LaunchedEffect(routen.los) {
            val r = routen.los ?: return@LaunchedEffect
            routen.los = null
            val punkte = routen.wegpunkte ?: return@LaunchedEffect
            val aktivitaet = context as? android.app.Activity
            val gps = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            // Auch die Simulation braucht die Ortung: der Dienst ist vom Typ „location“ (Michelle 0.1.59: Absturz)
            if (!gps) {
                // Hinweis bleibt in der Routenkarte stehen, auch nach „Nicht zulassen“ (Michelle 0.1.60)
                routen.hinweis = "Für die Navigation braucht LiMap den genauen Standort. Bitte „Bei Nutzung der App“ erlauben" +
                    " – oder in den Einstellungen unter Apps › LiMap › Berechtigungen."
                aktivitaet?.requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION), 7)
                return@LaunchedEffect
            }
            if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                aktivitaet?.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 8)
            routen.hinweis = null
            NavDienst.starten(context, NavPlan(r, punkte, routen.mittel, routen.meiden), messen.value.navsim)
        }
        // Kamera folgt der Fahrt selbst (Michelle 0.1.59: TRACKING_GPS folgte der Simulation nicht): geneigt,
        // Fahrtrichtung oben, Standort im unteren Teil; der Punkt der Standortanzeige weicht dem Navigationspfeil
        var navLief by remember { mutableStateOf(false) }
        LaunchedEffect(nav) {
            val k = karte ?: return@LaunchedEffect
            val st = nav
            val komponente = k.locationComponent.takeIf { it.isLocationComponentActivated }
            if (st != null && android.os.SystemClock.uptimeMillis() < st.ueberblickBis && st.sperren.isNotEmpty()) {
                // Übersicht: Standort, letzte Sperre und die nächsten 2 km der neuen Route
                val s = NavStrecke(st.plan.route)
                val vorn = s.lage(st.lat, st.lon, st.segment).entlang
                val punkte = listOf(LatLng(st.lat, st.lon), st.sperren.last().let { LatLng(it[0], it[1]) }) +
                    (0..8).map { s.punktBei(vorn + it * 250.0).let { (la, lo, _) -> LatLng(la, lo) } }
                val rand = with(dichte) { 56.dp.toPx() }.toInt()
                k.easeCamera(CameraUpdateFactory.newLatLngBounds(
                    org.maplibre.android.geometry.LatLngBounds.Builder().includes(punkte).build(),
                    rand, with(dichte) { 200.dp.toPx() }.toInt(), rand, with(dichte) { (navKarteHoehe + 40.dp).toPx() }.toInt(),
                ), 700)
            } else if (st != null) {
                if (!navLief) { navLief = true; komponente?.let { it.isLocationComponentEnabled = false } }
                k.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder()
                    .target(LatLng(st.lat, st.lon)).zoom(16.5).tilt(45.0).bearing(st.richtung.toDouble())
                    .padding(0.0, with(dichte) { 260.dp.toPx() }.toDouble(), 0.0, 0.0).build()), 1000, false)
            } else if (navLief) {
                navLief = false
                komponente?.let { it.isLocationComponentEnabled = true }
                k.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(k.cameraPosition)
                    .tilt(0.0).bearing(0.0).padding(0.0, 0.0, 0.0, 0.0).build()), 500)
            }
        }
        // Ortskarte zu: Kamera-Polster unten wieder weg, sonst bleibt die Kartenmitte verschoben
        LaunchedEffect(suche.gewaehlt) {
            val k = karte ?: return@LaunchedEffect
            if (suche.gewaehlt == null && k.cameraPosition.padding?.any { it != 0.0 } == true) {
                k.animateCamera(
                    CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(k.cameraPosition).padding(0.0, 0.0, 0.0, 0.0).build()), 300,
                )
            }
        }

        // ANR 0.1.75/0.1.76 (Michelle 17.12.: Kontrast → Kupferstich → Nacht schnell hintereinander): jeder Wechsel rief
        // setStyle, während der vorige Stil noch lud – die Ladevorgänge stapelten sich auf dem Hauptthread. Jetzt EIN
        // Ablauf je Karte: conflate() behält nur den neuesten Wunsch, setStyle kommt erst, wenn der vorige Stil fertig
        // geladen ist; Stil-JSON und Musterbilder entstehen im Hintergrund.
        val systemDunkelAktuell by androidx.compose.runtime.rememberUpdatedState(systemDunkel)
        LaunchedEffect(karte) {
            val k = karte ?: return@LaunchedEffect
            androidx.compose.runtime.snapshotFlow { Triple(modus, messen.value, systemDunkelAktuell) }
                .conflate()
                .collect { (m, mess, sysDunkel) ->
                    val farben = mess.anwenden(m.farben(sysDunkel))
                    val (json, muster) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        Stil.json(farben, datei.absolutePath, zusatz, kataster) to Muster.bilder(farben, dichte.density)
                    }
                    val bauer = Style.Builder().fromJson(json)
                    muster.forEach { (id, b) -> bauer.withImage(id, b) }
                    papierBild.takeIf { mess.overlay }?.let { if (farben.papier || farben.papierUeber) bauer.withImage(PAPIER_MUSTER, it) }
                    val geladen = kotlinx.coroutines.withTimeoutOrNull(15_000) {
                        kotlinx.coroutines.suspendCancellableCoroutine<Style> { weiter ->
                            k.setStyle(bauer) { if (weiter.isActive) weiter.resumeWith(Result.success(it)) }
                        }
                    }
                    if (geladen != null) {
                        stil = geladen
                        // War der Standort schon erlaubt, gleich anzeigen (ohne Kamera zu bewegen)
                        standortAktivieren(context, k, geladen)
                    }
                }
        }

        DisposableEffect(karte) {
            val k = karte
            val hoerer = MapLibreMap.OnCameraMoveListener {
                k?.let {
                    richtung = it.cameraPosition.bearing; neigung = it.cameraPosition.tilt; zoom = it.cameraPosition.zoom
                    mitte = it.cameraPosition.target // nur der Planzeiger liest das

                }
            }
            k?.addOnCameraMoveListener(hoerer)
            onDispose { k?.removeOnCameraMoveListener(hoerer) }
        }

        // Suchkarte mit Höhenstufen (bf5cf778); im Querformat links wie bei Apple
        val quer = maxWidth > maxHeight
        val unten = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val oben = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val linksFrei = if (quer) 7.5.dp + 380.dp + 16.dp else 0.dp
        // Bedienelemente wie Apple Karten iOS 27 (iPhone-Messung 26.10., 0c9698bb): zwei Spalten 16 dp über der
        // Suchkarte (wandern mit ihr), 22 dp vom Rand; links runde Knöpfe (Kompass, 2D/3D; Umsehen folgt mit
        // Panoramax), rechts die Kapsel aus Kartenmodus und Standort, Unterkanten bündig. Ausgeblendet, solange die
        // Kartenmodi offen sind oder die Suchkarte groß ist (wie Apple).
        val ueberSuche = (if (quer) 8.dp else suche.oberkante) + (if (quer) KNOPF_UEBER_KARTE else suche.knopfAbstand)
        val navAktiv = nav != null
        val knoepfe = !modiOffen && !navAktiv && (quer || suche.knoepfeSichtbar > 0f)
        val knopfAlpha = if (quer) 1f else suche.knoepfeSichtbar
        if (knoepfe) Column(
            Modifier.align(Alignment.BottomStart)
                .graphicsLayer { alpha = knopfAlpha }
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                .padding(start = linksFrei + KNOPF_RAND, bottom = ueberSuche),
            verticalArrangement = Arrangement.spacedBy(KNOPF_ABSTAND),
        ) {
            KompassKnopf(karte, richtung, dunkel, glas)
            DreiDKnopf(karte, zoom, neigung, dunkel, glas)
        }
        // Kartenmodi auch während der Navigation (Stilwechsel, 216a2dc7), dann über der Fahrtkarte
        if (knoepfe || (navAktiv && !modiOffen)) KartenKapsel(
            karte, stil, dunkel, glas, kartenmodus = { modiOffen = true },
            modifier = Modifier.align(Alignment.BottomEnd)
                .graphicsLayer { alpha = if (navAktiv) 1f else knopfAlpha }
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                .padding(end = KNOPF_RAND, bottom = if (navAktiv) 104.dp else ueberSuche),
        )

        // Nordrichtungsdiagramm oben links bei der NATO-Gitterkarte (5afa410c)
        if (modus.nordDiagramm && !modiOffen) {
            val m = mitte ?: karte?.cameraPosition?.target
            if (m != null) NordDiagramm(
                m.latitude, m.longitude, dunkel, glas,
                Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = oben + 6.dp + 56.dp),
            )
        }

        // Planzeiger: Fadenkreuz in der Mitte, MGRS der Kartenmitte oben (fd5a746c)
        if (modus.gitter) {
            val mitte = mitte ?: karte?.cameraPosition?.target
            val farbe = Color(if (systemDunkel) 0xFF8EC5FF else 0xFF1E5AA8)
            Canvas(Modifier.align(Alignment.Center).size(28.dp)) {
                val b = 1.5.dp.toPx()
                drawLine(farbe, Offset(0f, size.height / 2), Offset(size.width * 0.38f, size.height / 2), b)
                drawLine(farbe, Offset(size.width * 0.62f, size.height / 2), Offset(size.width, size.height / 2), b)
                drawLine(farbe, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height * 0.38f), b)
                drawLine(farbe, Offset(size.width / 2, size.height * 0.62f), Offset(size.width / 2, size.height), b)
            }
            if (mitte != null) {
                BasicText(
                    Utm.mgrs(mitte.latitude, mitte.longitude, 5),
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = oben + 6.dp + 10.dp)
                        .liGlasFlaeche(glas, RoundedCornerShape(50), LiGlas.KLEIN, nennungToenung(dunkel), dunkel, frost = GLAS_FROST)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .semantics { contentDescription = "Planzeiger, MGRS der Kartenmitte" },
                    style = TextStyle(
                        color = Color(if (dunkel) 0xFFFFFFFF else 0xFF000000), fontSize = 15.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    ),
                )
            }
        }

        if (!vorhanden) {
            BasicText(
                stringResource(R.string.keine_karte, datei.parent ?: ""),
                Modifier.align(Alignment.Center).padding(32.dp),
                style = TextStyle(color = if (dunkel) Color.White else Color.Black, fontSize = 15.sp),
            )
        }

        // Namensnennung fest an der Karte, 10 dp über der Suchkarte (HIG maps, e0eb70a8); Tipp öffnet später die
        // Quellenseite (554c0a8b). Auf kleiner Glaskapsel, weil Kartennamen nicht ausweichen können (Ottendorf).
        // Mittig zwischen den Knopfspalten (0c9698bb); umbrechen bei großer Schrift. Bei großer Suchkarte verdeckt.
        // Nur sichtbar, solange über der Suchkarte Platz ist; in „groß“ stand sie sonst in der Statusleiste
        // Olaf 27.10. (2596eded): nicht mitten in der Karte. Über dem Blatt nur in der flachen Stufe (wie Apples
        // „Rechtliches“); Orts-, Routen- und Suchkarte nennen die Quelle ab mittel selbst. Während der Navigation
        // 10 dp über der Fahrtkarte.
        val nennungFrei = navAktiv || quer || (suche.stufe == Stufe.FLACH && suche.oberkante + 40.dp < maxHeight - unten - oben)
        if (nennungFrei) BasicText(
            Stil.nennung(modus.farben(systemDunkel), zusatz != null, kataster != null),
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = linksFrei + KNOPF_RAND + KNOPF + 8.dp, end = KNOPF_RAND + KNOPF + 8.dp,
                    bottom = (if (navAktiv) navKarteHoehe + 8.dp else if (quer) 8.dp else suche.oberkante) + 10.dp,
                )
                .liGlasFlaeche(glas, RoundedCornerShape(50), LiGlas.KLEIN, nennungToenung(dunkel), dunkel, frost = GLAS_FROST)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            style = TextStyle(fontSize = 11.sp, color = Color(if (dunkel) 0xFFA1A1A8 else 0xFF6E6E73)),
        )

        nav?.let { st ->
            NavBanner(st, Modifier.align(Alignment.TopCenter).padding(top = oben + 8.dp, start = 8.dp, end = 8.dp), spurenZeigen = spurenAn)
            if (tempoAn) TempoSchild(
                st.tempolimit,
                Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 16.dp, bottom = navKarteHoehe + 24.dp),
            )
            NavKarte(
                st, ton, dunkel,
                tonUmschalten = { Navigation.ton.value = !Navigation.ton.value },
                beenden = { NavDienst.beenden(context) },
                hinweis = sprachHinweis,
                hindernis = { NavDienst.hindernis(context) },
                rueckgaengig = { NavDienst.rueckgaengig(context) },
                // Gemessene Höhe für Nennung und Tempo-Schild darüber (Michelle 0.1.64: Nennung lag hinter der Karte)
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp)
                    .onSizeChanged { navKarteHoehe = with(dichte) { it.height.toDp() } },
            )
        }
        if (!navAktiv) Suchkarte(
            suche, gesamt = maxHeight, oben = oben, unten = unten, quer = quer, dunkel = dunkel, glas = glas,
            suche = suchIndex,
            // Bezugspunkt eigener Standort, sonst Kartenmitte (Olaf 27.10.: Entfernung kam vom Kartenmittelpunkt)
            nahe = {
                karte?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation?.let { it.latitude to it.longitude }
                    ?: karte?.cameraPosition?.target?.let { it.latitude to it.longitude }
            },
            standort = {
                karte?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation
                    ?.let { it.latitude to it.longitude }
            },
            waehlen = { t, untenFrei ->
                // Ort mittig im freien Teil über der Ortskarte (Kamera-Polster unten = Kartenhöhe)
                val polster = with(dichte) { untenFrei.toPx() }.toDouble()
                kartePolster = polster
                karte?.animateCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder().target(LatLng(t.lat, t.lon)).zoom(t.zoom).padding(0.0, 0.0, 0.0, polster).build()
                    ),
                    900,
                )
            },
            routen = routen,
            routing = routingDa,
            nennung = Stil.nennung(modus.farben(systemDunkel), zusatz != null, kataster != null),
            // Unterer Abstand regelt die Suchkarte selbst (flach über, ab mittel auf der Gestenleiste wie iPhone)
            modifier = Modifier.align(if (quer) Alignment.BottomStart else Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
        )


        // Kartenmodi als schwebendes Glasblatt (c5c94920); Tipp auf die Karte daneben schließt es
        LiErscheinen(modiOffen) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { modiOffen = false }) {
                KartenmodiBlatt(
                    gewaehlt = modus,
                    dunkel = dunkel,
                    kartenDunkel = systemDunkel,
                    glas = glas,
                    kartenDatei = datei.absolutePath,
                    kamera = karte?.cameraPosition ?: CameraPosition.Builder().target(LatLng(kamera[0], kamera[1])).zoom(kamera[2]).build(),
                    waehlen = { neu -> modus = neu; Kartenmodi.speichern(context, neu) },
                    schliessen = { modiOffen = false },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
                )
            }
        }
    }
    }
}

@Composable
private fun KartenAnsicht(kamera: DoubleArray, modifier: Modifier, bereit: (MapLibreMap) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ansicht = remember {
        // TextureView, damit Glasflächen die Karte später als Bild abgreifen können
        val optionen = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .camera(
                CameraPosition.Builder().target(LatLng(kamera[0], kamera[1]))
                    .zoom(kamera[2]).bearing(kamera[3]).tilt(kamera[4]).build()
            )
        MapView(context, optionen).apply {
            onCreate(null)
            getMapAsync { k ->
                k.setLatLngBoundsForCameraTarget(
                    LatLngBounds.from(Stil.NORD, Stil.OST, Stil.SUED, Stil.WEST)
                )
                k.setMinZoomPreference(6.0)
                Neigen.einrichten(context, this, k)
                // Eigener Kompass im Knopfstapel (KompassKnopf); MapLibres lag über der Statusleiste (91b6931c)
                k.uiSettings.isCompassEnabled = false
                k.uiSettings.isLogoEnabled = false
                // Eigene Namensnennung statt MapLibres (i), das unter Suchfeld und Gestenleiste lag
                k.uiSettings.isAttributionEnabled = false
                k.addOnCameraIdleListener {
                    val p = k.cameraPosition
                    p.target?.let { kamera[0] = it.latitude; kamera[1] = it.longitude }
                    kamera[2] = p.zoom; kamera[3] = p.bearing; kamera[4] = p.tilt
                }
                bereit(k)
            }
        }
    }
    DisposableEffect(lifecycle) {
        val beobachter = LifecycleEventObserver { _, ereignis ->
            when (ereignis) {
                Lifecycle.Event.ON_START -> ansicht.onStart()
                Lifecycle.Event.ON_RESUME -> ansicht.onResume()
                Lifecycle.Event.ON_PAUSE -> ansicht.onPause()
                Lifecycle.Event.ON_STOP -> ansicht.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(beobachter)
        onDispose {
            lifecycle.removeObserver(beobachter)
            ansicht.onDestroy()
        }
    }
    AndroidView({ ansicht }, modifier)
}

/**
 * Kein Frost: kostete auf dem g84 11 % Ruckler (0.1.6/0.1.7). Olaf 26.10.: „einfach nur wie gewohnt scharf lassen
 * … dafür die flächen etwas aufhellen“ – die Tönung ([glasToenung]) übernimmt das Abheben. LiMaterial kann Frost
 * weiter (Parameter frost), falls ein günstigerer Weg kommt.
 */
val GLAS_FROST = 0.dp

/** Vorläufige Höhe der Fahrtkarte (Navigation), bis sie gemessen ist. */
val NAV_KARTE_HOEHE = 100.dp

/**
 * Tönung aller Glasflächen über der Karte: heller bzw. dunkler als „normal“ aus dem Glasvergleich (0x66FFFFFF /
 * 0x38000000), damit Namen darunter nur blass durchscheinen (c40e0725, Olaf 26.10.).
 */
/** Fester Kartenpunkt, an dem das Papier „klebt“. */

/** Messschalter (nur zum Eingrenzen von Kosten, Standard: alles an). */
data class Messschalter(
    val overlay: Boolean = true, val signaturen: Boolean = true, val schrift: Boolean = true,
    /** `--ez navsim true`: Navigation fährt die Route simuliert ab (216a2dc7, Test ohne Autofahrt). */
    val navsim: Boolean = false,
) {
    fun anwenden(f: Farbsatz): Farbsatz = f.copy(
        waldMuster = f.waldMuster && signaturen, wieseMuster = f.wieseMuster && signaturen,
        wasserSchraffur = f.wasserSchraffur && signaturen, ackerStreifen = f.ackerStreifen && signaturen,
        parkBaumschlag = f.parkBaumschlag && signaturen,
        schriftOrt = if (schrift) f.schriftOrt else null, schriftStadt = if (schrift) f.schriftStadt else null,
        schriftKursiv = if (schrift) f.schriftKursiv else null,
    )
}

/** Gitterfarben: Blau wie auf topographischen Karten, im Dunkeln heller. */
val GITTER_HELL = Gitter.Aussehen("#1E5AA8", "#FFFFFF")
val GITTER_DUNKEL = Gitter.Aussehen("#8EC5FF", "#1C1C1E")

@Composable
fun glasToenung(dunkel: Boolean): Int =
    if (LocalKraeftigesGlas.current) nennungToenungFest(dunkel)
    else if (dunkel) 0x96000000.toInt() else 0x8CFFFFFF.toInt()

/** Stile mit kräftigem Glas (Schwarzplan, Michelle 0.1.24/0.1.25). */
val LocalKraeftigesGlas = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Nennungskapsel: kräftiger getönt, damit Ortsnamen dahinter nicht als Schatten lesbar sind (Flintbek, 0.1.10). */
/** Kartenmodi-Blatt: fast deckend, damit keine Kartennamen durchlaufen (0.1.22, Nacht). */
fun blattToenung(dunkel: Boolean): Int = if (dunkel) 0xF0101012.toInt() else 0xF0F7F7F9.toInt()

@Composable
fun nennungToenung(dunkel: Boolean): Int =
    if (LocalKraeftigesGlas.current) (if (dunkel) 0xEB101012.toInt() else 0xEBF7F7F9.toInt()) else nennungToenungFest(dunkel)

private fun nennungToenungFest(dunkel: Boolean): Int = if (dunkel) 0xC8000000.toInt() else 0xC8FFFFFF.toInt()

/** Breiter als das Randband der Linse, damit es außerhalb des Bildschirms liegt. */
private val STATUSGLAS_UEBERSTAND = 24.dp

/** Glasstreifen hinter der Statusleiste, Höhe der Leiste plus 6 dp, unten ohne Rundung (Fläche bis zum Rand). */
@Composable
private fun StatusleistenGlas(glas: LiGlasQuelle, toenung: Int, dunkel: Boolean, modifier: Modifier) {
    val hoehe = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 6.dp
    Box(
        modifier
            .fillMaxWidth()
            .height(hoehe)
            // Links, rechts und oben ragt das Glas über den Bildschirm hinaus, damit Lichtkante und Randbrechung
            // nur an der freien Unterkante zur Karte zu sehen sind, nicht als Rahmen am Bildschirmrand (c40e0725)
            .layout { messbar, grenzen ->
                val ueber = STATUSGLAS_UEBERSTAND.roundToPx()
                val p = messbar.measure(Constraints.fixed(grenzen.maxWidth + 2 * ueber, grenzen.maxHeight + ueber))
                layout(grenzen.maxWidth, grenzen.maxHeight) { p.place(-ueber, -ueber) }
            }
            // Rounded-Umriss mit Ecke 0, damit liGlasFlaeche eine rechteckige Linse rechnet (Rectangle → halbe Höhe)
            .liGlasFlaeche(glas, RoundedCornerShape(0.dp, 0.dp, 0.1.dp, 0.1.dp), LiGlas.REGULAR, toenung, dunkel, frost = GLAS_FROST)
    )
}
