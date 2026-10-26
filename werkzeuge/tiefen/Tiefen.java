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
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Tiefen für die Seekarten (69d8fe79): BSH-DGM 50 m (GeoTIFF, Float32, UTM32) und EMODnet DTM 2024 (NetCDF classic,
 * WGS84) → ein Raster 100 m in UTM32 (BSH hat Vorrang, EMODnet füllt Lücken) → GeoJSON in WGS84:
 * tiefenlinien (LineString, tiefe), tiefenzonen (Polygon „mindestens so tief“ mit Löchern, ab), lotungen (Punkt, tiefe).
 * Eigener TIFF-, NetCDF-, Konturen- und UTM-Code, keine Fremdbibliothek. Nicht zur Navigation.
 * Aufruf: java -Xmx4g Tiefen.java <bsh-ostsee.tif> <bsh-nordsee.tiff> <emodnet.nc> <ausgabeordner>
 */
public class Tiefen {
    // Zielraster UTM32 (EPSG:25832): SH mit Nord- und Ostsee davor
    static final double X0 = 360000, X1 = 700000, Y0 = 5880000, Y1 = 6160000, ZELLE = 100;
    static final int NX = (int) ((X1 - X0) / ZELLE), NY = (int) ((Y1 - Y0) / ZELLE);
    // 0 m = Küstenlinie (auch für die historischen Stile: Uferstaffel 0/2/5/10, Olaf 26.10.)
    static final double[] LINIEN = {0, 2, 5, 10, 15, 20, 30, 40, 50};
    // ab 0 minus ab 2 = Flachs und Sandbänke (punktiert)
    static final double[] ZONEN = {0, 2, 5, 10, 20, 30, 50};
    // Trockenfallend (Watt, INT 1 grün): bis 3 m über dem Seekartennull, nur wo das BSH-Nordseeraster misst (Michelle 26.10.)
    static final double TROCKEN = -3;
    /**
     * Das BSH-DGM der Nordsee bezieht sich auf NHN, Seekarten auf LAT (Seekartennull); LAT liegt an der
     * schleswig-holsteinischen Westküste rund 1,5–2,0 m unter NHN. Ein fester Mittelwert reicht für „nicht zur
     * Navigation“; ohne ihn lag das halbe Watt in der blauen 0–2-m-Zone. EMODnet ist schon auf LAT bezogen, die
     * Ostsee hat kaum Tide.
     */
    static final double LAT_NORDSEE = 1.8;
    static final float FEHLT = Float.NaN;
    /** Zellen aus dem BSH-Nordseeraster (nur dort gibt es Watt). */
    static boolean[] nordsee = new boolean[NX * NY];

    public static void main(String[] a) throws Exception {
        float[] tiefe = new float[NX * NY];
        Arrays.fill(tiefe, FEHLT);
        int bsh = 0;
        for (int i = 0; i < 2; i++) bsh += tiffEinlesen(Path.of(a[i]), tiefe, i == 1);
        int emod = netcdfFuellen(Path.of(a[2]), tiefe);
        System.err.printf("Raster %dx%d: BSH %d Zellen, EMODnet %d Zellen%n", NX, NY, bsh, emod);
        Path aus = Path.of(a[3]);
        Files.createDirectories(aus);
        linien(tiefe, aus.resolve("tiefenlinien.geojson"));
        zonen(tiefe, aus.resolve("tiefenzonen.geojson"));
        lotungen(tiefe, aus.resolve("lotungen.geojson"));
    }

