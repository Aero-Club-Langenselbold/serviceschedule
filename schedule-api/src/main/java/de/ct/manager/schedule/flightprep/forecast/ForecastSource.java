package de.ct.manager.schedule.flightprep.forecast;

import java.time.Instant;
import java.util.List;

import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;

/**
 * Where a forecast comes from, in the common format of the application: a place, valid times in UTC and values in fixed
 * units (see {@link Hour}). A source knows neither clubs nor the stored forecasts.
 */
public interface ForecastSource {

    /** How much is needed; every value counts towards the limits of the source. */
    enum Detail {
        /** The wind up to a bit above 3000 m for the map. */
        WIND_MAP(List.of(950, 900, 850, 800, 700, 600), false),
        /** The wind up to about 5500 m along a route. */
        ROUTE(List.of(975, 950, 925, 900, 850, 800, 700, 600, 500), false),
        /** Everything for one place. */
        PLACE(List.of(1000, 975, 950, 925, 900, 850, 800, 700, 600, 500), true);

        private final List<Integer> pressures;
        private final boolean weather;

        Detail(List<Integer> pressures, boolean weather) {
            this.pressures = pressures;
            this.weather = weather;
        }

        /** Of the levels, in hPa. */
        List<Integer> pressures() {
            return pressures;
        }

        /** More than the wind: temperature, clouds, precipitation. */
        boolean weather() {
            return weather;
        }
    }

    record Position(double lon, double lat) {
    }

    /** A pressure level: height in metres above sea level, wind in m/s (u to the east, v to the north), temperatures in °C. {@code NaN} = missing. */
    record Level(double height, double u, double v, double temperature, double dewPoint) {
    }

    /**
     * One valid time. Wind and gusts 10 m above ground in m/s, temperatures 2 m above ground in °C, clouds in percent,
     * precipitation of the hour before in mm, {@code cape} in J/kg. {@code NaN} = missing. Levels from the lowest up.
     */
    record Hour(Instant at, double u, double v, double gusts, double temperature, double dewPoint, double clouds, double lowClouds, double midClouds, double highClouds,
            double precipitation, double cape, List<Level> levels) {

        boolean isMissing() {
            return Double.isNaN(u) || Double.isNaN(v);
        }
    }

    /** {@code elevation}: of the ground in metres above sea level. */
    record PlaceForecast(double elevation, List<Hour> hours) {
    }

    /** The newest run that is sure to be what the source answers with. */
    Instant run(Connection connection, WeatherModel model) throws InterfaceException;

    /** One answer per place in their order. {@code INVALID} also when one of them lies outside of the model. */
    List<PlaceForecast> load(Connection connection, WeatherModel model, Detail detail, List<Position> places, Instant from, int hours) throws InterfaceException;

    /** What {@link #load} takes from the limits of the source for one place. */
    double cost(Detail detail);
}
