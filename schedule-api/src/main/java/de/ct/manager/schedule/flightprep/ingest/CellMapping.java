package de.ct.manager.schedule.flightprep.ingest;

import java.util.Arrays;

import de.ct.manager.schedule.flightprep.IconField;
import de.ct.manager.schedule.flightprep.forecast.RegularGrid;

/**
 * Which cell of the triangular grid every cell of the regular one takes its values from: the one with the closest centre,
 * so nothing is mixed and every value is one of the model. Worked out once for the coordinates of a model.
 */
final class CellMapping {

    private static final int NONE = -1;

    private final float[] latitudes;
    private final float[] longitudes;
    private final int[] cells;

    CellMapping(IconField clat, IconField clon, RegularGrid grid) {
        latitudes = clat.values();
        longitudes = clon.values();
        if (latitudes.length != longitudes.length) {
            throw new IllegalArgumentException("CLAT and CLON belong to different grids");
        }
        // boxes of two steps hold a few centres each, and what is closest lies in the box of a place or one next to it
        double box = 2 * grid.step();
        int columns = grid.columns() / 2 + 3;
        int rows = grid.rows() / 2 + 3;
        double west = grid.west() - box;
        double south = grid.south() - box;
        int[] first = new int[columns * rows];
        int[] next = new int[latitudes.length];
        Arrays.fill(first, NONE);
        for (int cell = 0; cell < latitudes.length; cell++) {
            int column = (int) Math.floor((longitudes[cell] - west) / box);
            int row = (int) Math.floor((latitudes[cell] - south) / box);
            if (column >= 0 && column < columns && row >= 0 && row < rows) {
                next[cell] = first[row * columns + column];
                first[row * columns + column] = cell;
            }
        }
        cells = new int[grid.size()];
        for (int target = 0; target < cells.length; target++) {
            double latitude = grid.latitude(target);
            double longitude = grid.longitude(target);
            double narrowing = Math.cos(Math.toRadians(latitude));
            int column = (int) Math.floor((longitude - west) / box);
            int row = (int) Math.floor((latitude - south) / box);
            // farther away than this the model has no cell there
            double smallest = grid.step() * grid.step();
            int nearest = NONE;
            for (int y = Math.max(0, row - 1); y <= Math.min(rows - 1, row + 1); y++) {
                for (int x = Math.max(0, column - 1); x <= Math.min(columns - 1, column + 1); x++) {
                    for (int cell = first[y * columns + x]; cell != NONE; cell = next[cell]) {
                        double north = latitudes[cell] - latitude;
                        double east = (longitudes[cell] - longitude) * narrowing;
                        double distance = north * north + east * east;
                        if (distance < smallest) {
                            smallest = distance;
                            nearest = cell;
                        }
                    }
                }
            }
            cells[target] = nearest;
        }
    }

    boolean isFor(IconField clat, IconField clon) {
        return Arrays.equals(latitudes, clat.values()) && Arrays.equals(longitudes, clon.values());
    }

    /** -1 outside of the model. */
    int cell(int target) {
        return cells[target];
    }

    /** The values on the regular grid. */
    float[] map(IconField field) {
        if (field.values().length != latitudes.length) {
            throw new IllegalArgumentException("The field belongs to another grid");
        }
        float[] result = new float[cells.length];
        for (int target = 0; target < cells.length; target++) {
            result[target] = cells[target] == NONE ? Float.NaN : field.values()[cells[target]];
        }
        return result;
    }
}
