package de.ct.manager.schedule.flightprep.forecast;

import java.util.List;

import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Hour;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Level;

/** The wind at a height above sea level, between the levels of the model. */
final class WindProfile {

    /** Where the wind near the ground is measured and calculated. */
    private static final double ABOVE_GROUND = 10;
    private static final double KNOTS_PER_MS = 3600 / 1852.0;

    private WindProfile() {
    }

    /** To the east and north in m/s. */
    record Wind(double u, double v) {

        /** The direction it comes from, 0 up to 359. */
        int from() {
            return Math.floorMod(Math.round(Math.toDegrees(Math.atan2(-u, -v))), 360);
        }

        double knots() {
            return KNOTS_PER_MS * Math.hypot(u, v);
        }
    }

    static double knots(double metresPerSecond) {
        return KNOTS_PER_MS * metresPerSecond;
    }

    static Wind ground(Hour hour) {
        return hour.isMissing() ? null : new Wind(hour.u(), hour.v());
    }

    /** The levels above the ground; the model also has values for the ones below it, they mean nothing. */
    static List<Level> levels(Hour hour, double elevation) {
        return hour.levels().stream().filter(level -> level.height() > elevation + ABOVE_GROUND).toList();
    }

    /**
     * Linear between the two levels around the height, separately to the east and to the north, so that 350° and 010° make
     * 360°. {@code null} below the ground, above the highest level and without values: never a guess.
     */
    static Wind at(Hour hour, double elevation, double height) {
        if (hour.isMissing() || height < elevation) {
            return null;
        }
        double belowHeight = elevation + ABOVE_GROUND;
        Wind below = ground(hour);
        if (height <= belowHeight) {
            return below;
        }
        for (Level level : levels(hour, elevation)) {
            if (Double.isNaN(level.u()) || Double.isNaN(level.v())) {
                return null;
            }
            if (height <= level.height()) {
                double part = (height - belowHeight) / (level.height() - belowHeight);
                return new Wind(below.u() + part * (level.u() - below.u()), below.v() + part * (level.v() - below.v()));
            }
            belowHeight = level.height();
            below = new Wind(level.u(), level.v());
        }
        return null;
    }
}
