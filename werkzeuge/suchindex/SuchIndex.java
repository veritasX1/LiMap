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
import java.util.*;
import java.util.zip.Inflater;

/**
 * Liest einen OSM-PBF-Auszug (eigener Protobuf-Leser, keine Fremdbibliothek) und schreibt die Suchtreffer für
 * LiMaps Offline-Suche (3f4fa0a6) als TSV: art, name, zusatz, breite, laenge, details. details trägt für die
 * Ortskarte (c59661d7) ausgewählte Tags als schluessel=wert, getrennt durch \u001F.
 * Arten: ort (place), poi (amenity/shop/tourism/leisure/…), strasse (benannte highway-Wege), adresse
 * (addr:street + addr:housenumber an Knoten und Wegen). Wege bekommen die Lage ihres mittleren Knotens.
 * Aufruf: java SuchIndex.java auszug.osm.pbf treffer.tsv
 */
public class SuchIndex {
    // Reihenfolge = Vorrang der Art: Praxis mit tourism-Nebentag ist eine Praxis (Michelle: Zahnärzte als „Tourismus“)
    static final String[] POI_SCHLUESSEL = {"amenity", "healthcare", "shop", "office", "craft", "tourism", "historic",
            "leisure", "railway", "public_transport", "aeroway", "natural", "man_made", "sport"};

    // Alle Knoten (nach id sortiert im PBF): id, Breite/Länge in 1e-7 Grad
    static long[] knotenId = new long[1 << 22];
    static int[] knotenLat = new int[1 << 22];
    static int[] knotenLon = new int[1 << 22];
    static int knotenAnzahl = 0;
    static final List<Object[]> wege = new ArrayList<>(); // {Map tags, long mittlererKnoten}
    // Alle Wege (nach id sortiert im PBF): id und mittlerer Knoten, für Relationen (Kiel: Rathaus als Multipolygon)
    static long[] wegId = new long[1 << 20];
    static long[] wegMitte = new long[1 << 20];
    static int wegAnzahl = 0;
    static final List<Object[]> relationen = new ArrayList<>(); // {Map tags, long wegId}

    public static void main(String[] a) throws Exception {
        try (DataInputStream ein = new DataInputStream(new BufferedInputStream(new FileInputStream(a[0]), 1 << 20));
             PrintWriter aus = new PrintWriter(new BufferedWriter(new OutputStreamWriter(new FileOutputStream(a[1]), StandardCharsets.UTF_8), 1 << 20))) {
            int bloecke = 0;
            while (true) {
                int laenge;
                try { laenge = ein.readInt(); } catch (EOFException e) { break; }
                byte[] kopf = new byte[laenge];
                ein.readFully(kopf);
                String typ = null; int groesse = 0;
                Leser k = new Leser(kopf, 0, kopf.length);
                while (k.weiter()) {
                    int f = k.feld();
                    if (f == 1) typ = k.text(); else if (f == 3) groesse = (int) k.varint(); else k.ueberspringen();
                }
                byte[] blob = new byte[groesse];
                ein.readFully(blob);
                if (!"OSMData".equals(typ)) continue;
                block(entpacken(blob), aus);
                if (++bloecke % 200 == 0) System.err.println(bloecke + " Blöcke, " + knotenAnzahl + " Knoten");
            }
            for (Object[] w : wege) {
                @SuppressWarnings("unchecked") Map<String, String> t = (Map<String, String>) w[0];
                int i = Arrays.binarySearch(knotenId, 0, knotenAnzahl, (Long) w[1]);
                if (i < 0) continue;
                treffer(t, knotenLat[i], knotenLon[i], true, aus);
            }
            // Relationen an der Lage des mittleren Knotens ihres ersten äußeren Wegs
            for (Object[] r : relationen) {
                @SuppressWarnings("unchecked") Map<String, String> t = (Map<String, String>) r[0];
                int w = Arrays.binarySearch(wegId, 0, wegAnzahl, (Long) r[1]);
                if (w < 0) continue;
                int i = Arrays.binarySearch(knotenId, 0, knotenAnzahl, wegMitte[w]);
                if (i < 0) continue;
                treffer(t, knotenLat[i], knotenLon[i], true, aus);
            }
        }
        System.err.println("fertig: " + knotenAnzahl + " Knoten, " + wege.size() + " Wege und " + relationen.size() + " Relationen mit Suchtreffern");
    }

