package de.ct.manager.schedule.operations;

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
        jdbcTemplate.update("UPDATE maintenance_logbook_entry SET flight_ops_day_id = NULL");
        for (String table : List.of("maintenance_logbook_performer", "maintenance_logbook_entry", "flight_ops_event", "flight_ops_day", "user_notification", "operations_checklist_item", "operations_checklist", "operations_checklist_template_item",
                "operations_checklist_template", "maintenance_aircraft", "operations_role_service", "participant_service", "participant", "service")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id IN ('9998', '9999')");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id IN ('9998', '9999')");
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
        String id = filledInChecklist();
        expectStatus(call(HttpMethod.POST, "operations/checklists/" + id + "/submit", USER, null), HttpStatus.OK);
        return id;
    }

    private String filledInChecklist() throws Exception {
        ResponseEntity<String> aircraft = call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        expectStatus(aircraft, HttpStatus.CREATED);
        String aircraftId = json(aircraft).get("id").asText();
        expectStatus(call(HttpMethod.PUT, "operations/aircraft/" + aircraftId + "/templates/START", ADMIN, Map.of("items", List.of("Haube"))), HttpStatus.OK);
        HttpHeaders user = createHeadersWithToken(USER);
        ResponseEntity<String> started = call(HttpMethod.PUT, "operations/aircraft/" + aircraftId + "/checklists/START/today/items/0", user, Map.of("result", "OK"));
        expectStatus(started, HttpStatus.OK);
        return json(started).at("/checklist/id").asText();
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
        Assertions.assertThat(director.get("flightDirector").asBoolean()).isTrue();
        Assertions.assertThat(director.get("flightInstructor").asBoolean()).isFalse();
        Assertions.assertThat(instructor.get("flightInstructor").asBoolean()).isTrue();
        Assertions.assertThat(access(kiosk("other@test.com")).get("checklistApproval").asBoolean()).as("from the member, not a right").isTrue();

        JsonNode admin = access(createHeadersWithToken(ADMIN));
        Assertions.assertThat(admin.get("flightOperations").asBoolean()).isTrue();
        Assertions.assertThat(admin.get("checklistApproval").asBoolean()).isTrue();
        Assertions.assertThat(admin.get("settings").asBoolean()).isTrue();
        Assertions.assertThat(admin.get("flightDirector").asBoolean()).as("may do it, but is none").isFalse();
        Assertions.assertThat(admin.get("flightInstructor").asBoolean()).isFalse();
    }

    private int unread(HttpHeaders headers) throws Exception {
        return json(call(HttpMethod.GET, "notifications", headers, null)).get("unreadCount").asInt();
    }

    /** fritz@test.com, another flight instructor. */
    private HttpHeaders fritz() {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('9998', 0, 'fritz@test.com', 'x')");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES ('9998', 0, '9998')");
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES ('or-fritz', 0, 'Fritz', 'Lehrer', 'fritz@test.com', '1990-01-01')");
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES ('or-fritz', 'or-fi')");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(jwtUtils.generateJwtToken(new TestingAuthenticationToken(new UserDetailsImpl("9998", "fritz@test.com", "x", List.of()), null)));
        return headers;
    }

    @Test
    void testAChecklistIsAssignedToTheFlightInstructorOfTheDayOrTheOneChosen() throws Exception {
        setRoles(Set.of("or-fl"), Set.of("or-fi"));
        HttpHeaders fritz = fritz();
        HttpHeaders admin = createHeadersWithToken(ADMIN);
        String id = filledInChecklist();
        String submit = "operations/checklists/" + id + "/submit";
        String reopen = "operations/checklists/" + id + "/reopen";

        // no flight operations: every flight instructor can be chosen, only they are notified
        JsonNode detail = json(call(HttpMethod.GET, "operations/checklists/" + id, USER, null));
        Assertions.assertThat(detail.get("dayInstructor").isNull()).isTrue();
        Assertions.assertThat(detail.get("instructors").findValuesAsString("name")).containsExactly("Lehrer, Fritz", "Other, Otto");
        expectStatus(call(HttpMethod.POST, submit, USER, Map.of("instructorId", "5678")), HttpStatus.BAD_REQUEST);
        detail = json(call(HttpMethod.POST, submit, USER, Map.of("instructorId", "9998")));
        Assertions.assertThat(detail.at("/checklist/instructor/name").asString()).isEqualTo("Lehrer, Fritz");
        Assertions.assertThat(detail.get("instructors").size()).as("not filled in any more").isZero();
        Assertions.assertThat(List.of(unread(fritz), unread(other()), unread(admin))).containsExactly(1, 0, 0);

        // sent back: not assigned any more, without a choice everybody who approves is notified
        detail = json(call(HttpMethod.POST, reopen, other(), null));
        Assertions.assertThat(detail.at("/checklist/instructor").isNull()).isTrue();
        expectStatus(call(HttpMethod.POST, submit, USER, null), HttpStatus.OK);
        Assertions.assertThat(List.of(unread(fritz), unread(other()), unread(admin))).containsExactly(1, 1, 1);
        call(HttpMethod.POST, reopen, admin, null);

        // the one of the flight operations, also once these ended
        expectStatus(call(HttpMethod.POST, "operations/flight/today/start", USER, Map.of("instructorId", OTHER_ID)), HttpStatus.OK);
        expectStatus(call(HttpMethod.POST, "operations/flight/today/end", USER, Map.of()), HttpStatus.OK);
        Assertions.assertThat(json(call(HttpMethod.GET, "operations/checklists/" + id, USER, null)).at("/dayInstructor/name").asString()).isEqualTo("Other, Otto");
        Assertions.assertThat(json(call(HttpMethod.POST, submit, USER, Map.of())).at("/checklist/instructor/name").asString()).isEqualTo("Other, Otto");
        Assertions.assertThat(List.of(unread(fritz), unread(other()), unread(admin))).containsExactly(0, 1, 0);
        call(HttpMethod.POST, reopen, admin, null);

        // the choice goes before the one of the day; the others may still approve
        expectStatus(call(HttpMethod.POST, submit, USER, Map.of("instructorId", "9998")), HttpStatus.OK);
        Assertions.assertThat(List.of(unread(fritz), unread(other()), unread(admin))).containsExactly(1, 0, 0);
        expectStatus(call(HttpMethod.POST, "operations/checklists/" + id + "/approve", other(), null), HttpStatus.OK);
        Assertions.assertThat(unread(fritz)).isZero();
        call(HttpMethod.POST, reopen, admin, null);

        // who is no flight instructor any more gets nothing assigned
        jdbcTemplate.update("DELETE FROM participant_service WHERE participant_id = 'or-otto'");
        Assertions.assertThat(json(call(HttpMethod.POST, submit, USER, null)).at("/checklist/instructor").isNull()).isTrue();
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
