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

import com.onthegomap.planetiler.FeatureCollector;
import com.onthegomap.planetiler.Planetiler;
import com.onthegomap.planetiler.Profile;
import com.onthegomap.planetiler.config.Arguments;
import com.onthegomap.planetiler.reader.SourceFeature;
import com.onthegomap.planetiler.reader.osm.OsmElement;
import com.onthegomap.planetiler.reader.osm.OsmRelationInfo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * LiMaps Zusatzschicht (Gruppe 2 und Seekarte), neben sh.pmtiles (OpenMapTiles-Schema) eine zweite Datei
 * sh-zusatz.pmtiles mit dem, was OpenMapTiles weglässt:
 *  seezeichen  – seamark:* (Tonnen, Baken, Feuer mit Sektoren, Fahrwasser), 69d8fe79 und die internationalen/historischen Seekarten
 *  routen      – Rad-, Wander-, Reit- und ÖPNV-Linien aus Routen-Relationen (Name, Nummer, Netz, Farbe)
 *  bahn        – Gleise mit Nutzung, Spurweite, Strom, Höchstgeschwindigkeit (Eisenbahn-Stil)
 *  reiten      – Reitwege
 *  hausnummern – Hausnummern an Knoten und Gebäuden (ab z16)
 *  oeffentlich – Kirchen, Rathäuser, Schlösser … als Flächen (rote öffentliche Gebäude in den historischen Stilen)
 *  tiefenzonen, tiefenlinien, lotungen – aus BSH/EMODnet (werkzeuge/tiefen), nicht zur Navigation
 * Aufruf (Olaf per „!“, aus ~/LiMap):
 *   /opt/android-studio/jbr/bin/java -Xmx3g -cp werkzeuge/planetiler.jar werkzeuge/zusatz/LiMapZusatz.java
 */
public class LiMapZusatz implements Profile {

    /** Route einer Relation, an ihren Wegen. */
    record Route(long id, String typ, String name, String ref, String netz, String farbe) implements OsmRelationInfo { }

    static final List<String> ROUTEN = List.of("bicycle", "mtb", "hiking", "foot", "horse", "bus", "trolleybus", "tram",
        "train", "light_rail", "subway", "ferry");

    @Override
    public List<OsmRelationInfo> preprocessOsmRelation(OsmElement.Relation r) {
        // List.of(...).contains(null) wirft: Routen-Relationen ohne route-Tag (Planetiler-Lauf 26.10.: NPE)
        String route = r.getString("route");
        if (r.hasTag("type", "route") && route != null && ROUTEN.contains(route)) {
            return List.of(new Route(r.id(), route, r.getString("name"), r.getString("ref"),
                r.getString("network"), r.getString("colour")));
        }
        return null;
    }

    @Override
    public void processFeature(SourceFeature f, FeatureCollector fc) {
        switch (f.getSource()) {
            case "osm" -> osm(f, fc);
            case "tiefenzonen" -> fc.polygon("tiefenzonen").setMinZoom(6).setAttr("ab", f.getTag("ab")).setPixelTolerance(0.5);
            case "tiefenlinien" -> fc.line("tiefenlinien").setMinZoom(8).setAttr("tiefe", f.getTag("tiefe")).setPixelTolerance(0.5);
            case "lotungen" -> fc.point("lotungen").setMinZoom(11).setAttr("tiefe", f.getTag("tiefe")).setBufferPixels(16);
            default -> { }
        }
    }

