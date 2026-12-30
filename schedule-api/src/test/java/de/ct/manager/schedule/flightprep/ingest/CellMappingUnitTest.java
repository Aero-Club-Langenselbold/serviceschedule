package de.ct.manager.schedule.flightprep.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;

import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.flightprep.IconField;
import de.ct.manager.schedule.flightprep.IconGribReader;
import de.ct.manager.schedule.flightprep.IconGrid;
import de.ct.manager.schedule.flightprep.forecast.RegularGrid;
import de.ct.manager.schedule.flightprep.forecast.WeatherModel;

/** With the original coordinates of ICON-D2. */
class CellMappingUnitTest {

    private final IconGribReader reader = new IconGribReader();

    private IconField read(String parameter) throws IOException {
        return reader.read(Path.of("src/test/resources/flightprep/icon-d2-" + parameter + ".grib2"));
    }

    @Test
    void testEveryCellTakesTheClosestCentre() throws IOException {
        IconField clat = read("CLAT");
        IconField clon = read("CLON");
        IconField hsurf = read("HSURF");
        RegularGrid grid = RegularGrid.of(WeatherModel.ICON_D2);
        CellMapping mapping = new CellMapping(clat, clon, grid);
        IconGrid cells = new IconGrid(clat, clon);
        float[] terrain = mapping.map(hsurf);

        assertThat(terrain).hasSize(1215 * 746);
        Random random = new Random(1);
        int known = 0;
        for (int sample = 0; sample < 300; sample++) {
            int target = random.nextInt(grid.size());
            if (mapping.cell(target) >= 0) {
                int nearest = cells.nearestCell(grid.latitude(target), grid.longitude(target));
                assertThat(mapping.cell(target)).isEqualTo(nearest);
                assertThat(Float.valueOf(terrain[target])).isEqualTo(Float.valueOf(hsurf.values()[nearest]));
                known++;
            }
        }
        assertThat(known).isGreaterThan(250);
        assertThat(mapping.isFor(clat, clon)).isTrue();
        assertThat(mapping.isFor(clon, clat)).isFalse();
    }
}