    // ---------- GeoTIFF (unkomprimiert, Float32, Streifen) ----------
    static int tiffEinlesen(Path p, float[] tiefe, boolean nordseeRaster) throws IOException {
        try (FileChannel ch = FileChannel.open(p)) {
            MappedByteBuffer b = ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size());
            b.order(b.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            int ifd = b.getInt(4);
            int n = b.getShort(ifd) & 0xffff;
            int w = 0, h = 0, rps = 0;
            long[] offs = null;
            double sx = 0, sy = 0, tx = 0, ty = 0;
            for (int i = 0; i < n; i++) {
                int e = ifd + 2 + i * 12;
                int tag = b.getShort(e) & 0xffff, typ = b.getShort(e + 2) & 0xffff, anz = b.getInt(e + 4);
                switch (tag) {
                    case 256 -> w = wert(b, e, typ);
                    case 257 -> h = wert(b, e, typ);
                    case 278 -> rps = wert(b, e, typ);
                    case 273 -> offs = feld(b, e, typ, anz);
                    case 33550 -> { int o = b.getInt(e + 8); sx = b.getDouble(o); sy = b.getDouble(o + 8); }
                    case 33922 -> { int o = b.getInt(e + 8); tx = b.getDouble(o + 24); ty = b.getDouble(o + 32); }
                    default -> { }
                }
            }
            if (rps == 0) rps = h;
            int gesetzt = 0;
            for (int zy = 0; zy < NY; zy++) {
                double y = Y0 + (zy + 0.5) * ZELLE;
                int r = (int) ((ty - y) / sy);
                if (r < 0 || r >= h) continue;
                long zeile = offs[r / rps] + (long) (r % rps) * w * 4;
                for (int zx = 0; zx < NX; zx++) {
                    double x = X0 + (zx + 0.5) * ZELLE;
                    int c = (int) ((x - tx) / sx);
                    if (c < 0 || c >= w) continue;
                    float v = b.getFloat((int) (zeile + (long) c * 4));
                    // NoData; genau 0 steht im BSH-Raster für „nicht vermessen“ (Land und Gewässer außerhalb der deutschen
                    // Zuständigkeit, z. B. dänische Ostsee) – dort entscheidet EMODnet
                    if (Float.isNaN(v) || v < -1000 || v > 1000 || v == 0f) continue;
                    // Höhe → Tiefe unter LAT (positiv unter dem Seekartennull)
                    tiefe[zy * NX + zx] = nordseeRaster ? (float) (-v - LAT_NORDSEE) : -v;
                    if (nordseeRaster) nordsee[zy * NX + zx] = true;
                    gesetzt++;
                }
            }
            return gesetzt;
        }
    }

    static int wert(ByteBuffer b, int e, int typ) { return typ == 3 ? b.getShort(e + 8) & 0xffff : b.getInt(e + 8); }

    static long[] feld(ByteBuffer b, int e, int typ, int anz) {
        int groesse = typ == 3 ? 2 : 4;
        int o = anz * groesse <= 4 ? e + 8 : b.getInt(e + 8);
        long[] r = new long[anz];
        for (int i = 0; i < anz; i++) r[i] = typ == 3 ? b.getShort(o + i * 2) & 0xffff : b.getInt(o + i * 4) & 0xffffffffL;
        return r;
    }

