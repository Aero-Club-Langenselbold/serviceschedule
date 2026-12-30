package de.ct.manager.schedule.flightprep.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.ClubClock;
import tools.jackson.databind.JsonNode;

/**
 * Timeline, wind map, forecast of a place, wind of a route and the reports of the airports. The sources answer in their
 * real format, with invented weather: at every height the wind comes from the west with one m/s per 100 m.
 */
class ForecastIntegrationTest extends AbstractIntegrationTest {

    private static final double KNOTS = 3600 / 1852.0;

    @MockitoBean
    private OutboundHttp http;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ClubClock clock;

    private final List<URI> asked = new CopyOnWriteArrayList<>();
    /** Another one for every test: what was read before stays in memory. */
    private final String host = "w" + UUID.randomUUID().toString().substring(0, 8) + ".example.org";
    private Instant runD2 = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(Duration.ofHours(3));
    private Instant runEu = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(Duration.ofHours(6));
    private Duration availableSince = Duration.ofMinutes(30);
    private InterfaceError failure;
    private boolean forecastFails;

    @BeforeEach
    void setUpSources() throws Exception {
        jdbc.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'FLIGHT_PREPARATION')", TestTenant.ID);
        for (String kind : List.of("OPEN_METEO", "AVIATION_WEATHER")) {
            jdbc.update("INSERT INTO flight_prep_interface (id, version, tenant_id, kind, address, enabled) VALUES (?, 0, ?, ?, ?, true)", kind, TestTenant.ID, kind, "https://" + host + "/v1/");
        }
        when(http.get(any(), any(), anyInt())).thenAnswer(call -> {
            URI address = call.getArgument(0);
            asked.add(address);
            if (failure != null || (forecastFails && address.getPath().endsWith("/forecast"))) {
                throw new InterfaceException(failure == null ? InterfaceError.UNREACHABLE : failure);
            }
            return answer(address).replace('\'', '"').getBytes(StandardCharsets.UTF_8);
        });
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM tenant_module WHERE module = 'FLIGHT_PREPARATION'");
        jdbc.update("DELETE FROM flight_prep_interface");
    }

    // --- the sources

    private String answer(URI address) throws InterfaceException {
        String path = address.getPath();
        if (path.endsWith("/meta.json")) {
            assertThat(path).startsWith("/data/dwd_icon_");
            return "{'last_run_initialisation_time':%d,'last_run_availability_time':%d,'update_interval_seconds':10800}".formatted((path.contains("_d2") ? runD2 : runEu).getEpochSecond(),
                    Instant.now().minus(availableSince).getEpochSecond());
        }
        Map<String, String> query = Arrays.stream(address.getQuery().split("&")).map(part -> part.split("=", 2)).collect(Collectors.toMap(part -> part[0], part -> part[1]));
        if (path.endsWith("/metar")) {
            assertThat(query.get("bbox")).isEqualTo("43.15,-3.95,58.10,20.35");
            long time = Instant.now().minus(Duration.ofMinutes(20)).getEpochSecond();
            return "[{'icaoId':'EDDF','obsTime':%d,'altim':1017,'rawOb':'METAR EDDF 1','lat':50.045,'lon':8.598,'name':'Frankfurt/Main Arpt, HE, DE'},{'icaoId':'EDDF','obsTime':%d,'altim':1016,'rawOb':'METAR EDDF 0','lat':50.045,'lon':8.598},{'icaoId':'EDFM','obsTime':%d,'altim':null,'rawOb':'METAR EDFM','lat':49.474,'lon':8.515},{'icaoId':'EDDB','obsTime':%d,'altim':1010,'rawOb':'METAR EDDB','lat':52.38,'lon':13.53},{'icaoId':'BAD'}]"
                    .formatted(time, time - 1800, time - 7200, time);
        }
        if (path.endsWith("/taf")) {
            long now = Instant.now().getEpochSecond();
            return "[{'icaoId':'EDDF','validTimeFrom':%d,'validTimeTo':%d,'rawTAF':'TAF EDDF','lat':50.045,'lon':8.598},{'icaoId':'EDFM','validTimeFrom':%d,'validTimeTo':%d,'rawTAF':'TAF EDFM','lat':49.474,'lon':8.515}]"
                    .formatted(now - 60, now + 60_000, now - 90_000, now - 60);
        }
        String[] lats = query.get("latitude").split(",");
        String[] lons = query.get("longitude").split(",");
        boolean fine = "icon_d2".equals(query.get("models"));
        if (fine && Arrays.stream(lons).anyMatch(lon -> Double.parseDouble(lon) > 17)) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
        Instant from = LocalDateTime.parse(query.get("start_hour")).toInstant(ZoneOffset.UTC);
        Instant until = LocalDateTime.parse(query.get("end_hour")).toInstant(ZoneOffset.UTC);
        List<Instant> hours = new ArrayList<>();
        for (Instant hour = from; !hour.isAfter(until); hour = hour.plus(Duration.ofHours(1))) {
            hours.add(hour);
        }
        Instant end = fine ? runD2.plus(Duration.ofHours(48)) : runEu.plus(Duration.ofHours(120));
        String hourly = "'time':" + hours.stream().map(Instant::getEpochSecond).toList() + "," + Arrays.stream(query.get("hourly").split(","))
                .map(name -> "'" + name + "':" + hours.stream().map(hour -> hour.isAfter(end) ? "null" : value(name)).toList()).collect(Collectors.joining(","));
        String place = "{'latitude':50,'longitude':9,'elevation':200,'hourly':{" + hourly + "}}";
        return lats.length == 1 ? place : "[" + String.join(",", java.util.Collections.nCopies(lats.length, place)) + "]";
    }

    private static final Map<Integer, Integer> HEIGHTS = Map.of(1000, 100, 975, 320, 950, 540, 925, 780, 900, 1010, 850, 1480, 800, 1960, 700, 3010, 600, 4200, 500, 5570);

    private static String value(String name) {
        if (name.endsWith("hPa")) {
            int height = HEIGHTS.get(Integer.valueOf(name.replaceAll("\\D", "")));
            return name.startsWith("wind_speed") ? String.valueOf(height / 100.0) : name.startsWith("wind_direction") ? "270" : name.startsWith("geopotential") ? String.valueOf(height)
                    : name.startsWith("temperature") ? "10" : "2";
        }
        return switch (name) {
            case "wind_speed_10m" -> "2.1";
            case "wind_direction_10m" -> "270";
            case "temperature_2m" -> "16";
            case "dew_point_2m" -> "8";
            case "wind_gusts_10m" -> "5";
            default -> "0";
        };
    }

    private long asked(String part) {
        return asked.stream().filter(address -> address.toString().contains(part)).count();
    }

    // --- the requests

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("flight-preparation/" + path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode get(String path) {
        ResponseEntity<String> response = call(HttpMethod.GET, path, UserRole.ROLE_USER, null);
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(200);
        return objectMapper.readTree(response.getBody());
    }

    private static Instant hour(int later) {
        return Instant.now().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(later));
    }

    private JsonNode wind(String bbox, int later, String model) {
        return get("forecast/wind?bbox=" + bbox + "&at=" + hour(later) + "&model=" + model);
    }

    @Test
    void testTheTimelineNamesModelsAndRuns() {
        JsonNode timeline = get("forecast");
        assertThat(timeline.path("problem").isNull()).isTrue();
        assertThat(timeline.path("runs").path(0).path("model").asString()).isEqualTo("ICON_D2");
        assertThat(timeline.path("runs").path(0).path("run").asString()).isEqualTo(runD2.toString());
        assertThat(timeline.path("runs").path(1).path("run").asString()).isEqualTo(runEu.toString());
        assertThat(timeline.path("runs").path(0).path("outdated").asBoolean()).isFalse();

        List<JsonNode> steps = timeline.path("steps").valueStream().toList();
        assertThat(Instant.parse(steps.getFirst().path("at").asString())).isEqualTo(hour(0));
        Instant former = null;
        for (JsonNode step : steps) {
            Instant at = Instant.parse(step.path("at").asString());
            boolean fine = !at.isAfter(runD2.plus(Duration.ofHours(48)));
            assertThat(step.path("model").asString()).isEqualTo(fine ? "ICON_D2" : "ICON_EU");
            long lead = Duration.between(runEu, at).toHours();
            if (lead > 78) {
                assertThat(lead % 3).isZero();
            } else if (former != null) {
                assertThat(Duration.between(former, at)).isEqualTo(Duration.ofHours(1));
            }
            former = at;
        }
        // today and three more days of the club
        assertThat(steps.getLast().path("at").asString()).isLessThan(clock.today().plusDays(4).atStartOfDay(clock.zone()).toInstant().toString());
        assertThat(Duration.between(hour(0), former)).isGreaterThan(Duration.ofHours(69));

        JsonNode only = get("forecast?model=ICON_D2");
        assertThat(only.path("runs")).hasSize(1);
        assertThat(only.path("steps").valueStream().map(step -> Instant.parse(step.path("at").asString())).toList().getLast()).isEqualTo(runD2.plus(Duration.ofHours(48)));
    }

    @Test
    void testTheWindMap() {
        JsonNode map = wind("8,49,11,51", 5, "AUTO");
        assertThat(map.path("problem").isNull()).isTrue();
        assertThat(map.path("incomplete").asBoolean()).isFalse();
        assertThat(map.path("runs")).hasSize(1);
        assertThat(map.path("runs").path(0).path("run").asString()).isEqualTo(runD2.toString());
        assertThat(map.path("points").size()).isBetween(20, 130);
        JsonNode winds = map.path("points").path(0).path("winds");
        assertThat(winds).hasSize(5);
        assertThat(winds.path(0).path("speed").asDouble()).isCloseTo(2.1 * KNOTS, within(0.051));
        assertThat(winds.path(1).path("speed").asDouble()).isCloseTo(10 * KNOTS, within(0.051));
        assertThat(winds.path(4).path("speed").asDouble()).isCloseTo(30 * KNOTS, within(0.051));
        assertThat(winds.path(4).path("from").asInt()).isEqualTo(270);

        // another hour, height or a slightly smaller window needs nothing new
        long before = asked("forecast?");
        wind("8,49,11,51", 6, "AUTO");
        assertThat(asked("forecast?")).isEqualTo(before);
        assertThat(asked("meta.json")).isEqualTo(2);

        // later than the finer model reaches
        assertThat(wind("8,49,11,51", 60, "AUTO").path("points").path(0).path("model").asString()).isEqualTo("ICON_EU");
        assertThat(wind("8,49,11,51", 60, "ICON_D2").path("points")).isEmpty();
        assertThat(wind("8,49,11,51", -5, "AUTO").path("points")).as("over").isEmpty();
    }

    @Test
    void testBesideTheFinerModelTheOtherOneStepsIn() {
        JsonNode map = wind("15,49,19,51", 5, "AUTO");
        assertThat(map.path("points").valueStream().allMatch(point -> point.path("model").asString().equals(point.path("lon").asDouble() > 17 ? "ICON_EU" : "ICON_D2"))).isTrue();
        assertThat(map.path("runs")).hasSize(2);
        assertThat(map.path("problem").isNull()).isTrue();
        long before = asked("forecast?");
        assertThat(wind("15,49,19,51", 5, "ICON_D2").path("points").valueStream().allMatch(point -> point.path("lon").asDouble() <= 17)).isTrue();
        assertThat(asked("forecast?")).as("known to be outside").isEqualTo(before);
    }

    @Test
    void testTheForecastOfAPlace() {
        JsonNode point = get("forecast/point?lon=9.0123&lat=50.0077");
        assertThat(point.path("lon").asDouble()).as("rounded").isEqualTo(9.02);
        assertThat(asked.stream().map(URI::toString)).noneMatch(address -> address.contains("9.0123"));
        assertThat(point.path("elevation").asInt()).isEqualTo(200);
        assertThat(point.path("runs")).hasSize(2);
        JsonNode first = point.path("hours").path(0);
        assertThat(first.path("temperature").asDouble()).isEqualTo(16);
        assertThat(first.path("cloudBase").asInt()).as("(16 - 8) x 125").isEqualTo(1000);
        assertThat(first.path("winds")).hasSize(5);
        assertThat(first.path("profile").path(0).path("height").asInt()).as("the level at 100 m lies in the ground").isEqualTo(320);
        assertThat(first.path("profile")).hasSize(9);
        assertThat(point.path("hours").size()).isGreaterThan(45);
    }

    private static Map<String, Object> leg(double fromLat, double toLat, Integer altitude, Instant at) {
        Map<String, Object> leg = new java.util.HashMap<>(Map.of("from", Map.of("lon", 9, "lat", fromLat), "to", Map.of("lon", 9, "lat", toLat), "at", at.toString()));
        leg.put("altitude", altitude);
        return leg;
    }

    private JsonNode route(Object... legs) {
        ResponseEntity<String> response = call(HttpMethod.POST, "forecast/route", UserRole.ROLE_USER, Map.of("model", "AUTO", "legs", List.of(legs)));
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(200);
        return objectMapper.readTree(response.getBody());
    }

    @Test
    void testTheWindOfARoute() {
        Instant at = hour(3).plus(Duration.ofMinutes(20));
        JsonNode route = route(leg(50, 51, 1200, at), leg(51, 50, null, at), leg(50, 51, 150, at), leg(50, 51, 9000, at), leg(50, 51, 1200, hour(200)), leg(50, 51, 1200, hour(60)));
        JsonNode first = route.path("legs").path(0);
        assertThat(first.path("wind").path("speed").asDouble()).isCloseTo(12 * KNOTS, within(0.051));
        assertThat(first.path("wind").path("from").asInt()).isEqualTo(270);
        assertThat(first.path("at").asString()).isEqualTo(hour(3).toString());
        assertThat(first.path("model").asString()).isEqualTo("ICON_D2");
        assertThat(route.path("legs").valueStream().map(leg -> leg.path("reason").asString("")).toList()).containsExactly("", "NO_ALTITUDE", "BELOW_GROUND", "NO_DATA", "OUT_OF_TIME", "");
        assertThat(route.path("legs").path(5).path("model").asString()).isEqualTo("ICON_EU");
        assertThat(route.path("runs")).hasSize(2);
    }

    @Test
    void testAirportReports() {
        JsonNode near = get("airport-weather?lon=8.9&lat=50.1");
        assertThat(near.path("problem").isNull()).isTrue();
        assertThat(near.path("airports").valueStream().map(airport -> airport.path("icao").asString())).as("Berlin is too far").containsExactly("EDDF", "EDFM");
        JsonNode frankfurt = near.path("airports").path(0);
        assertThat(frankfurt.path("name").asString()).isEqualTo("Frankfurt/Main");
        assertThat(frankfurt.path("distanceKm").asInt()).isEqualTo(22);
        assertThat(frankfurt.path("metar").path("report").asString()).as("the newest").isEqualTo("METAR EDDF 1");
        assertThat(frankfurt.path("metar").path("qnh").asInt()).isEqualTo(1017);
        assertThat(frankfurt.path("taf").path("report").asString()).isEqualTo("TAF EDDF");
        JsonNode mannheim = near.path("airports").path(1);
        assertThat(mannheim.path("metar").path("outdated").asBoolean()).isTrue();
        assertThat(mannheim.path("metar").path("qnh").isNull()).isTrue();
        assertThat(mannheim.path("taf").isNull()).as("no longer valid").isTrue();

        get("airport-weather?lon=13&lat=52");
        assertThat(asked).as("one METAR and one TAF for everybody").hasSize(2);
        assertThat(asked.stream().map(URI::toString)).noneMatch(address -> address.contains("8.9") || address.contains("50.1"));
    }

    @Test
    void testAFailureIsNamedAndNotRepeatedAtOnce() {
        failure = InterfaceError.UNREACHABLE;
        assertThat(get("forecast").path("problem").asString()).isEqualTo("UNREACHABLE");
        assertThat(get("forecast").path("steps")).as("the page still has its hours").isNotEmpty();
        assertThat(get("forecast/point?lon=9&lat=50").path("hours")).isEmpty();
        assertThat(get("forecast/point?lon=9&lat=50").path("problem").asString()).isEqualTo("UNREACHABLE");
        assertThat(asked).hasSize(1);
        assertThat(get("airport-weather?lon=9&lat=50").path("problem").asString()).isEqualTo("UNREACHABLE");
        assertThat(jdbc.queryForList("SELECT last_error FROM flight_prep_interface", String.class)).containsExactly("UNREACHABLE", "UNREACHABLE");
    }

    @Test
    void testPlacesThatCannotBeLoadedAreNamed() {
        forecastFails = true;
        JsonNode map = wind("8,49,11,51", 5, "ICON_EU");
        assertThat(map.path("problem").asString()).isEqualTo("UNREACHABLE");
        assertThat(map.path("incomplete").asBoolean()).isTrue();
        assertThat(route(leg(50, 51, 1200, hour(2))).path("legs").path(0).path("reason").asString()).isEqualTo("NO_DATA");
    }

    @Test
    void testARunCountsOnlyOnceItIsEverywhere() {
        availableSince = Duration.ofMinutes(5);
        assertThat(get("forecast").path("runs").path(0).path("run").asString()).isEqualTo(runD2.minus(Duration.ofHours(3)).toString());
    }

    @Test
    void testAnOldRunIsMarked() {
        runEu = hour(-15);
        assertThat(get("forecast?model=ICON_EU").path("runs").path(0).path("outdated").asBoolean()).isTrue();
        assertThat(get("forecast/point?lon=9&lat=50&model=ICON_EU").path("runs").path(0).path("outdated").asBoolean()).isTrue();
    }

    @Test
    void testSwitchedOffAsksNothing() throws Exception {
        jdbc.update("UPDATE flight_prep_interface SET enabled = false");
        for (String path : List.of("forecast", "forecast/wind?bbox=8,49,11,51&at=" + hour(1), "forecast/point?lon=9&lat=50", "airport-weather?lon=9&lat=50")) {
            assertThat(get(path).path("problem").asString()).as(path).isEqualTo("OFF");
        }
        assertThat(route(leg(50, 51, 1200, hour(2))).path("problem").asString()).isEqualTo("OFF");
        verify(http, never()).get(any(), any(), anyInt());
    }

    @Test
    void testSettingsTellThatItWorks() {
        get("forecast");
        assertThat(jdbc.queryForObject("SELECT last_success_at IS NOT NULL FROM flight_prep_interface WHERE kind = 'OPEN_METEO'", Boolean.class)).isTrue();
    }

    @Test
    void testInvalidRequests() {
        for (String path : List.of("forecast?model=GFS", "forecast/wind?bbox=1,2&at=" + hour(1), "forecast/wind?bbox=8,49,11,51&at=x", "forecast/point?lon=200&lat=50", "forecast/point?lon=NaN&lat=50",
                "airport-weather?lon=9&lat=x")) {
            assertThat(call(HttpMethod.GET, path, UserRole.ROLE_USER, null).getStatusCode().value()).as(path).isEqualTo(400);
        }
        for (Object body : List.of(Map.of("model", "AUTO", "legs", List.of()), Map.of("legs", List.of(leg(50, 51, 1000, hour(1)))), Map.of("model", "AUTO", "legs", List.of(leg(50, 99, 1000, hour(1)))))) {
            assertThat(call(HttpMethod.POST, "forecast/route", UserRole.ROLE_USER, body).getStatusCode().value()).isEqualTo(400);
        }
        assertThat(call(HttpMethod.GET, "forecast", null, null).getStatusCode().value()).isEqualTo(401);
    }
}
