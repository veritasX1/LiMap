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

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Navigation als Vordergrunddienst (216a2dc7): läuft bei gesperrtem Bildschirm weiter (Standort „während der
 * Nutzung“ genügt, weil der Dienst aus der sichtbaren App startet). Nur GPS wie [StandortGps], Sprache über die
 * Systemsprachausgabe, Neuberechnung beim Abweichen mit Valhalla auf dem Gerät. Kein Netz.
 *
 * Testhilfe für Michelle: `am start -n io.github.veritasx1.limap/.MainActivity --ez navsim true` – dann fährt der
 * Dienst die Route mit Plan-Tempo × [SIM_FAKTOR] ab, statt GPS zu lesen.
 */
class NavDienst : Service(), TextToSpeech.OnInitListener {
    private val haupt = Handler(Looper.getMainLooper())
    private val rechner = Executors.newSingleThreadExecutor()
    private lateinit var routing: Routing
    private var tts: TextToSpeech? = null
    private var ttsBereit = false
    /** Letzte Ansage vor onInit, wird nachgeholt. */
    private var nachholen: String? = null
    private var strecke: NavStrecke? = null
    private var plan: NavPlan? = null
    private var segment = 0
    private var abseits = 0
    private var rechnet = false
    /** Bereits gesprochen: (Manöver-Index, 0 = früh / 1 = spät). */
    private val gesagt = HashSet<Pair<Int, Int>>()
    private var simuliert = false
    /** Gesperrte Stellen für die ganze Fahrt, gelten auch bei jeder Neuberechnung (bf2fd8da). */
    private val sperren = ArrayList<Pair<Double, Double>>()
    private var sperreSeit = 0L
    private var simMeter = 0.0

    /** Fahrtrichtung; im Stand liefert GPS keine, dann bleibt die letzte. */
    private var richtungAlt = 0f
    private val hoerer = LocationListener { ort ->
        if (ort.hasBearing() && ort.speed > 1f) richtungAlt = ort.bearing
        neuerOrt(ort.latitude, ort.longitude, richtungAlt, ort.speed, ort.accuracy)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        routing = Routing(this)
        sprachausgabeAnlegen()
    }

