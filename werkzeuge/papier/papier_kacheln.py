#!/usr/bin/env python3
# Copyright 2026, LiSoftware – GPLv3
"""
Erzeugt die Papierstruktur als nahtlose, durchsichtige PNG-Kacheln für MapLibre-Rasterquellen (0.1.41).
Michelles Kostenmatrix 0.1.40: das Compose-Overlay (MULTIPLY je Bild) kostete ≈ 20 Punkte zu später Bilder;
als Rasterlage zeichnet MapLibre sie im selben GL-Durchgang. Nur Sprenkel, Fasern, kleine Wolken – keine großen
Flecken (Olaf 26.10.). Aufruf: python3 -I papier_kacheln.py <assets/papier>
"""
import random
import sys
from PIL import Image, ImageDraw, ImageFilter

N = 512


def kachel(saat, dichte_sprenkel, fasern):
    zufall = random.Random(saat)
    bild = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    wolken = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    w = ImageDraw.Draw(wolken)
    for _ in range(14):  # kleine weiche Wolken, abwechselnd dunkel/hell, nahtlos
        x, y, r = zufall.random() * N, zufall.random() * N, 10 + zufall.random() * 18
        farbe = (96, 66, 26, 14) if zufall.random() < 0.5 else (255, 252, 240, 16)
        for dx in (-N, 0, N):
            for dy in (-N, 0, N):
                w.ellipse((x + dx - r, y + dy - r, x + dx + r, y + dy + r), fill=farbe)
    bild = Image.alpha_composite(bild, wolken.filter(ImageFilter.GaussianBlur(9)))
    d = ImageDraw.Draw(bild)
    for _ in range(dichte_sprenkel):
        x, y, r = zufall.random() * N, zufall.random() * N, 0.5 + zufall.random() * 1.4
        farbe = (90, 58, 16, 34) if zufall.random() < 0.6 else (255, 255, 245, 30)
        for dx in (-N, 0, N):
            for dy in (-N, 0, N):
                d.ellipse((x + dx - r, y + dy - r, x + dx + r, y + dy + r), fill=farbe)
    for _ in range(fasern):
        x, y = zufall.random() * N, zufall.random() * N
        ex, ey = x + (zufall.random() - 0.5) * 40, y + (zufall.random() - 0.5) * 10
        for dx in (-N, 0, N):
            for dy in (-N, 0, N):
                d.line((x + dx, y + dy, ex + dx, ey + dy), fill=(74, 46, 14, 40), width=1)
    return bild


if __name__ == "__main__":
    ziel = sys.argv[1]
    kachel(1900, 2600, 110).save(f"{ziel}/fein.png", optimize=True)
    kachel(1829, 1400, 60).save(f"{ziel}/fein2.png", optimize=True)
