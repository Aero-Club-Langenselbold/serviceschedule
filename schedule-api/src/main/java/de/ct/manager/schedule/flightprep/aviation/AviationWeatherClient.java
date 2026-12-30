package de.ct.manager.schedule.flightprep.aviation;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads METAR and TAF from the Aviation Weather Center of NOAA: the newest ones of a whole area at once. */
@Component
public class AviationWeatherClient implements AirportReportSource {

    private static final int MAX_BYTES = 10_000_000;
    /** An answer never holds more, whatever is missing then. */
    private static final int MOST_ENTRIES = 400;
    private static final int SMALLEST_DEGREES = 1;
    private static final int MAX_NAME = 100;
    private static final int MAX_REPORT = 2000;

    private final OutboundHttp http;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public AviationWeatherClient(OutboundHttp http) {
        this.http = http;
    }

    @Override
    public List<Metar> metars(Connection connection, Box area) throws InterfaceException {
        return read(connection, "metar", area, item -> {
            Station station = station(item);
            Instant observedAt = instant(item.path("obsTime"));
            String report = text(item, "rawOb", MAX_REPORT);
            JsonNode pressure = item.path("altim");
            boolean plausible = pressure.isNumber() && pressure.asDouble() >= 850 && pressure.asDouble() <= 1100;
            // the pressure is rounded down for the altimeter, as in the report
            return station == null || observedAt == null || report == null ? null : new Metar(station, observedAt, report, plausible ? Integer.valueOf((int) Math.floor(pressure.asDouble())) : null);
        });
    }

    @Override
    public List<Taf> tafs(Connection connection, Box area) throws InterfaceException {
        return read(connection, "taf", area, item -> {
            Station station = station(item);
            Instant until = instant(item.path("validTimeTo"));
            String report = text(item, "rawTAF", MAX_REPORT);
            return station == null || until == null || report == null ? null : new Taf(station, instant(item.path("validTimeFrom")), until, report);
        });
    }

    private <T> List<T> read(Connection connection, String kind, Box area, Function<JsonNode, T> reader) throws InterfaceException {
        JsonNode answer;
        try {
            byte[] body = http.get(URI.create(connection.address() + kind + "?format=json&bbox="
                    + String.format(Locale.ROOT, "%.2f,%.2f,%.2f,%.2f", area.south(), area.west(), area.north(), area.east())), Map.of(), MAX_BYTES);
            if (body.length == 0) {
                // 204: nothing there
                return List.of();
            }
            answer = mapper.readTree(body);
        } catch (JacksonException e) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
        if (!answer.isArray()) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
        if (answer.size() >= MOST_ENTRIES && area.east() - area.west() > SMALLEST_DEGREES) {
            double middle = (area.west() + area.east()) / 2;
            return Stream.concat(read(connection, kind, new Box(area.west(), area.south(), middle, area.north()), reader).stream(),
                    read(connection, kind, new Box(middle, area.south(), area.east(), area.north()), reader).stream()).toList();
        }
        return answer.valueStream().map(reader).filter(java.util.Objects::nonNull).toList();
    }

    private static Station station(JsonNode item) {
        String icao = text(item, "icaoId", 4);
        JsonNode lon = item.path("lon");
        JsonNode lat = item.path("lat");
        if (icao == null || !lon.isNumber() || !lat.isNumber()) {
            return null;
        }
        String name = text(item, "name", MAX_NAME);
        // "Frankfurt/Main Arpt, HE, DE"
        return new Station(icao, name == null ? icao : name.split(",")[0].replaceAll("\\s+(Arpt|Airport)$", ""), lon.asDouble(), lat.asDouble());
    }

    private static Instant instant(JsonNode seconds) {
        return seconds.isNumber() ? Instant.ofEpochSecond(seconds.asLong()) : null;
    }

    private static String text(JsonNode item, String field, int length) {
        JsonNode node = item.path(field);
        String text = node.isString() ? node.asString().strip() : "";
        return text.isEmpty() ? null : text.substring(0, Math.min(length, text.length()));
    }
}