    /**
     * Sprachausgabe mit der System-Standard-Engine (bei Olaf Supertonic, offline). Michelle 0.1.60: nie „bereit“,
     * keine Bindung – daher jeder Schritt im Log und die Engine ausdrücklich gewählt; nach 8 s ohne Antwort Hinweis.
     */
    private fun sprachausgabeAnlegen() {
        val standard = android.provider.Settings.Secure.getString(contentResolver, "tts_default_synth")
        val vorhanden = packageManager.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0)
            .map { it.serviceInfo.packageName }
        val engine = standard?.takeIf { it in vorhanden } ?: vorhanden.firstOrNull()
        Log.i(TAG, "Sprachausgabe anlegen: Standard=$standard, gefunden=$vorhanden, nehme=$engine")
        Navigation.sprache.value = "Sprachausgabe startet …"
        tts = try {
            TextToSpeech(applicationContext, this, engine)
        } catch (e: Exception) {
            Log.e(TAG, "TextToSpeech nicht anlegbar", e); null
        }
        haupt.postDelayed({
            if (!ttsBereit) {
                Log.w(TAG, "Sprachausgabe: nach 8 s kein onInit")
                Navigation.sprache.value = "Sprachausgabe antwortet nicht"
            }
        }, 8000)
    }

    override fun onInit(status: Int) {
        val t = tts
        Log.i(TAG, "Sprachausgabe onInit status=$status (0 = SUCCESS), Engine=${t?.defaultEngine}")
        if (t == null || status != TextToSpeech.SUCCESS) {
            Navigation.sprache.value = "Sprachausgabe nicht verfügbar"; return
        }
        val sprache = t.setLanguage(Locale.GERMANY)
        ttsBereit = sprache >= TextToSpeech.LANG_AVAILABLE
        Log.i(TAG, "Sprachausgabe ${if (ttsBereit) "bereit" else "ohne Deutsch"} (setLanguage=$sprache, Stimme=${t.voice?.name})")
        Navigation.sprache.value = if (ttsBereit) null else "Keine deutsche Stimme"
        if (ttsBereit) nachholen?.let { nachholen = null; sprechen(it) }
    }

    @SuppressLint("MissingPermission") // gestartet nur mit erteilter ACCESS_FINE_LOCATION
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOPP) { beenden(); return START_NOT_STICKY }
        if (intent?.action == HINDERNIS) { hindernis(); return START_NOT_STICKY }
        if (intent?.action == RUECKGAENGIG) { rueckgaengig(); return START_NOT_STICKY }
        val p = wartend ?: run { stopSelf(); return START_NOT_STICKY }
        wartend = null
        simuliert = intent?.getBooleanExtra("sim", false) == true
        sperren.clear(); sperreSeit = 0L
        starten(p)
        try {
            startForeground(MITTEILUNG, mitteilung("Navigation läuft"), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: SecurityException) {
            // Ohne Ortungsrecht kein Standort-Vordergrunddienst (Michelle 0.1.59); die App fragt vorher
            Log.w(TAG, "keine Navigation ohne Ortung: ${e.message}")
            Navigation._stand.value = null; stopSelf(); return START_NOT_STICKY
        }
        val lm = getSystemService(LocationManager::class.java)
        lm.removeUpdates(hoerer)
        if (simuliert) haupt.post(simSchritt)
        else lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, hoerer, Looper.getMainLooper())
        sprechen(p.route.manoever.firstOrNull()?.ansage ?: p.route.manoever.firstOrNull()?.text)
        return START_NOT_STICKY
    }

    /** Spuren/Tempolimits im Hintergrund nachladen; die Linie bleibt gleich, nur die Route im Plan wird ersetzt. */
    private fun anreichern(p: NavPlan) {
        rechner.execute {
            val voll = routing.anreichern(p.route, p.mittel)
            haupt.post {
                if (plan === p) {
                    val neu = p.copy(route = voll)
                    plan = neu; strecke = NavStrecke(voll)
                    Navigation._stand.value = Navigation.stand.value?.copy(plan = neu)
                }
            }
        }
    }

    private fun starten(p: NavPlan) {
        plan = p; strecke = NavStrecke(p.route); segment = 0; abseits = 0; gesagt.clear(); simMeter = 0.0
        anreichern(p)
        gesagt += 0 to 0; gesagt += 0 to 1
        val s = p.wegpunkte.first()
        Navigation._stand.value = NavStand(
            p, s.lat, s.lon, 0f, manoever = 1.coerceAtMost(p.route.manoever.lastIndex),
            bisManoever = 0.0, restMeter = p.route.meter, restSekunden = p.route.sekunden, simuliert = simuliert,
        )
    }

    private fun neuerOrt(lat: Double, lon: Double, richtung: Float, tempo: Float, genau: Float) {
        val p = plan ?: return
        val s = strecke ?: return
        val lage = s.lage(lat, lon, segment)
        segment = lage.segment
        // Abweichung: dreimal hintereinander mehr als 40 m (bzw. 1,5 × GPS-Ungenauigkeit) neben der Linie
        abseits = if (lage.seitlich > maxOf(40.0, genau * 1.5)) abseits + 1 else 0
        val (idx, bis) = s.naechstes(lage.entlang)
        val rest = (s.laenge - lage.entlang).coerceAtLeast(0.0)
        val angekommen = rest < 25.0 && idx == p.route.manoever.lastIndex
        Navigation._stand.value = NavStand(
            p, lat, lon, richtung, idx, bis, lage.segment, rest, s.restSekunden(lage.entlang),
            neuBerechnung = rechnet, angekommen = angekommen, simuliert = simuliert,
        )
        Navigation._stand.value = Navigation._stand.value?.copy(
            sperren = sperren.map { doubleArrayOf(it.first, it.second) }, sperreSeit = sperreSeit,
            // Nach „Hindernis“ 4 s Übersicht mit Sperrschild (Michelle 0.1.69: Kamera drehte weg)
            ueberblickBis = if (sperreSeit > 0) sperreSeit + 4000 else 0L,
            meldung = meldung.takeIf { android.os.SystemClock.uptimeMillis() < meldungBis },
        )
        mitteilungAktualisieren()
        if (angekommen) {
            if (gesagt.add(idx to 1)) sprechen(p.route.manoever[idx].ansage ?: "Sie haben Ihr Ziel erreicht.")
            return
        }
        if (abseits >= 3 && !rechnet) neuBerechnen(lat, lon, richtung)
        else ansagen(idx, bis, p.mittel, tempo)
    }

    private fun ansagen(idx: Int, bis: Double, mittel: Verkehrsmittel, tempo: Float) {
        val m = plan?.route?.manoever?.getOrNull(idx) ?: return
        if (bis <= Ansagen.spaet(mittel, tempo)) {
            if (gesagt.add(idx to 1)) { gesagt += idx to 0; sprechen(m.ansage ?: m.text) }
        } else if (bis <= Ansagen.frueh(mittel, tempo) && bis > Ansagen.spaet(mittel, tempo) * 2) {
            if (gesagt.add(idx to 0)) sprechen("${Ansagen.entfernung(bis)} ${(m.ankuendigung ?: m.text).replaceFirstChar { it.lowercase() }}")
        }
    }

    /** Neu rechnen vom jetzigen Ort zu den noch offenen Wegpunkten, mit Fahrtrichtung (kein Wenden-Vorschlag). */
    private fun neuBerechnen(lat: Double, lon: Double, richtung: Float) {
        val p = plan ?: return
        val idx = Navigation.stand.value?.manoever ?: 0
        val abschnitt = p.route.manoever.getOrNull(idx)?.abschnitt ?: 0
        val offen = p.wegpunkte.drop(abschnitt + 1)
        if (offen.isEmpty()) return
        rechnet = true
        sprechen("Route wird neu berechnet.", verwerfen = true)
        val start = android.os.SystemClock.uptimeMillis()
        rechner.execute {
            val neu = runCatching {
                routing.rechnen(listOf(lat to lon) + offen.map { it.lat to it.lon }, p.mittel, p.meiden, sperren.toList()).firstOrNull()
            }.getOrNull()
            haupt.post {
                rechnet = false; abseits = 0
                // Anzahl aktiver Sperren, damit „bleibt gesperrt“ nachprüfbar ist (Michelle 0.1.70)
                Log.i(TAG, "Neuberechnung in ${android.os.SystemClock.uptimeMillis() - start} ms mit ${sperren.size} Sperre(n) ${sperren.joinToString { "%.5f,%.5f".format(java.util.Locale.ROOT, it.first, it.second) }}: ${neu?.let { Routing.strecke(it.meter) }}")
                if (neu != null && plan === p) {
                    starten(NavPlan(neu, listOf(Startpunkt("Mein Standort", lat, lon, true)) + offen, p.mittel, p.meiden))
                    neu.manoever.getOrNull(1)?.let { sprechen(it.ankuendigung ?: it.text) }
                }
            }
        }
    }

    private var meldung: String? = null
    private var meldungBis = 0L

    private fun melden(text: String) {
        meldung = text; meldungBis = android.os.SystemClock.uptimeMillis() + 6000
        Navigation._stand.value = Navigation._stand.value?.copy(meldung = text)
    }

    /**
     * „Hindernis“ (Olaf 27.10., bf2fd8da): die Strecke voraus sperren und sofort umfahren. Liegt der eigene Ort auf
     * derselben langen Kante (Autobahn), findet Valhalla mit einer nahen Sperre keinen Weg – dann wandert die Sperre
     * weiter nach vorn (50 m, 150 m, hinter das nächste Manöver). Nur auf dem Gerät, nichts wird gemeldet.
     */
    private fun hindernis() {
        val p = plan ?: return
        val s = strecke ?: return
        val st = Navigation.stand.value ?: return
        if (rechnet) return
        val abschnitt = p.route.manoever.getOrNull(st.manoever)?.abschnitt ?: 0
        val offen = p.wegpunkte.drop(abschnitt + 1)
        if (offen.isEmpty()) return
        val entlang = s.lage(st.lat, st.lon, segment).entlang
        val naechstesManoever = p.route.manoever.getOrNull(st.manoever)?.let { s.bis[it.beginn.coerceIn(0, s.bis.size - 1)] }
        // Höchstens bis zur nächsten Kreuzung in der Nähe (Michelle 0.1.73: auf der Autobahn rückte die Sperre 40 km
        // vor und galt einem ganz anderen Abschnitt): Auto 3 km, Rad 500 m, zu Fuß 300 m
        val weit = when (p.mittel) { Verkehrsmittel.AUTO -> 3000.0; Verkehrsmittel.RAD -> 500.0; Verkehrsmittel.GEHEN -> 300.0 }
        val kandidaten = listOfNotNull(entlang + 50, entlang + 150, naechstesManoever?.plus(40))
            .filter { it < s.laenge - 20 && it - entlang <= weit }.distinct()
            .map { s.punktBei(it).let { (la, lo, _) -> la to lo } }
        if (kandidaten.isEmpty()) { melden("Kein Abschnitt voraus zum Sperren"); return }
        rechnet = true
        sprechen("Hindernis gemerkt. Route wird neu berechnet.", verwerfen = true)
        val (lat, lon) = st.lat to st.lon
        rechner.execute {
            var ergebnis: Pair<Pair<Double, Double>, Route>? = null
            for (k in kandidaten) {
                val r = runCatching {
                    routing.rechnen(listOf(lat to lon) + offen.map { it.lat to it.lon }, p.mittel, p.meiden, sperren + k).firstOrNull()
                }.getOrNull()
                // Nur gelten lassen, wenn die neue Route die Stelle wirklich meidet (sonst lag die Sperre z. B. auf
                // der Gegenfahrbahn und die Route blieb gleich)
                if (r != null && NavStrecke(r).lage(k.first, k.second).seitlich > 15.0) { ergebnis = k to r; break }
                if (r != null) Log.i(TAG, "Hindernis: Sperre bei $k greift nicht (Route führt weiter dort entlang)")
            }
            haupt.post {
                rechnet = false
                val e = ergebnis
                if (e == null || plan !== p) {
                    Log.i(TAG, "Hindernis: keine Umfahrung")
                    melden("Keine Umfahrung gefunden"); sprechen("Keine Umfahrung gefunden.")
                    return@post
                }
                sperren += e.first; sperreSeit = android.os.SystemClock.uptimeMillis()
                Log.i(TAG, "Hindernis bei ${e.first}: jetzt ${sperren.size} Sperre(n), neue Route ${Routing.strecke(e.second.meter)}, ${Routing.dauer(e.second.sekunden)}")
                starten(NavPlan(e.second, listOf(Startpunkt("Mein Standort", lat, lon, true)) + offen, p.mittel, p.meiden))
                neuerOrt(lat, lon, st.richtung, 0f, 5f)
                e.second.manoever.getOrNull(0)?.let { sprechen(it.ansage ?: it.text) }
            }
        }
    }

    /** Letzte Sperre aufheben und neu rechnen. */
    private fun rueckgaengig() {
        if (sperren.isEmpty()) return
        sperren.removeAt(sperren.lastIndex); sperreSeit = 0L
        Log.i(TAG, "Rückgängig: noch ${sperren.size} Sperre(n)")
        val st = Navigation.stand.value ?: return
        sprechen("Sperre aufgehoben.", verwerfen = true)
        neuBerechnen(st.lat, st.lon, st.richtung)
    }

    private val simSchritt = object : Runnable {
        override fun run() {
            val p = plan ?: return
            val s = strecke ?: return
            val tempo = (p.route.meter / p.route.sekunden.coerceAtLeast(1.0)).toFloat()
            simMeter += tempo * SIM_FAKTOR
            val (lat, lon, richtung) = s.punktBei(simMeter)
            neuerOrt(lat, lon, richtung, tempo, 5f)
            if (simMeter < s.laenge) haupt.postDelayed(this, 1000)
        }
    }

    /**
     * Ansagen hinten anstellen, damit eine laufende nicht abbricht (Michelle 0.1.63); [verwerfen] leert die
     * Schlange, wenn ältere Ansagen nicht mehr stimmen (Neuberechnung).
     */
    private fun sprechen(text: String?, verwerfen: Boolean = false) {
        if (text.isNullOrBlank()) return
        // Straßennummern in Klammern nicht vorlesen („Ringstraße (K 29)“ → „Ringstraße“)
        val gesprochen = text.replace(Regex(" \\([A-Z][A-Za-z]? [0-9]+[a-z]?\\)"), "")
        Log.i(TAG, "Ansage${if (!ttsBereit) " (wartet auf die Sprachausgabe)" else if (!Navigation.ton.value) " (Ton aus)" else ""}: $gesprochen")
        // Vor onInit merken und nachholen (Michelle 0.1.62: erste Ansage kam 55 ms zu früh und blieb stumm)
        if (!ttsBereit) { nachholen = gesprochen; return }
        if (!Navigation.ton.value) return
        val r = tts?.speak(gesprochen, if (verwerfen) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "limap-nav")
        if (r != TextToSpeech.SUCCESS) Log.w(TAG, "speak() = $r")
    }

    private fun mitteilung(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(KANAL) == null)
            nm.createNotificationChannel(NotificationChannel(KANAL, "Navigation", NotificationManager.IMPORTANCE_LOW))
        val oeffnen = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val stopp = PendingIntent.getService(this, 1, Intent(this, NavDienst::class.java).setAction(STOPP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, KANAL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("LiMap")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(oeffnen)
            .addAction(Notification.Action.Builder(null, "Beenden", stopp).build())
            .build()
    }

    private var letzteMitteilung = 0L

    private fun mitteilungAktualisieren() {
        val jetzt = android.os.SystemClock.uptimeMillis()
        if (jetzt - letzteMitteilung < 3000) return
        letzteMitteilung = jetzt
        val st = Navigation.stand.value ?: return
        val text = st.naechstes?.let { "${Routing.strecke(st.bisManoever)} · ${it.text}" } ?: "Navigation läuft"
        getSystemService(NotificationManager::class.java).notify(MITTEILUNG, mitteilung(text))
    }

    private fun beenden() {
        getSystemService(LocationManager::class.java).removeUpdates(hoerer)
        haupt.removeCallbacksAndMessages(null)
        plan = null; strecke = null
        Navigation._stand.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        getSystemService(LocationManager::class.java).removeUpdates(hoerer)
        haupt.removeCallbacksAndMessages(null)
        tts?.shutdown(); tts = null
        rechner.shutdownNow()
        Navigation._stand.value = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LiMapNavi"
        private const val KANAL = "navigation"
        private const val MITTEILUNG = 1
        private const val STOPP = "io.github.veritasx1.limap.NAV_STOPP"
        private const val HINDERNIS = "io.github.veritasx1.limap.NAV_HINDERNIS"
        private const val RUECKGAENGIG = "io.github.veritasx1.limap.NAV_RUECKGAENGIG"
        private const val SIM_FAKTOR = 4.0
        /** Plan für den nächsten Start (zu groß für ein Intent-Extra, bleibt im Prozess). */
        @Volatile private var wartend: NavPlan? = null

        fun starten(context: Context, plan: NavPlan, sim: Boolean) {
            wartend = plan
            context.startForegroundService(Intent(context, NavDienst::class.java).putExtra("sim", sim))
        }

        /** „Hindernis“: Abschnitt voraus sperren und umfahren. */
        fun hindernis(context: Context) { context.startService(Intent(context, NavDienst::class.java).setAction(HINDERNIS)) }

        fun rueckgaengig(context: Context) { context.startService(Intent(context, NavDienst::class.java).setAction(RUECKGAENGIG)) }

        fun beenden(context: Context) {
            context.startService(Intent(context, NavDienst::class.java).setAction(STOPP))
        }
    }
}
