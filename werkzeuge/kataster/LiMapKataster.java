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
import java.nio.file.Path;

/**
 * Katasterkacheln sh-kataster.pmtiles für den Katasterplan-Stil (75b35de4), aus daten/kataster/flurstuecke.geojson
 * (Flurstuecke.java). Nur z14 (darüber vergrößert die App): Flurstücke als Fläche mit „flur“, Nummern als Punkt.
 * Aufruf (Olaf per „!“, aus ~/LiMap):
 *   /opt/android-studio/jbr/bin/java -Xmx4g -cp werkzeuge/planetiler.jar werkzeuge/kataster/LiMapKataster.java
 */
public class LiMapKataster implements Profile {
    @Override
    public void processFeature(SourceFeature f, FeatureCollector fc) {
        if (!f.canBePolygon()) return;
        fc.polygon("flurstuecke").setMinZoom(14).setAttr("flur", f.getTag("flur"))
            .setPixelTolerance(0.1).setMinPixelSize(0);
        fc.pointOnSurface("flurnummern").setMinZoom(14).setAttr("nummer", f.getTag("nummer"));
    }

    @Override public String name() { return "LiMap Kataster"; }
    @Override public String description() { return "ALKIS-Flurstücke Schleswig-Holstein (ohne Eigentümerangaben)"; }
    @Override public String attribution() { return "© GeoBasis-DE/LVermGeo SH/CC BY 4.0"; }

    public static void main(String[] args) throws Exception {
        Path daten = Path.of("daten");
        Planetiler.create(Arguments.fromArgs(args).orElse(Arguments.of("minzoom", "14", "maxzoom", "14")))
            .setProfile(new LiMapKataster())
            .addGeoJsonSource("flurstuecke", daten.resolve("kataster/flurstuecke.geojson"))
            .overwriteOutput(daten.resolve("sh-kataster.pmtiles"))
            .run();
    }
}
