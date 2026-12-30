package de.ct.manager.schedule.flightprep.forecast;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import de.ct.manager.schedule.flightprep.forecast.RasterStore.Raster;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.CloudSource;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.ThermalHint;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.ClubClock;
import tools.jackson.databind.JsonNode;

/** What the pages get of stored maps, here the same values everywhere. How they are made: ThermalIngestUnitTest. */
class ThermalIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private RasterStore store;
    @Autowired
    private ClubClock clock;

    /** Another one for every test. */
    private final String address = "https://t" + UUID.randomUUID() + ".example.org/m/";
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);

    @BeforeEach
    void setUp() {
        jdbc.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'FLIGHT_PREPARATION')", TestTenant.ID);
        jdbc.update("INSERT INTO flight_prep_interface (id, version, tenant_id, kind, address, enabled) VALUES ('DWD', 0, ?, 'DWD', ?, true)", TestTenant.ID, address);
    }

    @AfterEach
    void cleanUp() throws IOException {
        jdbc.update("DELETE FROM tenant_module WHERE module = 'FLIGHT_PREPARATION'");
        jdbc.update("DELETE FROM flight_prep_interface");
        store.forgetUnused(java.util.Set.of(), Instant.now().plus(Duration.ofDays(1)));
    }

    private void write(WeatherModel model, Instant run, double climb, Instant... hours) throws IOException {
        for (Instant hour : hours) {
            short[][] grids = new short[ThermalValue.values().length][RegularGrid.of(model).size()];
            for (ThermalValue value : ThermalValue.values()) {
                Arrays.fill(grids[value.ordinal()], value.encode(switch (value) {
                    case CLIMB -> climb;
                    case TOP, CEILING -> 1800;
                    case CLOUD_BASE -> Double.NaN;
                    case CONDENSATION -> 2200;
                    case CLOUD_SOURCE -> CloudSource.BLUE.ordinal();
                    case HINT -> ThermalHint.SHOWERS.ordinal();
                    case RAIN -> 0.25;
                    case TEMPERATURE -> 24.5;
                    default -> 100;
                }));
            }
            store.write(new Raster(address, model, run, hour), grids);
        }
        store.finish(address, model, run, 2);
    }

    private ResponseEntity<JsonNode> call(String path) {
        return restTemplate.exchange(createURLWithPort("flight-preparation/thermals" + path), HttpMethod.GET, new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_USER)), JsonNode.class);
    }

    private static List<String> texts(JsonNode list, String field) {
        return StreamSupport.stream(list.spliterator(), false).map(item -> item.path(field).asString()).toList();
    }

    @Test
    void testTimelineTakesTheFinerModelAndMarksWhatIsLessCertain() throws IOException {
        Instant runD2 = now.minus(3, ChronoUnit.HOURS);
        Instant runEu = now.minus(6, ChronoUnit.HOURS);
        Instant third = clock.today().plusDays(2).atTime(12, 0).atZone(clock.zone()).toInstant();
        Instant interpolated = now.plus(74, ChronoUnit.HOURS); // 80 hours after the run
        write(WeatherModel.ICON_D2, runD2, 1.5, now.minus(1, ChronoUnit.HOURS), now, now.plus(1, ChronoUnit.HOURS));
        write(WeatherModel.ICON_EU, runEu, 0.5, now.plus(1, ChronoUnit.HOURS), now.plus(2, ChronoUnit.HOURS), third, interpolated, now.plus(120, ChronoUnit.HOURS));

        JsonNode timeline = call("").getBody();
        assertThat(timeline.path("problem").isNull()).isTrue();
        // without the hour that is over and the one after the last day
        assertThat(texts(timeline.path("steps"), "at")).startsWith(now.toString(), now.plus(1, ChronoUnit.HOURS).toString(), now.plus(2, ChronoUnit.HOURS).toString())
                .doesNotContain(now.plus(120, ChronoUnit.HOURS).toString());
        assertThat(texts(timeline.path("steps"), "model")).startsWith("ICON_D2", "ICON_D2", "ICON_EU");
        assertThat(texts(timeline.path("runs"), "run")).containsExactly(runD2.toString(), runEu.toString());
        assertThat(timeline.path("runs").path(0).path("outdated").asBoolean()).isFalse();
        assertThat(Instant.parse(timeline.path("runs").path(0).path("loadedAt").asString())).isBetween(Instant.now().minusSeconds(120), Instant.now().plusSeconds(1));
        for (JsonNode step : timeline.path("steps")) {
            LocalDate day = Instant.parse(step.path("at").asString()).atZone(clock.zone()).toLocalDate();
            assertThat(step.path("uncertain").asBoolean()).isEqualTo(!day.isBefore(clock.today().plusDays(2)));
            assertThat(step.path("interpolated").asBoolean()).isEqualTo(step.path("at").asString().equals(interpolated.toString()));
        }
        assertThat(texts(timeline.path("layers"), "layer")).containsExactly("CLIMB", "CEILING", "CLOUD_BASE", "COVER", "HINTS");
        assertThat(timeline.path("layers").path(0).path("legend").path(1).path("from").asDouble()).isEqualTo(0.5);
        assertThat(timeline.path("layers").path(0).path("legend").path(1).path("color").asString()).isEqualTo("#f7b384");
        assertThat(timeline.path("layers").path(0).path("densities")).isEmpty();
        assertThat(timeline.path("layers").path(3).path("legend").path(0).path("code").asString()).isEqualTo("NO_CLIMB");
        assertThat(timeline.path("layers").path(3).path("densities").path(0).path("from").asDouble()).isEqualTo(12.5);
        assertThat(timeline.path("layers").path(4).path("legend").path(2).path("code").asString()).isEqualTo("THUNDERSTORMS");
        assertThat(timeline.path("ownSink").asDouble()).isEqualTo(1.0);
    }

    @Test
    void testPoint() throws IOException {
        write(WeatherModel.ICON_EU, now.minus(20, ChronoUnit.HOURS), 1.53, now);

        JsonNode point = call("/point?lon=9.06&lat=50.18").getBody();
        assertThat(point.path("terrain").asInt()).isEqualTo(100);
        // it should have been replaced long ago
        assertThat(point.path("runs").path(0).path("outdated").asBoolean()).isTrue();
        JsonNode hour = point.path("hours").path(0);
        assertThat(hour.path("step").path("model").asString()).isEqualTo("ICON_EU");
        assertThat(hour.path("climb").asDouble()).isEqualTo(1.53);
        assertThat(hour.path("ceiling").asInt()).isEqualTo(1800);
        assertThat(hour.path("cloudBase").isNull()).isTrue();
        assertThat(hour.path("cloudSource").asString()).isEqualTo("BLUE");
        assertThat(hour.path("condensation").asInt()).isEqualTo(2200);
        assertThat(hour.path("hint").asString()).isEqualTo("SHOWERS");
        assertThat(hour.path("rain").asDouble()).isEqualTo(0.25);
        assertThat(hour.path("temperature").asDouble()).isEqualTo(24.5);

        assertThat(call("/point?lon=30&lat=50").getBody().path("hours")).isEmpty();
        assertThat(call("/point?lon=NaN&lat=50").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testTiles() throws IOException {
        Instant run = now.minus(3, ChronoUnit.HOURS);
        write(WeatherModel.ICON_EU, run, 1.5, now);
        String hour = "&model=ICON_EU&run=" + run + "&at=" + now;

        ResponseEntity<byte[]> tile = restTemplate.exchange(createURLWithPort("flight-preparation/thermals/tile?layer=CLIMB&z=7&x=67&y=43" + hour), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_USER)), byte[].class);
        assertThat(tile.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(tile.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
        assertThat(tile.getHeaders().getCacheControl()).contains("max-age=86400").contains("private");
        assertThat(tile.getBody()).startsWith(0x89, 'P', 'N', 'G');

        assertThat(call("/tile?layer=CLIMB&z=7&x=67&y=43&model=ICON_EU&at=" + now + "&run=" + now).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(call("/tile?layer=CLIMB&z=8&x=67&y=43" + hour).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(call("/tile?layer=CLIMB&z=7&x=128&y=43" + hour).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(call("/tile?layer=SOMETHING&z=7&x=67&y=43" + hour).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testWithoutData() {
        JsonNode timeline = call("").getBody();
        assertThat(timeline.path("problem").isNull()).isTrue();
        assertThat(timeline.path("steps")).isEmpty();
        jdbc.update("UPDATE flight_prep_interface SET last_error = 'UNREACHABLE', last_error_at = CURRENT_TIMESTAMP");
        assertThat(call("").getBody().path("problem").asString()).isEqualTo("UNREACHABLE");
    }

    @Test
    void testSwitchedOffShowsNothingAtAll() throws IOException {
        Instant run = now.minus(3, ChronoUnit.HOURS);
        write(WeatherModel.ICON_EU, run, 1.5, now);
        jdbc.update("UPDATE flight_prep_interface SET enabled = false");
        assertThat(call("").getBody().path("problem").asString()).isEqualTo("OFF");
        assertThat(call("").getBody().path("steps")).isEmpty();
        assertThat(call("/point?lon=9&lat=50").getBody().path("problem").asString()).isEqualTo("OFF");
        assertThat(call("/tile?layer=CLIMB&z=7&x=67&y=43&model=ICON_EU&run=" + run + "&at=" + now).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void testWithoutTheModule() {
        jdbc.update("DELETE FROM tenant_module WHERE module = 'FLIGHT_PREPARATION'");
        assertThat(call("").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
