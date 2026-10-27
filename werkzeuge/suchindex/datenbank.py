#!/usr/bin/env python3
# Copyright 2026, LiSoftware – GPLv3+
"""
Baut LiMaps Offline-Suchindex (3f4fa0a6) aus der TSV von SuchIndex.java: SQLite mit FTS4 (Android-SQLite kennt
kein FTS5), Präfixsuche, Umlaute gefaltet. Straßenstücke gleichen Namens im Umkreis von 1,5 km werden zu einem
Treffer; Treffer ohne Ort bekommen den nächsten Ort (city/town/village/suburb) als Zusatz.
Aufruf: python3 -I datenbank.py treffer.tsv sh-suche.sqlite
"""
import math
import sqlite3
import sys
from collections import defaultdict

RANG_ORT = {"city": 100, "town": 85, "village": 65, "suburb": 60, "borough": 60, "quarter": 50,
            "hamlet": 40, "neighbourhood": 35, "isolated_dwelling": 25, "locality": 20, "island": 45}
RANG = {"poi": 30, "strasse": 25, "adresse": 10}
ZELLE = 0.05  # Grad, Raster für die Ortssuche

# Deutsche Suchwörter je OSM-Wert, damit „bus kiel“ oder „apotheke“ findet (3f4fa0a6, Michelle 26.10.)
KATEGORIE_WOERTER = {
    "bus_stop": "bus bushaltestelle haltestelle", "platform": "haltestelle bahnsteig bus bahn",
    "stop_position": "haltestelle bus bahn", "station": "bahnhof station bahn", "halt": "haltepunkt bahn bahnhof",
    "restaurant": "restaurant essen", "cafe": "cafe kaffee", "fast_food": "imbiss essen", "bar": "bar kneipe",
    "pub": "kneipe bar", "supermarket": "supermarkt einkaufen lebensmittel", "bakery": "bäckerei backen",
    "pharmacy": "apotheke", "hospital": "krankenhaus klinik", "doctors": "arzt arztpraxis", "dentist": "zahnarzt",
    "school": "schule", "kindergarten": "kindergarten kita", "fuel": "tankstelle tanken", "parking": "parkplatz parken",
    "bank": "bank geld", "atm": "geldautomat bank geld", "post_office": "post", "police": "polizei",
    "fire_station": "feuerwehr", "townhall": "rathaus", "library": "bücherei bibliothek",
    "place_of_worship": "kirche gotteshaus", "hotel": "hotel übernachten", "guest_house": "pension übernachten",
    "museum": "museum", "attraction": "sehenswürdigkeit", "viewpoint": "aussicht aussichtspunkt",
    "playground": "spielplatz", "park": "park", "swimming_pool": "schwimmbad baden", "beach": "strand baden",
    "camp_site": "camping campingplatz", "marina": "hafen marina", "toilets": "toilette wc",
    "charging_station": "ladesäule laden strom", "taxi": "taxi", "ferry_terminal": "fähre fähranleger",
    "cinema": "kino", "theatre": "theater", "ice_cream": "eis eiscafé", "kiosk": "kiosk", "hairdresser": "friseur",
    "car_repair": "werkstatt autowerkstatt", "veterinary": "tierarzt", "city_gate": "stadttor tor wahrzeichen",
    "toys": "spielwaren spielzeug spielzeugladen", "games": "spiele spielwaren", "model": "modellbau",
    "hobby": "hobby bastelbedarf", "sports": "sport sportgeschäft", "jewelry": "schmuck juwelier", "gift": "geschenke",
    "pet": "zoohandlung tierbedarf", "garden_centre": "gartencenter garten", "hardware": "eisenwaren werkzeug",
    "mobile_phone": "handy telefon", "computer": "computer", "music": "musik", "musical_instrument": "musikinstrumente",
    "craft": "bastelbedarf", "second_hand": "gebraucht secondhand", "confectionery": "süßwaren", "deli": "feinkost",
    "farm": "hofladen", "greengrocer": "obst gemüse", "seafood": "fisch",
    "castle": "schloss burg", "monument": "denkmal", "memorial": "gedenkstätte denkmal", "lighthouse": "leuchtturm",
}
GRUPPEN_WOERTER = {"amenity": "", "shop": "geschäft laden", "tourism": "tourismus", "historic": "historisch",
                   "railway": "bahn", "public_transport": "nahverkehr", "leisure": "freizeit"}
# Wahrzeichen vor Geschäften gleichen Namens (holstentor → Holstentor vor Holstentörn)
RANG_POI = {"tourism": 40, "historic": 40, "railway": 35, "public_transport": 32}


def ss(s):
    # ß und ss gleichsetzen („dorfstrasse“ findet „Dorfstraße“)
    return s.replace("ß", "ss").replace("ẞ", "SS")


def abstand_km(a, b, c, d):
    x = math.radians(d - b) * math.cos(math.radians((a + c) / 2))
    y = math.radians(c - a)
    return 6371 * math.hypot(x, y)


