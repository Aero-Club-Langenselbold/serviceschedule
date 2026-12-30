package de.ct.manager.schedule.flightprep.forecast;

import java.util.Map;

/**
 * The regular grid a model is stored on, centres of the cells in degrees: about as fine as the triangles of the model
 * (ICON-D2 2 km, ICON-EU 7 km), the area of ICON-D2 for both. Row 0 is the southernmost one.
 */
public record RegularGrid(double west, double south, double step, int columns, int rows) {

    private static final Map<WeatherModel, RegularGrid> OF_MODEL = Map.of(
            WeatherModel.ICON_D2, new RegularGrid(-3.94, 43.18, 0.02, 1215, 746),
            WeatherModel.ICON_EU, new RegularGrid(-3.9375, 43.1875, 0.0625, 389, 239));

    public static RegularGrid of(WeatherModel model) {
        return OF_MODEL.get(model);
    }

    public int size() {
        return columns * rows;
    }

    public double longitude(int cell) {
        return west + cell % columns * step;
    }

    public double latitude(int cell) {
        return south + cell / columns * step;
    }

    /** The cell a place lies in, -1 outside. */
    public int cellAt(double longitude, double latitude) {
        long column = Math.round((longitude - west) / step);
        long row = Math.round((latitude - south) / step);
        return column >= 0 && column < columns && row >= 0 && row < rows ? (int) (row * columns + column) : -1;
    }
}
