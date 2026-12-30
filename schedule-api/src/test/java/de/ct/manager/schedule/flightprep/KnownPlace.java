package de.ct.manager.schedule.flightprep;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Airports with their published elevation, to check the terrain of a model (which smooths hills, hence the tolerance). */
public enum KnownPlace {
    FRANKFURT(50.0333, 8.5706, 111, 15),
    HAMBURG(53.6304, 9.9882, 16, 10),
    MUNICH(48.3538, 11.7861, 453, 15);

    private final double latitude;
    private final double longitude;
    private final double elevation;
    private final double tolerance;

    KnownPlace(double latitude, double longitude, double elevation, double tolerance) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.elevation = elevation;
        this.tolerance = tolerance;
    }

    public double latitude() {
        return latitude;
    }

    public double longitude() {
        return longitude;
    }

    float valueOf(IconGrid grid, IconField field) {
        return field.values()[grid.nearestCell(latitude, longitude)];
    }

    void assertTerrain(IconGrid grid, IconField hsurf) {
        assertEquals(elevation, valueOf(grid, hsurf), tolerance, name());
    }
}
