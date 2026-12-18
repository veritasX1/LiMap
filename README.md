<p align="center">
  <img src="docs/bilder/symbol.svg" width="112" alt="">
</p>

<h1 align="center">LiMap</h1>

<p align="center">
  <b>Karten wie Apple Karten – aus OpenStreetMap, mit Navigation ohne Netz.</b><br>
  Android · Karte auf dem Gerät · ohne Tracking · GPL-3.0<br>
  <a href="https://lisoftware.de/limap/">lisoftware.de/limap</a>
</p>

<p align="center">
  <a href="https://github.com/veritasX1/LiMap/releases/download/v0.1.75/LiMap-0.1.75.apk"><b>⬇ APK herunterladen</b></a> · Android · Version 0.1.75<br>
  <sub>SHA-256 818796f47b4751e70931b794c9429c39d22a974a61ce48e3cf38f912a3f50af8</sub><br>
  <sub><a href="https://github.com/veritasX1/LiMap/releases">alle Versionen</a> · auch auf <a href="https://lisoftware.de/limap/">lisoftware.de/limap</a></sub>
</p>

<p align="center">
  <img src="docs/bilder/01-hero.jpg" width="200" alt="LiMap in 3D am Holstentor in Lübeck">
  <img src="docs/bilder/02-kupferstich.jpg" width="200" alt="Kupferstich">
  <img src="docs/bilder/03-modi.jpg" width="200" alt="Kartenmodi">
</p>

## Was LiMap kann

LiMap sieht aus und bedient sich wie Apple Karten. Die Daten stammen aus OpenStreetMap und liegen auf deinem Gerät.
Zum Start gibt es Schleswig-Holstein.

- **Route und Navigation ohne Netz:** für Auto, Rad und zu Fuß auf dem Gerät berechnet, mit Ansagen, Spurpfeilen und Tempolimit.
- **Meiden** wie bei Apple: Maut, Autobahnen, Fähren, Treppen, Hauptstraßen. Bis zu 14 Stopps mit Zeitplan.
- **Suche ohne Netz** mit Umlauten, Kategorien und Wahrzeichen.
- **3D:** Häuser und Wege geneigt.
- **Seekarte** im Stil amtlicher Seekarten (INT 1) mit Seezeichen und Tiefen.
- **Historische Karten:** Uraufnahme um 1820, Biedermeier 1830, Reiseführer um 1900, Kupferstich – auf Papier gedruckt.
- **Katasterplan** mit Flurstücken aus den offenen ALKIS-Daten, ohne Eigentümer.
- **Gitterkarte** mit Meldegitter und Nordrichtungsdiagramm.
- **Hell und dunkel** für jede Karte.

## Datenschutz

Wer Kartenkacheln aus dem Netz lädt, verrät, wo er ist. LiMap liest die Karte aus einer Datei auf dem Gerät
und rechnet Routen selbst. Die Sprachausgabe nutzt die Stimme deines Geräts.

## Grundsätze

Alle Li-Apps folgen demselben Kompass:

- **Privatsphäre:** Deine Daten bleiben auf deinem Gerät oder deinem eigenen Server.
- **Kontrolle:** Jede Funktion lässt sich abschalten, nichts geschieht ungefragt.
- **Einfachheit:** Bedienung nach Apples Human Interface Guidelines.
- **Kostenlos für immer:** keine Käufe, keine Abos, keine Werbung, keine Telemetrie.

## Laden

APK unter [Releases](https://github.com/veritasX1/LiMap/releases) oder auf [lisoftware.de/limap](https://lisoftware.de/limap/).
LiMap ist noch in Entwicklung.

## Bauen

Die App braucht [LiMaterial](https://github.com/veritasX1/LiMaterial) als Nachbarordner (`../LiMaterial`).
Die Kartendaten sind nicht im Repo; die Werkzeuge zum Erzeugen liegen in `werkzeuge/`
(Kacheln mit Planetiler, Routing mit Valhalla, Suchindex, Tiefen, Kataster).

```sh
./gradlew assembleRelease
```

## Lizenz

GNU General Public License, Version 3 ([LICENSE](LICENSE)).
Kartendaten © OpenStreetMap-Mitwirkende, ODbL. Alle fremden Bestandteile und Daten mit ihren Lizenzen: [NOTICE](NOTICE).
Seekarten nicht zur Navigation.

---

LiMap ist ein privates, nichtkommerzielles Projekt von LiSoftware und steht in keiner Verbindung zu Apple Inc. oder Google.
Genannte Namen gehören ihren Inhabern. Es werden keine Grafiken oder Schriften von Apple mitgeliefert.
Alle Bilder zeigen erfundene Beispieldaten.