    // ---------- NetCDF classic (CDF-1/2) ----------
    static int netcdfFuellen(Path p, float[] tiefe) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(p)).order(ByteOrder.BIG_ENDIAN);
        int version = b.get(3);
        b.position(4);
        b.getInt(); // numrecs
        List<String> dimName = new ArrayList<>(); List<Integer> dimLen = new ArrayList<>();
        if (b.getInt() == 0x0A) { int nd = b.getInt(); for (int i = 0; i < nd; i++) { dimName.add(name(b)); dimLen.add(b.getInt()); } } else b.getInt();
        attribute(b);
        Map<String, long[]> var = new HashMap<>(); // name -> {typ, begin, dim0, dim1}
        if (b.getInt() == 0x0B) {
            int nv = b.getInt();
            for (int i = 0; i < nv; i++) {
                String nm = name(b);
                int nd = b.getInt();
                int[] dims = new int[nd];
                for (int k = 0; k < nd; k++) dims[k] = b.getInt();
                attribute(b);
                int typ = b.getInt();
                b.getInt(); // vsize
                long begin = version == 2 ? b.getLong() : b.getInt();
                var.put(nm, new long[]{typ, begin, dims.length > 0 ? dims[0] : -1, dims.length > 1 ? dims[1] : -1});
            }
        } else b.getInt();
        int nlat = dimLen.get(dimName.indexOf("latitude")), nlon = dimLen.get(dimName.indexOf("longitude"));
        double[] lat = doubles(b, var.get("latitude"), nlat), lon = doubles(b, var.get("longitude"), nlon);
        long[] el = var.get("elevation");
        int start = (int) el[1];
        double lat0 = lat[0], dlat = (lat[nlat - 1] - lat[0]) / (nlat - 1);
        double lon0 = lon[0], dlon = (lon[nlon - 1] - lon[0]) / (nlon - 1);
        int gesetzt = 0;
        for (int zy = 0; zy < NY; zy++) for (int zx = 0; zx < NX; zx++) {
            int i = zy * NX + zx;
            if (!Float.isNaN(tiefe[i])) continue;
            double[] g = geo(X0 + (zx + 0.5) * ZELLE, Y0 + (zy + 0.5) * ZELLE);
            int r = (int) Math.round((g[0] - lat0) / dlat), c = (int) Math.round((g[1] - lon0) / dlon);
            if (r < 0 || r >= nlat || c < 0 || c >= nlon) continue;
            float v = b.getFloat(start + (r * nlon + c) * 4);
            if (Float.isNaN(v) || v < -1000 || v > 10000) continue;
            tiefe[i] = -v;
            gesetzt++;
        }
        return gesetzt;
    }

    static String name(ByteBuffer b) { int n = b.getInt(); byte[] s = new byte[n]; b.get(s); b.position(b.position() + ((4 - n % 4) % 4)); return new String(s, StandardCharsets.UTF_8); }

    static void attribute(ByteBuffer b) {
        int kennung = b.getInt(), n = b.getInt();
        if (kennung != 0x0C) return;
        for (int i = 0; i < n; i++) {
            name(b);
            int typ = b.getInt(), anz = b.getInt();
            int groesse = switch (typ) { case 1, 2 -> 1; case 3 -> 2; case 4, 5 -> 4; default -> 8; };
            int len = anz * groesse;
            b.position(b.position() + len + ((4 - len % 4) % 4));
        }
    }

    static double[] doubles(ByteBuffer b, long[] v, int n) {
        double[] r = new double[n];
        for (int i = 0; i < n; i++) r[i] = v[0] == 6 ? b.getDouble((int) v[1] + i * 8) : b.getFloat((int) v[1] + i * 4);
        return r;
    }

    // ---------- Konturen (Marching Squares) ----------
    static float w(float[] t, int x, int y) {
        // Rand und Lücken: „hoch über Wasser“, schließt alle Ringe – auch die Trockenfall-Zone (−3 m), für die −1 innen läge
        if (x < 0 || y < 0 || x >= NX || y >= NY) return -1e4f;
        float v = t[y * NX + x];
        return Float.isNaN(v) ? -1e4f : v;
    }

    /**
     * Segmente der Kontur [s]; die Fläche „tiefe ≥ s“ liegt jeweils RECHTS der Laufrichtung (Zellecken v0…v3 gegen den
     * Uhrzeigersinn, y nach Norden) – Außenringe laufen also im Uhrzeigersinn (Fläche < 0), Löcher dagegen.
     */
    static List<double[]> segmente(float[] t, double stufe, boolean gepolstert) {
        // 0 m nicht genau auf 0: Land steht in den BSH-Rastern als 0 und darf nicht als „mindestens 0 m tief“ gelten
        // Leicht neben die Schwelle: Rasterwerte auf genau 2,00/5,00 m legten den Schnittpunkt auf eine Zellecke,
        // mehrere Segmente begannen dort und überschrieben sich beim Verketten (offene Ringe)
        double s = (stufe == 0 ? 0.05 : stufe) + 0.000123;
        List<double[]> seg = new ArrayList<>();
        int a = gepolstert ? -1 : 0, ex = gepolstert ? NX : NX - 1, ey = gepolstert ? NY : NY - 1;
        for (int y = a; y < ey; y++) for (int x = a; x < ex; x++) {
            float v0 = w(t, x, y), v1 = w(t, x + 1, y), v2 = w(t, x + 1, y + 1), v3 = w(t, x, y + 1);
            int k = (v0 >= s ? 1 : 0) | (v1 >= s ? 2 : 0) | (v2 >= s ? 4 : 0) | (v3 >= s ? 8 : 0);
            if (k == 0 || k == 15) continue;
            double[] u = {x + f(v0, v1, s), y}, r = {x + 1, y + f(v1, v2, s)}, o = {x + f(v3, v2, s), y + 1}, l = {x, y + f(v0, v3, s)};
            switch (k) {
                case 1 -> seg.add(z(l, u)); case 2 -> seg.add(z(u, r)); case 3 -> seg.add(z(l, r));
                case 4 -> seg.add(z(r, o)); case 5 -> { seg.add(z(l, o)); seg.add(z(r, u)); }
                case 6 -> seg.add(z(u, o)); case 7 -> seg.add(z(l, o));
                case 8 -> seg.add(z(o, l)); case 9 -> seg.add(z(o, u)); case 10 -> { seg.add(z(u, l)); seg.add(z(o, r)); }
                case 11 -> seg.add(z(o, r)); case 12 -> seg.add(z(r, l)); case 13 -> seg.add(z(r, u)); case 14 -> seg.add(z(u, l));
                default -> { }
            }
        }
        return seg;
    }

    static double f(float a, float b, double s) { return a == b ? 0.5 : Math.max(0, Math.min(1, (s - a) / (b - a))); }
    static double[] z(double[] p, double[] q) { return new double[]{p[0], p[1], q[0], q[1]}; }

    /** Segmente zu Linienzügen verketten (Endpunkt = Anfangspunkt des nächsten). */
    static List<List<double[]>> verketten(List<double[]> seg) {
        Map<Punkt, double[]> abAnfang = new HashMap<>();
        int doppelt = 0, ohneNachfolger = 0;
        for (double[] s : seg) if (abAnfang.put(schluessel(s[0], s[1]), s) != null) doppelt++;
        for (double[] s : seg) if (!abAnfang.containsKey(schluessel(s[2], s[3]))) ohneNachfolger++;
        if (doppelt + ohneNachfolger > 0) System.err.println("  verketten: " + seg.size() + " Segmente, doppelte Anfänge " + doppelt + ", ohne Nachfolger " + ohneNachfolger);
        Set<double[]> benutzt = Collections.newSetFromMap(new IdentityHashMap<>());
        List<List<double[]>> zuege = new ArrayList<>();
        for (double[] s : seg) {
            if (benutzt.contains(s)) continue;
            // rückwärts bis zum Anfang (offene Linien) – über eine Endpunkt-Tabelle
            List<double[]> zug = new ArrayList<>();
            double[] akt = s;
            while (akt != null && !benutzt.contains(akt)) {
                benutzt.add(akt);
                if (zug.isEmpty()) zug.add(new double[]{akt[0], akt[1]});
                zug.add(new double[]{akt[2], akt[3]});
                akt = abAnfang.get(schluessel(akt[2], akt[3]));
            }
            zuege.add(zug);
            if (DIAG && !gleich(zug.get(0), zug.get(zug.size() - 1)) && diagnosen++ < 3) {
                double[] e = zug.get(zug.size() - 1), b0 = zug.get(0);
                double[] nf = abAnfang.get(schluessel(e[0], e[1]));
                System.err.printf("  offen: Länge %d, Anfang %.4f/%.4f Ende %.4f/%.4f, Nachfolger %s benutzt=%s%n", zug.size(), b0[0], b0[1], e[0], e[1],
                    nf == null ? "keiner" : String.format("%.4f/%.4f→%.4f/%.4f", nf[0], nf[1], nf[2], nf[3]), nf != null && benutzt.contains(nf));
            }
        }
        return zuege;
    }

    static boolean DIAG = false;
    static int diagnosen = 0;

    /**
     * Exakte Koordinaten als Schlüssel: beide Nachbarzellen rechnen den Schnittpunkt bitgleich. Gerundet (0,001)
     * fielen Anfang und Ende winziger Segmente an Zellecken zusammen, die Kette lief in sich selbst und brach ab.
     */
    record Punkt(double x, double y) { }

    static Punkt schluessel(double x, double y) { return new Punkt(x, y); }

    // ---------- Ausgaben ----------
    static void linien(float[] t, Path datei) throws IOException {
        try (Writer o = Files.newBufferedWriter(datei)) {
            o.write("{\"type\":\"FeatureCollection\",\"features\":[\n");
            boolean erst = true; int n = 0;
            for (double s : LINIEN) {
                for (List<double[]> zug : verketten(segmente(t, s, false))) {
                    List<double[]> d = vereinfachen(zug, 0.3);
                    if (d.size() < 2 || laenge(d) < 5) continue; // < 500 m weglassen
                    o.write((erst ? "" : ",\n") + "{\"type\":\"Feature\",\"properties\":{\"tiefe\":" + (int) s + "},\"geometry\":{\"type\":\"LineString\",\"coordinates\":" + koords(d) + "}}");
                    erst = false; n++;
                }
            }
            o.write("\n]}\n");
            System.err.println(datei.getFileName() + ": " + n + " Linien");
        }
    }

    static void zonen(float[] t, Path datei) throws IOException {
        try (Writer o = Files.newBufferedWriter(datei)) {
            o.write("{\"type\":\"FeatureCollection\",\"features\":[\n");
            boolean erst = true; int n = 0;
            double[] stufen = new double[ZONEN.length + 1];
            stufen[0] = TROCKEN;
            System.arraycopy(ZONEN, 0, stufen, 1, ZONEN.length);
            // Trockenfall-Zone nur im Nordseeraster: anderswo stünde niedriges Land (EMODnet-Höhen) darin
            float[] watt = t.clone();
            for (int i = 0; i < watt.length; i++) if (!nordsee[i]) watt[i] = FEHLT;
            for (double s : stufen) {
                List<List<double[]>> aussen = new ArrayList<>(), loecher = new ArrayList<>();
                List<List<double[]>> ketten = verketten(segmente(s < 0 ? watt : t, s, true));
                long offen = ketten.stream().filter(k -> !gleich(k.get(0), k.get(k.size() - 1))).count();
                if (offen > 0) System.err.println("Zone " + s + ": " + offen + " offene Ketten von " + ketten.size());
                for (List<double[]> ring : ketten) {
                    List<double[]> d = vereinfachen(ring, 0.3);
                    if (d.size() < 4) continue;
                    double f = flaeche(d);
                    if (Math.abs(f) < 4) continue; // < 4 Zellen = 4 ha
                    if (!gleich(d.get(0), d.get(d.size() - 1))) d.add(d.get(0));
                    // im Uhrzeigersinn = außen; für GeoJSON (RFC 7946) umdrehen: außen gegen, Löcher im Uhrzeigersinn
                    Collections.reverse(d);
                    (f < 0 ? aussen : loecher).add(d);
                }
                // Löcher dem kleinsten umgebenden Außenring zuordnen
                Map<List<double[]>, List<List<double[]>>> zu = new IdentityHashMap<>();
                for (List<double[]> a : aussen) zu.put(a, new ArrayList<>());
                aussen.sort(Comparator.comparingDouble(r -> Math.abs(flaeche(r))));
                for (List<double[]> l : loecher) for (List<double[]> a : aussen) if (enthaelt(a, l.get(0))) { zu.get(a).add(l); break; }
                for (List<double[]> a : aussen) {
                    StringBuilder g = new StringBuilder("[" + koords(a));
                    for (List<double[]> l : zu.get(a)) g.append(",").append(koords(l));
                    g.append("]");
                    o.write((erst ? "" : ",\n") + "{\"type\":\"Feature\",\"properties\":{\"ab\":" + (int) s + "},\"geometry\":{\"type\":\"Polygon\",\"coordinates\":" + g + "}}");
                    erst = false; n++;
                }
            }
            o.write("\n]}\n");
            System.err.println(datei.getFileName() + ": " + n + " Flächen");
        }
    }

    static void lotungen(float[] t, Path datei) throws IOException {
        try (Writer o = Files.newBufferedWriter(datei)) {
            o.write("{\"type\":\"FeatureCollection\",\"features\":[\n");
            boolean erst = true; int n = 0;
            int schritt = 15; // alle 1,5 km, versetzt
            for (int y = 0; y < NY; y += schritt) for (int x = (y / schritt % 2) * schritt / 2; x < NX; x += schritt) {
                float v = t[y * NX + x];
                if (Float.isNaN(v) || v < 0.5f) continue;
                double[] g = geo(X0 + (x + 0.5) * ZELLE, Y0 + (y + 0.5) * ZELLE);
                o.write((erst ? "" : ",\n") + String.format(Locale.ROOT, "{\"type\":\"Feature\",\"properties\":{\"tiefe\":%.1f},\"geometry\":{\"type\":\"Point\",\"coordinates\":[%.5f,%.5f]}}", v, g[1], g[0]));
                erst = false; n++;
            }
            o.write("\n]}\n");
            System.err.println(datei.getFileName() + ": " + n + " Lotungen");
        }
    }

    static String koords(List<double[]> zug) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < zug.size(); i++) {
            double[] g = geo(X0 + zug.get(i)[0] * ZELLE + ZELLE / 2, Y0 + zug.get(i)[1] * ZELLE + ZELLE / 2);
            if (i > 0) s.append(',');
            s.append(String.format(Locale.ROOT, "[%.5f,%.5f]", g[1], g[0]));
        }
        return s.append(']').toString();
    }

    static boolean gleich(double[] a, double[] b) { return a[0] == b[0] && a[1] == b[1]; }

    static double flaeche(List<double[]> r) {
        double f = 0;
        for (int i = 0; i < r.size() - 1; i++) f += r.get(i)[0] * r.get(i + 1)[1] - r.get(i + 1)[0] * r.get(i)[1];
        return f / 2;
    }

    static double laenge(List<double[]> r) {
        double l = 0;
        for (int i = 1; i < r.size(); i++) l += Math.hypot(r.get(i)[0] - r.get(i - 1)[0], r.get(i)[1] - r.get(i - 1)[1]);
        return l;
    }

    static boolean enthaelt(List<double[]> ring, double[] p) {
        boolean drin = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double[] a = ring.get(i), b = ring.get(j);
            if ((a[1] > p[1]) != (b[1] > p[1]) && p[0] < (b[0] - a[0]) * (p[1] - a[1]) / (b[1] - a[1]) + a[0]) drin = !drin;
        }
        return drin;
    }

    /** Douglas-Peucker in Zelleneinheiten. */
    static List<double[]> vereinfachen(List<double[]> p, double toleranz) {
        if (p.size() < 3) return new ArrayList<>(p);
        boolean[] behalten = new boolean[p.size()];
        behalten[0] = behalten[p.size() - 1] = true;
        Deque<int[]> stapel = new ArrayDeque<>();
        stapel.push(new int[]{0, p.size() - 1});
        while (!stapel.isEmpty()) {
            int[] ab = stapel.pop();
            double max = 0; int idx = -1;
            double[] a = p.get(ab[0]), b = p.get(ab[1]);
            for (int i = ab[0] + 1; i < ab[1]; i++) {
                double d = abstand(p.get(i), a, b);
                if (d > max) { max = d; idx = i; }
            }
            if (max > toleranz) { behalten[idx] = true; stapel.push(new int[]{ab[0], idx}); stapel.push(new int[]{idx, ab[1]}); }
        }
        List<double[]> r = new ArrayList<>();
        for (int i = 0; i < p.size(); i++) if (behalten[i]) r.add(p.get(i));
        return r;
    }

    static double abstand(double[] p, double[] a, double[] b) {
        double dx = b[0] - a[0], dy = b[1] - a[1];
        double l = dx * dx + dy * dy;
        if (l == 0) return Math.hypot(p[0] - a[0], p[1] - a[1]);
        double t = Math.max(0, Math.min(1, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / l));
        return Math.hypot(p[0] - a[0] - t * dx, p[1] - a[1] - t * dy);
    }

    // ---------- UTM32 → WGS84 (Krüger, wie Utm.kt in der App) ----------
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
