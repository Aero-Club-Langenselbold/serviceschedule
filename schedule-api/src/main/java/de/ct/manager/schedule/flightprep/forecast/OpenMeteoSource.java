package de.ct.manager.schedule.flightprep.forecast;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads ICON-D2 and ICON-EU of the DWD from Open-Meteo (CC BY 4.0). */
@Component
public class OpenMeteoSource implements ForecastSource {

    private static final int MAX_BYTES = 20_000_000;
    /** The servers of Open-Meteo do not get a new run all at once; its documentation asks to wait that long. */
    private static final Duration UNTIL_EVERYWHERE = Duration.ofMinutes(10);
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.ROOT).withZone(ZoneOffset.UTC);
    private static final List<String> WIND = List.of("wind_speed_10m", "wind_direction_10m");
    private static final List<String> WEATHER = List.of("wind_gusts_10m", "temperature_2m", "dew_point_2m", "cloud_cover", "cloud_cover_low", "cloud_cover_mid", "cloud_cover_high",
            "precipitation", "cape");
    /** More values than this count as several requests. */
    private static final double VALUES_PER_REQUEST = 10;

    private final OutboundHttp http;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public OpenMeteoSource(OutboundHttp http) {
        this.http = http;
    }

    /** Names of the model: in requests for a forecast and in the ones for its last run. */
    private record Names(String forecast, String run) {
    }

    private static Names names(WeatherModel model) {
        return switch (model) {
            case ICON_D2 -> new Names("icon_d2", "dwd_icon_d2_native");
            case ICON_EU -> new Names("icon_eu", "dwd_icon_eu_native");
        };
    }

    @Override
    public Instant run(Connection connection, WeatherModel model) throws InterfaceException {
        // beside the versioned part of the address
        JsonNode answer = get(URI.create(connection.address()).resolve("../data/" + names(model).run() + "/static/meta.json"));
        JsonNode run = answer.path("last_run_initialisation_time");
        JsonNode available = answer.path("last_run_availability_time");
        if (!run.isNumber() || !available.isNumber()) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
        Instant newest = Instant.ofEpochSecond(run.asLong());
        boolean everywhere = !Instant.ofEpochSecond(available.asLong()).plus(UNTIL_EVERYWHERE).isAfter(Instant.now());
        // until then the answer may still be of the run before
        return everywhere ? newest : newest.minusSeconds(answer.path("update_interval_seconds").asLong(10_800));
    }

    @Override
    public List<PlaceForecast> load(Connection connection, WeatherModel model, Detail detail, List<Position> places, Instant from, int hours) throws InterfaceException {
        String query = "forecast?latitude=" + join(places, Position::lat) + "&longitude=" + join(places, Position::lon) + "&hourly=" + String.join(",", variables(detail))
                + "&models=" + names(model).forecast() + "&start_hour=" + HOUR.format(from) + "&end_hour=" + HOUR.format(from.plus(Duration.ofHours(hours - 1L)))
                + "&timeformat=unixtime&wind_speed_unit=ms" + connection.apiKey().map(key -> "&apikey=" + URLEncoder.encode(key, StandardCharsets.UTF_8)).orElse("");
        JsonNode answer = get(URI.create(connection.address() + query));
        List<JsonNode> answers = answer.isArray() ? answer.valueStream().toList() : List.of(answer);
        if (answers.size() != places.size()) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
        List<PlaceForecast> forecasts = new ArrayList<>(answers.size());
        for (JsonNode place : answers) {
            forecasts.add(read(place, detail, from, hours));
        }
        return forecasts;
    }

    private static String join(List<Position> places, Function<Position, Double> part) {
        return places.stream().map(place -> String.format(Locale.ROOT, "%.4f", part.apply(place))).collect(Collectors.joining(","));
    }

    private static List<String> variables(Detail detail) {
        Stream<String> levels = detail.pressures().stream().flatMap(pressure -> (detail.weather() ? Stream.of("wind_speed_", "wind_direction_", "geopotential_height_", "temperature_", "dew_point_")
                : Stream.of("wind_speed_", "wind_direction_", "geopotential_height_")).map(name -> name + pressure + "hPa"));
        return Stream.of(WIND.stream(), detail.weather() ? WEATHER.stream() : Stream.<String>empty(), levels).flatMap(Function.identity()).toList();
    }

    @Override
    public double cost(Detail detail) {
        return Math.max(1, variables(detail).size() / VALUES_PER_REQUEST);
    }

    private static PlaceForecast read(JsonNode place, Detail detail, Instant from, int hours) throws InterfaceException {
        JsonNode hourly = place.path("hourly");
        JsonNode times = hourly.path("time");
        if (times.size() != hours || times.path(0).asLong(-1) != from.getEpochSecond() || !place.path("elevation").isNumber()) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
        List<Hour> result = new ArrayList<>(hours);
        for (int index = 0; index < hours; index++) {
            int hour = index;
            Function<String, Double> value = name -> {
                JsonNode node = hourly.path(name).path(hour);
                return node.isNumber() ? node.asDouble() : Double.NaN;
            };
            List<Level> levels = detail.pressures().stream().map(pressure -> {
                double speed = value.apply("wind_speed_" + pressure + "hPa");
                double direction = Math.toRadians(value.apply("wind_direction_" + pressure + "hPa"));
                return new Level(value.apply("geopotential_height_" + pressure + "hPa"), -speed * Math.sin(direction), -speed * Math.cos(direction),
                        value.apply("temperature_" + pressure + "hPa"), value.apply("dew_point_" + pressure + "hPa"));
            }).toList();
            double speed = value.apply("wind_speed_10m");
            double direction = Math.toRadians(value.apply("wind_direction_10m"));
            result.add(new Hour(Instant.ofEpochSecond(times.path(hour).asLong()), -speed * Math.sin(direction), -speed * Math.cos(direction), value.apply("wind_gusts_10m"),
                    value.apply("temperature_2m"), value.apply("dew_point_2m"), value.apply("cloud_cover"), value.apply("cloud_cover_low"), value.apply("cloud_cover_mid"),
                    value.apply("cloud_cover_high"), value.apply("precipitation"), value.apply("cape"), levels));
        }
        return new PlaceForecast(place.path("elevation").asDouble(), List.copyOf(result));
    }

    private JsonNode get(URI address) throws InterfaceException {
        try {
            return mapper.readTree(http.get(address, Map.of(), MAX_BYTES));
        } catch (JacksonException e) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
    }
}
