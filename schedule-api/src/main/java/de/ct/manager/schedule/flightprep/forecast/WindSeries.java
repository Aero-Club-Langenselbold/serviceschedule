package de.ct.manager.schedule.flightprep.forecast;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Hour;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.PlaceForecast;
import de.ct.manager.schedule.flightprep.forecast.WindProfile.Wind;

/** The winds of one place of the map at all its heights and hours, in little memory: there are thousands of them. */
record WindSeries(Instant from, int hours, float[] values) {

    /** Of the map in metres above sea level; 0 = 10 m above the ground. */
    static final List<Integer> HEIGHTS = List.of(0, 1000, 1500, 2000, 3000);

    static WindSeries of(PlaceForecast forecast) {
        List<Hour> hours = forecast.hours();
        float[] values = new float[hours.size() * HEIGHTS.size() * 2];
        int position = 0;
        for (Hour hour : hours) {
            for (int height : HEIGHTS) {
                Wind wind = at(hour, forecast.elevation(), height);
                values[position++] = wind == null ? Float.NaN : (float) wind.u();
                values[position++] = wind == null ? Float.NaN : (float) wind.v();
            }
        }
        return new WindSeries(hours.getFirst().at(), hours.size(), values);
    }

    static Wind at(Hour hour, double elevation, int height) {
        return height == 0 ? WindProfile.ground(hour) : WindProfile.at(hour, elevation, height);
    }

    /** {@code null} without a value. */
    Wind at(Instant at, int heightIndex) {
        long hour = Duration.between(from, at).toHours();
        if (hour < 0 || hour >= hours) {
            return null;
        }
        int position = ((int) hour * HEIGHTS.size() + heightIndex) * 2;
        return Float.isNaN(values[position]) ? null : new Wind(values[position], values[position + 1]);
    }
}
