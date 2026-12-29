package de.ct.manager.schedule.flightprep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Files of the ICON-D2 run of 2026-12-29 06 UTC, unchanged from opendata.dwd.de (source: Deutscher Wetterdienst, CC BY 4.0). */
class IconGribReaderUnitTest {

    private static final int CELLS = 542040;

    private final IconGribReader reader = new IconGribReader();

    private IconField read(String parameter) throws IOException {
        return reader.read(Path.of("src/test/resources/flightprep/icon-d2-" + parameter + ".grib2"));
    }

    @Test
    void testTerrainAtKnownPlaces() throws IOException {
        IconGrid grid = new IconGrid(read("CLAT"), read("CLON"));
        IconField hsurf = read("HSURF");

        assertEquals(CELLS, grid.size());
        assertEquals(CELLS, hsurf.values().length);
        assertEquals(Instant.parse("2026-12-29T06:00:00Z"), hsurf.run());
        for (KnownPlace place : KnownPlace.values()) {
            place.assertTerrain(grid, hsurf);
        }
    }

    @Test
    void testCellsWithoutValueAreNaN() throws IOException {
        int missing = 0;
        for (float value : read("HSURF").values()) {
            missing += Float.isNaN(value) ? 1 : 0;
        }
        // the bitmap of the file: 542040 cells, 525072 values
        assertEquals(16968, missing);
    }

    @Test
    void testOtherFilesAreRefused(@TempDir Path directory) throws IOException {
        Path file = Files.writeString(directory.resolve("error.grib2"), "<html>404 Not Found</html>");
        IOException refused = assertThrows(IOException.class, () -> reader.read(file));
        assertTrue(refused.getMessage().contains("error.grib2"));
    }
}
