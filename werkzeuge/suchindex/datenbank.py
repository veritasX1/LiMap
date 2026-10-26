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
        CREATE VIRTUAL TABLE suche USING fts4(name, ort, tokenize=unicode61 "remove_diacritics=2", prefix="2,3");
        -- Für 1–2 Zeichen: nur Orte ab Weiler, damit „k“ nicht Hunderttausende Treffer sortiert (0.1.19: 450 ms)
        CREATE VIRTUAL TABLE suche_kurz USING fts4(name, tokenize=unicode61 "remove_diacritics=2", prefix="1,2");
    """)
    def rang_von(z):
        return RANG_ORT.get(z[2], 20) if z[0] == "ort" else RANG[z[0]]

    # docid nach Rang absteigend: FTS4 liefert Treffer in docid-Reihenfolge, die App kann so nach den ersten
    # N Zeilen aufhören statt alle Treffer zu sortieren (0.1.20: „k“ auf dem g84 > 1 s)
    rest.sort(key=lambda z: (-rang_von(z), len(z[1]), z[1]))
    for i, (art, name, zusatz, lat, lon, details) in enumerate(rest, 1):
        if art == "ort":
            rang, ort = RANG_ORT.get(zusatz, 20), ""
        else:
            rang = RANG[art]
            teile = zusatz.split("|")
            ort = teile[-1].split(", ")[-1] if "|" in zusatz or art == "adresse" else ""
            # Postleitzahl vorn abtrennen, nur der Ortsname zählt für die Suche
            ort = " ".join(w for w in ort.split() if not w.isdigit())
            if not ort:
                ort = naechster_ort(lat, lon)
        db.execute("INSERT INTO treffer VALUES (?,?,?,?,?,?,?,?,?)",
                   (i, art, name, zusatz, ort, lat, lon, rang, details or None))
        db.execute("INSERT INTO suche(docid, name, ort) VALUES (?,?,?)", (i, name, ort))
        if art == "ort" and rang >= 40:
            db.execute("INSERT INTO suche_kurz(docid, name) VALUES (?,?)", (i, name))
    db.execute("INSERT INTO suche(suche) VALUES('optimize')")
    db.execute("INSERT INTO suche_kurz(suche_kurz) VALUES('optimize')")
    db.commit()
    db.execute("VACUUM")
    print(len(rest), "Treffer")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
