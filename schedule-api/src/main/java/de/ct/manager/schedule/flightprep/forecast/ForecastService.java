package de.ct.manager.schedule.flightprep.forecast;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.LegWind;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.NoWind;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.PointForecast;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.PointHour;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.ProfileLevel;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.RouteWind;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.RouteWindRequest;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.RunInfo;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.Step;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.Timeline;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.WindLeg;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.WindMap;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.WindPoint;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.WindView;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Hour;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.PlaceForecast;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Position;
import de.ct.manager.schedule.flightprep.forecast.ForecastStore.Attempt;
import de.ct.manager.schedule.flightprep.forecast.ForecastStore.Stored;
import de.ct.manager.schedule.flightprep.forecast.WindProfile.Wind;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceHealth;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.util.ClubClock;
import de.ct.manager.schedule.util.RequestDatabaseConnection;

/**
 * Wind for the map, the forecast of one place and the wind along a route: from today over the three days that follow. What
 * the model does not know stays empty, nothing is guessed.
 */
@Service
public class ForecastService {

    private static final int DAYS = 4;
    /** Runs come every three hours and take up to four. */
    private static final Duration OUTDATED_AFTER = Duration.ofHours(12);
    /** Assumed while the source does not say which run it has. */
    private static final Duration USUAL_AGE = Duration.ofHours(6);
    /** Distances of the arrows on the map in degrees; every finer grid also has the places of the ones before. */
    private static final double[][] GRIDS = { { 0.375, 0.25 }, { 0.75, 0.5 }, { 1.5, 1 }, { 3, 2 } };
    private static final int MOST_ARROWS = 130;
    /** Fractions of a degree places are rounded to (about 2 and 5 km): neighbours share a forecast, and the source learns no exact places. */
    private static final int PLACE_GRID = 50;
    private static final int ROUTE_GRID = 20;
    private static final double SAMPLE_KM = 60;
    private static final int MOST_SAMPLES = 5;
    private static final double KM_PER_DEGREE = 111.2;
    /** A leg is matched with the nearest hour, late in the forecast they lie three hours apart. */
    private static final Duration NEAR_ENOUGH = Duration.ofMinutes(90);
    /** Rule of thumb: metres per degree between temperature and dew point. */
    private static final int CLOUD_BASE_FACTOR = 125;

    private final ForecastStore store;
    private final InterfaceSettings settings;
    private final InterfaceHealth health;
    private final RequestDatabaseConnection databaseConnection;
    private final ClubClock clock;

    public ForecastService(ForecastStore store, InterfaceSettings settings, InterfaceHealth health, RequestDatabaseConnection databaseConnection, ClubClock clock) {
        this.store = store;
        this.settings = settings;
        this.health = health;
        this.databaseConnection = databaseConnection;
        this.clock = clock;
    }

    /** One request of a member: what it reads with, and which runs its values come from. */
    private final class Reading {
        private final Connection connection;
        private final Attempt attempt = new Attempt();
        private final Instant from;
        private final int hours;
        /** The oldest one used per model; a stored forecast may be older than the current run. */
        private final Map<WeatherModel, RunInfo> runs = new EnumMap<>(WeatherModel.class);

        Reading(Connection connection) {
            this.connection = connection;
            LocalDate today = clock.today();
            this.from = today.atStartOfDay(clock.zone()).toInstant().truncatedTo(ChronoUnit.HOURS);
            this.hours = (int) Duration.between(from, today.plusDays(DAYS).atStartOfDay(clock.zone()).toInstant()).toHours();
        }

        List<Step> steps(ModelChoice choice) {
            Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
            Map<WeatherModel, Instant> reach = new EnumMap<>(WeatherModel.class);
            for (WeatherModel model : choice.models()) {
                Instant run = store.run(connection, model, attempt);
                reach.put(model, run == null ? now.minus(USUAL_AGE) : run);
            }
            return IntStream.range(0, hours).mapToObj(hour -> from.plus(Duration.ofHours(hour))).filter(hour -> !hour.isBefore(now))
                    .flatMap(hour -> choice.models().stream().filter(model -> reach.get(model).isAfter(hour) || model.covers(reach.get(model), hour)).limit(1).map(model -> new Step(hour, model))).toList();
        }

