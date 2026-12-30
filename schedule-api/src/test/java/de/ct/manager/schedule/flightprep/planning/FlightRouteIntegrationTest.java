package de.ct.manager.schedule.flightprep.planning;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import tools.jackson.databind.JsonNode;

/** Routes, the airspaces along them and the aircraft over HTTP. */
class FlightRouteIntegrationTest extends AbstractIntegrationTest {

    private static final String ROUTES = "flight-preparation/routes";
    private static final String AIRCRAFT = "flight-preparation/aircraft";
    private static final String CONTENT = """
            {"points":[{"name":"Aichach","lon":11.13,"lat":48.46,"elevation":450},{"name":"Stillberghof","lon":10.8,"lat":48.71}],
             "legs":[{"altitude":1000,"windFrom":300,"windSpeed":10.8,"variation":3,"tas":70,"qnh":1013,"notes":"Donau"}],
             "aircraft":{"type":"ASK 21","registration":"D-0021","deviations":[{"heading":90,"deviation":-2.5}]},"weather":"blau"}""";

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void switchOn() {
        jdbc.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'FLIGHT_PREPARATION')", TestTenant.ID);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM tenant_module WHERE module = 'FLIGHT_PREPARATION'");
        jdbc.update("DELETE FROM tenant_membership_permission");
        for (String table : List.of("route", "aircraft", "interface", "airspace")) {
            jdbc.update("DELETE FROM flight_prep_" + table);
        }
        jdbc.update("DELETE FROM maintenance_aircraft WHERE id IN ('fp-1', 'fp-2')");
        jdbc.update("DELETE FROM tenant_membership_role WHERE membership_id = 'leaver'");
        jdbc.update("DELETE FROM tenant_membership WHERE id = 'leaver'");
        jdbc.update("DELETE FROM auth_user WHERE id = 'leaver'");
    }

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, String body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private int status(HttpMethod method, String path, UserRole role, String body) {
        return call(method, path, createHeadersWithToken(role), body).getStatusCode().value();
    }

    private JsonNode ok(HttpMethod method, String path, UserRole role, String body) {
        ResponseEntity<String> response = call(method, path, createHeadersWithToken(role), body);
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(200);
        return objectMapper.readTree(response.getBody());
    }

    private static String route(String name, boolean shared, Integer version, String content) {
        return "{\"name\":\"%s\",\"shared\":%s,\"version\":%s,\"content\":%s}".formatted(name, shared, version, content);
    }

    private String create(boolean shared) {
        return ok(HttpMethod.POST, ROUTES, UserRole.ROLE_USER, route(" Dreieck ", shared, null, CONTENT)).path("route").path("id").asString();
    }

    // --- routes

    @Test
    void testARouteIsStoredWithItsCalculation() {
        String id = create(false);

        JsonNode loaded = ok(HttpMethod.GET, ROUTES + "/" + id, UserRole.ROLE_USER, null);
        assertThat(loaded.path("route").path("name").asString()).isEqualTo("Dreieck");
        assertThat(loaded.path("route").path("mine").asBoolean()).isTrue();
        assertThat(loaded.path("route").path("owner").isNull()).isTrue();
        JsonNode content = loaded.path("content");
        assertThat(content.path("points").path(0).path("lon").asDouble()).isEqualTo(11.13);
        assertThat(content.path("points").path(1).path("elevation").isNull()).isTrue();
        assertThat(content.path("legs").path(0).path("windSpeed").asDouble()).isEqualTo(10.8);
        assertThat(content.path("legs").path(0).path("course").isNull()).isTrue();
        assertThat(content.path("aircraft").path("deviations").path(0).path("deviation").asDouble()).isEqualTo(-2.5);
        assertThat(content.toString()).doesNotContain("omplete");

        JsonNode list = ok(HttpMethod.GET, ROUTES, UserRole.ROLE_USER, null);
        assertThat(list).hasSize(1);
        assertThat(list.path(0).path("points").toString()).isEqualTo("[\"Aichach\",\"Stillberghof\"]");

        assertThat(ok(HttpMethod.PUT, ROUTES + "/" + id, UserRole.ROLE_USER, route("Neu", false, 0, CONTENT)).path("version").asInt()).isEqualTo(1);
        assertThat(status(HttpMethod.PUT, ROUTES + "/" + id, UserRole.ROLE_USER, route("Alt", false, 0, CONTENT))).isEqualTo(409);
        assertThat(status(HttpMethod.PUT, ROUTES + "/" + id, UserRole.ROLE_USER, route("Alt", false, null, CONTENT))).isEqualTo(409);
        assertThat(status(HttpMethod.DELETE, ROUTES + "/" + id, UserRole.ROLE_USER, null)).isEqualTo(204);
        assertThat(status(HttpMethod.GET, ROUTES + "/" + id, UserRole.ROLE_USER, null)).isEqualTo(404);
    }

    /** Not even an administrator learns that there is one. */
    @Test
    void testAPrivateRouteIsUnknownToEverybodyElse() {
        String id = create(false);
        assertThat(ok(HttpMethod.GET, ROUTES, UserRole.ROLE_ADMIN, null)).isEmpty();
        assertThat(status(HttpMethod.GET, ROUTES + "/" + id, UserRole.ROLE_ADMIN, null)).isEqualTo(404);
        assertThat(status(HttpMethod.PUT, ROUTES + "/" + id, UserRole.ROLE_ADMIN, route("x", true, 0, CONTENT))).isEqualTo(404);
        assertThat(status(HttpMethod.DELETE, ROUTES + "/" + id, UserRole.ROLE_ADMIN, null)).isEqualTo(404);
        assertThat(status(HttpMethod.GET, ROUTES + "/" + id, UserRole.ROLE_USER, null)).isEqualTo(200);
    }

    @Test
    void testASharedRouteIsReadByAllAndOnlyChangedByItsMember() {
        String id = create(true);
        JsonNode summary = ok(HttpMethod.GET, ROUTES, UserRole.ROLE_ADMIN, null).path(0);
        assertThat(summary.path("mine").asBoolean()).isFalse();
        assertThat(summary.path("deletable").asBoolean()).isTrue();
        assertThat(summary.path("owner").asString()).isNotBlank();
        assertThat(ok(HttpMethod.GET, ROUTES + "/" + id, UserRole.ROLE_ADMIN, null).path("content").path("points")).hasSize(2);
        assertThat(status(HttpMethod.PUT, ROUTES + "/" + id, UserRole.ROLE_ADMIN, route("x", true, 0, CONTENT))).isEqualTo(403);
        assertThat(status(HttpMethod.DELETE, ROUTES + "/" + id, UserRole.ROLE_ADMIN, null)).isEqualTo(204);

        // the route of an administrator, read by a member without the right
        String other = ok(HttpMethod.POST, ROUTES, UserRole.ROLE_ADMIN, route("Admin", true, null, CONTENT)).path("route").path("id").asString();
        assertThat(ok(HttpMethod.GET, ROUTES + "/" + other, UserRole.ROLE_USER, null).path("route").path("deletable").asBoolean()).isFalse();
        assertThat(status(HttpMethod.DELETE, ROUTES + "/" + other, UserRole.ROLE_USER, null)).isEqualTo(403);
    }

    @Test
    void testWorkingAsAnotherUserShowsOnlySharedRoutes() {
        create(false);
        String shared = create(true);
        String token = ok(HttpMethod.POST, "user/1234/impersonate", UserRole.ROLE_ADMIN, null).path("token").asString();
        HttpHeaders headers = createHeadersWithToken(UserRole.ROLE_USER);
        headers.setBearerAuth(token);

        JsonNode list = objectMapper.readTree(call(HttpMethod.GET, ROUTES, headers, null).getBody());
        assertThat(list).hasSize(1);
        assertThat(list.path(0).path("id").asString()).isEqualTo(shared);
        assertThat(list.path(0).path("mine").asBoolean()).isFalse();
        assertThat(call(HttpMethod.POST, ROUTES, headers, route("x", false, null, CONTENT)).getStatusCode().value()).isEqualTo(403);
        assertThat(call(HttpMethod.DELETE, ROUTES + "/" + shared, headers, null).getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void testPrivateRoutesGoWithTheMembership() {
        String kept = create(false);
        jdbc.update("INSERT INTO auth_user (id, version, username, password) VALUES ('leaver', 0, 'leaver@test.com', 'x')");
        jdbc.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('leaver', 0, ?, 'leaver')", TestTenant.ID);
        jdbc.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('leaver', 'ROLE_USER')");
        for (boolean shared : new boolean[] { true, false }) {
            jdbc.update("INSERT INTO flight_prep_route (id, version, tenant_id, user_id, name, shared, updated_at, content) VALUES (?, 0, ?, 'leaver', 'x', ?, CURRENT_TIMESTAMP, ?)",
                    shared ? "shared" : "private", TestTenant.ID, shared, CONTENT);
        }
        assertThat(status(HttpMethod.DELETE, "user/leaver", UserRole.ROLE_ADMIN, null)).isLessThan(300);
        assertThat(jdbc.queryForList("SELECT id FROM flight_prep_route", String.class)).containsExactlyInAnyOrder(kept, "shared");
        assertThat(ok(HttpMethod.GET, ROUTES, UserRole.ROLE_ADMIN, null).path(0).path("id").asString()).isEqualTo("shared");
    }

    @Test
    void testInvalidRoutes() {
        for (String content : List.of(
                // a leg is missing, only one place, half a position
                CONTENT.replaceFirst("\"legs\":\\[.*]", "\"legs\":[]"), "{\"points\":[{\"name\":\"A\"}],\"legs\":[],\"aircraft\":{\"deviations\":[]}}", CONTENT.replace("\"lat\":48.46,", ""),
                CONTENT.replace("\"windFrom\":300", "\"windFrom\":400"), CONTENT.replace("48.46", "91"), CONTENT.replace("\"heading\":90", "\"heading\":500"), "null")) {
            assertThat(status(HttpMethod.POST, ROUTES, UserRole.ROLE_USER, route("x", false, null, content))).as(content).isEqualTo(400);
        }
        assertThat(status(HttpMethod.POST, ROUTES, UserRole.ROLE_USER, route(" ", false, null, CONTENT))).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flight_prep_route", Integer.class)).isZero();
    }

    // --- airspaces

    @Test
    void testTheAirspacesAlongARoute() {
        String request = "{\"legs\":[{\"from\":{\"lon\":9,\"lat\":50},\"to\":{\"lon\":9,\"lat\":51},\"altitude\":500}]}";
        assertThat(ok(HttpMethod.POST, "flight-preparation/airspace-check", UserRole.ROLE_USER, request).path("available").asBoolean()).isFalse();

        jdbc.update("INSERT INTO flight_prep_interface (id, version, tenant_id, kind, enabled, data_loaded_at) VALUES ('i', 0, ?, 'OPENAIP', true, CURRENT_TIMESTAMP)", TestTenant.ID);
        jdbc.update("INSERT INTO flight_prep_airspace (tenant_id, id, name, country, airspace_type, airspace_class, airspace_group, lower_value, lower_unit, lower_datum, upper_value, upper_unit, "
                + "upper_datum, lower_metres, on_demand, on_request, by_notam, min_lon, min_lat, max_lon, max_lat, geometry) "
                + "VALUES (?, 'ctr', 'Musterstadt', 'DE', 'CTR', 'D', 'CONTROLLED', 0, 'FT', 'GND', 2500, 'FT', 'MSL', 0, false, false, false, 8.9, 50.2, 9.1, 50.4, ?)", TestTenant.ID,
                "{\"type\":\"Polygon\",\"coordinates\":[[[8.9,50.2],[9.1,50.2],[9.1,50.4],[8.9,50.4],[8.9,50.2]]]}");
        JsonNode check = ok(HttpMethod.POST, "flight-preparation/airspace-check", UserRole.ROLE_USER, request);
        assertThat(check.path("available").asBoolean()).isTrue();
        JsonNode crossing = check.path("legs").path(0).path("crossings").path(0);
        assertThat(crossing.path("airspace").path("id").asString()).isEqualTo("ctr");
        assertThat(crossing.path("relation").asString()).isEqualTo("INSIDE");
        assertThat(crossing.path("sections")).hasSize(1);

        for (String invalid : List.of("{\"legs\":[]}", "{}", request.replace("51", "89"), request.replace("51", "10"))) {
            assertThat(status(HttpMethod.POST, "flight-preparation/airspace-check", UserRole.ROLE_USER, invalid)).as(invalid).isEqualTo(400);
        }
    }

    // --- aircraft

    private static String aircraft(String registration, String deviations, Integer version) {
        return "{\"type\":\"ASK 21\",\"registration\":\"%s\",\"glideRatio\":34,\"glideSpeed\":90,\"minSink\":0.65,\"cruiseSpeed\":100,\"deviations\":%s,\"version\":%s}".formatted(registration, deviations, version);
    }

    @Test
    void testOnlyTheRightKeepsTheAircraft() {
        String body = aircraft("D-0021", "[{\"heading\":360,\"deviation\":1},{\"heading\":90,\"deviation\":-2.5}]", null);
        assertThat(status(HttpMethod.POST, AIRCRAFT, UserRole.ROLE_USER, body)).isEqualTo(403);
        jdbc.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')");
        JsonNode item = ok(HttpMethod.POST, AIRCRAFT, UserRole.ROLE_USER, body).path(0);
        jdbc.update("DELETE FROM tenant_membership_permission");
        assertThat(item.path("deviations").toString()).isEqualTo("[{\"heading\":0,\"deviation\":1.0},{\"heading\":90,\"deviation\":-2.5}]");

        String path = AIRCRAFT + "/" + item.path("id").asString();
        assertThat(ok(HttpMethod.GET, AIRCRAFT, UserRole.ROLE_USER, null)).hasSize(1);
        assertThat(status(HttpMethod.PUT, path, UserRole.ROLE_USER, aircraft("D-0022", "[]", 0))).isEqualTo(403);
        assertThat(status(HttpMethod.DELETE, path, UserRole.ROLE_USER, null)).isEqualTo(403);

        assertThat(ok(HttpMethod.PUT, path, UserRole.ROLE_ADMIN, aircraft("D-0022", "[]", 0)).path(0).path("registration").asString()).isEqualTo("D-0022");
        assertThat(status(HttpMethod.PUT, path, UserRole.ROLE_ADMIN, aircraft("D-0023", "[]", 0))).isEqualTo(409);
        assertThat(status(HttpMethod.POST, AIRCRAFT, UserRole.ROLE_ADMIN, aircraft("d-0022", "[]", null))).isEqualTo(409);
        // 0 and 360 are the same heading
        assertThat(status(HttpMethod.POST, AIRCRAFT, UserRole.ROLE_ADMIN, aircraft("D-0024", "[{\"heading\":0,\"deviation\":1},{\"heading\":360,\"deviation\":1}]", null))).isEqualTo(400);
        assertThat(ok(HttpMethod.DELETE, path, UserRole.ROLE_ADMIN, null)).isEmpty();
    }

    @Test
    void testTheAircraftOfTheClubKeepTheirNameAndGetValues() {
        jdbc.update("INSERT INTO maintenance_aircraft (id, version, tenant_id, category, aircraft_type, registration, created_at) VALUES ('fp-1', 0, ?, 'AIRCRAFT', 'LS 4', 'D-4711', CURRENT_TIMESTAMP),"
                + " ('fp-2', 0, ?, 'VEHICLE', 'Traktor', 'Lepo', CURRENT_TIMESTAMP)", TestTenant.ID, TestTenant.ID);
        String club = "flight-preparation/club-aircraft/";
        String body = """
                {"glideRatio":40.5,"glideSpeed":100,"cruiseSpeed":110,"deviations":[{"heading":360,"deviation":2}],"ballast":{"litres":130,"glideSpeed":118,"cruiseSpeed":130},"version":%s}""";
        // without values everybody can choose it already, other equipment is no aircraft
        JsonNode item = ok(HttpMethod.GET, AIRCRAFT, UserRole.ROLE_USER, null);
        assertThat(item).hasSize(1);
        assertThat(item.path(0).path("aircraftId").asString()).isEqualTo("fp-1");
        assertThat(item.path(0).path("id").isNull() && item.path(0).path("version").isNull() && item.path(0).path("ballast").isNull()).isTrue();

        assertThat(status(HttpMethod.PUT, club + "fp-1", UserRole.ROLE_USER, body.formatted("null"))).isEqualTo(403);
        assertThat(status(HttpMethod.PUT, club + "fp-2", UserRole.ROLE_ADMIN, body.formatted("null"))).isEqualTo(404);
        assertThat(status(HttpMethod.PUT, club + "fp-1", UserRole.ROLE_ADMIN, body.formatted("null").replace("130,\"glide", "0,\"glide"))).isEqualTo(400);
        // who keeps the aircraft may also enter their values
        jdbc.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_MAINTENANCE_MANAGE')");
        item = ok(HttpMethod.PUT, club + "fp-1", UserRole.ROLE_USER, body.formatted("null")).path(0);
        assertThat(item.path("registration").asString()).isEqualTo("D-4711");
        assertThat(item.path("deviations").path(0).path("heading").asInt()).isZero();
        assertThat(item.path("ballast").path("litres").asInt()).isEqualTo(130);
        assertThat(item.path("ballast").path("glideRatio").isNull()).isTrue();
        String values = AIRCRAFT + "/" + item.path("id").asString();
        assertThat(status(HttpMethod.PUT, club + "fp-1", UserRole.ROLE_ADMIN, body.formatted("null"))).isEqualTo(409);
        assertThat(ok(HttpMethod.PUT, club + "fp-1", UserRole.ROLE_ADMIN, body.formatted(0).replace("40.5", "41"))).hasSize(1);
        // its name is the one of the equipment, also for further aircraft
        assertThat(status(HttpMethod.PUT, values, UserRole.ROLE_ADMIN, aircraft("D-0001", "[]", 1))).isEqualTo(400);
        assertThat(status(HttpMethod.POST, AIRCRAFT, UserRole.ROLE_ADMIN, aircraft("d-4711", "[]", null))).isEqualTo(409);
        assertThat(ok(HttpMethod.POST, AIRCRAFT, UserRole.ROLE_ADMIN, aircraft("D-0009", "[]", null))).hasSize(2);
        jdbc.update("UPDATE maintenance_aircraft SET registration = 'D-4712' WHERE id = 'fp-1'");
        assertThat(ok(HttpMethod.GET, AIRCRAFT, UserRole.ROLE_USER, null).toString()).contains("D-4712").doesNotContain("D-4711");

        // without a list of the equipment the ones with values stay
        jdbc.update("DELETE FROM tenant_module WHERE module IN ('MAINTENANCE', 'DEFECTS', 'CHECKLISTS', 'WINCH')");
        try {
            assertThat(ok(HttpMethod.GET, AIRCRAFT, UserRole.ROLE_USER, null)).hasSize(2);
            assertThat(ok(HttpMethod.DELETE, values, UserRole.ROLE_ADMIN, null)).hasSize(1);
        } finally {
            jdbc.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'MAINTENANCE'), (?, 'DEFECTS'), (?, 'CHECKLISTS'), (?, 'WINCH')", TestTenant.ID, TestTenant.ID, TestTenant.ID, TestTenant.ID);
        }
        // deleting the aircraft takes its values along
        ok(HttpMethod.PUT, club + "fp-1", UserRole.ROLE_ADMIN, body.formatted("null"));
        assertThat(status(HttpMethod.DELETE, "maintenance/aircraft/fp-1", UserRole.ROLE_ADMIN, null)).isEqualTo(204);
        assertThat(ok(HttpMethod.GET, AIRCRAFT, UserRole.ROLE_USER, null)).hasSize(1);
    }
}
