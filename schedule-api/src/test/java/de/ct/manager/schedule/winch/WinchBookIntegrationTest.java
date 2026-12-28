package de.ct.manager.schedule.winch;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The winch book: settings (ropes, incident types), the page of today, photos, remarks, launches, earlier days and the kiosk mode. */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class WinchBookIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;
    private static final String USER_ID = "1234";
    private static final String OTHER_ID = "9999";
    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, (byte) 0xFF, (byte) 0xD9 };

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Done here rather than with @Sql on the class, which would hide the users seeded by the base class.
    @BeforeEach
    void addOtherUser() {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('9999', 0, 'other@test.com', 'x')");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES ('9999', 0, '9999')");
        // Only winch drivers and winch book administrators use the winch book: the three users are winch drivers. The
        // members are spelled differently from the usernames (drivers are found ignoring case), so the names in the
        // responses stay the usernames (names are resolved by the exact e-mail address).
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('wb-winch', 0, 'Winde fahren', false)");
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES "
                + "('wb-test', 0, 'Tina', 'Test', 'TEST@test.com', '1990-01-01'), "
                + "('wb-other', 0, 'Otto', 'Other', 'OTHER@test.com', '1990-01-01'), "
                + "('wb-admin', 0, 'Anna', 'Admin', 'ADMIN@test.de', '1990-01-01')");
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES "
                + "('wb-test', 'wb-winch'), ('wb-other', 'wb-winch'), ('wb-admin', 'wb-winch')");
        driverService("wb-winch");
    }

    /** Chooses the service of the winch drivers (null: none). */
    private void driverService(String serviceId) {
        jdbcTemplate.update("DELETE FROM winch_book_setting");
        jdbcTemplate.update("INSERT INTO winch_book_setting (id, version, winch_driver_service_id) VALUES ('winch-book', 0, ?)", serviceId);
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("winch_book_setting", "user_notification", "maintenance_logbook_material", "maintenance_logbook_performer",
                "maintenance_logbook_entry", "maintenance_defect_event", "maintenance_defect", "maintenance_aircraft",
                "winch_photo_content", "winch_photo", "winch_incident_answer", "winch_incident_material", "winch_incident", "winch_rope_day",
                "winch_launch_count", "winch_day_driver", "winch_day", "winch_rope_retirement_incident", "winch_rope_retirement", "winch_rope", "winch_incident_question", "winch_incident_type_material",
                "winch_incident_type", "maintenance_inventory_compatibility", "maintenance_inventory_history", "maintenance_inventory_item_aircraft_type", "maintenance_inventory_item", "tenant_membership_permission",
                "participant_service", "participant", "service")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("DELETE FROM auth_user WHERE id = '9999'");
    }

    // --- helpers

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return call(method, path, createHeadersWithToken(role), body);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    /** A plain member besides test@test.com. */
    private HttpHeaders other() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(jwtUtils.generateJwtToken(new TestingAuthenticationToken(new UserDetailsImpl(OTHER_ID, "other@test.com", "x", List.of()), null)));
        return headers;
    }

    private HttpHeaders kiosk(String username) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(jwtUtils.generateKioskToken(new UserDetailsImpl("x", username, "x", List.of())));
        return headers;
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Europe/Berlin"));
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private static void expectStatus(ResponseEntity<String> response, HttpStatus status) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    private JsonNode addOption(String kind, String name) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/winch/settings/" + kind, ADMIN, Map.of("name", name));
        expectStatus(response, HttpStatus.CREATED);
        return json(response);
    }

    private static String idOf(JsonNode options, String name) {
        for (JsonNode option : options) {
            if (option.get("name").asText().equals(name)) {
                return option.get("id").asText();
            }
        }
        throw new AssertionError(name + " not found in " + options);
    }

    private static List<String> names(JsonNode nodes, String field) {
        List<String> names = new ArrayList<>();
        nodes.forEach(node -> names.add(node.at(field).asText()));
        return names;
    }

    /** Two ropes and two kinds of incidents; answers the settings. */
    private JsonNode setUpWinch() throws Exception {
        addOption("ropes", "Seil 1");
        addOption("ropes", "Seil 2");
        addOption("incident-types", "Seilriss");
        return addOption("incident-types", "Schlaufe");
    }

    private ResponseEntity<String> addIncident(HttpHeaders headers, String ropeId, String typeId, String comment) {
        Map<String, Object> body = new HashMap<>();
        body.put("ropeId", ropeId);
        body.put("typeId", typeId);
        body.put("comment", comment);
        return call(HttpMethod.POST, "maintenance/winch/incidents", headers, body);
    }

    private ResponseEntity<String> remark(String path, HttpHeaders headers, String text, Integer version) {
        Map<String, Object> body = new HashMap<>();
        body.put("text", text);
        body.put("version", version);
        return call(HttpMethod.PUT, path, headers, body);
    }

    private ResponseEntity<String> upload(HttpHeaders auth, String ropeId, byte[] content, String filename, MediaType type) {
        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(type);
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new HttpEntity<>(new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        }, partHeaders));
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(auth.getFirst(HttpHeaders.AUTHORIZATION).substring("Bearer ".length()));
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return restTemplate.exchange(createURLWithPort("maintenance/winch/ropes/" + ropeId + "/photos"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);
    }

    private static JsonNode rope(JsonNode detail, String name) {
        for (JsonNode rope : detail.get("ropes")) {
            if (rope.at("/rope/name").asText().equals(name)) {
                return rope;
            }
        }
        throw new AssertionError(name + " not on the page " + detail);
    }

    /** An earlier page written directly into the database: one rope break on Seil 1 by test@test.com. */
    private void earlierDay(String dayId, LocalDate date, String ropeId, String typeId) {
        jdbcTemplate.update("INSERT INTO winch_day (id, version, day_date, remark) VALUES (?, 0, ?, ?)", dayId, date, "Viel Seitenwind");
        jdbcTemplate.update("INSERT INTO winch_day_driver (day_id, user_id) VALUES (?, ?)", dayId, USER_ID);
        jdbcTemplate.update("INSERT INTO winch_incident (id, version, day_id, rope_id, type_id, driver_id, created_at) VALUES (?, 0, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                dayId + "-i", dayId, ropeId, typeId, USER_ID);
    }

    // --- who uses the winch book

    /**
     * The first calls of {@link #callEverything} a winch driver passes; the trainings at the end are refused with 403
     * behind the gate too, because only instructors enter them (see WinchTrainingIntegrationTest).
     */
    private static final int PAST_THE_GATE = 11;

    /** Every endpoint of the winch book a winch driver may call, with a body where it needs one. */
    private List<ResponseEntity<String>> callEverything(HttpHeaders headers, String seil1, String riss) {
        String today = "maintenance/winch/days/" + today();
        return List.of(
                call(HttpMethod.GET, "maintenance/winch/settings", headers, null),
                call(HttpMethod.GET, "maintenance/winch/days/today", headers, null),
                call(HttpMethod.GET, today, headers, null),
                call(HttpMethod.PUT, today + "/remark", headers, Map.of("text", "Westwind")),
                call(HttpMethod.PUT, today + "/ropes/" + seil1 + "/remark", headers, Map.of("text", "neu gespleißt")),
                call(HttpMethod.PUT, today + "/ropes/" + seil1 + "/launches", headers, Map.of("launches", 3)),
                call(HttpMethod.POST, "maintenance/winch/ropes/" + seil1 + "/launches", headers, null),
                addIncident(headers, seil1, riss, null),
                call(HttpMethod.DELETE, "maintenance/winch/incidents/unknown", headers, null),
                call(HttpMethod.GET, "maintenance/winch/photos/unknown", headers, null),
                call(HttpMethod.DELETE, "maintenance/winch/photos/unknown", headers, null),
                call(HttpMethod.POST, today + "/trainings", headers, Map.of("studentId", "unknown", "launches", 1)),
                call(HttpMethod.PUT, "maintenance/winch/trainings/unknown", headers, Map.of("launches", 1)),
                call(HttpMethod.DELETE, "maintenance/winch/trainings/unknown", headers, null));
    }

    private boolean access(HttpHeaders headers) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.GET, "maintenance/winch/access", headers, null);
        expectStatus(response, HttpStatus.OK);
        return json(response).get("allowed").asBoolean();
    }

    @Test
    void testOnlyWinchDriversAndWinchBookAdministratorsUseTheWinchBook() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        HttpHeaders driver = createHeadersWithToken(USER);
        HttpHeaders member = other();
        HttpHeaders memberKiosk = kiosk("other@test.com");

        // other@test.com loses the service of the winch drivers: neither the session nor the tablet gets in
        jdbcTemplate.update("DELETE FROM participant_service WHERE participant_id = 'wb-other'");
        Assertions.assertThat(access(member)).isFalse();
        Assertions.assertThat(access(memberKiosk)).isFalse();
        for (HttpHeaders headers : List.of(member, memberKiosk)) {
            Assertions.assertThat(callEverything(headers, seil1, riss)).allSatisfy(response -> expectStatus(response, HttpStatus.FORBIDDEN));
        }
        Assertions.assertThat(upload(member, seil1, JPEG, "seil.jpg", MediaType.IMAGE_JPEG).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM winch_day", Long.class)).isZero();

        // the winch driver gets in, in the session and on the tablet; the answers past the gate are the usual ones
        Assertions.assertThat(access(driver)).isTrue();
        Assertions.assertThat(access(kiosk("test@test.com"))).isTrue();
        // the roles are those of the member, administrators may use it without driving
        JsonNode roles = json(call(HttpMethod.GET, "maintenance/winch/access", driver, null));
        Assertions.assertThat(roles.get("driver").asBoolean()).isTrue();
        Assertions.assertThat(roles.get("instructor").asBoolean()).isFalse();
        Assertions.assertThat(roles.get("student").asBoolean()).isFalse();
        jdbcTemplate.update("DELETE FROM participant_service WHERE participant_id = 'wb-admin'");
        JsonNode administrator = json(call(HttpMethod.GET, "maintenance/winch/access", createHeadersWithToken(UserRole.ROLE_ADMIN), null));
        Assertions.assertThat(administrator.get("allowed").asBoolean()).isTrue();
        Assertions.assertThat(administrator.get("driver").asBoolean()).isFalse();
        Assertions.assertThat(callEverything(driver, seil1, riss).subList(0, PAST_THE_GATE)).noneSatisfy(response ->
                Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        // the rest of the maintenance module stays open to every member, the entries of the winch book in the logbook too
        expectStatus(call(HttpMethod.GET, "maintenance/logbook", member, null), HttpStatus.OK);
        expectStatus(call(HttpMethod.GET, "maintenance/defects", member, null), HttpStatus.OK);
        expectStatus(call(HttpMethod.GET, "operations/overview", memberKiosk, null), HttpStatus.OK);
    }

    @Test
    void testMaintenanceAndOperationsAdministratorsUseTheWinchBookWithoutTheService() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        jdbcTemplate.update("DELETE FROM participant_service");

        Assertions.assertThat(access(createHeadersWithToken(USER))).isFalse();
        Assertions.assertThat(access(createHeadersWithToken(ADMIN))).isTrue();
        Assertions.assertThat(callEverything(createHeadersWithToken(ADMIN), seil1, riss).subList(0, PAST_THE_GATE)).noneSatisfy(response ->
                Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        // the rights of an administrator do not count on a tablet
        Assertions.assertThat(access(kiosk("admin@test.de"))).isFalse();

        for (String permission : List.of("PERMISSION_MAINTENANCE_MANAGE", "PERMISSION_OPERATIONS_MANAGE")) {
            jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, ?)", OTHER_ID, permission);
            Assertions.assertThat(access(other())).as(permission).isTrue();
            expectStatus(call(HttpMethod.GET, "maintenance/winch/days/today", other(), null), HttpStatus.OK);
            jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        }
        // schedule administrators are no winch book administrators
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, ?)", OTHER_ID, "PERMISSION_SCHEDULE_MANAGE");
        Assertions.assertThat(access(other())).isFalse();
        expectStatus(call(HttpMethod.GET, "maintenance/winch/days/today", other(), null), HttpStatus.FORBIDDEN);
    }

    @Test
    void testWithoutTheServiceOfTheWinchDriversNobodyButTheAdministratorsGetsIn() throws Exception {
        Assertions.assertThat(access(createHeadersWithToken(USER))).isTrue();
        driverService(null);
        Assertions.assertThat(access(createHeadersWithToken(USER))).isFalse();
        Assertions.assertThat(access(kiosk("test@test.com"))).isFalse();
        expectStatus(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.GET, "maintenance/winch/days/today", ADMIN, null), HttpStatus.OK);
        // another service is no winch driver service
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('wb-fl', 0, 'Flugleiter', false)");
        driverService("wb-fl");
        Assertions.assertThat(access(createHeadersWithToken(USER))).isFalse();
        // users without member never get in
        jdbcTemplate.update("DELETE FROM participant_service WHERE participant_id = 'wb-test'");
        jdbcTemplate.update("DELETE FROM participant WHERE id = 'wb-test'");
        driverService("wb-winch");
        Assertions.assertThat(access(createHeadersWithToken(USER))).isFalse();
    }

    @Test
    void testAskingForTheAccessNeedsASignIn() {
        expectStatus(restTemplate.exchange(createURLWithPort("maintenance/winch/access"), HttpMethod.GET, HttpEntity.EMPTY, String.class),
                HttpStatus.UNAUTHORIZED);
    }

    // --- settings

    @Test
    void testMaintenanceAdministratorsDefineRopesAndIncidentTypes() throws Exception {
        Assertions.assertThat(call(HttpMethod.POST, "maintenance/winch/settings/ropes", USER, Map.of("name", "Seil 3")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        JsonNode settings = setUpWinch();
        Assertions.assertThat(names(settings.get("ropes"), "/name")).containsExactly("Seil 1", "Seil 2");
        Assertions.assertThat(names(settings.get("incidentTypes"), "/name")).containsExactly("Seilriss", "Schlaufe");

        // everybody reads them
        ResponseEntity<String> read = call(HttpMethod.GET, "maintenance/winch/settings", USER, null);
        expectStatus(read, HttpStatus.OK);
        Assertions.assertThat(names(json(read).get("ropes"), "/name")).containsExactly("Seil 1", "Seil 2");

        // names are unique, ignoring case, and required
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes", ADMIN, Map.of("name", " seil 1 ")), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes", ADMIN, Map.of("name", " ")), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/hooks", ADMIN, Map.of("name", "Haken")), HttpStatus.NOT_FOUND);

        // the maintenance right is enough to rename and reorder
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, ?)", USER_ID, "PERMISSION_MAINTENANCE_MANAGE");
        String seil2 = idOf(settings.get("ropes"), "Seil 2");
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        ResponseEntity<String> renamed = call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil2, USER, Map.of("name", "Rechtes Seil", "active", true));
        expectStatus(renamed, HttpStatus.OK);
        Assertions.assertThat(names(json(renamed).get("ropes"), "/name")).containsExactly("Seil 1", "Rechtes Seil");

        ResponseEntity<String> reordered = call(HttpMethod.PUT, "maintenance/winch/settings/ropes/order", USER, Map.of("ids", List.of(seil2, seil1)));
        expectStatus(reordered, HttpStatus.OK);
        Assertions.assertThat(names(json(reordered).get("ropes"), "/name")).containsExactly("Rechtes Seil", "Seil 1");
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/order", USER, Map.of("ids", List.of(seil2))), HttpStatus.BAD_REQUEST);
    }

    @Test
    void testOperationsAdministratorsAdministerTheWinchBookToo() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        LocalDate yesterday = today().minusDays(1);
        earlierDay("d-yesterday", yesterday, seil1, riss);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes", USER, Map.of("name", "Seil 3")), HttpStatus.FORBIDDEN);

        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, ?)", USER_ID, "PERMISSION_OPERATIONS_MANAGE");
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes", USER, Map.of("name", "Seil 3")), HttpStatus.CREATED);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil1 + "/launch-total", USER, Map.of("launchTotal", 0)), HttpStatus.OK);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", USER, Collections.singletonMap("aircraftId", null)), HttpStatus.OK);

        // and correct earlier days
        JsonNode page = json(call(HttpMethod.GET, "maintenance/winch/days/" + yesterday, USER, null));
        Assertions.assertThat(page.get("remarksEditable").asBoolean()).isTrue();
        Assertions.assertThat(rope(page, "Seil 1").at("/incidents/0/deletable").asBoolean()).isTrue();
        page = json(remark("maintenance/winch/days/" + yesterday + "/remark", createHeadersWithToken(USER), "Korrektur", page.at("/remark/version").asInt()));
        Assertions.assertThat(page.at("/remark/text").asText()).isEqualTo("Korrektur");
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/d-yesterday-i", USER, null), HttpStatus.OK);
    }

    @Test
    void testRemovingDeletesUnusedOptionsAndOnlyDeactivatesUsedOnes() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String seil2 = idOf(settings.get("ropes"), "Seil 2");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        String schlaufe = idOf(settings.get("incidentTypes"), "Schlaufe");
        expectStatus(addIncident(createHeadersWithToken(USER), seil1, riss, null), HttpStatus.CREATED);

        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/winch/settings/ropes/" + seil1, USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        JsonNode afterRopes = json(call(HttpMethod.DELETE, "maintenance/winch/settings/ropes/" + seil2, ADMIN, null));
        Assertions.assertThat(names(afterRopes.get("ropes"), "/name")).containsExactly("Seil 1");
        afterRopes = json(call(HttpMethod.DELETE, "maintenance/winch/settings/ropes/" + seil1, ADMIN, null));
        Assertions.assertThat(afterRopes.at("/ropes/0/active").asBoolean()).isFalse();
        Assertions.assertThat(afterRopes.at("/ropes/0/used").asBoolean()).isTrue();

        JsonNode afterTypes = json(call(HttpMethod.DELETE, "maintenance/winch/settings/incident-types/" + riss, ADMIN, null));
        afterTypes = json(call(HttpMethod.DELETE, "maintenance/winch/settings/incident-types/" + schlaufe, ADMIN, null));
        Assertions.assertThat(names(afterTypes.get("incidentTypes"), "/name")).containsExactly("Seilriss");
        Assertions.assertThat(afterTypes.at("/incidentTypes/0/active").asBoolean()).isFalse();

        // the entry keeps them, but they can no longer be chosen
        JsonNode today = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null));
        Assertions.assertThat(names(today.get("ropes"), "/rope/name")).containsExactly("Seil 1");
        Assertions.assertThat(rope(today, "Seil 1").at("/rope/active").asBoolean()).isFalse();
        Assertions.assertThat(rope(today, "Seil 1").at("/incidents/0/type/name").asText()).isEqualTo("Seilriss");
        Assertions.assertThat(today.get("incidentTypes")).isEmpty();
        expectStatus(addIncident(createHeadersWithToken(USER), seil1, riss, null), HttpStatus.BAD_REQUEST);

        // reactivated, it is offered again
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil1, ADMIN, Map.of("name", "Seil 1", "active", true)), HttpStatus.OK);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/incident-types/" + riss, ADMIN, Map.of("name", "Seilriss", "active", true)), HttpStatus.OK);
        expectStatus(addIncident(createHeadersWithToken(USER), seil1, riss, null), HttpStatus.CREATED);
    }

    // --- the page of today

    @Test
    void testEveryMemberRecordsIncidentsOfTodayAsWinchDriver() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String seil2 = idOf(settings.get("ropes"), "Seil 2");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        String schlaufe = idOf(settings.get("incidentTypes"), "Schlaufe");

        JsonNode empty = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null));
        Assertions.assertThat(empty.get("date").asText()).isEqualTo(today().toString());
        Assertions.assertThat(empty.get("exists").asBoolean()).isFalse();
        Assertions.assertThat(empty.get("editable").asBoolean()).isTrue();
        Assertions.assertThat(names(empty.get("ropes"), "/rope/name")).containsExactly("Seil 1", "Seil 2");
        Assertions.assertThat(names(empty.get("incidentTypes"), "/name")).containsExactly("Seilriss", "Schlaufe");

        expectStatus(addIncident(createHeadersWithToken(USER), seil1, riss, " am Startplatz "), HttpStatus.CREATED);
        expectStatus(addIncident(createHeadersWithToken(USER), seil1, riss, null), HttpStatus.CREATED);
        ResponseEntity<String> third = addIncident(other(), seil2, schlaufe, "");
        expectStatus(third, HttpStatus.CREATED);

        JsonNode page = json(third);
        Assertions.assertThat(page.get("exists").asBoolean()).isTrue();
        Assertions.assertThat(names(page.get("drivers"), "/name")).containsExactly("other@test.com", "test@test.com");
        JsonNode first = rope(page, "Seil 1");
        Assertions.assertThat(first.get("incidents")).hasSize(2);
        Assertions.assertThat(first.at("/incidents/0/type/name").asText()).isEqualTo("Seilriss");
        Assertions.assertThat(first.at("/incidents/0/driver/name").asText()).isEqualTo("test@test.com");
        Assertions.assertThat(first.at("/incidents/0/comment").asText()).isEqualTo("am Startplatz");
        // the other member deletes only own entries
        Assertions.assertThat(first.at("/incidents/0/deletable").asBoolean()).isFalse();
        Assertions.assertThat(rope(page, "Seil 2").at("/incidents/0/deletable").asBoolean()).isTrue();
        Assertions.assertThat(rope(page, "Seil 2").at("/incidents/0/comment").isNull()).isTrue();

        expectStatus(addIncident(createHeadersWithToken(USER), "missing", riss, null), HttpStatus.NOT_FOUND);
        expectStatus(addIncident(createHeadersWithToken(USER), seil1, "missing", null), HttpStatus.NOT_FOUND);
    }

    @Test
    void testMembersDeleteTheirOwnIncidentsAndAnEmptyPageDisappears() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        JsonNode page = json(addIncident(createHeadersWithToken(USER), seil1, riss, null));
        String incident = rope(page, "Seil 1").at("/incidents/0/id").asText();

        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/" + incident, other(), null), HttpStatus.FORBIDDEN);
        ResponseEntity<String> deleted = call(HttpMethod.DELETE, "maintenance/winch/incidents/" + incident, USER, null);
        expectStatus(deleted, HttpStatus.OK);
        Assertions.assertThat(json(deleted).get("exists").asBoolean()).isFalse();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM winch_day", Long.class)).isZero();

        // maintenance administrators delete everybody's
        page = json(addIncident(other(), seil1, riss, null));
        incident = rope(page, "Seil 1").at("/incidents/0/id").asText();
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/" + incident, ADMIN, null), HttpStatus.OK);
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/" + incident, ADMIN, null), HttpStatus.NOT_FOUND);
    }

    @Test
    void testRemarksOfTheDayAndPerRope() throws Exception {
        JsonNode settings = setUpWinch();
        String seil2 = idOf(settings.get("ropes"), "Seil 2");
        String dayPath = "maintenance/winch/days/" + today() + "/remark";
        String ropePath = "maintenance/winch/days/" + today() + "/ropes/" + seil2 + "/remark";

        // a remark alone starts the page, the writer becomes a winch driver
        ResponseEntity<String> saved = remark(dayPath, other(), " Winde läuft rund ", null);
        expectStatus(saved, HttpStatus.OK);
        JsonNode page = json(saved);
        Assertions.assertThat(page.at("/remark/text").asText()).isEqualTo("Winde läuft rund");
        Assertions.assertThat(page.at("/remark/updatedBy/name").asText()).isEqualTo("other@test.com");
        Assertions.assertThat(names(page.get("drivers"), "/name")).containsExactly("other@test.com");
        int version = page.at("/remark/version").asInt();

        // everybody changes it, but not over a change of somebody else
        expectStatus(remark(dayPath, createHeadersWithToken(USER), "Überschrieben", null), HttpStatus.CONFLICT);
        expectStatus(remark(dayPath, createHeadersWithToken(USER), "Überschrieben", version + 1), HttpStatus.CONFLICT);
        page = json(remark(dayPath, createHeadersWithToken(USER), "Winde läuft rund, Öl nachgefüllt", version));
        Assertions.assertThat(page.at("/remark/text").asText()).isEqualTo("Winde läuft rund, Öl nachgefüllt");
        Assertions.assertThat(page.at("/remark/updatedBy/name").asText()).isEqualTo("test@test.com");
        Assertions.assertThat(names(page.get("drivers"), "/name")).containsExactly("other@test.com", "test@test.com");

        // the remark of a rope; recording an incident afterwards does not count as a change of the remark
        page = json(remark(ropePath, createHeadersWithToken(USER), "Seil an der Kausch aufgeraut", null));
        JsonNode rope = rope(page, "Seil 2");
        Assertions.assertThat(rope.at("/remark/text").asText()).isEqualTo("Seil an der Kausch aufgeraut");
        int ropeVersion = rope.at("/remark/version").asInt();
        int dayVersion = page.at("/remark/version").asInt();
        page = json(addIncident(createHeadersWithToken(ADMIN), seil2, idOf(settings.get("incidentTypes"), "Schlaufe"), null));
        Assertions.assertThat(names(page.get("drivers"), "/name")).containsExactly("admin@test.de", "other@test.com", "test@test.com");
        Assertions.assertThat(page.at("/remark/version").asInt()).isEqualTo(dayVersion);
        Assertions.assertThat(rope(page, "Seil 2").at("/remark/version").asInt()).isEqualTo(ropeVersion);

        // blank removes it
        page = json(remark(ropePath, createHeadersWithToken(USER), "  ", ropeVersion));
        Assertions.assertThat(rope(page, "Seil 2").at("/remark/text").isNull()).isTrue();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM winch_rope_day", Long.class)).isZero();

        expectStatus(remark("maintenance/winch/days/" + today().plusDays(1) + "/remark", createHeadersWithToken(USER), "Morgen", null), HttpStatus.BAD_REQUEST);
        expectStatus(remark("maintenance/winch/days/" + today() + "/ropes/missing/remark", createHeadersWithToken(USER), "x", null), HttpStatus.NOT_FOUND);
    }

    // --- photos

    @Test
    void testPhotosPerRope() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");

        ResponseEntity<String> uploaded = upload(createHeadersWithToken(USER), seil1, JPEG, "C:\\Fotos\\seil.jpg", MediaType.IMAGE_JPEG);
        expectStatus(uploaded, HttpStatus.CREATED);
        JsonNode photo = rope(json(uploaded), "Seil 1").at("/photos/0");
        Assertions.assertThat(photo.get("filename").asText()).isEqualTo("seil.jpg");
        Assertions.assertThat(photo.get("contentType").asText()).isEqualTo("image/jpeg");
        Assertions.assertThat(photo.get("size").asLong()).isEqualTo(JPEG.length);
        Assertions.assertThat(photo.at("/uploadedBy/name").asText()).isEqualTo("test@test.com");
        Assertions.assertThat(names(json(uploaded).get("drivers"), "/name")).containsExactly("test@test.com");
        String photoId = photo.get("id").asText();

        // everybody sees it
        ResponseEntity<byte[]> image = restTemplate.exchange(createURLWithPort("maintenance/winch/photos/" + photoId), HttpMethod.GET,
                new HttpEntity<>(other()), byte[].class);
        Assertions.assertThat(image.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(image.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        Assertions.assertThat(image.getBody()).isEqualTo(JPEG);

        // only images, and not too large
        expectStatus(upload(createHeadersWithToken(USER), seil1, "kein Bild".getBytes(), "notiz.txt", MediaType.TEXT_PLAIN), HttpStatus.BAD_REQUEST);
        expectStatus(upload(createHeadersWithToken(USER), seil1, new byte[0], "leer.jpg", MediaType.IMAGE_JPEG), HttpStatus.BAD_REQUEST);
        expectStatus(upload(createHeadersWithToken(USER), seil1, new byte[WinchBookService.MAX_PHOTO_BYTES + 1], "riesig.jpg", MediaType.IMAGE_JPEG),
                HttpStatus.CONTENT_TOO_LARGE);
        expectStatus(upload(createHeadersWithToken(USER), "missing", JPEG, "seil.jpg", MediaType.IMAGE_JPEG), HttpStatus.NOT_FOUND);

        // uploaders and maintenance administrators delete
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/photos/" + photoId, other(), null), HttpStatus.FORBIDDEN);
        ResponseEntity<String> deleted = call(HttpMethod.DELETE, "maintenance/winch/photos/" + photoId, USER, null);
        expectStatus(deleted, HttpStatus.OK);
        Assertions.assertThat(rope(json(deleted), "Seil 1").get("photos")).isEmpty();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM winch_photo_content", Long.class)).isZero();
        expectStatus(call(HttpMethod.GET, "maintenance/winch/photos/" + photoId, USER, null), HttpStatus.NOT_FOUND);
    }

    // --- earlier days

    @Test
    void testEarlierDaysAreReadByEverybodyAndCorrectedOnlyByMaintenanceAdministrators() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        LocalDate yesterday = today().minusDays(1);
        earlierDay("d-yesterday", yesterday, seil1, riss);

        ResponseEntity<String> read = call(HttpMethod.GET, "maintenance/winch/days/" + yesterday, USER, null);
        expectStatus(read, HttpStatus.OK);
        JsonNode page = json(read);
        Assertions.assertThat(page.get("today").asBoolean()).isFalse();
        Assertions.assertThat(page.get("editable").asBoolean()).isFalse();
        Assertions.assertThat(page.get("remarksEditable").asBoolean()).isFalse();
        Assertions.assertThat(page.get("incidentTypes")).isEmpty();
        // only the ropes with entries of that day
        Assertions.assertThat(names(page.get("ropes"), "/rope/name")).containsExactly("Seil 1");
        Assertions.assertThat(rope(page, "Seil 1").at("/incidents/0/deletable").asBoolean()).isFalse();
        Assertions.assertThat(page.at("/remark/text").asText()).isEqualTo("Viel Seitenwind");
        Assertions.assertThat(names(page.get("drivers"), "/name")).containsExactly("test@test.com");

        expectStatus(call(HttpMethod.GET, "maintenance/winch/days/" + yesterday.minusDays(1), USER, null), HttpStatus.NOT_FOUND);
        expectStatus(call(HttpMethod.GET, "maintenance/winch/days/kein-datum", USER, null), HttpStatus.BAD_REQUEST);

        // members neither change nor delete anything of earlier days, not even their own entries
        int version = page.at("/remark/version").asInt();
        String dayRemark = "maintenance/winch/days/" + yesterday + "/remark";
        expectStatus(remark(dayRemark, createHeadersWithToken(USER), "Korrektur", version), HttpStatus.FORBIDDEN);
        expectStatus(remark("maintenance/winch/days/" + yesterday + "/ropes/" + seil1 + "/remark", createHeadersWithToken(USER), "Korrektur", null),
                HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/d-yesterday-i", USER, null), HttpStatus.FORBIDDEN);

        // maintenance administrators correct remarks and delete entries, which does not make them winch drivers
        JsonNode adminView = json(call(HttpMethod.GET, "maintenance/winch/days/" + yesterday, ADMIN, null));
        Assertions.assertThat(adminView.get("remarksEditable").asBoolean()).isTrue();
        Assertions.assertThat(adminView.get("editable").asBoolean()).isFalse();
        Assertions.assertThat(rope(adminView, "Seil 1").at("/incidents/0/deletable").asBoolean()).isTrue();
        page = json(remark(dayRemark, createHeadersWithToken(ADMIN), "Viel Seitenwind aus West", version));
        Assertions.assertThat(page.at("/remark/text").asText()).isEqualTo("Viel Seitenwind aus West");
        Assertions.assertThat(names(page.get("drivers"), "/name")).containsExactly("test@test.com");
        expectStatus(remark("maintenance/winch/days/" + yesterday.minusDays(1) + "/remark", createHeadersWithToken(ADMIN), "x", null), HttpStatus.NOT_FOUND);

        page = json(call(HttpMethod.DELETE, "maintenance/winch/incidents/d-yesterday-i", ADMIN, null));
        Assertions.assertThat(page.get("exists").asBoolean()).isTrue();
        page = json(remark(dayRemark, createHeadersWithToken(ADMIN), "", page.at("/remark/version").asInt()));
        // nothing left: the page is gone
        Assertions.assertThat(page.get("exists").asBoolean()).isFalse();
        expectStatus(call(HttpMethod.GET, "maintenance/winch/days/" + yesterday, USER, null), HttpStatus.NOT_FOUND);
    }

    /** Creates the winch as equipment of the defect book and links the winch book to it; answers its id. */
    private String linkWinch() throws Exception {
        ResponseEntity<String> created = call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", "OTHER", "type", "Winde", "registration", "Winde 1"));
        expectStatus(created, HttpStatus.CREATED);
        String winch = json(created).get("id").asText();
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", ADMIN, Map.of("aircraftId", winch)), HttpStatus.OK);
        return winch;
    }

    private JsonNode winchLogbook(String winch) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.GET, "maintenance/logbook?aircraftId=" + winch, USER, null);
        expectStatus(response, HttpStatus.OK);
        return json(response).get("content");
    }

    @Test
    void testTheDaysAppearInTheLogbookOfTheWinchAndFollowEveryChange() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        LocalDate earlier = today().minusDays(3);
        earlierDay("d-earlier", earlier, seil1, riss);

        // linking writes the days written so far
        String winch = linkWinch();
        JsonNode entries = winchLogbook(winch);
        Assertions.assertThat(entries).hasSize(1);
        JsonNode old = entries.get(0);
        Assertions.assertThat(old.get("date").asText()).isEqualTo(earlier.toString());
        Assertions.assertThat(old.get("kind").asText()).isEqualTo("WINCH_BOOK");
        Assertions.assertThat(old.get("winchBook").asBoolean()).isTrue();
        Assertions.assertThat(old.get("summary").asText()).isEqualTo("Windenbetrieb: 1 Vorfall (Seilriss)");
        Assertions.assertThat(old.get("details").asText()).contains("Bemerkung des Tages: Viel Seitenwind", "Seil 1", "Seilriss (test@test.com)");
        Assertions.assertThat(names(old.get("performers"), "/name")).containsExactly("test@test.com");

        // every change of today is written into its entry
        expectStatus(countLaunch(createHeadersWithToken(USER), seil1), HttpStatus.OK);
        JsonNode page = json(countLaunch(other(), seil1));
        String entryId = page.get("logbookEntryId").asText();
        Assertions.assertThat(page.at("/winch/id").asText()).isEqualTo(winch);
        JsonNode entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null));
        Assertions.assertThat(entry.get("date").asText()).isEqualTo(today().toString());
        Assertions.assertThat(entry.get("summary").asText()).isEqualTo("Windenbetrieb: 2 Starts");
        Assertions.assertThat(names(entry.get("performers"), "/name")).containsExactly("other@test.com", "test@test.com");

        expectStatus(addIncident(createHeadersWithToken(USER), seil1, riss, "am Seilende"), HttpStatus.CREATED);
        page = json(remark("maintenance/winch/days/" + today() + "/ropes/" + seil1 + "/remark", createHeadersWithToken(USER), "Seil getauscht", null));
        entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null));
        Assertions.assertThat(entry.get("summary").asText()).isEqualTo("Windenbetrieb: 2 Starts, 1 Vorfall (Seilriss)");
        Assertions.assertThat(entry.get("details").asText()).contains("Seil 1 – 2 Starts", "Seilriss (test@test.com): am Seilende", "• Bemerkung: Seil getauscht");
        // the entry is the same one, not written anew
        Assertions.assertThat(page.get("logbookEntryId").asText()).isEqualTo(entryId);
        Assertions.assertThat(entry.get("updatedBy").get("name").asText()).isEqualTo("test@test.com");

        // nobody changes it in the logbook, not even administrators, and nobody writes such entries there
        Assertions.assertThat(entry.get("editable").asBoolean()).isFalse();
        Assertions.assertThat(entry.get("deletable").asBoolean()).isFalse();
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + entryId, ADMIN, null), HttpStatus.CONFLICT);
        Map<String, Object> request = new HashMap<>();
        request.put("aircraftId", winch);
        request.put("date", today().toString());
        request.put("kind", "WINCH_BOOK");
        request.put("summary", "Windenbetrieb");
        request.put("performerIds", List.of(USER_ID));
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + entryId, ADMIN, request), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", ADMIN, request), HttpStatus.BAD_REQUEST);

        // a day without entries left disappears from the logbook
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/d-earlier-i", ADMIN, null), HttpStatus.OK);
        JsonNode earlierPage = json(call(HttpMethod.GET, "maintenance/winch/days/" + earlier, USER, null));
        expectStatus(remark("maintenance/winch/days/" + earlier + "/remark", createHeadersWithToken(ADMIN), "", earlierPage.at("/remark/version").asInt()),
                HttpStatus.OK);
        Assertions.assertThat(names(winchLogbook(winch), "/date")).containsExactly(today().toString());

        // unlinking removes the entries of the winch book, linking writes them again
        Map<String, Object> unlink = new HashMap<>();
        unlink.put("aircraftId", null);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", ADMIN, unlink), HttpStatus.OK);
        Assertions.assertThat(winchLogbook(winch)).isEmpty();
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null)).get("logbookEntryId").isNull()).isTrue();
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", ADMIN, Map.of("aircraftId", winch)), HttpStatus.OK);
        Assertions.assertThat(winchLogbook(winch).get(0).get("summary").asText()).isEqualTo("Windenbetrieb: 2 Starts, 1 Vorfall (Seilriss)");
    }

    // --- texts of the logbook

    private Map<String, String> logbookTexts(JsonNode settings) {
        Map<String, String> texts = new HashMap<>();
        settings.get("logbookTexts").forEach(text -> texts.put(text.get("key").asText(), text.get("template").asText()));
        return texts;
    }

    private ResponseEntity<String> putTexts(UserRole role, Map<String, String> texts) {
        return call(HttpMethod.PUT, "maintenance/winch/settings/logbook-texts", role, Map.of("texts", texts));
    }

    private void expectRefused(Map<String, String> defaults, String key, String template) {
        Map<String, String> texts = new HashMap<>(defaults);
        texts.put(key, template);
        expectStatus(putTexts(ADMIN, texts), HttpStatus.BAD_REQUEST);
    }

    @Test
    void testWinchBookAdministratorsSetTheTextsOfTheLogbook() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        // the texts of the migration with their placeholders
        JsonNode texts = settings.get("logbookTexts");
        Assertions.assertThat(names(texts, "/key")).hasSize(19).startsWith("SUMMARY", "SUMMARY_LAUNCHES", "SUMMARY_INCIDENTS");
        Assertions.assertThat(texts.get(0).get("template").asText()).isEqualTo("Windenbetrieb[: {parts}]");
        Assertions.assertThat(names(texts.get(5).get("required"), "")).containsExactly("type");
        Assertions.assertThat(names(texts.get(5).get("optional"), "")).containsExactly("time", "driver", "comment");
        Assertions.assertThat(names(texts.get(14).get("numbers"), "")).containsExactly("launches");
        Map<String, String> defaults = logbookTexts(settings);

        String winch = linkWinch();
        expectStatus(countLaunch(createHeadersWithToken(USER), seil1), HttpStatus.OK);
        expectStatus(countLaunch(createHeadersWithToken(USER), seil1), HttpStatus.OK);
        String entryId = json(addIncident(createHeadersWithToken(USER), seil1, riss, null)).get("logbookEntryId").asText();
        JsonNode entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null));
        Assertions.assertThat(entry.get("summary").asText()).isEqualTo("Windenbetrieb: 2 Starts, 1 Vorfall (Seilriss)");
        String updatedAt = entry.get("updatedAt").asText();

        try {
            // only winch book administrators, every text valid
            expectStatus(putTexts(USER, defaults), HttpStatus.FORBIDDEN);
            Map<String, String> incomplete = new HashMap<>(defaults);
            incomplete.remove("PHOTOS");
            expectStatus(putTexts(ADMIN, incomplete), HttpStatus.BAD_REQUEST);
            expectRefused(defaults, "SUMMARY", "Winch operation");
            expectRefused(defaults, "ROPE", "{rope} {unknown}");
            expectRefused(defaults, "ROPE", "{rope}[ – {launches}");
            expectRefused(defaults, "ROPE", "{rope} – {launches}]");
            expectRefused(defaults, "ROPE", "{rope}[[{launches}]]");
            expectRefused(defaults, "ROPE", "{rope|a|b}");
            expectRefused(defaults, "ROPE", "{rope} {launches|launch}");
            expectRefused(defaults, "ANSWER_YES", " ");
            expectRefused(defaults, "DAY_REMARK", "Remark:\n{remark}");
            expectRefused(defaults, "DAY_REMARK", "{remark}" + "x".repeat(300));

            // the entries are written again with the new texts, the last change stays as it was
            Map<String, String> english = new HashMap<>(defaults);
            english.put("SUMMARY", "Winch operation[: {parts}]");
            english.put("SUMMARY_LAUNCHES", "{launches} {launches|launch|launches}");
            english.put("SUMMARY_INCIDENTS", "{incidents} {incidents|incident|incidents}[ ({types})]");
            english.put("ROPE", "Rope {rope}[: {launches} {launches|launch|launches}]");
            english.put("INCIDENT", "- {type}[ by {driver}][, {comment}]");
            ResponseEntity<String> saved = putTexts(ADMIN, english);
            expectStatus(saved, HttpStatus.OK);
            Assertions.assertThat(logbookTexts(json(saved))).isEqualTo(english);
            entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null));
            Assertions.assertThat(entry.get("summary").asText()).isEqualTo("Winch operation: 2 launches, 1 incident (Seilriss)");
            Assertions.assertThat(entry.get("details").asText()).isEqualTo("Rope Seil 1: 2 launches\n- Seilriss by test@test.com");
            Assertions.assertThat(entry.get("updatedAt").asText()).isEqualTo(updatedAt);
            Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook?aircraftId=" + winch, USER, null)).get("content")).hasSize(1);
        } finally {
            expectStatus(putTexts(ADMIN, defaults), HttpStatus.OK);
        }
        entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null));
        Assertions.assertThat(entry.get("summary").asText()).isEqualTo("Windenbetrieb: 2 Starts, 1 Vorfall (Seilriss)");
    }

    // --- questions of the incident types

    private ResponseEntity<String> setQuestions(UserRole role, String typeId, List<Map<String, Object>> questions) {
        return call(HttpMethod.PUT, "maintenance/winch/settings/incident-types/" + typeId + "/questions", role, Map.of("questions", questions));
    }

    private static Map<String, Object> question(String id, String text, String answerType, List<String> options, boolean required) {
        Map<String, Object> question = new HashMap<>();
        question.put("id", id);
        question.put("question", text);
        question.put("answerType", answerType);
        question.put("options", options);
        question.put("required", required);
        return question;
    }

    private ResponseEntity<String> addIncident(HttpHeaders headers, String ropeId, String typeId, List<Map<String, Object>> answers,
            List<Map<String, Object>> materials) {
        Map<String, Object> body = new HashMap<>();
        body.put("ropeId", ropeId);
        body.put("typeId", typeId);
        body.put("answers", answers);
        body.put("materials", materials);
        return call(HttpMethod.POST, "maintenance/winch/incidents", headers, body);
    }

    private static JsonNode typeOf(JsonNode settings, String name) {
        for (JsonNode type : settings.get("incidentTypes")) {
            if (type.get("name").asText().equals(name)) {
                return type;
            }
        }
        throw new AssertionError(name + " not found");
    }

    @Test
    void testIncidentTypesAskQuestionsTheWinchDriverAnswers() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        List<Map<String, Object>> questions = List.of(
                question(null, "Wurde der Seilriss behoben?", "YES_NO", null, true),
                question(null, "Wo?", "CHOICE", List.of("Seilende", " Mitte ", "Mitte", ""), true),
                question(null, "Neue Seillänge (m)", "NUMBER", null, false));
        expectStatus(setQuestions(USER, riss, questions), HttpStatus.FORBIDDEN);
        expectStatus(setQuestions(ADMIN, riss, List.of(question(null, "Wo?", "CHOICE", List.of("Seilende"), true))), HttpStatus.BAD_REQUEST);
        expectStatus(setQuestions(ADMIN, riss, List.of(question("missing", "Wo?", "TEXT", null, true))), HttpStatus.BAD_REQUEST);
        ResponseEntity<String> saved = setQuestions(ADMIN, riss, questions);
        expectStatus(saved, HttpStatus.OK);
        JsonNode type = typeOf(json(saved), "Seilriss");
        Assertions.assertThat(names(type.get("questions"), "/question")).containsExactly("Wurde der Seilriss behoben?", "Wo?", "Neue Seillänge (m)");
        Assertions.assertThat(type.at("/questions/1/options").toString()).isEqualTo("[\"Seilende\",\"Mitte\"]");
        Assertions.assertThat(typeOf(json(saved), "Schlaufe").get("questions")).isEmpty();
        String fixed = type.at("/questions/0/id").asText();
        String where = type.at("/questions/1/id").asText();
        String length = type.at("/questions/2/id").asText();

        // the page of today offers them with the type
        JsonNode today = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null));
        Assertions.assertThat(today.at("/incidentTypes/0/questions/0/answerType").asText()).isEqualTo("YES_NO");

        // required questions have to be answered, every answer has to fit its question
        HttpHeaders user = createHeadersWithToken(USER);
        expectStatus(addIncident(user, seil1, riss, List.of(Map.of("questionId", fixed, "answer", "YES")), null), HttpStatus.BAD_REQUEST);
        expectStatus(addIncident(user, seil1, riss, List.of(Map.of("questionId", fixed, "answer", "vielleicht"), Map.of("questionId", where, "answer", "Mitte")),
                null), HttpStatus.BAD_REQUEST);
        expectStatus(addIncident(user, seil1, riss, List.of(Map.of("questionId", fixed, "answer", "NO"), Map.of("questionId", where, "answer", "Anfang")),
                null), HttpStatus.BAD_REQUEST);
        expectStatus(addIncident(user, seil1, riss, List.of(Map.of("questionId", fixed, "answer", "NO"), Map.of("questionId", where, "answer", "Mitte"),
                Map.of("questionId", length, "answer", "viel")), null), HttpStatus.BAD_REQUEST);
        expectStatus(addIncident(user, seil1, riss, List.of(Map.of("questionId", fixed, "answer", "NO"), Map.of("questionId", where, "answer", "Mitte"),
                Map.of("questionId", "other", "answer", "x")), null), HttpStatus.BAD_REQUEST);
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null)).get("exists").asBoolean()).isFalse();

        ResponseEntity<String> recorded = addIncident(user, seil1, riss, List.of(Map.of("questionId", fixed, "answer", "YES"),
                Map.of("questionId", where, "answer", "Seilende"), Map.of("questionId", length, "answer", "812,5")), null);
        expectStatus(recorded, HttpStatus.CREATED);
        JsonNode answers = rope(json(recorded), "Seil 1").at("/incidents/0/answers");
        Assertions.assertThat(names(answers, "/answer")).containsExactly("YES", "Seilende", "812,5");
        Assertions.assertThat(answers.at("/0/answerType").asText()).isEqualTo("YES_NO");
        // an optional question may stay open
        expectStatus(addIncident(user, seil1, riss, List.of(Map.of("questionId", fixed, "answer", "NO"), Map.of("questionId", where, "answer", "Mitte"),
                Map.of("questionId", length, "answer", " ")), null), HttpStatus.CREATED);

        // changing or removing a question keeps the answers given
        expectStatus(setQuestions(ADMIN, riss, List.of(question(fixed, "Behoben?", "YES_NO", null, true))), HttpStatus.OK);
        JsonNode page = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null));
        Assertions.assertThat(names(rope(page, "Seil 1").at("/incidents/0/answers"), "/question"))
                .containsExactly("Wurde der Seilriss behoben?", "Wo?", "Neue Seillänge (m)");
        Assertions.assertThat(names(rope(page, "Seil 1").at("/incidents/1/answers"), "/question")).containsExactly("Wurde der Seilriss behoben?", "Wo?");
        Assertions.assertThat(page.at("/incidentTypes/0/questions").size()).isEqualTo(1);
    }

    // --- material of incidents

    private String inventoryItem(String name, String kind, int quantity, String category, List<String> types) throws Exception {
        Map<String, Object> item = new HashMap<>();
        item.put("name", name);
        item.put("kind", kind);
        item.put("counting", "COUNT");
        item.put("quantity", quantity);
        item.put("unit", "Stk");
        item.put("category", category);
        item.put("aircraftTypes", types);
        ResponseEntity<String> created = call(HttpMethod.POST, "maintenance/inventory", ADMIN, item);
        expectStatus(created, HttpStatus.CREATED);
        return json(created).get("id").asText();
    }

    private int stock(String itemId) throws Exception {
        for (JsonNode item : json(call(HttpMethod.GET, "maintenance/inventory", USER, null))) {
            if (item.get("id").asText().equals(itemId)) {
                return item.get("quantity").asInt();
            }
        }
        throw new AssertionError(itemId + " not found");
    }

    @Test
    void testIncidentsBookTheirMaterialOutOfTheInventory() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        String weakLink = inventoryItem("Sollbruchstelle", "CONSUMABLE", 10, null, null);
        String drum = inventoryItem("Seiltrommel", "SPARE_PART", 2, "OTHER", List.of("Winde"));
        String wing = inventoryItem("Flächenschoner", "SPARE_PART", 2, "AIRCRAFT", null);
        // consumables of a category follow the same rule as spare parts
        String gliderWax = inventoryItem("Flugzeugpolitur", "CONSUMABLE", 2, "AIRCRAFT", null);
        HttpHeaders user = createHeadersWithToken(USER);

        // a quantity is needed for items counted in units, spare parts need the winch linked and must fit it
        expectStatus(addIncident(user, seil1, riss, null, List.of(Map.of("itemId", weakLink))), HttpStatus.BAD_REQUEST);
        expectStatus(addIncident(user, seil1, riss, null, List.of(Map.of("itemId", drum, "quantity", 1))), HttpStatus.BAD_REQUEST);
        expectStatus(addIncident(user, seil1, riss, null, List.of(Map.of("itemId", "missing", "quantity", 1))), HttpStatus.BAD_REQUEST);
        linkWinch();
        expectStatus(addIncident(user, seil1, riss, null, List.of(Map.of("itemId", wing, "quantity", 1))), HttpStatus.BAD_REQUEST);
        expectStatus(addIncident(user, seil1, riss, null, List.of(Map.of("itemId", gliderWax, "quantity", 1))), HttpStatus.BAD_REQUEST);
        Assertions.assertThat(stock(weakLink)).isEqualTo(10);

        ResponseEntity<String> recorded = addIncident(user, seil1, riss, null,
                List.of(Map.of("itemId", weakLink, "quantity", 3), Map.of("itemId", drum, "quantity", 1)));
        expectStatus(recorded, HttpStatus.CREATED);
        JsonNode incident = rope(json(recorded), "Seil 1").at("/incidents/0");
        Assertions.assertThat(names(incident.get("materials"), "/name")).containsExactly("Sollbruchstelle", "Seiltrommel");
        Assertions.assertThat(incident.at("/materials/0/quantity").asInt()).isEqualTo(3);
        Assertions.assertThat(stock(weakLink)).isEqualTo(7);
        Assertions.assertThat(stock(drum)).isEqualTo(1);
        // the history tells how much was taken out
        JsonNode history = json(call(HttpMethod.GET, "maintenance/inventory/" + weakLink + "/history", USER, null));
        Assertions.assertThat(history.at("/0/action").asText()).isEqualTo("WINCH_CONSUMED");
        Assertions.assertThat(history.at("/0/change").asInt()).isEqualTo(-3);
        // and the logbook of the winch lists the material of the day
        JsonNode entry = json(call(HttpMethod.GET, "maintenance/logbook/" + json(recorded).get("logbookEntryId").asText(), USER, null));
        Assertions.assertThat(names(entry.get("materials"), "/name")).containsExactly("Sollbruchstelle", "Seiltrommel");
        Assertions.assertThat(entry.get("details").asText()).contains("Material: 3 Stk Sollbruchstelle, 1 Stk Seiltrommel");

        // deleting the incident books it back
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/" + incident.get("id").asText(), user, null), HttpStatus.OK);
        Assertions.assertThat(stock(weakLink)).isEqualTo(10);
        Assertions.assertThat(stock(drum)).isEqualTo(2);
        history = json(call(HttpMethod.GET, "maintenance/inventory/" + weakLink + "/history", USER, null));
        Assertions.assertThat(history.at("/0/action").asText()).isEqualTo("WINCH_RETURNED");
        Assertions.assertThat(history.at("/0/change").asInt()).isEqualTo(3);
    }

    // --- material of the incident types and compound material

    private ResponseEntity<String> setTypeMaterials(UserRole role, String typeId, List<String> itemIds) {
        return call(HttpMethod.PUT, "maintenance/winch/settings/incident-types/" + typeId + "/materials", role, Map.of("itemIds", itemIds));
    }

    /** Links an item with others (compound material), as maintenance administrators do in the inventory. */
    private void link(String itemId, String name, List<String> compatible) {
        Map<String, Object> item = new HashMap<>();
        item.put("name", name);
        item.put("kind", "CONSUMABLE");
        item.put("counting", "COUNT");
        item.put("quantity", 10);
        item.put("unit", "Stk");
        item.put("compatibleItemIds", compatible);
        expectStatus(call(HttpMethod.PUT, "maintenance/inventory/" + itemId, ADMIN, item), HttpStatus.OK);
    }

    private static Map<String, Object> used(String itemId) {
        return Map.of("itemId", itemId, "quantity", 1);
    }

    @Test
    void testIncidentTypesNameTheMaterialThatMayBeUsed() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        String schlaufe = idOf(settings.get("incidentTypes"), "Schlaufe");
        String splice = inventoryItem("Spleißhülse", "CONSUMABLE", 10, null, null);
        String weakLink = inventoryItem("Sollbruchstelle", "CONSUMABLE", 10, null, null);
        String tape = inventoryItem("Klebeband", "CONSUMABLE", 10, null, null);

        // winch book administrators only, known items only
        expectStatus(setTypeMaterials(USER, riss, List.of(splice)), HttpStatus.FORBIDDEN);
        expectStatus(setTypeMaterials(ADMIN, riss, List.of(splice, "unknown")), HttpStatus.BAD_REQUEST);
        expectStatus(setTypeMaterials(ADMIN, "unknown", List.of(splice)), HttpStatus.NOT_FOUND);
        ResponseEntity<String> saved = setTypeMaterials(ADMIN, riss, List.of(splice, tape));
        expectStatus(saved, HttpStatus.OK);
        Assertions.assertThat(names(typeOf(json(saved), "Seilriss").get("materials"), "/name")).containsExactly("Klebeband", "Spleißhülse");
        Assertions.assertThat(typeOf(json(saved), "Schlaufe").get("materials")).isEmpty();
        // replacing keeps the rows of items still chosen
        saved = setTypeMaterials(ADMIN, riss, List.of(tape, splice, weakLink));
        expectStatus(saved, HttpStatus.OK);
        Assertions.assertThat(names(typeOf(json(saved), "Seilriss").get("materials"), "/name")).containsExactly("Klebeband", "Sollbruchstelle", "Spleißhülse");
        expectStatus(setTypeMaterials(ADMIN, riss, List.of(splice, tape)), HttpStatus.OK);

        // the page of today offers them with the type
        JsonNode today = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null));
        for (JsonNode type : today.get("incidentTypes")) {
            if (type.get("id").asText().equals(riss)) {
                Assertions.assertThat(names(type.get("materialItemIds"), "")).containsExactlyInAnyOrder(splice, tape);
            } else {
                Assertions.assertThat(type.get("materialItemIds")).isEmpty();
            }
        }

        // only the material of the type can be used for it, a type without material allows every item
        HttpHeaders user = createHeadersWithToken(USER);
        expectStatus(addIncident(user, seil1, riss, null, List.of(used(splice), used(weakLink))), HttpStatus.BAD_REQUEST);
        Assertions.assertThat(stock(splice)).isEqualTo(10);
        expectStatus(addIncident(user, seil1, riss, null, List.of(used(splice), used(tape))), HttpStatus.CREATED);
        expectStatus(addIncident(user, seil1, schlaufe, null, List.of(used(weakLink))), HttpStatus.CREATED);
        Assertions.assertThat(stock(weakLink)).isEqualTo(9);

        // a deleted item leaves the list; none left = every item again
        expectStatus(call(HttpMethod.DELETE, "maintenance/inventory/" + tape, ADMIN, null), HttpStatus.NO_CONTENT);
        JsonNode after = json(call(HttpMethod.GET, "maintenance/winch/settings", ADMIN, null));
        Assertions.assertThat(names(typeOf(after, "Seilriss").get("materials"), "/name")).containsExactly("Spleißhülse");
        expectStatus(setTypeMaterials(ADMIN, riss, List.of()), HttpStatus.OK);
        expectStatus(addIncident(user, seil1, riss, null, List.of(used(weakLink))), HttpStatus.CREATED);
    }

    @Test
    void testMaterialThatDoesNotWorkTogetherIsMarkedInTheIncidentAndTheLogbook() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        // two compounds: nut A with bolt B, bolt B with washer C (A and C do not work together); tape is no compound material
        String nut = inventoryItem("Mutter A", "CONSUMABLE", 10, null, null);
        String bolt = inventoryItem("Schraube B", "CONSUMABLE", 10, null, null);
        String washer = inventoryItem("Scheibe C", "CONSUMABLE", 10, null, null);
        String tape = inventoryItem("Klebeband", "CONSUMABLE", 10, null, null);
        link(bolt, "Schraube B", List.of(nut, washer));
        expectStatus(setTypeMaterials(ADMIN, riss, List.of(nut, bolt, washer, tape)), HttpStatus.OK);
        linkWinch();
        HttpHeaders user = createHeadersWithToken(USER);

        // material of one compound, plus material without links: nothing to warn about
        JsonNode day = json(addIncident(user, seil1, riss, null, List.of(used(nut), used(bolt), used(tape))));
        JsonNode incident = rope(day, "Seil 1").at("/incidents/0");
        Assertions.assertThat(names(incident.get("materials"), "/incompatible")).containsOnly("false");
        String entryId = day.get("logbookEntryId").asText();
        JsonNode entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null));
        Assertions.assertThat(entry.get("incompatibleMaterial").asBoolean()).isFalse();
        Assertions.assertThat(entry.get("details").asText()).doesNotContain("ACHTUNG");

        // the link is not transitive: nut A and washer C are recorded anyway, but marked
        ResponseEntity<String> recorded = addIncident(user, seil1, riss, null, List.of(used(nut), used(bolt), used(washer), used(tape)));
        expectStatus(recorded, HttpStatus.CREATED);
        incident = rope(json(recorded), "Seil 1").at("/incidents/1");
        Assertions.assertThat(names(incident.get("materials"), "/name")).containsExactly("Mutter A", "Schraube B", "Scheibe C", "Klebeband");
        Assertions.assertThat(names(incident.get("materials"), "/incompatible")).containsExactly("true", "false", "true", "false");
        Assertions.assertThat(stock(washer)).isEqualTo(9);
        entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null));
        Assertions.assertThat(entry.get("incompatibleMaterial").asBoolean()).isTrue();
        Assertions.assertThat(entry.get("details").asText())
                .contains("Material: 1 Stk Mutter A, 1 Stk Schraube B, 1 Stk Scheibe C, 1 Stk Klebeband\n  ⚠ ACHTUNG – nicht zueinander passendes Material verwendet: Mutter A, Scheibe C");

        // the mark is kept as recorded; once the incident is gone the logbook entry is no longer marked
        link(nut, "Mutter A", List.of(bolt, washer));
        Assertions.assertThat(names(rope(json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null)), "Seil 1").at("/incidents/1/materials"),
                "/incompatible")).containsExactly("true", "false", "true", "false");
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/" + incident.get("id").asText(), user, null), HttpStatus.OK);
        entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null));
        Assertions.assertThat(entry.get("incompatibleMaterial").asBoolean()).isFalse();
        Assertions.assertThat(entry.get("details").asText()).doesNotContain("ACHTUNG");
    }

    // --- launches

    private ResponseEntity<String> countLaunch(HttpHeaders headers, String ropeId) {
        return call(HttpMethod.POST, "maintenance/winch/ropes/" + ropeId + "/launches", headers, null);
    }

    private ResponseEntity<String> setLaunches(HttpHeaders headers, LocalDate date, String ropeId, Object launches) {
        Map<String, Object> body = new HashMap<>();
        body.put("launches", launches);
        return call(HttpMethod.PUT, "maintenance/winch/days/" + date + "/ropes/" + ropeId + "/launches", headers, body);
    }

    private static JsonNode option(JsonNode options, String name) {
        for (JsonNode option : options) {
            if (option.get("name").asText().equals(name)) {
                return option;
            }
        }
        throw new AssertionError(name + " not found in " + options);
    }

    private void launchesOn(String dayId, String ropeId, int launches) {
        jdbcTemplate.update("INSERT INTO winch_launch_count (id, version, day_id, rope_id, launches) VALUES (?, 0, ?, ?, ?)",
                UUID.randomUUID().toString(), dayId, ropeId, launches);
    }

    @Test
    void testEveryMemberCountsTheLaunchesOfTodayPerRope() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String seil2 = idOf(settings.get("ropes"), "Seil 2");

        // nothing counted yet
        JsonNode today = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isZero();
        Assertions.assertThat(rope(today, "Seil 1").get("launchTotal").asLong()).isZero();
        Assertions.assertThat(rope(today, "Seil 1").get("launchesUpdatedBy").isNull()).isTrue();

        // "+" counts one more each time, whoever counts becomes a winch driver
        ResponseEntity<String> counted = countLaunch(createHeadersWithToken(USER), seil1);
        expectStatus(counted, HttpStatus.OK);
        Assertions.assertThat(json(counted).get("exists").asBoolean()).isTrue();
        countLaunch(createHeadersWithToken(USER), seil1);
        today = json(countLaunch(other(), seil1));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(3);
        Assertions.assertThat(rope(today, "Seil 1").get("launchTotal").asLong()).isEqualTo(3);
        Assertions.assertThat(rope(today, "Seil 1").at("/launchesUpdatedBy/name").asText()).isEqualTo("other@test.com");
        Assertions.assertThat(rope(today, "Seil 1").get("launchesUpdatedAt").isNull()).isFalse();
        Assertions.assertThat(rope(today, "Seil 2").get("launches").asInt()).isZero();
        Assertions.assertThat(names(today.get("drivers"), "/name")).containsExactly("other@test.com", "test@test.com");

        // entered by hand, the count replaces the one of today and the total follows
        today = json(setLaunches(createHeadersWithToken(USER), today(), seil1, 12));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(12);
        Assertions.assertThat(rope(today, "Seil 1").get("launchTotal").asLong()).isEqualTo(12);
        today = json(countLaunch(createHeadersWithToken(USER), seil1));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(13);
        today = json(setLaunches(other(), today(), seil2, 4));
        Assertions.assertThat(rope(today, "Seil 2").get("launches").asInt()).isEqualTo(4);
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(13);

        // invalid counts
        expectStatus(setLaunches(createHeadersWithToken(USER), today(), seil1, -1), HttpStatus.BAD_REQUEST);
        expectStatus(setLaunches(createHeadersWithToken(USER), today(), seil1, 10_000), HttpStatus.BAD_REQUEST);
        expectStatus(setLaunches(createHeadersWithToken(USER), today(), seil1, null), HttpStatus.BAD_REQUEST);
        expectStatus(setLaunches(createHeadersWithToken(USER), today().plusDays(1), seil1, 1), HttpStatus.BAD_REQUEST);
        expectStatus(setLaunches(createHeadersWithToken(USER), today(), "missing", 1), HttpStatus.NOT_FOUND);
        expectStatus(countLaunch(createHeadersWithToken(USER), "missing"), HttpStatus.NOT_FOUND);

        // 0 removes the count; a page with nothing else on it disappears
        setLaunches(createHeadersWithToken(USER), today(), seil2, 0);
        today = json(setLaunches(createHeadersWithToken(USER), today(), seil1, 0));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isZero();
        Assertions.assertThat(today.get("exists").asBoolean()).isFalse();
        // nothing to remove
        Assertions.assertThat(json(setLaunches(createHeadersWithToken(USER), today(), seil1, 0)).get("exists").asBoolean()).isFalse();
    }

    @Test
    void testTheTotalOfARopeRunsOverAllDaysAndIsSetOrResetByMaintenanceAdministrators() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String seil2 = idOf(settings.get("ropes"), "Seil 2");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        Assertions.assertThat(option(settings.get("ropes"), "Seil 1").get("launchTotal").asLong()).isZero();
        Assertions.assertThat(option(settings.get("ropes"), "Seil 1").has("launchOffset")).isFalse();
        // incident types have no launches
        Assertions.assertThat(option(settings.get("incidentTypes"), "Seilriss").get("launchTotal").isNull()).isTrue();

        earlierDay("d-before", today().minusDays(7), seil1, riss);
        launchesOn("d-before", seil1, 20);
        launchesOn("d-before", seil2, 5);
        earlierDay("d-yesterday", today().minusDays(1), seil1, riss);
        launchesOn("d-yesterday", seil1, 8);
        countLaunch(createHeadersWithToken(USER), seil1);
        countLaunch(createHeadersWithToken(USER), seil1);

        JsonNode read = json(call(HttpMethod.GET, "maintenance/winch/settings", USER, null));
        Assertions.assertThat(option(read.get("ropes"), "Seil 1").get("launchTotal").asLong()).isEqualTo(30);
        Assertions.assertThat(option(read.get("ropes"), "Seil 2").get("launchTotal").asLong()).isEqualTo(5);

        // only maintenance administrators set the total, e.g. the launches of a rope before the winch book
        String path = "maintenance/winch/settings/ropes/" + seil1 + "/launch-total";
        Map<String, Object> total = new HashMap<>();
        total.put("launchTotal", 1000);
        expectStatus(call(HttpMethod.PUT, path, USER, total), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, path, ADMIN, Map.of("launchTotal", -1)), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.PUT, path, ADMIN, Map.of("launchTotal", 1_000_000)), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.PUT, path, ADMIN, new HashMap<>()), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/missing/launch-total", ADMIN, total), HttpStatus.NOT_FOUND);
        ResponseEntity<String> saved = call(HttpMethod.PUT, path, ADMIN, total);
        expectStatus(saved, HttpStatus.OK);
        Assertions.assertThat(option(json(saved).get("ropes"), "Seil 1").get("launchTotal").asLong()).isEqualTo(1000);
        Assertions.assertThat(option(json(saved).get("ropes"), "Seil 2").get("launchTotal").asLong()).isEqualTo(5);

        // counting goes on from the total; every page shows the total as of now, the launches of the days stay
        JsonNode today = json(countLaunch(createHeadersWithToken(USER), seil1));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(3);
        Assertions.assertThat(rope(today, "Seil 1").get("launchTotal").asLong()).isEqualTo(1001);
        JsonNode before = json(call(HttpMethod.GET, "maintenance/winch/days/" + today().minusDays(7), USER, null));
        Assertions.assertThat(rope(before, "Seil 1").get("launches").asInt()).isEqualTo(20);
        Assertions.assertThat(rope(before, "Seil 1").get("launchTotal").asLong()).isEqualTo(1001);
        // a rope with only launches on a day is shown on that day
        Assertions.assertThat(rope(before, "Seil 2").get("launches").asInt()).isEqualTo(5);

        // resetting to 0, e.g. after the rope was replaced: the day counts stay, the total starts anew
        JsonNode reset = json(call(HttpMethod.PUT, path, ADMIN, Map.of("launchTotal", 0)));
        Assertions.assertThat(option(reset.get("ropes"), "Seil 1").get("launchTotal").asLong()).isZero();
        today = json(countLaunch(createHeadersWithToken(USER), seil1));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(4);
        Assertions.assertThat(rope(today, "Seil 1").get("launchTotal").asLong()).isEqualTo(1);
        today = json(setLaunches(createHeadersWithToken(USER), today(), seil1, 10));
        Assertions.assertThat(rope(today, "Seil 1").get("launchTotal").asLong()).isEqualTo(7);

        // a rope with launches is used: removing it only deactivates it and its total stays
        JsonNode removed = json(call(HttpMethod.DELETE, "maintenance/winch/settings/ropes/" + seil2, ADMIN, null));
        Assertions.assertThat(option(removed.get("ropes"), "Seil 2").get("active").asBoolean()).isFalse();
        Assertions.assertThat(option(removed.get("ropes"), "Seil 2").get("launchTotal").asLong()).isEqualTo(5);
    }

    // --- retiring a rope

    @Test
    void testWinchBookAdministratorsRetireARopeAndANewOneTakesItsPlace() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        String schlaufe = idOf(settings.get("incidentTypes"), "Schlaufe");
        LocalDate first = today().minusDays(30);
        earlierDay("d-first", first, seil1, riss);
        launchesOn("d-first", seil1, 20);
        earlierDay("d-mid", today().minusDays(10), seil1, schlaufe);
        launchesOn("d-mid", seil1, 7);
        countLaunch(createHeadersWithToken(USER), seil1);
        String todaysIncident = rope(json(addIncident(createHeadersWithToken(USER), seil1, riss, null)), "Seil 1").at("/incidents/0/id").asText();
        // the rope came with 72 launches from before the winch book
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil1 + "/launch-total", ADMIN, Map.of("launchTotal", 100)), HttpStatus.OK);

        // only winch book administrators, not in the kiosk mode
        String path = "maintenance/winch/settings/ropes/" + seil1 + "/retire";
        expectStatus(call(HttpMethod.POST, path, USER, Map.of()), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.POST, path, kiosk("admin@test.de"), Map.of()), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.POST, path, ADMIN, Map.of("comment", "x".repeat(501))), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes/missing/retire", ADMIN, Map.of()), HttpStatus.NOT_FOUND);

        ResponseEntity<String> retired = call(HttpMethod.POST, path, ADMIN, Map.of("comment", "Verschlissen, ersetzt"));
        expectStatus(retired, HttpStatus.OK);
        // a new rope with the same name and place, no launches
        JsonNode ropes = json(retired).get("ropes");
        Assertions.assertThat(names(ropes, "/name")).containsExactly("Seil 1", "Seil 2");
        JsonNode successor = option(ropes, "Seil 1");
        String seil1New = successor.get("id").asText();
        Assertions.assertThat(seil1New).isNotEqualTo(seil1);
        Assertions.assertThat(successor.get("launchTotal").asLong()).isZero();
        Assertions.assertThat(successor.get("active").asBoolean()).isTrue();
        Assertions.assertThat(successor.get("used").asBoolean()).isFalse();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT in_service_since FROM winch_rope WHERE id = ?", LocalDate.class, seil1New)).isEqualTo(today());
        // the old one is retired once only and no option any more
        expectStatus(call(HttpMethod.POST, path, ADMIN, Map.of()), HttpStatus.NOT_FOUND);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil1, ADMIN, Map.of("name", "Altes Seil", "active", true)), HttpStatus.NOT_FOUND);
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/settings/ropes/" + seil1, ADMIN, null), HttpStatus.NOT_FOUND);
        // the name is taken by the new rope only
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes", ADMIN, Map.of("name", "seil 1")), HttpStatus.CONFLICT);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM winch_rope WHERE name = 'Seil 1'", Integer.class)).isEqualTo(2);

        // today shows the old rope with its entries (retired) and the new one without
        JsonNode today = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null));
        Assertions.assertThat(names(today.get("ropes"), "/rope/name")).containsExactly("Seil 1", "Seil 1", "Seil 2");
        JsonNode old = today.get("ropes").get(0).at("/rope/id").asText().equals(seil1) ? today.get("ropes").get(0) : today.get("ropes").get(1);
        JsonNode fresh = old == today.get("ropes").get(0) ? today.get("ropes").get(1) : today.get("ropes").get(0);
        Assertions.assertThat(old.get("retiredOn").asText()).isEqualTo(today().toString());
        Assertions.assertThat(old.get("launches").asInt()).isEqualTo(1);
        Assertions.assertThat(old.get("incidents")).hasSize(1);
        Assertions.assertThat(fresh.at("/rope/id").asText()).isEqualTo(seil1New);
        Assertions.assertThat(fresh.get("retiredOn").isNull()).isTrue();
        Assertions.assertThat(fresh.get("launches").asInt()).isZero();
        Assertions.assertThat(fresh.get("launchTotal").asLong()).isZero();
        Assertions.assertThat(fresh.get("incidents")).isEmpty();
        // earlier days keep the old rope
        JsonNode earlier = json(call(HttpMethod.GET, "maintenance/winch/days/" + first, USER, null));
        Assertions.assertThat(rope(earlier, "Seil 1").at("/rope/id").asText()).isEqualTo(seil1);
        Assertions.assertThat(rope(earlier, "Seil 1").get("retiredOn").asText()).isEqualTo(today().toString());

        // the launches and incidents of the old rope are closed, the new one is counted
        expectStatus(countLaunch(createHeadersWithToken(USER), seil1), HttpStatus.BAD_REQUEST);
        expectStatus(addIncident(createHeadersWithToken(USER), seil1, riss, null), HttpStatus.BAD_REQUEST);
        expectStatus(setLaunches(createHeadersWithToken(USER), today(), seil1, 5), HttpStatus.CONFLICT);
        expectStatus(setLaunches(createHeadersWithToken(ADMIN), first, seil1, 5), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/" + todaysIncident, ADMIN, null), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/d-first-i", ADMIN, null), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil1 + "/launch-total", ADMIN, Map.of("launchTotal", 0)), HttpStatus.CONFLICT);
        // remarks stay open
        expectStatus(remark("maintenance/winch/days/" + today() + "/ropes/" + seil1 + "/remark", createHeadersWithToken(USER), "abgelegt", null), HttpStatus.OK);
        JsonNode counted = json(countLaunch(createHeadersWithToken(USER), seil1New));
        JsonNode countedNew = null;
        for (JsonNode entry : counted.get("ropes")) {
            countedNew = entry.at("/rope/id").asText().equals(seil1New) ? entry : countedNew;
        }
        Assertions.assertThat(countedNew.get("launchTotal").asLong()).isEqualTo(1);

        // the totals of the old rope are kept for the statistics
        JsonNode stats = json(call(HttpMethod.GET, "statistics/winch?from=" + today().minusDays(60) + "&to=" + today(), ADMIN, null));
        Assertions.assertThat(stats.get("retiredRopes")).hasSize(1);
        JsonNode summary = stats.get("retiredRopes").get(0);
        Assertions.assertThat(summary.get("id").asText()).isEqualTo(seil1);
        Assertions.assertThat(summary.get("name").asText()).isEqualTo("Seil 1");
        // created in the settings today, but used since the first day in the book
        Assertions.assertThat(summary.get("usedFrom").asText()).isEqualTo(first.toString());
        Assertions.assertThat(summary.get("usedTo").asText()).isEqualTo(today().toString());
        Assertions.assertThat(summary.get("days").asLong()).isEqualTo(3);
        Assertions.assertThat(summary.get("launches").asLong()).isEqualTo(100);
        Assertions.assertThat(names(summary.get("incidents"), "/typeName")).containsExactly("Seilriss", "Schlaufe");
        Assertions.assertThat(names(summary.get("incidents"), "/typeId")).containsExactly(riss, schlaufe);
        Assertions.assertThat(names(summary.get("incidents"), "/incidents")).containsExactly("2", "1");
        Assertions.assertThat(summary.get("comment").asText()).isEqualTo("Verschlissen, ersetzt");
        Assertions.assertThat(summary.at("/retiredBy/id").asText()).isNotEmpty();
        // the rows per rope tell the two apart
        JsonNode rows = stats.get("ropes");
        Assertions.assertThat(names(rows, "/rope/name")).containsExactly("Seil 1", "Seil 1", "Seil 2");
        Assertions.assertThat(names(rows, "/retiredOn")).containsExactlyInAnyOrder(today().toString(), "", "");
        // a period the rope was not used in does not list it
        stats = json(call(HttpMethod.GET, "statistics/winch?from=" + today().minusDays(400) + "&to=" + today().minusDays(100), ADMIN, null));
        Assertions.assertThat(stats.get("retiredRopes")).isEmpty();

        // the new rope is retired the same way, used from the day it was put into service
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes/" + seil1New + "/retire", ADMIN, null), HttpStatus.OK);
        stats = json(call(HttpMethod.GET, "statistics/winch?from=" + today().minusDays(60) + "&to=" + today(), ADMIN, null));
        Assertions.assertThat(stats.get("retiredRopes")).hasSize(2);
        JsonNode second = stats.get("retiredRopes").get(0).get("id").asText().equals(seil1New) ? stats.get("retiredRopes").get(0) : stats.get("retiredRopes").get(1);
        Assertions.assertThat(second.get("usedFrom").asText()).isEqualTo(today().toString());
        Assertions.assertThat(second.get("launches").asLong()).isEqualTo(1);
        Assertions.assertThat(second.get("incidents")).isEmpty();
        Assertions.assertThat(second.get("comment").isNull()).isTrue();
        // without a link to equipment there is no logbook of the winch to write into
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM maintenance_logbook_entry", Integer.class)).isZero();
    }

    @Test
    void testRetiringARopeWritesAnEditableEntryIntoTheLogbookOfTheWinch() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String seil2 = idOf(settings.get("ropes"), "Seil 2");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        String schlaufe = idOf(settings.get("incidentTypes"), "Schlaufe");
        String winch = linkWinch();
        LocalDate first = today().minusDays(30);
        earlierDay("d-first", first, seil1, riss);
        launchesOn("d-first", seil1, 20);
        earlierDay("d-mid", today().minusDays(10), seil1, riss);
        jdbcTemplate.update("INSERT INTO winch_incident (id, version, day_id, rope_id, type_id, driver_id, created_at) VALUES ('d-mid-i2', 0, 'd-mid', ?, ?, ?, CURRENT_TIMESTAMP)",
                seil1, schlaufe, USER_ID);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil1 + "/launch-total", ADMIN, Map.of("launchTotal", 100)), HttpStatus.OK);

        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes/" + seil1 + "/retire", ADMIN, Map.of("comment", "Verschlissen")), HttpStatus.OK);

        JsonNode entries = json(call(HttpMethod.GET, "maintenance/logbook?aircraftId=" + winch + "&kind=MAINTENANCE", ADMIN, null)).get("content");
        Assertions.assertThat(entries).hasSize(1);
        JsonNode entry = entries.get(0);
        java.time.format.DateTimeFormatter date = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy");
        Assertions.assertThat(entry.get("date").asText()).isEqualTo(today().toString());
        Assertions.assertThat(entry.get("summary").asText()).isEqualTo("Seil 1 ausgebucht nach 100 Starts");
        Assertions.assertThat(entry.get("details").asText()).isEqualTo("Im Einsatz vom " + date.format(first) + " bis " + date.format(today())
                + ", an 2 Tagen, 100 Starts\n3 Vorfälle: 2× Seilriss, 1× Schlaufe\nGrund: Verschlissen");
        Assertions.assertThat(names(entry.get("performers"), "/id")).containsExactly("5678");
        Assertions.assertThat(entry.get("winchBook").asBoolean()).isFalse();
        Assertions.assertThat(entry.get("editable").asBoolean()).isTrue();
        Assertions.assertThat(entry.get("deletable").asBoolean()).isTrue();
        String entryId = entry.get("id").asText();

        // an ordinary entry: the rules of the logbook apply, others than creator, performers and administrators may not edit it
        Map<String, Object> request = new HashMap<>(Map.of("aircraftId", winch, "date", today().toString(), "kind", "REPAIR",
                "summary", "Seil 1 getauscht", "details", "Neues Seil eingezogen", "performerIds", List.of("5678", USER_ID),
                "version", entry.get("version").asInt()));
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null)).get("editable").asBoolean()).isFalse();
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + entryId, USER, request), HttpStatus.FORBIDDEN);
        ResponseEntity<String> updated = call(HttpMethod.PUT, "maintenance/logbook/" + entryId, ADMIN, request);
        expectStatus(updated, HttpStatus.OK);
        Assertions.assertThat(json(updated).get("summary").asText()).isEqualTo("Seil 1 getauscht");
        Assertions.assertThat(json(updated).get("kind").asText()).isEqualTo("REPAIR");
        // changing the texts does not touch it
        Map<String, String> texts = logbookTexts(json(call(HttpMethod.GET, "maintenance/winch/settings", ADMIN, null)));
        Map<String, String> changed = new HashMap<>(texts);
        changed.put("ROPE_RETIRED", "Rope {rope} retired");
        try {
            expectStatus(putTexts(ADMIN, changed), HttpStatus.OK);
            Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, ADMIN, null)).get("summary").asText()).isEqualTo("Seil 1 getauscht");
            // a rope without entries and comment: only what is known, with the texts as they are now
            expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes/" + seil2 + "/retire", ADMIN, Map.of()), HttpStatus.OK);
            JsonNode all = json(call(HttpMethod.GET, "maintenance/logbook?aircraftId=" + winch, ADMIN, null)).get("content");
            Assertions.assertThat(names(all, "/summary")).containsExactlyInAnyOrder("Seil 1 getauscht", "Rope Seil 2 retired");
        } finally {
            expectStatus(putTexts(ADMIN, texts), HttpStatus.OK);
        }
        // and it can be deleted like any other
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + entryId, ADMIN, null), HttpStatus.NO_CONTENT);
    }

    @Test
    void testRopesNoLongerInUseCannotBeCountedAnew() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String seil2 = idOf(settings.get("ropes"), "Seil 2");
        countLaunch(createHeadersWithToken(USER), seil1);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil1, ADMIN, Map.of("name", "Seil 1", "active", false)), HttpStatus.OK);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil2, ADMIN, Map.of("name", "Seil 2", "active", false)), HttpStatus.OK);

        expectStatus(countLaunch(createHeadersWithToken(USER), seil1), HttpStatus.BAD_REQUEST);
        expectStatus(setLaunches(createHeadersWithToken(USER), today(), seil2, 3), HttpStatus.BAD_REQUEST);
        // the count it already has today can still be corrected
        JsonNode today = json(setLaunches(createHeadersWithToken(USER), today(), seil1, 5));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(5);
        Assertions.assertThat(names(today.get("ropes"), "/rope/name")).containsExactly("Seil 1");
    }

    @Test
    void testCountingLaunchesDoesNotClashWithTheRopeRemark() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String path = "maintenance/winch/days/" + today() + "/ropes/" + seil1 + "/remark";
        JsonNode loaded = json(remark(path, createHeadersWithToken(USER), "Kausch prüfen", null));
        int version = rope(loaded, "Seil 1").at("/remark/version").asInt();

        // somebody counts launches while the remark is being edited
        countLaunch(other(), seil1);
        setLaunches(other(), today(), seil1, 7);

        ResponseEntity<String> saved = remark(path, createHeadersWithToken(USER), "Kausch getauscht", version);
        expectStatus(saved, HttpStatus.OK);
        Assertions.assertThat(rope(json(saved), "Seil 1").at("/remark/text").asText()).isEqualTo("Kausch getauscht");
        Assertions.assertThat(rope(json(saved), "Seil 1").get("launches").asInt()).isEqualTo(7);

        // removing the remark keeps the launches and the page
        JsonNode cleared = json(remark(path, createHeadersWithToken(USER), "", rope(json(saved), "Seil 1").at("/remark/version").asInt()));
        Assertions.assertThat(cleared.get("exists").asBoolean()).isTrue();
        Assertions.assertThat(rope(cleared, "Seil 1").get("launches").asInt()).isEqualTo(7);
    }

    @Test
    void testLaunchesOfEarlierDaysAreCorrectedOnlyByMaintenanceAdministrators() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String seil2 = idOf(settings.get("ropes"), "Seil 2");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");
        LocalDate yesterday = today().minusDays(1);
        earlierDay("d-yesterday", yesterday, seil1, riss);
        launchesOn("d-yesterday", seil1, 9);

        expectStatus(setLaunches(createHeadersWithToken(USER), yesterday, seil1, 10), HttpStatus.FORBIDDEN);
        expectStatus(setLaunches(kiosk("admin@test.de"), yesterday, seil1, 10), HttpStatus.FORBIDDEN);
        expectStatus(setLaunches(createHeadersWithToken(ADMIN), yesterday.minusDays(1), seil1, 10), HttpStatus.NOT_FOUND);

        // corrections do not make the administrator a winch driver of that day
        JsonNode page = json(setLaunches(createHeadersWithToken(ADMIN), yesterday, seil1, 11));
        Assertions.assertThat(rope(page, "Seil 1").get("launches").asInt()).isEqualTo(11);
        Assertions.assertThat(rope(page, "Seil 1").get("launchTotal").asLong()).isEqualTo(11);
        Assertions.assertThat(names(page.get("drivers"), "/name")).containsExactly("test@test.com");
        page = json(setLaunches(createHeadersWithToken(ADMIN), yesterday, seil2, 2));
        Assertions.assertThat(rope(page, "Seil 2").get("launches").asInt()).isEqualTo(2);

        // "+" always counts for today
        JsonNode today = json(countLaunch(createHeadersWithToken(USER), seil1));
        Assertions.assertThat(today.get("date").asText()).isEqualTo(today().toString());
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(1);
        Assertions.assertThat(rope(today, "Seil 1").get("launchTotal").asLong()).isEqualTo(12);
    }

    @Test
    void testLaunchesAreCountedInTheKioskMode() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        HttpHeaders tablet = kiosk("test@test.com");
        countLaunch(tablet, seil1);
        JsonNode today = json(setLaunches(tablet, today(), seil1, 6));
        Assertions.assertThat(rope(today, "Seil 1").get("launches").asInt()).isEqualTo(6);
        Assertions.assertThat(names(today.get("drivers"), "/name")).containsExactly("test@test.com");
        // setting the total is no business of the tablet
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/ropes/" + seil1 + "/launch-total", kiosk("admin@test.de"),
                Map.of("launchTotal", 5)), HttpStatus.FORBIDDEN);
    }

    // --- kiosk

    @Test
    void testTheWinchBookWorksInTheKioskModeWithoutAdministration() throws Exception {
        JsonNode settings = setUpWinch();
        String seil1 = idOf(settings.get("ropes"), "Seil 1");
        String riss = idOf(settings.get("incidentTypes"), "Seilriss");

        HttpHeaders kioskAdmin = kiosk("admin@test.de");
        expectStatus(call(HttpMethod.GET, "maintenance/winch/days/today", kioskAdmin, null), HttpStatus.OK);
        expectStatus(call(HttpMethod.GET, "maintenance/logbook", kioskAdmin, null), HttpStatus.OK);
        expectStatus(call(HttpMethod.GET, "maintenance/winch/settings", kioskAdmin, null), HttpStatus.OK);
        ResponseEntity<String> recorded = addIncident(kioskAdmin, seil1, riss, null);
        expectStatus(recorded, HttpStatus.CREATED);
        Assertions.assertThat(rope(json(recorded), "Seil 1").at("/incidents/0/driver/name").asText()).isEqualTo("admin@test.de");
        expectStatus(upload(kioskAdmin, seil1, JPEG, "seil.jpg", MediaType.IMAGE_JPEG), HttpStatus.CREATED);
        expectStatus(remark("maintenance/winch/days/" + today() + "/remark", kioskAdmin, "Vom Tablet", null), HttpStatus.OK);

        // the rights of the administrator do not count on the tablet
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes", kioskAdmin, Map.of("name", "Seil 3")), HttpStatus.FORBIDDEN);
        String foreign = rope(json(addIncident(createHeadersWithToken(USER), seil1, riss, null)), "Seil 1").at("/incidents/1/id").asText();
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/incidents/" + foreign, kioskAdmin, null), HttpStatus.FORBIDDEN);
    }

    // --- link to the defect book

    @Test
    void testMaintenanceAdministratorsLinkTheWinchToTheDefectBook() throws Exception {
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/winch/settings", USER, null)).get("defectAircraft").isNull()).isTrue();
        ResponseEntity<String> created = call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", "OTHER", "type", "Winde", "registration", "Winde 1"));
        expectStatus(created, HttpStatus.CREATED);
        String winch = json(created).get("id").asText();

        Map<String, Object> link = new HashMap<>();
        link.put("aircraftId", winch);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", USER, link), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", ADMIN, Map.of("aircraftId", "missing")), HttpStatus.BAD_REQUEST);
        JsonNode settings = json(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", ADMIN, link));
        Assertions.assertThat(settings.at("/defectAircraft/id").asText()).isEqualTo(winch);
        Assertions.assertThat(settings.at("/defectAircraft/label").asText()).isEqualTo("Winde 1 · Winde");

        // every member, also on the kiosk tablet, sees the link, reports defects of the winch and lists them
        HttpHeaders tablet = kiosk("test@test.com");
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/winch/settings", tablet, null)).at("/defectAircraft/id").asText()).isEqualTo(winch);
        expectStatus(call(HttpMethod.POST, "maintenance/aircraft/" + winch + "/defects", tablet, Map.of("title", "Seil ausgefranst", "priority", "NORMAL")),
                HttpStatus.CREATED);
        JsonNode defects = json(call(HttpMethod.GET, "maintenance/defects?aircraftId=" + winch, tablet, null));
        Assertions.assertThat(defects.findValuesAsString("title")).containsExactly("Seil ausgefranst");

        // unlinking, and deleting the equipment unlinks it as well
        Map<String, Object> unlink = new HashMap<>();
        unlink.put("aircraftId", null);
        Assertions.assertThat(json(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", ADMIN, unlink)).get("defectAircraft").isNull()).isTrue();
        json(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", ADMIN, link));
        expectStatus(call(HttpMethod.DELETE, "maintenance/aircraft/" + winch, ADMIN, null), HttpStatus.NO_CONTENT);
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/winch/settings", USER, null)).get("defectAircraft").isNull()).isTrue();
    }
}