        /** From the model of the step; places it does not reach from the other one, if the choice allows it. */
        <V> Map<Position, Found<V>> load(ForecastStore.Places<V> kind, ModelChoice choice, WeatherModel preferred, List<Position> places) {
            Map<Position, Found<V>> result = new HashMap<>();
            List<Position> open = places.stream().filter(ForecastStore::isInArea).toList();
            for (WeatherModel model : choice.models().subList(choice.models().indexOf(preferred), choice.models().size())) {
                if (!open.isEmpty()) {
                    kind.get(connection, model, open, from, hours, attempt).forEach((place, stored) -> {
                        if (stored.value() != null) {
                            result.put(place, new Found<>(model, stored));
                        }
                    });
                    open = open.stream().filter(place -> !result.containsKey(place)).toList();
                }
            }
            return result;
        }

        void used(Found<?> found) {
            Instant run = found.stored().run();
            runs.merge(found.model(), new RunInfo(found.model(), run, isOutdated(run), found.stored().loadedAt()), (one, other) -> one.run() == null || (other.run() != null && one.run().isBefore(other.run())) ? one : other);
        }

        List<RunInfo> runs() {
            return List.copyOf(runs.values());
        }

        /** Notes for the settings how it went; {@code null} without a problem. */
        String finish() {
            InterfaceError error = attempt.error();
            if (error != null || attempt.asked()) {
                health.record(InterfaceKind.OPEN_METEO, error);
            }
            return error == null ? null : error.name();
        }
    }

    private record Found<V>(WeatherModel model, Stored<V> stored) {
    }

    static boolean isOutdated(Instant run) {
        return run != null && run.isBefore(Instant.now().minus(OUTDATED_AFTER));
    }

    /** Empty while the club has switched the source off. Reading from it may take a while, so the database connection goes back. */
    private Optional<Reading> reading() {
        Optional<Connection> connection = settings.connection(InterfaceKind.OPEN_METEO);
        databaseConnection.release();
        return connection.map(Reading::new);
    }

    private static WindView view(Wind wind) {
        return wind == null ? null : new WindView(wind.from(), rounded(wind.knots(), 10));
    }

    private static double rounded(double value, double parts) {
        return Math.round(value * parts) / parts;
    }

    private static Double tenths(double value) {
        return Double.isNaN(value) ? null : Double.valueOf(rounded(value, 10));
    }

    public Timeline timeline(ModelChoice choice) {
        Reading reading = reading().orElse(null);
        if (reading == null) {
            return new Timeline(ForecastDtos.OFF, List.of(), List.of(), WindSeries.HEIGHTS);
        }
        List<Step> steps = reading.steps(choice);
        List<RunInfo> runs = choice.models().stream().map(model -> {
            Instant run = store.run(reading.connection, model, reading.attempt);
            return new RunInfo(model, run, isOutdated(run), null);
        }).toList();
        return new Timeline(reading.finish(), runs, steps, WindSeries.HEIGHTS);
    }

    /** As many arrows as fit well into the section, at places that stay when it moves. */
    public WindMap wind(Box section, Instant at, ModelChoice choice) {
        Reading reading = reading().orElse(null);
        Instant hour = at.truncatedTo(ChronoUnit.HOURS);
        if (reading == null) {
            return new WindMap(ForecastDtos.OFF, hour, List.of(), List.of(), false);
        }
        Step step = reading.steps(choice).stream().filter(other -> other.at().equals(hour)).findFirst().orElse(null);
        if (step == null) {
            return new WindMap(reading.finish(), hour, List.of(), List.of(), false);
        }
        List<Position> places = grid(section);
        Map<Position, Found<WindSeries>> found = reading.load(store.map(), choice, step.model(), places);
        List<WindPoint> points = new ArrayList<>();
        for (Position place : places) {
            Found<WindSeries> here = found.get(place);
            if (here == null) {
                continue;
            }
            List<WindView> winds = new ArrayList<>();
            for (int height = 0; height < WindSeries.HEIGHTS.size(); height++) {
                winds.add(view(here.stored().value().at(hour, height)));
            }
            if (winds.stream().anyMatch(Objects::nonNull)) {
                reading.used(here);
                points.add(new WindPoint(place.lon(), place.lat(), here.model(), winds));
            }
        }
        String problem = reading.finish();
        return new WindMap(problem, hour, reading.runs(), points, problem != null && points.size() < places.size());
    }

