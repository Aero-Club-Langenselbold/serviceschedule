package de.ct.manager.schedule.flightprep.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.flightprep.aviation.AirportReportSource;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Hour;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Level;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.PlaceForecast;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Position;
import de.ct.manager.schedule.flightprep.forecast.RasterStore.Raster;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.PostgresApplication;
import lombok.extern.slf4j.Slf4j;

/**
 * A fine Saturday morning: 100 members open the map at the same moment, look at the thermals of some hours, at a place and
 * check a route. Over HTTP and on PostgreSQL with the pool of the production (10 connections); the sources answer after a
 * third of a second. Prints the times it took.
 */
@Tag("postgres")
@Timeout(300)
@Slf4j
class FlightPreparationLoadPostgresTest extends AbstractIntegrationTest {

    private static final int MEMBERS = 100;
    /** What a browser asks for at the same time. */
    private static final int PER_MEMBER = 6;
    private static final int AIRSPACES = 4_000;
    private static final String ADDRESS = "https://load.example.org/m/";
    private static final PostgreSQLContainer POSTGRES = PostgresApplication.start();
    @TempDir
    private static Path directory;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresApplication.register(registry, POSTGRES);
        registry.add("app.flightPreparationDirectory", directory::toString);
    }

    @MockitoBean
    private ForecastSource source;
    @MockitoBean
    private AirportReportSource airports;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private RasterStore store;
    @Autowired
    private JwtUtils jwt;

    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).executor(Executors.newVirtualThreadPerTaskExecutor()).build();
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
    private final Map<String, List<Long>> times = new ConcurrentHashMap<>();
    private final List<String> refused = new CopyOnWriteArrayList<>();

    private void prepare() throws Exception {
        jdbc.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'FLIGHT_PREPARATION')", TestTenant.ID);
        jdbc.update("INSERT INTO flight_prep_interface (id, kind, address) VALUES ('load', 'DWD', ?)", ADDRESS);
        jdbc.batchUpdate("INSERT INTO flight_prep_airspace (id, name, country, airspace_type, airspace_class, airspace_group, lower_value, lower_unit, lower_datum, upper_value, upper_unit, "
                + "upper_datum, lower_metres, on_demand, on_request, by_notam, min_lon, min_lat, max_lon, max_lat, geometry) "
                + "VALUES (?, ?, 'DE', 'CTR', 'D', 'CONTROLLED', 0, 'FT', 'GND', 6500, 'FT', 'MSL', 0, false, false, false, ?, ?, ?, ?, ?)", IntStream.range(0, AIRSPACES).mapToObj(index -> {
                    double west = 5 + index % 100 * 0.1;
                    double south = 47 + index / 100 * 0.2;
                    String ring = String.join(",", IntStream.rangeClosed(0, 60)
                            .mapToObj(point -> "[" + (west + 0.1 + 0.1 * Math.cos(point * Math.PI / 30)) + "," + (south + 0.1 + 0.1 * Math.sin(point % 60 * Math.PI / 30)) + "]").toList());
                    // the rounding of the cosine must not leave the ring open
                    String closed = ring.substring(0, ring.lastIndexOf(",[")) + "," + ring.substring(0, ring.indexOf("]") + 1);
                    return new Object[] { "a" + index, "Space " + index, west, south, west + 0.2, south + 0.2, "{\"type\":\"Polygon\",\"coordinates\":[[" + closed + "]]}" };
                }).toList());

        Instant run = now.minus(3, ChronoUnit.HOURS);
        for (int hour = 0; hour < 6; hour++) {
            short[][] grids = new short[ThermalValue.values().length][RegularGrid.of(WeatherModel.ICON_D2).size()];
            for (ThermalValue value : ThermalValue.values()) {
                for (int cell = 0; cell < grids[0].length; cell++) {
                    grids[value.ordinal()][cell] = value.encode(cell % 3);
                }
            }
            store.write(new Raster(ADDRESS, WeatherModel.ICON_D2, run, now.plus(hour, ChronoUnit.HOURS)), grids);
        }
        store.finish(ADDRESS, WeatherModel.ICON_D2, run, 1);

        when(source.run(any(), any())).thenReturn(run);
        when(source.load(any(), any(), any(), any(), any(), anyInt())).thenAnswer(call -> {
            Thread.sleep(300);
            Instant from = call.getArgument(4);
            List<Hour> hours = IntStream.range(0, call.getArgument(5)).mapToObj(hour -> new Hour(from.plus(hour, ChronoUnit.HOURS), 3, 1, 8, 20, 10, 50, 30, 20, 10, 0, 100,
                    IntStream.rangeClosed(1, 10).mapToObj(level -> new Level(level * 500, level, 0, 20 - level * 3, 10 - level * 3)).toList())).toList();
            return Collections.nCopies(call.<List<Position>>getArgument(3).size(), new PlaceForecast(200, hours));
        });
        when(airports.metars(any(), any())).thenReturn(List.of());
        when(airports.tafs(any(), any())).thenReturn(List.of());
    }

    private String member(int index) {
        String id = "load-%03d".formatted(index);
        String email = id + "@test.com";
        jdbc.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", id, email);
        jdbc.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES (?, 0, ?, ?)", id, TestTenant.ID, id);
        jdbc.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_USER')", id);
        return jwt.generateJwtToken(new UserDetailsImpl(email, email, "", List.of()));
    }

    private void ask(String token, String path, String body) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(createURLWithPort("flight-preparation/" + path))).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).timeout(Duration.ofSeconds(60));
            if (body != null) {
                request.header(HttpHeaders.CONTENT_TYPE, "application/json").POST(HttpRequest.BodyPublishers.ofString(body.replace('\'', '"')));
            }
            long start = System.nanoTime();
            int status = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray()).statusCode();
            times.computeIfAbsent(path.replaceAll("\\?.*", ""), key -> Collections.synchronizedList(new ArrayList<>())).add(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
            if (status != 200) {
                refused.add(path + " " + status);
            }
        } catch (Exception e) {
            refused.add(path + " " + e);
        }
    }

    /** The requests of one member in groups, each of them follows on the one before. */
    private List<List<Runnable>> visit(String token, int member) {
        double west = 6 + member % 10 * 0.5;
        double south = 48 + member / 10 * 0.4;
        String bbox = "bbox=" + west + "," + south + "," + (west + 3) + "," + (south + 2);
        String leg = "'from':{'lon':%s,'lat':%s},'to':{'lon':%s,'lat':%s},'altitude':1500".formatted(west, south, west + 1, south + 0.5);
        List<Runnable> tiles = new ArrayList<>();
        for (int hour = 0; hour < 3; hour++) {
            String of = "&model=ICON_D2&run=" + now.minus(3, ChronoUnit.HOURS) + "&at=" + now.plus((member + hour) % 6, ChronoUnit.HOURS);
            for (int tile = 0; tile < 6; tile++) {
                String place = "&z=7&x=" + (66 + (member + tile) % 5) + "&y=" + (42 + (member + tile) % 4);
                tiles.add(() -> ask(token, "thermals/tile?layer=CLIMB" + place + of, null));
            }
        }
        return List.of(
                List.of(() -> ask(token, "map", null)),
                List.of(() -> ask(token, "airspaces?" + bbox, null), () -> ask(token, "airfields?" + bbox, null), () -> ask(token, "forecast", null), () -> ask(token, "thermals", null)),
                tiles,
                List.of(() -> ask(token, "forecast/wind?" + bbox + "&at=" + now.plus(member % 6, ChronoUnit.HOURS), null)),
                List.of(() -> ask(token, "thermals/point?lon=" + west + "&lat=" + south, null), () -> ask(token, "airport-weather?lon=" + west + "&lat=" + south, null),
                        () -> ask(token, "airspace-check", "{'legs':[{" + leg + "}]}"), () -> ask(token, "forecast/route", "{'model':'AUTO','legs':[{" + leg + ",'at':'" + now.plus(2, ChronoUnit.HOURS) + "'}]}")));
    }

    @Test
    void testAHundredMembersPrepareTheirFlightAtOnce() throws Exception {
        prepare();
        List<String> tokens = IntStream.range(0, MEMBERS).mapToObj(this::member).toList();
        long start = System.nanoTime();
        try (ExecutorService members = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> visits = new ArrayList<>();
            for (int index = 0; index < MEMBERS; index++) {
                List<List<Runnable>> steps = visit(tokens.get(index), index);
                visits.add(members.submit(() -> {
                    try (ExecutorService browser = Executors.newFixedThreadPool(PER_MEMBER, Thread.ofVirtual().factory())) {
                        for (List<Runnable> step : steps) {
                            browser.invokeAll(step.stream().map(Executors::callable).toList());
                        }
                    }
                    return null;
                }));
            }
            for (Future<?> visit : visits) {
                visit.get(120, TimeUnit.SECONDS);
            }
        }
        long all = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        StringBuilder report = new StringBuilder("Load of %d members: everything answered in %d ms".formatted(MEMBERS, all));
        long worst = 0;
        for (Map.Entry<String, List<Long>> request : new TreeMap<>(times).entrySet()) {
            long[] sorted = request.getValue().stream().mapToLong(Long::longValue).sorted().toArray();
            long most = sorted[sorted.length * 95 / 100];
            report.append("%n  %-18s %5d requests, median %5d ms, 95 %% %5d ms, slowest %5d ms".formatted(request.getKey(), sorted.length, sorted[sorted.length / 2], most, sorted[sorted.length - 1]));
            worst = Math.max(worst, most);
        }
        log.warn(report.toString());
        assertThat(refused).isEmpty();
        assertThat(times.values().stream().mapToInt(List::size).sum()).isEqualTo(MEMBERS * 28);
        // generous: the computer of the tests also is the one that asks
        assertThat(worst).isLessThan(10_000);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM flight_prep_interface WHERE last_error IS NOT NULL", Integer.class)).isZero();
    }
}
