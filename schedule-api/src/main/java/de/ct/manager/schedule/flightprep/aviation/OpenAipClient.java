package de.ct.manager.schedule.flightprep.aviation;

import java.net.URI;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Airfield;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Airspace;
import de.ct.manager.schedule.flightprep.aviation.AviationData.ReportingPoint;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Loads everything the map shows from the core API of openAIP, page by page and one request after another. */
@Component
public class OpenAipClient {

    /** Germany and its neighbours; what lies beyond {@code Box.AREA} is left out. */
    static final List<String> COUNTRIES = List.of("DE", "AT", "BE", "CH", "CZ", "DK", "FR", "LU", "NL", "PL");
    private static final int PAGE_SIZE = 500;
    private static final int MAX_PAGES = 100;
    private static final int MAX_BYTES = 60_000_000;
    private static final int ATTEMPTS = 4;

    private final OutboundHttp http;
    private final OpenAipReader reader;
    private final long waitMs;
    private final JsonMapper mapper = JsonMapper.builder().build();

    /** {@code app.openAipWaitMs}: how long to wait after "too many requests", longer every time. */
    public OpenAipClient(OutboundHttp http, OpenAipReader reader, @Value("${app.openAipWaitMs:10000}") long waitMs) {
        this.http = http;
        this.reader = reader;
        this.waitMs = waitMs;
    }

    /** Everything or an exception, never only a part: an airspace that is missing would not be noticed. */
    public AviationData load(Connection connection) throws InterfaceException, InterruptedException {
        // records at a border come with several countries
        Map<String, Airspace> airspaces = new LinkedHashMap<>();
        Map<String, Airfield> airfields = new LinkedHashMap<>();
        Map<String, ReportingPoint> points = new LinkedHashMap<>();
        for (String country : COUNTRIES) {
            pages(connection, "airspaces", country, item -> reader.airspace(item, country).ifPresent(airspace -> airspaces.putIfAbsent(airspace.id(), airspace)));
            if (airspaces.isEmpty()) {
                // Germany without airspaces: the answer is not what it seems, better keep what is stored
                throw new InterfaceException(InterfaceError.INVALID);
            }
            pages(connection, "airports", country, item -> reader.airfield(item, country).ifPresent(airfield -> airfields.putIfAbsent(airfield.id(), airfield)));
        }
        Map<String, String> names = new HashMap<>();
        airfields.values().forEach(airfield -> names.put(airfield.id(), airfield.name()));
        for (String country : COUNTRIES) {
            pages(connection, "reporting-points", country, item -> reader.reportingPoint(item, country, names).ifPresent(point -> points.putIfAbsent(point.id(), point)));
        }
        return new AviationData(List.copyOf(airspaces.values()), List.copyOf(airfields.values()), List.copyOf(points.values()));
    }

    private void pages(Connection connection, String resource, String country, Consumer<JsonNode> item) throws InterfaceException, InterruptedException {
        for (int page = 1; page <= MAX_PAGES; page++) {
            JsonNode answer = page(connection, resource + "?country=" + country + "&limit=" + PAGE_SIZE + "&sortBy=_id&page=" + page);
            if (!answer.path("items").isArray() || !answer.path("totalPages").isNumber()) {
                throw new InterfaceException(InterfaceError.INVALID);
            }
            answer.path("items").forEach(item);
            if (page >= answer.path("totalPages").asInt()) {
                return;
            }
        }
        throw new InterfaceException(InterfaceError.INVALID);
    }

    private JsonNode page(Connection connection, String path) throws InterfaceException, InterruptedException {
        Map<String, String> headers = Map.of("x-openaip-api-key", connection.apiKey().orElseThrow());
        for (int attempt = 1;; attempt++) {
            try {
                return mapper.readTree(http.get(URI.create(connection.address() + path), headers, MAX_BYTES));
            } catch (JacksonException e) {
                throw new InterfaceException(InterfaceError.INVALID);
            } catch (InterfaceException e) {
                boolean passing = e.error() == InterfaceError.RATE_LIMITED || e.error() == InterfaceError.UNREACHABLE;
                if (!passing || attempt == ATTEMPTS) {
                    throw e;
                }
                Thread.sleep(waitMs * attempt);
            }
        }
    }
}