    void osm(SourceFeature f, FeatureCollector fc) {
        // Seezeichen: Punkt (Knoten) oder Mittelpunkt der Fläche/Linie; alle seamark:-Tags kompakt mitnehmen
        if (f.hasTag("seamark:type")) {
            String typ = f.getString("seamark:type");
            var ziel = f.isPoint() ? fc.point("seezeichen") : f.canBePolygon() && !typ.equals("fairway")
                ? fc.pointOnSurface("seezeichen") : f.canBeLine() ? fc.line("seezeichen") : fc.pointOnSurface("seezeichen");
            ziel.setMinZoom(typ.startsWith("light") || typ.contains("major") ? 8 : 11).setBufferPixels(32).setAttr("typ", typ);
            for (var e : f.tags().entrySet()) {
                String k = e.getKey();
                if (k.startsWith("seamark:") && !k.equals("seamark:type")) ziel.setAttr(k.substring(8), String.valueOf(e.getValue()));
            }
            if (f.hasTag("name")) ziel.setAttr("name", f.getString("name"));
        }
        // Routen aus Relationen
        if (f.canBeLine()) {
            for (var m : f.relationInfo(Route.class)) {
                Route r = m.relation();
                boolean fern = r.netz() != null && (r.netz().startsWith("i") || r.netz().startsWith("n") || r.netz().startsWith("r"));
                fc.line("routen").setMinZoom(fern ? 7 : 10).setAttr("typ", r.typ()).setAttr("name", r.name())
                    .setAttr("ref", r.ref()).setAttr("netz", r.netz()).setAttr("farbe", r.farbe()).setPixelTolerance(0.5);
            }
            if (f.hasTag("railway", "rail", "light_rail", "narrow_gauge", "tram", "subway", "disused", "abandoned", "preserved")) {
                fc.line("bahn").setMinZoom(f.hasTag("service") ? 13 : 8).setAttr("bahn", f.getString("railway"))
                    .setAttr("nutzung", f.getString("usage")).setAttr("dienst", f.getString("service"))
                    .setAttr("spur", f.getString("gauge")).setAttr("strom", f.getString("electrified"))
                    .setAttr("vmax", f.getString("maxspeed")).setAttr("name", f.getString("name"));
            }
            if (f.hasTag("highway", "bridleway") || (f.hasTag("highway") && f.hasTag("horse", "designated"))) {
                fc.line("reiten").setMinZoom(12).setAttr("name", f.getString("name"));
            }
        }
        // Hausnummern
        if (f.hasTag("addr:housenumber")) {
            (f.isPoint() ? fc.point("hausnummern") : fc.pointOnSurface("hausnummern")).setMinZoom(16)
                .setAttr("nummer", f.getString("addr:housenumber"));
        }
        // Öffentliche Gebäude
        if (f.canBePolygon() && f.hasTag("building")) {
            String art = f.hasTag("amenity", "place_of_worship") || f.hasTag("building", "church", "cathedral", "chapel") ? "kirche"
                : f.hasTag("amenity", "townhall") || f.hasTag("building", "government", "civic", "public") ? "rathaus"
                : f.hasTag("historic", "castle", "manor") || f.hasTag("building", "castle") ? "schloss"
                // Bahnhofsgebäude zählen wie im Katasterplan zu den öffentlichen (Michelle 0.1.51: Kiel Hbf karmin)
                : f.hasTag("building", "train_station", "transportation") || f.hasTag("railway", "station") ? "bahnhof"
                : f.hasTag("amenity", "school", "university", "hospital", "library", "theatre", "museum") ? "oeffentlich" : null;
            if (art != null) fc.polygon("oeffentlich").setMinZoom(13).setAttr("art", art);
        }
    }

    @Override public String name() { return "LiMap Zusatz"; }
    @Override public String description() { return "Seezeichen, Routen, Bahn, Reiten, Hausnummern, öffentliche Gebäude, Tiefen (SH)"; }
    @Override public String attribution() {
        return "© OpenStreetMap-Mitwirkende · Tiefen: Quelle: Bundesamt für Seeschifffahrt und Hydrographie (DL-DE-BY-2.0, Daten geändert), "
            + "EMODnet Bathymetry DTM 2024 (CC BY 4.0) · nicht zur Navigation";
    }

    public static void main(String[] args) throws Exception {
        Path daten = Path.of("daten");
        Path tiefen = daten.resolve("tiefen/geojson");
        var p = Planetiler.create(Arguments.fromArgs(args))
            .setProfile(new LiMapZusatz())
            .addOsmSource("osm", daten.resolve("schleswig-holstein-latest.osm.pbf"));
        for (String t : List.of("tiefenzonen", "tiefenlinien", "lotungen")) {
            Path g = tiefen.resolve(t + ".geojson");
            if (Files.exists(g)) p.addGeoJsonSource(t, g);
        }
        p.overwriteOutput(daten.resolve("sh-zusatz.pmtiles")).run();
    }
}
