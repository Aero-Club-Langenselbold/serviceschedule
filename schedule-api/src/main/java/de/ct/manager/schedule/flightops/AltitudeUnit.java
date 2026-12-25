package de.ct.manager.schedule.flightops;

/** The unit of an altitude of a release: feet above mean sea level or a flight level (hundreds of feet). */
public enum AltitudeUnit {
    FT_MSL(60000), FL(600);

    private final int max;

    AltitudeUnit(int max) {
        this.max = max;
    }

    /** The highest value that makes sense. */
    public int max() {
        return max;
    }

    /** About the altitude in feet, only to compare a lower and an upper limit. */
    public int feet(int value) {
        return this == FL ? value * 100 : value;
    }
}