    static byte[] entpacken(byte[] blob) throws Exception {
        Leser b = new Leser(blob, 0, blob.length);
        byte[] roh = null, zlib = null; int rohGroesse = 0;
        while (b.weiter()) {
            int f = b.feld();
            if (f == 1) roh = b.bytes(); else if (f == 2) rohGroesse = (int) b.varint(); else if (f == 3) zlib = b.bytes(); else b.ueberspringen();
        }
        if (roh != null) return roh;
        Inflater inf = new Inflater();
        inf.setInput(zlib);
        byte[] ergebnis = new byte[rohGroesse];
        int n = 0;
        while (n < rohGroesse) n += inf.inflate(ergebnis, n, rohGroesse - n);
        inf.end();
        return ergebnis;
    }

    static void block(byte[] d, PrintWriter aus) {
        Leser b = new Leser(d, 0, d.length);
        List<String> texte = new ArrayList<>();
        List<int[]> gruppen = new ArrayList<>();
        long granularitaet = 100, latVersatz = 0, lonVersatz = 0;
        while (b.weiter()) {
            int f = b.feld();
            if (f == 1) {
                int[] g = b.abschnitt();
                Leser s = new Leser(d, g[0], g[1]);
                while (s.weiter()) { s.feld(); texte.add(s.text()); }
            } else if (f == 2) gruppen.add(b.abschnitt());
            else if (f == 17) granularitaet = b.varint();
            else if (f == 19) latVersatz = b.varint();
            else if (f == 20) lonVersatz = b.varint();
            else b.ueberspringen();
        }
        String[] tab = texte.toArray(new String[0]);
        for (int[] g : gruppen) {
            Leser p = new Leser(d, g[0], g[1]);
            while (p.weiter()) {
                int f = p.feld();
                if (f == 2) dicht(d, p.abschnitt(), tab, granularitaet, latVersatz, lonVersatz, aus);
                else if (f == 3) weg(d, p.abschnitt(), tab);
                else if (f == 4) relation(d, p.abschnitt(), tab);
                else if (f == 1) einzelknoten(d, p.abschnitt(), tab, granularitaet, latVersatz, lonVersatz, aus);
                else p.ueberspringen();
            }
        }
    }

    static void merke(long id, int lat, int lon) {
        if (knotenAnzahl == knotenId.length) {
            int neu = knotenId.length * 2;
            knotenId = Arrays.copyOf(knotenId, neu);
            knotenLat = Arrays.copyOf(knotenLat, neu);
            knotenLon = Arrays.copyOf(knotenLon, neu);
        }
        knotenId[knotenAnzahl] = id; knotenLat[knotenAnzahl] = lat; knotenLon[knotenAnzahl] = lon; knotenAnzahl++;
    }

    static int grad7(long wert, long gran, long versatz) { return (int) ((versatz + gran * wert) / 100); }

    static void dicht(byte[] d, int[] a, String[] tab, long gran, long latV, long lonV, PrintWriter aus) {
        long[] ids = null, lats = null, lons = null; int[] kv = null;
        Leser l = new Leser(d, a[0], a[1]);
        while (l.weiter()) {
            int f = l.feld();
            if (f == 1) ids = l.gepacktSint(); else if (f == 8) lats = l.gepacktSint(); else if (f == 9) lons = l.gepacktSint();
            else if (f == 10) kv = l.gepacktInt(); else l.ueberspringen();
        }
        if (ids == null) return;
        long id = 0, lat = 0, lon = 0; int k = 0;
        for (int i = 0; i < ids.length; i++) {
            id += ids[i]; lat += lats[i]; lon += lons[i];
            int la = grad7(lat, gran, latV), lo = grad7(lon, gran, lonV);
            merke(id, la, lo);
            Map<String, String> tags = null;
            if (kv != null) {
                while (k < kv.length && kv[k] != 0) {
                    if (tags == null) tags = new HashMap<>();
                    tags.put(tab[kv[k]], tab[kv[k + 1]]);
                    k += 2;
                }
                k++;
            }
            if (tags != null) treffer(tags, la, lo, false, aus);
        }
    }

