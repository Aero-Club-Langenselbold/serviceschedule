package de.ct.manager.schedule.flightprep.aviation;

/** A limit as it is published, e.g. FL 100, 2500 ft MSL or ground. */
public record VerticalLimit(int value, Unit unit, Datum datum) {

    public enum Unit {
        M, FT, FL
    }

    /** {@code STD}: flight levels. */
    public enum Datum {
        GND, MSL, STD
    }

    private static final double METRES_PER_FOOT = 0.3048;

    /**
     * About how high it is. Heights above ground count from sea level, so a limit is never taken for higher than it is: what
     * is filtered by its lower limit is rather shown than hidden.
     */
    int metres() {
        return (int) Math.round(switch (unit) {
            case M -> value;
            case FT -> value * METRES_PER_FOOT;
            case FL -> value * 100 * METRES_PER_FOOT;
        });
    }
}
