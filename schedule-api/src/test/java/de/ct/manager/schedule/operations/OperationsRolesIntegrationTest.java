package de.ct.manager.schedule.operations;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/**
 * The roles of the operations follow from the services chosen in the operations settings, like the winch drivers:
 * flight instructors approve checklists and read their archive, flight directors run the flight operations.
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class OperationsRolesIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;
    private static final String OTHER_ID = "9999";

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('9999', 0, 'other@test.com', 'x')");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES ('9999', 0, '9999')");
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('or-fi', 0, 'Fluglehrer', false), "
                + "('or-bl', 0, 'Betriebsleiter', false), ('or-fl', 0, 'Flugleiter', false)");
        // test@test.com is a flight director (Flugleiter), other@test.com a flight instructor
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES "
                + "('or-tina', 0, 'Tina', 'Test', 'TEST@test.com', '1990-01-01'), ('or-otto', 0, 'Otto', 'Other', 'other@test.com', '1990-01-01')");
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES ('or-tina', 'or-fl'), ('or-otto', 'or-fi')");
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("user_notification", "operations_checklist_item", "operations_checklist", "operations_checklist_template_item",
                "operations_checklist_template", "maintenance_aircraft", "operations_role_service", "participant_service", "participant", "service")) {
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

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private static void expectStatus(ResponseEntity<String> response, HttpStatus status) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    private JsonNode setRoles(Set<String> directors, Set<String> instructors) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.PUT, "operations/settings/roles", ADMIN,
                Map.of("flightDirectorServiceIds", directors, "flightInstructorServiceIds", instructors));
        expectStatus(response, HttpStatus.OK);
        return json(response);
    }

    private JsonNode access(HttpHeaders headers) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.GET, "operations/access", headers, null);
        expectStatus(response, HttpStatus.OK);
        return json(response);
    }

    /** A submitted START checklist of today, filled in by test@test.com. */
    private String submittedChecklist() throws Exception {
        ResponseEntity<String> aircraft = call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        expectStatus(aircraft, HttpStatus.CREATED);
        String aircraftId = json(aircraft).get("id").asText();
        expectStatus(call(HttpMethod.PUT, "operations/aircraft/" + aircraftId + "/templates/START", ADMIN, Map.of("items", List.of("Haube"))), HttpStatus.OK);
        HttpHeaders user = createHeadersWithToken(USER);
        ResponseEntity<String> started = call(HttpMethod.POST, "operations/aircraft/" + aircraftId + "/checklists/START/today", user, null);
        expectStatus(started, HttpStatus.CREATED);
        JsonNode detail = json(started);
        String id = detail.at("/checklist/id").asText();
        Map<String, Object> ok = new HashMap<>();
        ok.put("result", "OK");
        expectStatus(call(HttpMethod.PUT, "operations/checklists/" + id + "/items/" + detail.at("/items/0/id").asText(), user, ok), HttpStatus.OK);
        expectStatus(call(HttpMethod.POST, "operations/checklists/" + id + "/submit", user, null), HttpStatus.OK);
        return id;
    }

    // --- tests

    @Test
    void testOnlyOperationsAdministratorsChooseTheServices() throws Exception {
        expectStatus(call(HttpMethod.GET, "operations/settings/roles", USER, null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "operations/settings/roles", USER, Map.of("flightDirectorServiceIds", Set.of(), "flightInstructorServiceIds", Set.of())),
                HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "operations/settings/roles", ADMIN, Map.of("flightDirectorServiceIds", Set.of("unknown"), "flightInstructorServiceIds", Set.of())),
                HttpStatus.BAD_REQUEST);

        JsonNode saved = setRoles(Set.of("or-bl", "or-fl"), Set.of("or-fi"));
        Assertions.assertThat(saved.get("flightDirectorServices").findValuesAsString("name")).containsExactly("Betriebsleiter", "Flugleiter");
        Assertions.assertThat(saved.get("flightInstructorServices").findValuesAsString("name")).containsExactly("Fluglehrer");
        Assertions.assertThat(saved.get("services").findValuesAsString("name")).containsExactly("Betriebsleiter", "Fluglehrer", "Flugleiter");

        // replacing keeps what stays, deleting a service takes it out of the roles
        Assertions.assertThat(setRoles(Set.of("or-fl"), Set.of("or-fi")).get("flightDirectorServices").findValuesAsString("id")).containsExactly("or-fl");
        expectStatus(call(HttpMethod.DELETE, "service/delete/or-fl", ADMIN, null), HttpStatus.OK);
        Assertions.assertThat(json(call(HttpMethod.GET, "operations/settings/roles", ADMIN, null)).get("flightDirectorServices")).isEmpty();
    }

    @Test
    void testTheRolesFollowTheServicesAlsoOnTheKiosk() throws Exception {
        HttpHeaders user = createHeadersWithToken(USER);
        Assertions.assertThat(access(user).get("flightOperations").asBoolean()).as("no service chosen").isFalse();
        Assertions.assertThat(access(other()).get("checklistApproval").asBoolean()).isFalse();

        setRoles(Set.of("or-bl", "or-fl"), Set.of("or-fi"));
        JsonNode director = access(user);
        Assertions.assertThat(director.get("flightOperations").asBoolean()).isTrue();
        Assertions.assertThat(director.get("checklistApproval").asBoolean()).isFalse();
        Assertions.assertThat(director.get("settings").asBoolean()).isFalse();
        JsonNode instructor = access(other());
        Assertions.assertThat(instructor.get("flightOperations").asBoolean()).isFalse();
        Assertions.assertThat(instructor.get("checklistApproval").asBoolean()).isTrue();
        Assertions.assertThat(access(kiosk("other@test.com")).get("checklistApproval").asBoolean()).as("from the member, not a right").isTrue();

        JsonNode admin = access(createHeadersWithToken(ADMIN));
        Assertions.assertThat(admin.get("flightOperations").asBoolean()).isTrue();
        Assertions.assertThat(admin.get("checklistApproval").asBoolean()).isTrue();
        Assertions.assertThat(admin.get("settings").asBoolean()).isTrue();
    }

    @Test
    void testFlightInstructorsApproveChecklistsAndReadTheArchive() throws Exception {
        setRoles(Set.of("or-fl"), Set.of("or-fi"));
        String checklist = submittedChecklist();

        // the instructor is notified and approves, the flight director neither
        Assertions.assertThat(json(call(HttpMethod.GET, "notifications", other(), null)).get("unreadCount").asInt()).isOne();
        expectStatus(call(HttpMethod.GET, "operations/checklists", USER, null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.POST, "operations/checklists/" + checklist + "/approve", USER, null), HttpStatus.FORBIDDEN);
        Assertions.assertThat(json(call(HttpMethod.GET, "operations/checklists/" + checklist, other(), null)).get("approvable").asBoolean()).isTrue();
        expectStatus(call(HttpMethod.GET, "operations/checklists", other(), null), HttpStatus.OK);
        expectStatus(call(HttpMethod.POST, "operations/checklists/" + checklist + "/approve", other(), null), HttpStatus.OK);
        Assertions.assertThat(json(call(HttpMethod.GET, "operations/checklists/" + checklist, other(), null)).get("reopenable").asBoolean()).isTrue();

        // templates stay with the administrators
        String aircraft = jdbcTemplate.queryForObject("SELECT id FROM maintenance_aircraft", String.class);
        expectStatus(call(HttpMethod.PUT, "operations/aircraft/" + aircraft + "/templates/END", other(), Map.of("items", List.of("Halle"))), HttpStatus.FORBIDDEN);

        // without the service the role is gone
        jdbcTemplate.update("DELETE FROM participant_service WHERE participant_id = 'or-otto'");
        expectStatus(call(HttpMethod.GET, "operations/checklists", other(), null), HttpStatus.FORBIDDEN);
    }
}