    static void einzelknoten(byte[] d, int[] a, String[] tab, long gran, long latV, long lonV, PrintWriter aus) {
        long id = 0, lat = 0, lon = 0; int[] keys = null, vals = null;
        Leser l = new Leser(d, a[0], a[1]);
        while (l.weiter()) {
            int f = l.feld();
            if (f == 1) id = Leser.zickzack(l.varint()); else if (f == 2) keys = l.gepacktInt(); else if (f == 3) vals = l.gepacktInt();
            else if (f == 8) lat = Leser.zickzack(l.varint()); else if (f == 9) lon = Leser.zickzack(l.varint()); else l.ueberspringen();
        }
        int la = grad7(lat, gran, latV), lo = grad7(lon, gran, lonV);
        merke(id, la, lo);
        if (keys != null) {
            Map<String, String> tags = new HashMap<>();
            for (int i = 0; i < keys.length; i++) tags.put(tab[keys[i]], tab[vals[i]]);
            treffer(tags, la, lo, false, aus);
        }
    }

    static void weg(byte[] d, int[] a, String[] tab) {
        int[] keys = null, vals = null; long[] refs = null; long id = 0;
        Leser l = new Leser(d, a[0], a[1]);
        while (l.weiter()) {
            int f = l.feld();
            if (f == 1) id = l.varint();
            else if (f == 2) keys = l.gepacktInt(); else if (f == 3) vals = l.gepacktInt(); else if (f == 8) refs = l.gepacktSint(); else l.ueberspringen();
        }
        if (refs == null || refs.length == 0) return;
        {
            long r = 0;
            for (int i = 0; i <= refs.length / 2; i++) r += refs[i];
            if (wegAnzahl == wegId.length) { wegId = Arrays.copyOf(wegId, wegAnzahl * 2); wegMitte = Arrays.copyOf(wegMitte, wegAnzahl * 2); }
            wegId[wegAnzahl] = id; wegMitte[wegAnzahl] = r; wegAnzahl++;
        }
        if (keys == null) return;
        Map<String, String> tags = new HashMap<>();
        for (int i = 0; i < keys.length; i++) tags.put(tab[keys[i]], tab[vals[i]]);
        if (!relevant(tags, true)) return;
        long ref = 0, mitte = 0;
        for (int i = 0; i <= refs.length / 2; i++) { ref += refs[i]; }
        mitte = ref;
        wege.add(new Object[]{tags, mitte});
    }

    /** Relation (Multipolygon u. a.) mit Suchtags: merken mit ihrem ersten äußeren (sonst ersten) Weg. */
    static void relation(byte[] d, int[] a, String[] tab) {
        int[] keys = null, vals = null, rollen = null, typen = null; long[] mitglieder = null;
        Leser l = new Leser(d, a[0], a[1]);
        while (l.weiter()) {
            int f = l.feld();
            if (f == 2) keys = l.gepacktInt(); else if (f == 3) vals = l.gepacktInt();
            else if (f == 8) rollen = l.gepacktInt(); else if (f == 9) mitglieder = l.gepacktSint(); else if (f == 10) typen = l.gepacktInt();
            else l.ueberspringen();
        }
        if (keys == null || mitglieder == null || typen == null) return;
        Map<String, String> tags = new HashMap<>();
        for (int i = 0; i < keys.length; i++) tags.put(tab[keys[i]], tab[vals[i]]);
        // Routen, Grenzen u. ä. sind keine Orte zum Suchen
        String typ = tags.get("type");
        if (typ != null && !typ.equals("multipolygon") && !typ.equals("building")) return;
        if (tags.containsKey("highway") || !relevant(tags, false)) return;
        long id = 0, erster = -1, aussen = -1;
        for (int i = 0; i < mitglieder.length; i++) {
            id += mitglieder[i];
            if (typen[i] != 1) continue; // nur Wege
            if (erster < 0) erster = id;
            if (aussen < 0 && rollen != null && "outer".equals(tab[rollen[i]])) aussen = id;
        }
        long weg = aussen >= 0 ? aussen : erster;
        if (weg >= 0) relationen.add(new Object[]{tags, weg});
    }

    static boolean relevant(Map<String, String> t, boolean istWeg) {
        if (t.containsKey("addr:housenumber") && t.containsKey("addr:street")) return true;
        if (!t.containsKey("name")) return "townhall".equals(t.get("amenity"));
        if (t.containsKey("place")) return true;
        if (istWeg && t.containsKey("highway")) return true;
        for (String s : POI_SCHLUESSEL) if (t.containsKey(s)) return true;
        return false;
    }