    static List<Position> grid(Box section) {
        double west = Math.max(section.west(), Box.AREA.west());
        double east = Math.min(section.east(), Box.AREA.east());
        double south = Math.max(section.south(), Box.AREA.south());
        double north = Math.min(section.north(), Box.AREA.north());
        for (double[] grid : GRIDS) {
            int[] columns = IntStream.rangeClosed((int) Math.ceil(west / grid[0]), (int) Math.floor(east / grid[0])).toArray();
            int[] rows = IntStream.rangeClosed((int) Math.ceil(south / grid[1]), (int) Math.floor(north / grid[1])).toArray();
            if (columns.length * rows.length <= MOST_ARROWS) {
                return IntStream.of(rows).boxed().flatMap(row -> IntStream.of(columns).mapToObj(column -> new Position(column * grid[0], row * grid[1]))).toList();
            }
        }
        return List.of();
    }

    public PointForecast point(double lon, double lat, ModelChoice choice) {
        Position place = round(lon, lat, PLACE_GRID);
        Reading reading = reading().orElse(null);
        if (reading == null) {
            return new PointForecast(ForecastDtos.OFF, place.lon(), place.lat(), null, List.of(), List.of());
        }
        List<PointHour> hours = new ArrayList<>();
        Map<WeatherModel, Map<Position, Found<PlaceForecast>>> loaded = new EnumMap<>(WeatherModel.class);
        Integer elevation = null;
        for (Step step : reading.steps(choice)) {
            Found<PlaceForecast> found = loaded.computeIfAbsent(step.model(), model -> reading.load(store.places(), choice, model, List.of(place))).get(place);
            Hour hour = found == null ? null : hour(found.stored().value(), step.at());
            if (hour != null) {
                double ground = found.stored().value().elevation();
                elevation = elevation == null ? Integer.valueOf((int) Math.round(ground)) : elevation;
                reading.used(found);
                hours.add(view(hour, found.model(), ground));
            }
        }
        return new PointForecast(reading.finish(), place.lon(), place.lat(), elevation, reading.runs(), hours);
    }

    /** {@code null}: not in this forecast. */
    private static Hour hour(PlaceForecast forecast, Instant at) {
        return forecast.hours().stream().filter(hour -> hour.at().equals(at) && !hour.isMissing()).findFirst().orElse(null);
    }

    private static PointHour view(Hour hour, WeatherModel model, double elevation) {
        double spread = hour.temperature() - hour.dewPoint();
        Integer base = Double.isNaN(spread) ? null : Integer.valueOf((int) (Math.round(Math.max(0, spread) * CLOUD_BASE_FACTOR / 10) * 10));
        List<ProfileLevel> profile = WindProfile.levels(hour, elevation).stream()
                .map(level -> new ProfileLevel((int) Math.round(level.height()), tenths(level.temperature()), tenths(level.dewPoint()),
                        Double.isNaN(level.u()) || Double.isNaN(level.v()) ? null : view(new Wind(level.u(), level.v()))))
                .toList();
        return new PointHour(hour.at(), model, tenths(hour.temperature()), tenths(hour.dewPoint()), base, view(WindProfile.ground(hour)), tenths(WindProfile.knots(hour.gusts())), tenths(hour.clouds()),
                tenths(hour.lowClouds()), tenths(hour.midClouds()), tenths(hour.highClouds()), tenths(hour.precipitation()), tenths(hour.cape()),
                WindSeries.HEIGHTS.stream().map(height -> view(WindSeries.at(hour, elevation, height))).toList(), profile);
    }

