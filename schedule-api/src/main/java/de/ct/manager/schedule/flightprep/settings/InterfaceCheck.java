package de.ct.manager.schedule.flightprep.settings;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.flightprep.settings.InterfaceDtos.CheckResult;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind.FetchedBy;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Asks an interface of the server for something small, to see whether address and key work. What browsers load is checked by the browser. */
@Component
public class InterfaceCheck {

    private static final int MAX_BYTES = 5_000_000;

    private final InterfaceSettings settings;
    private final OutboundHttp http;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public InterfaceCheck(InterfaceSettings settings, OutboundHttp http) {
        this.settings = settings;
        this.http = http;
    }

    /** {@code 400} for what the server does not read, {@code 409} while it is switched off or lacks its key. */
    public CheckResult check(InterfaceKind kind) {
        if (kind.fetchedBy() != FetchedBy.SERVER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The server does not read this interface");
        }
        Connection connection = settings.connection(kind).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Switched off or without key"));
        try {
            if (!answers(kind, connection)) {
                throw new InterfaceException(InterfaceError.INVALID);
            }
            settings.succeeded(kind, false);
            return new CheckResult(null);
        } catch (InterfaceException e) {
            settings.failed(kind, e.error());
            return new CheckResult(e.error());
        }
    }

    private boolean answers(InterfaceKind kind, Connection connection) throws InterfaceException {
        return switch (kind) {
            case DWD -> new String(get(connection, "", Map.of()), StandardCharsets.UTF_8).contains("icon-d2");
            case OPEN_METEO -> json(get(connection, "forecast?latitude=50&longitude=9&hourly=temperature_2m&forecast_days=1"
                    + connection.apiKey().map(key -> "&apikey=" + URLEncoder.encode(key, StandardCharsets.UTF_8)).orElse(""), Map.of())).path("hourly").isObject();
            // the airport always reports; an empty answer means no reports
            case AVIATION_WEATHER -> json(get(connection, "metar?ids=EDDF&format=json", Map.of())).isArray();
            case OPENAIP -> json(get(connection, "airspaces?country=DE&limit=1", Map.of("x-openaip-api-key", connection.apiKey().orElseThrow()))).path("items").isArray();
            case BASE_MAP, TERRAIN, AIP_LINK -> false;
        };
    }

    private byte[] get(Connection connection, String path, Map<String, String> headers) throws InterfaceException {
        return http.get(URI.create(connection.address() + path), headers, MAX_BYTES);
    }

    private JsonNode json(byte[] body) throws InterfaceException {
        try {
            return mapper.readTree(body);
        } catch (JacksonException e) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
    }
}