    static String sauber(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' '); }

    static final String[] DETAILS = {"opening_hours", "phone", "contact:phone", "website", "contact:website",
            "wheelchair", "addr:street", "addr:housenumber", "addr:postcode", "addr:city", "cuisine", "operator",
            "description", "email", "contact:email", "wikidata", "wikipedia"};

    static void zeile(PrintWriter aus, String art, String name, String zusatz, int lat, int lon) {
        zeile(aus, art, name, zusatz, lat, lon, null);
    }

    static void zeile(PrintWriter aus, String art, String name, String zusatz, int lat, int lon, Map<String, String> t) {
        aus.print(art); aus.print('\t'); aus.print(sauber(name)); aus.print('\t'); aus.print(sauber(zusatz));
        aus.print('\t'); aus.print(lat / 1e7); aus.print('\t'); aus.print(lon / 1e7); aus.print('\t');
        if (t != null) {
            boolean erst = true;
            for (String k : DETAILS) {
                String v = t.get(k);
                if (v == null) continue;
                if (!erst) aus.print('\u001F');
                aus.print(k); aus.print('='); aus.print(sauber(v).replace('\u001F', ' '));
                erst = false;
            }
        }
        aus.println();
    }

    static void treffer(Map<String, String> t, int lat, int lon, boolean istWeg, PrintWriter aus) {
        if (!relevant(t, istWeg)) return;
        String ort = t.getOrDefault("addr:city", "");
        String plz = t.getOrDefault("addr:postcode", "");
        String ortZusatz = (plz + " " + ort).trim();
        if (t.containsKey("addr:housenumber") && t.containsKey("addr:street")) {
            zeile(aus, "adresse", t.get("addr:street") + " " + t.get("addr:housenumber"), ortZusatz, lat, lon);
        }
        String name = t.get("name");
        // Unbenannte Rathäuser heißen „Rathaus“ (Kiel: amenity=townhall ohne name; Michelle 0.1.30)
        if (name == null && "townhall".equals(t.get("amenity"))) name = "Rathaus";
        if (name == null) return;
        if (t.containsKey("place")) { zeile(aus, "ort", name, t.get("place"), lat, lon); return; }
        for (String s : POI_SCHLUESSEL) if (t.containsKey(s)) {
            String z = s + "=" + t.get(s);
            if (!t.containsKey("addr:housenumber") && !ortZusatz.isEmpty()) z += "|" + ortZusatz;
            else if (t.containsKey("addr:street")) z += "|" + t.get("addr:street") + " " + t.getOrDefault("addr:housenumber", "") + ", " + ortZusatz;
            zeile(aus, "poi", name, z, lat, lon, t);
            return;
        }
        if (istWeg && t.containsKey("highway")) zeile(aus, "strasse", name, t.get("highway"), lat, lon);
    }

    /** Minimaler Protobuf-Leser über einem Bytebereich. */
    static final class Leser {
        final byte[] d; int pos; final int ende; int typ;
        Leser(byte[] d, int von, int bis) { this.d = d; this.pos = von; this.ende = bis; }
        boolean weiter() { return pos < ende; }
        int feld() { long k = varint(); typ = (int) (k & 7); return (int) (k >>> 3); }
        long varint() {
            long r = 0; int s = 0;
            while (true) { byte b = d[pos++]; r |= (long) (b & 0x7f) << s; if ((b & 0x80) == 0) return r; s += 7; }
        }
        static long zickzack(long n) { return (n >>> 1) ^ -(n & 1); }
        int[] abschnitt() { int n = (int) varint(); int[] r = {pos, pos + n}; pos += n; return r; }
        byte[] bytes() { int[] a = abschnitt(); return Arrays.copyOfRange(d, a[0], a[1]); }
        String text() { int[] a = abschnitt(); return new String(d, a[0], a[1] - a[0], StandardCharsets.UTF_8); }
        long[] gepacktSint() {
            int[] a = abschnitt(); Leser l = new Leser(d, a[0], a[1]);
            long[] r = new long[16]; int n = 0;
            while (l.weiter()) { if (n == r.length) r = Arrays.copyOf(r, n * 2); r[n++] = zickzack(l.varint()); }
            return Arrays.copyOf(r, n);
        }
        int[] gepacktInt() {
            int[] a = abschnitt(); Leser l = new Leser(d, a[0], a[1]);
            int[] r = new int[16]; int n = 0;
            while (l.weiter()) { if (n == r.length) r = Arrays.copyOf(r, n * 2); r[n++] = (int) l.varint(); }
            return Arrays.copyOf(r, n);
        }
        void ueberspringen() {
            switch (typ) {
                case 0 -> varint();
                case 1 -> pos += 8;
                case 2 -> { int n = (int) varint(); pos += n; } // erst die Länge lesen, dann springen
                case 5 -> pos += 4;
                default -> throw new IllegalStateException("Drahttyp " + typ);
            }
        }
    }
}
