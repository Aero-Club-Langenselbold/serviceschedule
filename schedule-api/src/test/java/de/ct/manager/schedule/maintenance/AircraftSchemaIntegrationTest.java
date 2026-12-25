package de.ct.manager.schedule.maintenance;

import java.util.HashMap;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The schema of an aircraft and the location of a defect on it: who sets them, what is accepted and what stays when the schema changes. */
@SuppressWarnings("null")
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(statements = { "DELETE FROM user_achievement", "DELETE FROM maintenance_logbook_defect", "DELETE FROM maintenance_logbook_performer",
    "DELETE FROM maintenance_logbook_entry", "DELETE FROM user_notification", "DELETE FROM maintenance_defect_event", "DELETE FROM maintenance_defect_assignee",
    "DELETE FROM maintenance_defect", "DELETE FROM maintenance_aircraft_schema", "DELETE FROM maintenance_aircraft", "DELETE FROM tenant_membership_permission" },
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class AircraftSchemaIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private String createAircraft(String category) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", category, "type", "ASK 21", "registration", "D-" + category));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response).get("id").asString();
    }

    private static Map<String, Object> schema(boolean winglets) {
        Map<String, Object> schema = new HashMap<>(Map.of("engine", "NONE", "tail", "T", "wingPosition", "MID", "wingSpan", "LONG", "seats", "TANDEM",
                "landingGear", "CENTRAL_NOSE", "flaps", false, "airbrakes", true, "wingStruts", false));
        schema.put("winglets", winglets);
        return schema;
    }

    private static Map<String, Object> location(String view, String zone, double u, double v) {
        return Map.of("view", view, "zone", zone, "u", u, "v", v);
    }

    private ResponseEntity<String> report(String aircraftId, UserRole role, Map<String, Object> location) {
        Map<String, Object> request = new HashMap<>(Map.of("title", "Lackschaden", "priority", "LOW"));
        if (location != null) {
            request.put("location", location);
        }
        return call(HttpMethod.POST, "maintenance/aircraft/" + aircraftId + "/defects", role, request);
    }

    @Test
    void testAircraftAdministratorsSetTheSchemaThatEveryMemberSees() throws Exception {
        String aircraft = createAircraft("AIRCRAFT");
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/aircraft/" + aircraft, USER, null)).get("schema").isNull()).isTrue();
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", USER, schema(true)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<String> saved = call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, schema(true));
        Assertions.assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(saved).at("/schema/winglets").asBoolean()).isTrue();
        Assertions.assertThat(json(saved).at("/schema/seats").asString()).isEqualTo("TANDEM");
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/aircraft", USER, null)).at("/0/schema/tail").asString()).isEqualTo("T");

        // saving again replaces it
        call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, schema(false));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft_schema", Integer.class)).isOne();
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/aircraft/" + aircraft, USER, null)).at("/schema/winglets").asBoolean()).isFalse();

        ResponseEntity<String> deleted = call(HttpMethod.DELETE, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, null);
        Assertions.assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(deleted).get("schema").isNull()).isTrue();
    }

    @Test
    @Sql(statements = "INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_OPERATIONS_MANAGE')")
    void testOperationsAdministratorsSetItToo() throws Exception {
        String aircraft = createAircraft("AIRCRAFT");
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", USER, schema(false)).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void testOnlyAircraftHaveASchemaAndInvalidOnesAreRefused() throws Exception {
        String vehicle = createAircraft("VEHICLE");
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/aircraft/" + vehicle + "/schema", ADMIN, schema(false)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/aircraft/unknown/schema", ADMIN, schema(false)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        String aircraft = createAircraft("AIRCRAFT");
        Map<String, Object> invalid = schema(false);
        invalid.put("tail", "H");
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, invalid).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        invalid = schema(false);
        invalid.remove("engine");
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, invalid).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // an aircraft that becomes other equipment loses its schema
        call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, schema(false));
        call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft, ADMIN, Map.of("category", "OTHER", "type", "Winde", "registration", "W-1"));
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/aircraft/" + aircraft, USER, null)).get("schema").isNull()).isTrue();
    }

    @Test
    void testALocationIsAPartOfTheSchemaOfTheAircraft() throws Exception {
        String aircraft = createAircraft("AIRCRAFT");
        // without schema there is nothing to mark
        Assertions.assertThat(report(aircraft, USER, location("TOP", "WING_LEFT", 0.5, 0.5)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(report(aircraft, USER, null).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, schema(false));
        ResponseEntity<String> reported = report(aircraft, USER, location("BOTTOM", "WING_LEFT", 0.6, 0.1));
        Assertions.assertThat(reported.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode location = json(reported).at("/defect/location");
        Assertions.assertThat(json(reported).at("/schema/seats").asString()).isEqualTo("TANDEM");
        Assertions.assertThat(location.get("view").asString()).isEqualTo("BOTTOM");
        Assertions.assertThat(location.get("zone").asString()).isEqualTo("WING_LEFT");
        Assertions.assertThat(location.get("u").asDouble()).isEqualTo(0.6);
        Assertions.assertThat(location.get("v").asDouble()).isEqualTo(0.1);
        Assertions.assertThat(json(reported).at("/defect/locatable").asBoolean()).isTrue();

        // parts the schema does not have (no winglets, no V tail), points outside the part, incomplete locations
        Assertions.assertThat(report(aircraft, USER, location("TOP", "WINGLET_LEFT", 0.5, 0.5)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(report(aircraft, USER, location("TOP", "VTAIL_LEFT", 0.5, 0.5)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(report(aircraft, USER, location("TOP", "WING_LEFT", 1.2, 0.5)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(report(aircraft, USER, location("TOP", "WING_LEFT", 0.5, -0.1)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(report(aircraft, USER, Map.of("view", "TOP", "zone", "WING_LEFT", "u", 0.5)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(report(aircraft, USER, location("FRONT", "WING_LEFT", 0.5, 0.5)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_defect", Integer.class)).isEqualTo(2);
    }

    @Test
    void testEveryMemberSetsTheLocationLaterUntilTheDefectIsSignedOff() throws Exception {
        String aircraft = createAircraft("AIRCRAFT");
        call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, schema(true));
        // reported by the administrator: the member is neither reporter nor assignee
        String defect = json(report(aircraft, ADMIN, null)).at("/defect/id").asString();

        ResponseEntity<String> set = call(HttpMethod.PUT, "maintenance/defects/" + defect + "/location", USER, location("TOP", "WINGLET_RIGHT", 0.5, 0.5));
        Assertions.assertThat(set.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(set).at("/defect/location/zone").asString()).isEqualTo("WINGLET_RIGHT");
        JsonNode event = json(set).get("events").get(json(set).get("events").size() - 1);
        Assertions.assertThat(event.get("action").asString()).isEqualTo("LOCATION_SET");
        Assertions.assertThat(event.get("content").asString()).isEqualTo("WINGLET_RIGHT/TOP");

        ResponseEntity<String> changed = call(HttpMethod.PUT, "maintenance/defects/" + defect + "/location", USER, location("LEFT", "FUSELAGE", 0.3, 0.7));
        Assertions.assertThat(json(changed).get("events").findValuesAsString("action")).containsSubsequence("LOCATION_SET", "LOCATION_CHANGED");
        // the same again changes nothing
        int events = json(changed).get("events").size();
        Assertions.assertThat(json(call(HttpMethod.PUT, "maintenance/defects/" + defect + "/location", USER, location("LEFT", "FUSELAGE", 0.3, 0.7))).get("events")).hasSize(events);
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/defects/" + defect + "/location", USER, location("LEFT", "COWLING", 0.3, 0.7)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/defects/unknown/location", USER, location("LEFT", "FUSELAGE", 0.3, 0.7)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        // editing the defect leaves the location as it is
        call(HttpMethod.PUT, "maintenance/defects/" + defect, ADMIN, Map.of("title", "Kratzer", "priority", "LOW"));
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/defects/" + defect, USER, null)).at("/defect/location/zone").asString()).isEqualTo("FUSELAGE");

        ResponseEntity<String> removed = call(HttpMethod.DELETE, "maintenance/defects/" + defect + "/location", USER, null);
        Assertions.assertThat(json(removed).at("/defect/location").isNull()).isTrue();
        Assertions.assertThat(json(removed).get("events").findValuesAsString("action")).contains("LOCATION_REMOVED");

        call(HttpMethod.PUT, "maintenance/defects/" + defect + "/location", USER, location("TOP", "WING_LEFT", 0.5, 0.5));
        call(HttpMethod.PUT, "maintenance/defects/" + defect + "/status", ADMIN, Map.of("status", "DONE"));
        call(HttpMethod.POST, "maintenance/defects/" + defect + "/sign", ADMIN, null);
        JsonNode signed = json(call(HttpMethod.GET, "maintenance/defects/" + defect, USER, null)).get("defect");
        Assertions.assertThat(signed.get("locatable").asBoolean()).isFalse();
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/defects/" + defect + "/location", ADMIN, location("TOP", "WING_RIGHT", 0.5, 0.5)).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/defects/" + defect + "/location", ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void testTheLocationStaysWhenTheSchemaChangesOrGoes() throws Exception {
        String aircraft = createAircraft("AIRCRAFT");
        call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, schema(true));
        String defect = json(report(aircraft, USER, location("TOP", "WINGLET_LEFT", 0.4, 0.5))).at("/defect/id").asString();

        call(HttpMethod.PUT, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, schema(false));
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/defects?aircraftId=" + aircraft, USER, null)).at("/0/location/zone").asString())
                .isEqualTo("WINGLET_LEFT");
        call(HttpMethod.DELETE, "maintenance/aircraft/" + aircraft + "/schema", ADMIN, null);
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/defects/" + defect, USER, null)).at("/defect/location/zone").asString()).isEqualTo("WINGLET_LEFT");
        // but a new location needs a schema again
        Assertions.assertThat(call(HttpMethod.PUT, "maintenance/defects/" + defect + "/location", USER, location("TOP", "WING_LEFT", 0.5, 0.5)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testTheSchemaNamesThePartsOfTheAircraft() {
        MaintenanceAircraftSchema glider = new MaintenanceAircraftSchema();
        Assertions.assertThat(glider.zones()).contains(DefectZone.FIN, DefectZone.ELEVATOR_LEFT, DefectZone.AIRBRAKE_RIGHT, DefectZone.MAIN_WHEEL, DefectZone.TAIL_WHEEL)
                .doesNotContain(DefectZone.VTAIL_LEFT, DefectZone.WINGLET_LEFT, DefectZone.FLAP_LEFT, DefectZone.PROPELLER, DefectZone.NOSE_WHEEL, DefectZone.STRUT_LEFT);

        MaintenanceAircraftSchema towPlane = new MaintenanceAircraftSchema();
        towPlane.setEngine(MaintenanceAircraftSchema.Engine.NOSE);
        towPlane.setTail(MaintenanceAircraftSchema.Tail.V);
        towPlane.setLandingGear(MaintenanceAircraftSchema.LandingGear.TAILDRAGGER);
        towPlane.setAirbrakes(false);
        towPlane.setFlaps(true);
        towPlane.setWingStruts(true);
        Assertions.assertThat(towPlane.zones()).contains(DefectZone.COWLING, DefectZone.PROPELLER, DefectZone.RUDDERVATOR_RIGHT, DefectZone.MAIN_GEAR_LEFT,
                DefectZone.TAIL_WHEEL, DefectZone.FLAP_RIGHT, DefectZone.STRUT_LEFT)
                .doesNotContain(DefectZone.FIN, DefectZone.RUDDER, DefectZone.MAIN_WHEEL, DefectZone.AIRBRAKE_LEFT, DefectZone.ENGINE_BAY);
    }
}
