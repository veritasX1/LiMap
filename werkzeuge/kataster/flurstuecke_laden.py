#!/usr/bin/env python3
# Copyright 2026, LiSoftware – GPLv3
"""
Lädt die ALKIS-Flurstücke Schleswig-Holsteins aus dem INSPIRE-Downloaddienst des LVermGeo SH
(cp:CadastralParcel, CC BY 4.0, „© GeoBasis-DE/LVermGeo SH/CC BY 4.0“) für den Katasterplan-Stil (75b35de4).

Behalten wird nur, was der Stil braucht: Flurstückskennzeichen (Land, Gemarkung, Flur, Zähler, Nenner),
Flurnummer (label) und der Umriss in EPSG:25832 auf Zentimeter. Der Dienst enthält keine Eigentümer; den
WFS „ALKIS Vereinfacht (mit Eigentümerangaben)“ nutzt dieses Werkzeug bewusst nicht.

Ausgabe: gzip-TSV, je Zeile: kennzeichen, label, ring1;ring2… (Ringe als „x y x y …“). Kachelweise (5 km,
volle Kacheln geviertelt) mit Pause; Flurstücke an Kachelgrenzen nur einmal (nach Kennzeichen).
Aufruf: python3 -I flurstuecke_laden.py ~/LiMap/daten/alkis-sh-flurstuecke.tsv.gz
"""
import gzip
import os
import re
import sys
import time
import urllib.request

DIENST = "https://service.gdi-sh.de/SH_INSPIREDOWNLOAD_AI_CP_ALKIS?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature" \
         "&TYPENAMES=cp:CadastralParcel"
# Der Dienst ignoriert STARTINDEX (kein Blättern) – deshalb in Kacheln über die BBOX (EPSG:25832), volle Kacheln
# werden geviertelt. SH liegt in E 420–660 km, N 5900–6110 km.
GEBIET = (420000, 5900000, 660000, 6110000)
KACHEL = 5000
HOECHSTENS = 30000
PAUSE = 0.3

MITGLIED = re.compile(r"<wfs:member>(.*?)</wfs:member>", re.S)
KENNZ = re.compile(r"<nationalCadastralReference>([^<]*)</nationalCadastralReference>")
LABEL = re.compile(r"<label>([^<]*)</label>")
GEOM = re.compile(r"<geometry>(.*?)</geometry>", re.S)
RING = re.compile(r"<gml:posList[^>]*>([^<]*)</gml:posList>")
ANZAHL = re.compile(r'numberReturned="(\d+)"[^>]*numberMatched="(\d+)"|numberMatched="(\d+)"[^>]*numberReturned="(\d+)"')


def runde(poslist):
    return " ".join("%.2f" % float(v) for v in poslist.split())


def holen(url):
    for versuch in range(5):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "LiMap-Kataster/0.1 (Offline-Karte; einmaliger Abzug)"})
            with urllib.request.urlopen(req, timeout=300) as r:
                t = r.read().decode("utf-8")
            if "ExceptionReport" in t[:400]:
                raise RuntimeError(re.sub(r"\s+", " ", t[:600]))
            return t
        except Exception as e:  # Netz oder Dienst: kurz warten, erneut
            print(f"{url[-80:]}: {e}, Versuch {versuch + 1}", file=sys.stderr)
            time.sleep(10 * (versuch + 1))
    raise SystemExit("nach 5 Versuchen nicht geladen")


def kachel(x0, y0, x1, y1, aus, gesehen):
    url = f"{DIENST}&COUNT={HOECHSTENS}&BBOX={x0},{y0},{x1},{y1},urn:ogc:def:crs:EPSG::25832"
    xml = holen(url)
    m = ANZAHL.search(xml)
    zurueck = int(m.group(1) or m.group(4)) if m else 0
    passend = int(m.group(2) or m.group(3)) if m else 0
    if passend > zurueck and x1 - x0 > 500:
        # zu voll: vierteln
        mx, my = (x0 + x1) // 2, (y0 + y1) // 2
        n = 0
        for a, b, c, d in ((x0, y0, mx, my), (mx, y0, x1, my), (x0, my, mx, y1), (mx, my, x1, y1)):
            n += kachel(a, b, c, d, aus, gesehen)
        return n
    neu = 0
    for mm in MITGLIED.findall(xml):
        k = KENNZ.search(mm); g = GEOM.search(mm)
        if not k or not g or k.group(1) in gesehen:
            continue
        gesehen.add(k.group(1))
        l = LABEL.search(mm)
        ringe = ";".join(runde(r) for r in RING.findall(g.group(1)))
        aus.write(f"{k.group(1)}\t{l.group(1) if l else ''}\t{ringe}\n")
        neu += 1
    time.sleep(PAUSE)
    return neu


def main(ausgabe):
    gesehen = set()
    gesamt = 0
    with gzip.open(ausgabe, "wt", encoding="utf-8") as aus:
        for y in range(GEBIET[1], GEBIET[3], KACHEL):
            for x in range(GEBIET[0], GEBIET[2], KACHEL):
                gesamt += kachel(x, y, x + KACHEL, y + KACHEL, aus, gesehen)
            aus.flush()
            print(f"Zeile N {y}: {gesamt} Flurstücke", file=sys.stderr, flush=True)
    print(f"fertig: {gesamt} Flurstücke", file=sys.stderr)


if __name__ == "__main__":
    main(os.path.expanduser(sys.argv[1]))