    private static Position round(double lon, double lat, int grid) {
        return new Position(Math.round(lon * grid) / (double) grid, Math.round(lat * grid) / (double) grid);
    }

    /** The mean wind of every leg at its altitude, from places about every 60 km. Without a value at one of them there is none. */
    public RouteWind route(RouteWindRequest request) {
        Reading reading = reading().orElse(null);
        if (reading == null) {
            return new RouteWind(ForecastDtos.OFF, List.of(), List.of());
        }
        List<Step> steps = reading.steps(request.model());
        List<Step> stepOfLeg = request.legs().stream().map(leg -> nearest(steps, leg.at())).toList();
        Map<WeatherModel, Map<Position, Found<PlaceForecast>>> loaded = new EnumMap<>(WeatherModel.class);
        for (WeatherModel model : request.model().models()) {
            Collection<Position> places = new LinkedHashSet<>();
            for (int index = 0; index < stepOfLeg.size(); index++) {
                Step step = stepOfLeg.get(index);
                if (step != null && step.model() == model && request.legs().get(index).altitude() != null) {
                    places.addAll(samples(request.legs().get(index)));
                }
            }
            loaded.put(model, places.isEmpty() ? Map.of() : reading.load(store.route(), request.model(), model, List.copyOf(places)));
        }
        List<LegWind> legs = new ArrayList<>();
        for (int index = 0; index < stepOfLeg.size(); index++) {
            legs.add(wind(reading, request.legs().get(index), stepOfLeg.get(index), loaded));
        }
        return new RouteWind(reading.finish(), reading.runs(), legs);
    }

    private static LegWind wind(Reading reading, WindLeg leg, Step step, Map<WeatherModel, Map<Position, Found<PlaceForecast>>> loaded) {
        if (leg.altitude() == null) {
            return new LegWind(null, NoWind.NO_ALTITUDE, null, null);
        }
        if (step == null) {
            return new LegWind(null, NoWind.OUT_OF_TIME, null, null);
        }
        double u = 0;
        double v = 0;
        List<Position> samples = samples(leg);
        List<Found<PlaceForecast>> used = new ArrayList<>();
        for (Position place : samples) {
            Found<PlaceForecast> found = loaded.get(step.model()).get(place);
            Hour hour = found == null ? null : hour(found.stored().value(), step.at());
            if (hour == null) {
                return new LegWind(null, NoWind.NO_DATA, null, step.at());
            }
            double elevation = found.stored().value().elevation();
            Wind wind = WindProfile.at(hour, elevation, leg.altitude());
            if (wind == null) {
                return new LegWind(null, leg.altitude() < elevation ? NoWind.BELOW_GROUND : NoWind.NO_DATA, null, step.at());
            }
            used.add(found);
            u += wind.u();
            v += wind.v();
        }
        used.forEach(reading::used);
        // of a leg that leaves the finer model, the coarser one is named
        WeatherModel model = used.stream().map(Found::model).max(WeatherModel::compareTo).orElseThrow();
        return new LegWind(view(new Wind(u / samples.size(), v / samples.size())), null, model, step.at());
    }

    private static Step nearest(List<Step> steps, Instant at) {
        return steps.stream().filter(step -> Duration.between(step.at(), at).abs().compareTo(NEAR_ENOUGH) <= 0)
                .min((one, other) -> Duration.between(one.at(), at).abs().compareTo(Duration.between(other.at(), at).abs())).orElse(null);
    }

    /** The middles of equal parts. */
    static List<Position> samples(WindLeg leg) {
        double lon = leg.to().lon() - leg.from().lon();
        double lat = leg.to().lat() - leg.from().lat();
        double km = KM_PER_DEGREE * Math.hypot(lat, lon * Math.cos(Math.toRadians((leg.from().lat() + leg.to().lat()) / 2)));
        int count = (int) Math.clamp(Math.round(km / SAMPLE_KM), 1, MOST_SAMPLES);
        return IntStream.range(0, count).mapToDouble(index -> (index + 0.5) / count).mapToObj(part -> round(leg.from().lon() + part * lon, leg.from().lat() + part * lat, ROUTE_GRID)).toList();
    }
}
