package de.ct.manager.schedule.flightprep;

/** The centres of the cells of a model in degrees, from its fields CLAT and CLON; the other fields have the same order. */
public class IconGrid {

    private final float[] latitudes;
    private final float[] longitudes;

    public IconGrid(IconField clat, IconField clon) {
        if (clat.values().length != clon.values().length) {
            throw new IllegalArgumentException("CLAT and CLON belong to different grids");
        }
        this.latitudes = clat.values();
        this.longitudes = clon.values();
    }

    public int size() {
        return latitudes.length;
    }

    /** The cell whose centre is closest. Looks at every cell: for single places, not for whole maps. */
    public int nearestCell(double latitude, double longitude) {
        double narrowing = Math.cos(Math.toRadians(latitude));
        int nearest = -1;
        double smallest = Double.POSITIVE_INFINITY;
        for (int cell = 0; cell < latitudes.length; cell++) {
            double north = latitudes[cell] - latitude;
            double east = (longitudes[cell] - longitude) * narrowing;
            double distance = north * north + east * east;
            if (distance < smallest) {
                smallest = distance;
                nearest = cell;
            }
        }
        return nearest;
    }
}
