package de.ct.manager.schedule.flightprep.forecast;

import java.time.Instant;
import java.util.List;

import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.Position;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * What the pages get. Every answer names its models with their runs. {@code problem}: {@code null}, {@code OFF} or an
 * {@code InterfaceError}; with an older forecast still at hand both a problem and values. Winds in knots and degrees they
 * come from, heights in metres above sea level, times in UTC.
 */
public final class ForecastDtos {

    static final String OFF = "OFF";

    private ForecastDtos() {
    }

    /** {@code run} {@code null}: unknown. {@code outdated}: newer runs should have come long ago. {@code loadedAt}: when the values were read, {@code null} without any. */
    public record RunInfo(WeatherModel model, Instant run, boolean outdated, Instant loadedAt) {
    }

    /** {@code model}: which one calculates that hour. */
    public record Step(Instant at, WeatherModel model) {
    }

    /** {@code heights}: the ones the map offers, 0 = 10 m above the ground. */
    public record Timeline(String problem, List<RunInfo> runs, List<Step> steps, List<Integer> heights) {
    }

    public record WindView(int from, double speed) {
    }

    /** {@code winds}: one per height of the timeline, {@code null} below the ground or without a value. */
    public record WindPoint(double lon, double lat, WeatherModel model, List<WindView> winds) {
    }

    /** {@code incomplete}: some places could not be loaded. */
    public record WindMap(String problem, Instant at, List<RunInfo> runs, List<WindPoint> points, boolean incomplete) {
    }

    /** {@code wind} at that height; temperatures in °C. */
    public record ProfileLevel(int height, Double temperature, Double dewPoint, WindView wind) {
    }

    /**
     * Temperatures 2 m above ground in °C, wind and gusts 10 m above ground, clouds in percent, precipitation in mm of the
     * hour before, {@code cape} in J/kg. {@code cloudBase}: metres above ground by the rule of thumb (temperature - dew point)
     * x 125. {@code winds} as in {@link WindPoint}, {@code profile} from the lowest level above the ground up.
     */
    public record PointHour(Instant at, WeatherModel model, Double temperature, Double dewPoint, Integer cloudBase, WindView wind, Double gusts, Double clouds, Double lowClouds, Double midClouds,
            Double highClouds, Double precipitation, Double cape, List<WindView> winds, List<ProfileLevel> profile) {
    }

    /** {@code lon}, {@code lat}: the place asked for, rounded. */
    public record PointForecast(String problem, double lon, double lat, Integer elevation, List<RunInfo> runs, List<PointHour> hours) {
    }

    /** {@code at}: about when it is flown. */
    public record WindLeg(@NotNull @Valid Position from, @NotNull @Valid Position to, @Min(0) @Max(15000) Integer altitude, @NotNull Instant at) {
    }

    /** Neither stored nor logged. */
    public record RouteWindRequest(@NotNull ModelChoice model, @NotNull @Size(min = 1, max = 99) List<@NotNull @Valid WindLeg> legs) {
    }

    public enum NoWind {
        NO_ALTITUDE,
        /** In the past or later than the forecast reaches. */
        OUT_OF_TIME,
        /** The altitude lies below the ground somewhere on the way. */
        BELOW_GROUND,
        /** Outside of the model or above its levels. */
        NO_DATA
    }

    /** {@code wind}: the mean over the leg, else {@code reason}. {@code at}: the hour it is valid for. */
    public record LegWind(WindView wind, NoWind reason, WeatherModel model, Instant at) {
    }

    public record RouteWind(String problem, List<RunInfo> runs, List<LegWind> legs) {
    }
}
