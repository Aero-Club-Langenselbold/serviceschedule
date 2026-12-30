package de.ct.manager.schedule.flightprep.forecast;

/** What is stored for every cell and hour, as {@code short} (value x {@code scale}). The order is the one of the files, see {@link RasterStore}. */
public enum ThermalValue {
    /** Estimated climb of a glider in m/s, 0 = nothing usable. */
    CLIMB(100),
    /** Top of the dry convection in m above sea level. */
    TOP(1),
    /** How high a glider gets: the top or the clouds, whichever is lower, in m above sea level. */
    CEILING(1),
    /** Of the convective clouds in m above sea level, also of the ones without usable thermals below, see {@link CloudSource}. */
    CLOUD_BASE(1),
    /** Rule of thumb (temperature - dew point) x 125, in m above sea level. */
    CONDENSATION(1),
    /** Ordinal of {@link CloudSource}. */
    CLOUD_SOURCE(1),
    /** Ordinal of {@link ThermalHint}. */
    HINT(1),
    /** Percent. */
    COVER(1), LOW_COVER(1),
    /** Upward flux of sensible heat in W/m², mean of the time before. */
    HEAT(1),
    /** J/kg */
    CAPE(1),
    /** mm per hour, mean of the time before. */
    RAIN(100),
    /** °C, 2 m above the ground. */
    TEMPERATURE(100), DEW_POINT(100),
    /** Of the model, in m above sea level. */
    TERRAIN(1);

    /** No value. */
    public static final short NONE = Short.MIN_VALUE;

    private final int scale;

    ThermalValue(int scale) {
        this.scale = scale;
    }

    public short encode(double value) {
        return Double.isNaN(value) ? NONE : (short) Math.clamp(Math.round(value * scale), Short.MIN_VALUE + 1, Short.MAX_VALUE);
    }

    public double decode(short stored) {
        return stored == NONE ? Double.NaN : stored / (double) scale;
    }

    /** Where the cloud base comes from. */
    public enum CloudSource {
        /** Neither usable thermals nor convective clouds. */
        NONE,
        /** Base of the convective clouds of the model. */
        MODEL,
        /** The model has no clouds, but the thermals reach the height the rule of thumb gives. */
        RULE,
        /** Thermals that end below the condensation level: dry thermals without clouds. */
        BLUE,
        /** Convective clouds of the model without usable thermals below. */
        OTHER
    }

    /** What may spoil the thermals; the worst one counts. */
    public enum ThermalHint {
        NONE,
        /** The clouds of the thermals spread and shade the ground. */
        SPREADING,
        /** Precipitation is forecast, or showers are possible. */
        SHOWERS, THUNDERSTORMS
    }
}
