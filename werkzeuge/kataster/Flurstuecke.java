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

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * ALKIS-Flurstücke (flurstuecke_laden.py, EPSG:25832) → GeoJSON in WGS84 für den Katasterplan (75b35de4).
 * Eigenschaften nur „nummer“ (Zähler/Nenner, wie das Label) und „flur“ (Land+Gemarkung+Flur aus dem Kennzeichen),
 * keine Personen- oder Eigentumsangaben (es gibt keine in der Quelle). Koordinaten auf 6 Nachkommastellen (≈ 10 cm).
 * Aufruf: java Flurstuecke.java daten/alkis-sh-flurstuecke.tsv.gz daten/kataster/flurstuecke.geojson
 */
public class Flurstuecke {
    public static void main(String[] a) throws IOException {
        long n = 0, fehler = 0;
        try (BufferedReader ein = new BufferedReader(new InputStreamReader(new GZIPInputStream(new FileInputStream(a[0]), 1 << 16), StandardCharsets.UTF_8));
             Writer aus = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(a[1]), StandardCharsets.UTF_8), 1 << 20)) {
            aus.write("{\"type\":\"FeatureCollection\",\"features\":[\n");
            String z;
            while ((z = ein.readLine()) != null) {
                String[] t = z.split("\t", 3);
                if (t.length < 3 || t[2].isEmpty()) { fehler++; continue; }
                StringBuilder g = new StringBuilder("[");
                boolean ok = true;
                for (String ring : t[2].split(";")) {
                    String[] w = ring.trim().split(" ");
                    if (w.length < 8 || w.length % 2 != 0) { ok = false; break; }
                    if (g.length() > 1) g.append(',');
                    g.append('[');
                    for (int i = 0; i < w.length; i += 2) {
                        double[] p = geo(Double.parseDouble(w[i]), Double.parseDouble(w[i + 1]));
                        if (i > 0) g.append(',');
                        g.append(String.format(Locale.ROOT, "[%.6f,%.6f]", p[1], p[0]));
                    }
                    g.append(']');
                }
                if (!ok) { fehler++; continue; }
                g.append(']');
                String kz = t[0];
                String flur = kz.length() >= 9 ? kz.substring(0, 9) : kz;
                aus.write((n == 0 ? "" : ",\n") + "{\"type\":\"Feature\",\"properties\":{\"nummer\":\"" + t[1].replace("\"", "")
                    + "\",\"flur\":\"" + flur + "\"},\"geometry\":{\"type\":\"Polygon\",\"coordinates\":" + g + "}}");
                n++;
            }
            aus.write("\n]}\n");
        }
        System.err.println(n + " Flurstücke, " + fehler + " übersprungen");
    }

    // UTM32 → WGS84 (Krüger, wie Tiefen.java und Utm.kt)
    static final double A = 6378137.0, F = 1 / 298.257223563, K0 = 0.9996, N = F / (2 - F);
    static final double AG = A / (1 + N) * (1 + N * N / 4 + N * N * N * N / 64);
    static final double[] BETA = {N / 2 - 2 * N * N / 3 + 37 * N * N * N / 96, N * N / 48 + N * N * N / 15, 17 * N * N * N / 480};
    static final double[] DELTA = {2 * N - 2 * N * N / 3 - 2 * N * N * N, 7 * N * N / 3 - 8 * N * N * N / 5, 56 * N * N * N / 15};

    static double[] geo(double ost, double nord) {
        double xi = nord / (K0 * AG), eta = (ost - 500000) / (K0 * AG);
        double xi2 = xi, eta2 = eta;
        for (int j = 1; j <= 3; j++) {
            xi2 -= BETA[j - 1] * Math.sin(2 * j * xi) * Math.cosh(2 * j * eta);
            eta2 -= BETA[j - 1] * Math.cos(2 * j * xi) * Math.sinh(2 * j * eta);
        }
        double chi = Math.asin(Math.sin(xi2) / Math.cosh(eta2));
        double phi = chi;
        for (int j = 1; j <= 3; j++) phi += DELTA[j - 1] * Math.sin(2 * j * chi);
        return new double[]{Math.toDegrees(phi), 9 + Math.toDegrees(Math.atan(Math.sinh(eta2) / Math.cos(xi2)))};
    }
}
