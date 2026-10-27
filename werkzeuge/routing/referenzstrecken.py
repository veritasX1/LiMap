"""15 Referenzstrecken in SH (f7bec9d9) mit Sollwerten aus denselben Valhalla-Kacheln wie in der App.
Aufruf: PATH=werkzeuge/routing/.venv/bin:$PATH werkzeuge/routing/.venv/bin/python -I werkzeuge/routing/referenzstrecken.py
Ausgabe: Markdown-Tabelle (| grep "^|" > werkzeuge/routing/referenzstrecken.md, Valhalla loggt auch nach stdout). Nur öffentliche Orte (Bahnhöfe, Plätze, Fähranleger)."""
import json, sys, time
from valhalla import Actor

ORTE = {
    "Kiel Hbf": (54.3150, 10.1320), "Lübeck Holstentor": (53.8665, 10.6797), "Hamburg Hbf (Rand)": (53.5530, 10.0060),
    "Flensburg ZOB": (54.7836, 9.4343), "Husum Bahnhof": (54.4727, 9.0598), "Heide Marktplatz": (54.1961, 9.0985),
    "Neumünster Großflecken": (54.0731, 9.9851), "Itzehoe Bahnhof": (53.9238, 9.5106), "Schleswig Dom": (54.5137, 9.5698),
    "Rendsburg Schiffbrücke": (54.3058, 9.6656), "Eckernförde Hafen": (54.4692, 9.8380), "Plön Schloss": (54.1600, 10.4210),
    "Puttgarden Fähre": (54.5003, 11.2257), "Niebüll Bahnhof": (54.7883, 8.8297), "Wyk auf Föhr": (54.6930, 8.5680),
    "Lübeck-Kücknitz": (53.9227, 10.8095), "Travemünde Strandbahnhof": (53.9606, 10.8714), "Bad Segeberg Kalkberg": (53.9367, 10.3111), "Lübeck Burgtor": (53.8753, 10.6905),
}
STRECKEN = [
    ("Kiel Hbf", "Lübeck Holstentor", "auto", None),
    ("Kiel Hbf", "Hamburg Hbf (Rand)", "auto", None),
    ("Kiel Hbf", "Hamburg Hbf (Rand)", "auto", "use_highways"),
    ("Flensburg ZOB", "Husum Bahnhof", "auto", None),
    ("Heide Marktplatz", "Neumünster Großflecken", "auto", None),
    ("Itzehoe Bahnhof", "Schleswig Dom", "auto", None),
    ("Travemünde Strandbahnhof", "Lübeck Burgtor", "auto", None),  # durch den Herrentunnel (Maut)
    ("Travemünde Strandbahnhof", "Lübeck Burgtor", "auto", "use_tolls"),  # außen herum über die A 1/A 226
    ("Niebüll Bahnhof", "Wyk auf Föhr", "auto", "use_ferry"),
    ("Kiel Hbf", "Puttgarden Fähre", "auto", None),
    ("Rendsburg Schiffbrücke", "Eckernförde Hafen", "bicycle", None),
    ("Kiel Hbf", "Plön Schloss", "bicycle", "use_roads"),
    ("Travemünde Strandbahnhof", "Lübeck Holstentor", "bicycle", None),
    ("Bad Segeberg Kalkberg", "Neumünster Großflecken", "pedestrian", None),
    ("Schleswig Dom", "Flensburg ZOB", "pedestrian", "step_penalty"),
]
NAMEN = {"auto": "Auto", "bicycle": "Rad", "pedestrian": "Gehen"}
MEIDEN = {"use_highways": "Autobahnen", "use_tolls": "Maut", "use_ferry": "Fähren", "use_roads": "Hauptstraßen", "step_penalty": "Treppen"}

def dauer(s):
    m = max(1, round(s / 60)); return f"{m} Min." if m < 60 else f"{m // 60} Std." + (f" {m % 60} Min." if m % 60 else "")

a = Actor(sys.argv[1] if len(sys.argv) > 1 else "daten/routing/valhalla.json")
print("| # | Von → Nach | Mittel | Meiden | Länge | Zeit | Hinweise | Rechenzeit |\n|---|---|---|---|---|---|---|---|")
for i, (v, n, c, m) in enumerate(STRECKEN, 1):
    opt = {m: (600.0 if m == "step_penalty" else 0.0)} if m else {}
    q = {"locations": [dict(zip(("lat", "lon"), ORTE[v])), dict(zip(("lat", "lon"), ORTE[n]))], "costing": c, "costing_options": {c: opt}}
    t = time.time(); s = json.loads(a.route(json.dumps(q)))["trip"]["summary"]; ms = (time.time() - t) * 1000
    h = ", ".join(x for x, k in (("Maut", "has_toll"), ("Fähre", "has_ferry"), ("Autobahn", "has_highway")) if s.get(k)) or "–"
    print(f"| {i} | {v} → {n} | {NAMEN[c]} | {MEIDEN.get(m, '–')} | {s['length']:.1f} km | {dauer(s['time'])} | {h} | {ms:.0f} ms |")
