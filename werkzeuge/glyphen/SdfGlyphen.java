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

import java.awt.Font;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Eigener SDF-Glyphen-Erzeuger für MapLibre (statt fremdem font-maker; Olaf/Michelle 26.10.): liest eine TTF/OTF,
 * schreibt je Bereich {start}-{ende}.pbf im Glyphs-Protobuf. Konventionen wie die Noto-Glyphen in den Assets:
 * Schriftgröße 24 px, Rand 3 px, Radius 8, Schwelle 0,25 (Kante = 191), top = Oberkante − 25.
 * Abstand per exakter euklidischer Distanztransformation (Felzenszwalb) auf 4-fach überabgetastetem Raster.
 * Aufruf: java SdfGlyphen.java schrift.ttf "Stapelname" ausgabeordner
 */
public class SdfGlyphen {
    static final int GROESSE = 24, RAND = 3, UEBER = 4;
    static final double RADIUS = 8, SCHWELLE = 0.25;
    static final int[][] BEREICHE = {{0, 255}, {256, 511}, {7680, 7935}, {8192, 8447}};

    public static void main(String[] a) throws Exception {
        Font font = Font.createFont(Font.TRUETYPE_FONT, new File(a[0])).deriveFont((float) GROESSE);
        String stapel = a[1];
        File aus = new File(a[2], stapel);
        aus.mkdirs();
        FontRenderContext frc = new FontRenderContext(new AffineTransform(), true, true);
        for (int[] b : BEREICHE) {
            ByteArrayOutputStream glyphen = new ByteArrayOutputStream();
            int anzahl = 0;
            for (int cp = b[0]; cp <= b[1]; cp++) {
                if (!font.canDisplay(cp)) continue;
                byte[] g = glyph(font, frc, cp);
                if (g == null) continue;
                feld(glyphen, 3, g);
                anzahl++;
            }
            ByteArrayOutputStream fs = new ByteArrayOutputStream();
            feld(fs, 1, stapel.getBytes(StandardCharsets.UTF_8));
            feld(fs, 2, (b[0] + "-" + b[1]).getBytes(StandardCharsets.UTF_8));
            fs.write(glyphen.toByteArray());
            ByteArrayOutputStream ganz = new ByteArrayOutputStream();
            feld(ganz, 1, fs.toByteArray());
            try (FileOutputStream o = new FileOutputStream(new File(aus, b[0] + "-" + b[1] + ".pbf"))) { o.write(ganz.toByteArray()); }
            System.err.println(stapel + " " + b[0] + "-" + b[1] + ": " + anzahl + " Glyphen");
        }
    }