def main(ein, aus):
    zeilen = []
    with open(ein, encoding="utf-8") as f:
        for z in f:
            teile = z.rstrip("\n").split("\t")
            art, name, zusatz, lat, lon = teile[:5]
            details = teile[5] if len(teile) > 5 else ""
            if name:
                zeilen.append([art, name, zusatz, float(lat), float(lon), details])

    # Orte für den Zusatz „nächster Ort“
    orte = defaultdict(list)
    for art, name, zusatz, lat, lon, _ in zeilen:
        if art == "ort" and zusatz in ("city", "town", "village", "suburb"):
            orte[(int(lat / ZELLE), int(lon / ZELLE))].append((name, lat, lon))

    def naechster_ort(lat, lon):
        bester, beste_d = "", 1e9
        zx, zy = int(lat / ZELLE), int(lon / ZELLE)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for name, a, b in orte.get((zx + dx, zy + dy), ()):
                    d = abstand_km(lat, lon, a, b)
                    if d < beste_d:
                        bester, beste_d = name, d
        return bester

    # Dubletten (gleiche Art, Name, Lage auf ≈ 1 m) und Haltestellen-Paare (Mast + Bahnsteig, ≤ 60 m) zusammenfassen
    # – b17a1852: doppelter „Holstentorplatz“ brachte die Trefferliste zum Absturz
    gesehen = {}
    einzeln = []
    for z in zeilen:
        schluessel = (z[0], z[1], round(z[3], 5), round(z[4], 5))
        if schluessel in gesehen:
            continue
        gesehen[schluessel] = True
        einzeln.append(z)
    halte = defaultdict(list)
    zeilen = []
    for z in einzeln:
        if z[0] == "poi" and z[2].split("|")[0] in ("public_transport=platform", "public_transport=stop_position",
                                                     "highway=bus_stop", "public_transport=station"):
            if any(abstand_km(z[3], z[4], h[3], h[4]) < 0.06 for h in halte[z[1]]):
                continue
            halte[z[1]].append(z)
        zeilen.append(z)

    # Gleichnamige Einrichtungen gleicher Art im Umkreis von 300 m nur einmal („Dorfstraße · Geschichte · Niesgrau“)
    nah = defaultdict(list)
    zusammen = []
    for z in zeilen:
        if z[0] == "poi":
            art_wert = z[2].split("|")[0]
            if any(abstand_km(z[3], z[4], h[3], h[4]) < 0.3 for h in nah[(z[1], art_wert)]):
                continue
            nah[(z[1], art_wert)].append(z)
        zusammen.append(z)
    zeilen = zusammen

    # Straßenstücke zusammenfassen
    strassen = defaultdict(list)
    rest = []
    for z in zeilen:
        (strassen[z[1]] if z[0] == "strasse" else rest).append(z)
    for name, stuecke in strassen.items():
        gruppen = []
        for z in stuecke:
            for g in gruppen:
                if abstand_km(z[3], z[4], g[3], g[4]) < 1.5:
                    break
            else:
                gruppen.append(z)
        rest.extend(gruppen)

    db = sqlite3.connect(aus)
    db.executescript("""
        DROP TABLE IF EXISTS treffer; DROP TABLE IF EXISTS suche; DROP TABLE IF EXISTS suche_kurz;
        CREATE TABLE treffer(id INTEGER PRIMARY KEY, art TEXT, name TEXT, zusatz TEXT, ort TEXT,
                             lat REAL, lon REAL, rang INTEGER, details TEXT);
        CREATE VIRTUAL TABLE suche USING fts4(name, ort, kategorie, tokenize=unicode61 "remove_diacritics=2", prefix="2,3");
        -- Für 1–2 Zeichen: nur Orte ab Weiler, damit „k“ nicht Hunderttausende Treffer sortiert (0.1.19: 450 ms)
        CREATE VIRTUAL TABLE suche_kurz USING fts4(name, tokenize=unicode61 "remove_diacritics=2", prefix="1,2");
    """)
    def rang_von(z):
        if z[0] == "ort":
            return RANG_ORT.get(z[2], 20)
        if z[0] == "poi":
            r = RANG_POI.get(z[2].split("|")[0].split("=")[0], RANG["poi"])
            # Mit Wikidata/Wikipedia bekannt → vor Namensvettern (Holstentor Lübeck vor Sierksdorf)
            if len(z) > 5 and ("wikidata=" in z[5] or "wikipedia=" in z[5]):
                r += 15
            return r
        return RANG[z[0]]

    # docid nach Rang absteigend: FTS4 liefert Treffer in docid-Reihenfolge, die App kann so nach den ersten
    # N Zeilen aufhören statt alle Treffer zu sortieren (0.1.20: „k“ auf dem g84 > 1 s)
    rest.sort(key=lambda z: (-rang_von(z), len(z[1]), z[1]))
    for i, (art, name, zusatz, lat, lon, details) in enumerate(rest, 1):
        if art == "ort":
            rang, ort = RANG_ORT.get(zusatz, 20), ""
        else:
            rang = rang_von((art, name, zusatz, lat, lon, details))
            teile = zusatz.split("|")
            ort = teile[-1].split(", ")[-1] if "|" in zusatz or art == "adresse" else ""
            # Postleitzahl vorn abtrennen, nur der Ortsname zählt für die Suche
            ort = " ".join(w for w in ort.split() if not w.isdigit())
            if not ort:
                ort = naechster_ort(lat, lon)
        db.execute("INSERT INTO treffer VALUES (?,?,?,?,?,?,?,?,?)",
                   (i, art, name, zusatz, ort, lat, lon, rang, details or None))
        kategorie = ""
        if art == "poi":
            schluessel, _, wert = zusatz.split("|")[0].partition("=")
            kategorie = (KATEGORIE_WOERTER.get(wert, "") + " " + GRUPPEN_WOERTER.get(schluessel, "")).strip()
        elif art == "strasse":
            kategorie = "strasse"
        db.execute("INSERT INTO suche(docid, name, ort, kategorie) VALUES (?,?,?,?)", (i, ss(name), ss(ort), kategorie))
        if art == "ort" and rang >= 40:
            db.execute("INSERT INTO suche_kurz(docid, name) VALUES (?,?)", (i, ss(name)))
    db.execute("INSERT INTO suche(suche) VALUES('optimize')")
    db.execute("INSERT INTO suche_kurz(suche_kurz) VALUES('optimize')")
    db.commit()
    db.execute("VACUUM")
    print(len(rest), "Treffer")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