    static byte[] glyph(Font font, FontRenderContext frc, int cp) {
        GlyphVector gv = font.createGlyphVector(frc, new String(Character.toChars(cp)));
        Shape umriss = gv.getGlyphOutline(0);
        Rectangle2D r = umriss.getBounds2D();
        int vorschub = (int) Math.round(gv.getGlyphMetrics(0).getAdvanceX());
        ByteArrayOutputStream g = new ByteArrayOutputStream();
        if (r.isEmpty()) { // Leerzeichen und Ähnliches: nur Maße
            zahl(g, 1, cp); zahl(g, 3, 0); zahl(g, 4, 0); zick(g, 5, 0); zick(g, 6, -25); zahl(g, 7, vorschub);
            return g.toByteArray();
        }
        int links = (int) Math.floor(r.getMinX()), oben = (int) Math.floor(r.getMinY());
        int w = (int) Math.ceil(r.getMaxX()) - links, h = (int) Math.ceil(r.getMaxY()) - oben;
        int bw = w + 2 * RAND, bh = h + 2 * RAND;
        // Überabgetastet rastern
        int sw = bw * UEBER, sh = bh * UEBER;
        BufferedImage bild = new BufferedImage(sw, sh, BufferedImage.TYPE_BYTE_GRAY);
        java.awt.Graphics2D gr = bild.createGraphics();
        gr.setColor(java.awt.Color.WHITE);
        gr.scale(UEBER, UEBER);
        gr.translate(RAND - links, RAND - oben);
        gr.fill(umriss);
        gr.dispose();
        boolean[] innen = new boolean[sw * sh];
        for (int y = 0; y < sh; y++) for (int x = 0; x < sw; x++) innen[y * sw + x] = (bild.getRaster().getSample(x, y, 0) & 0xff) >= 128;
        double[] zuInnen = edt(innen, sw, sh, true), zuAussen = edt(innen, sw, sh, false);
        byte[] karte = new byte[bw * bh];
        for (int y = 0; y < bh; y++) for (int x = 0; x < bw; x++) {
            int sx = x * UEBER + UEBER / 2, sy = y * UEBER + UEBER / 2;
            int i = sy * sw + sx;
            // Abstand zur Kante in Ausgabepixeln: außen positiv, innen negativ
            double d = innen[i] ? -(Math.sqrt(zuAussen[i]) - 0.5) / UEBER : (Math.sqrt(zuInnen[i]) - 0.5) / UEBER;
            double v = 255 - 255 * (d / RADIUS + SCHWELLE);
            karte[y * bw + x] = (byte) Math.max(0, Math.min(255, (int) Math.round(v)));
        }
        zahl(g, 1, cp);
        feld(g, 2, karte);
        zahl(g, 3, w); zahl(g, 4, h);
        zick(g, 5, links);
        zick(g, 6, -oben - 25); // Oberkante über der Grundlinie minus 25 wie in den Noto-Glyphen
        zahl(g, 7, vorschub);
        return g.toByteArray();
    }

    /** Quadrierte Abstände jedes Punkts zum nächsten Punkt mit innen == ziel (Felzenszwalb/Huttenlocher). */
    static double[] edt(boolean[] innen, int w, int h, boolean ziel) {
        double unendlich = 1e20;
        double[] f = new double[w * h];
        for (int i = 0; i < f.length; i++) f[i] = innen[i] == ziel ? 0 : unendlich;
        double[] zeile = new double[Math.max(w, h)], erg = new double[Math.max(w, h)];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) zeile[y] = f[y * w + x];
            edt1(zeile, h, erg);
            for (int y = 0; y < h; y++) f[y * w + x] = erg[y];
        }
        for (int y = 0; y < h; y++) {
            System.arraycopy(f, y * w, zeile, 0, w);
            edt1(zeile, w, erg);
            System.arraycopy(erg, 0, f, y * w, w);
        }
        return f;
    }

    static void edt1(double[] f, int n, double[] d) {
        int[] v = new int[n];
        double[] z = new double[n + 1];
        int k = 0;
        v[0] = 0; z[0] = Double.NEGATIVE_INFINITY; z[1] = Double.POSITIVE_INFINITY;
        for (int q = 1; q < n; q++) {
            double s;
            while (true) {
                s = ((f[q] + (double) q * q) - (f[v[k]] + (double) v[k] * v[k])) / (2.0 * q - 2.0 * v[k]);
                if (s <= z[k]) { k--; if (k < 0) { k = 0; break; } } else break;
            }
            k++; v[k] = q; z[k] = s; z[k + 1] = Double.POSITIVE_INFINITY;
        }
        k = 0;
        for (int q = 0; q < n; q++) {
            while (z[k + 1] < q) k++;
            d[q] = (double) (q - v[k]) * (q - v[k]) + f[v[k]];
        }
    }

    // Protobuf
    static void varint(ByteArrayOutputStream o, long v) { while ((v & ~0x7FL) != 0) { o.write((int) ((v & 0x7F) | 0x80)); v >>>= 7; } o.write((int) v); }
    static void zahl(ByteArrayOutputStream o, int feld, long v) { varint(o, (long) feld << 3); varint(o, v); }
    static void zick(ByteArrayOutputStream o, int feld, int v) { zahl(o, feld, (v << 1) ^ (v >> 31)); }
    static void feld(ByteArrayOutputStream o, int feld, byte[] b) { varint(o, ((long) feld << 3) | 2); varint(o, b.length); o.write(b, 0, b.length); }
}
