package de.ct.manager.schedule.user;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.assertj.core.api.Assertions;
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
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/**
 * Deleting users (users page and the daily job) and participants without losing what they recorded: users are
 * anonymised and keep their last known name, plan entries and requests keep the name of a removed participant.
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(statements = {
    "DELETE FROM user_notification", "DELETE FROM maintenance_defect_event", "DELETE FROM maintenance_defect_assignee",
    "DELETE FROM maintenance_defect", "DELETE FROM maintenance_aircraft",
    "DELETE FROM request", "DELETE FROM date_participant_availability", "DELETE FROM plan_entry", "DELETE FROM plan",
    "DELETE FROM participant_service", "DELETE FROM participant", "DELETE FROM service",
    "DELETE FROM tenant_membership_permission WHERE membership_id NOT IN ('1234', '5678')",
    "DELETE FROM tenant_membership_role WHERE membership_id NOT IN ('1234', '5678')",
    "DELETE FROM auth_user WHERE id NOT IN ('1234', '5678')"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class UserDeletionIntegrationTest extends AbstractIntegrationTest {

    private static final String ROLE_USER = "ROLE_USER";
    private static final String ROLE_ADMIN = "ROLE_ADMIN";

    private static final String MEMBER_ID = "9001";
    private static final String MEMBER = "member@test.com";
    private static final String GHOST_ID = "9002";
    private static final String GHOST = "ghost@test.com";
    private static final String INACTIVE_ID = "9003";
    private static final String INACTIVE = "inactive@test.com";
    private static final String OTHER_ADMIN_ID = "9004";
    private static final String OTHER_ADMIN = "boss@test.com";
    private static final String MEMBER_PARTICIPANT_ID = "8001";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private UserService userService;

    @Autowired
    private UserCleanupJob userCleanupJob;

    @BeforeEach
    void createUsers() {
        insertUser(MEMBER_ID, MEMBER, ROLE_USER);
        insertUser(GHOST_ID, GHOST, ROLE_USER);
        insertUser(INACTIVE_ID, INACTIVE, ROLE_USER);
        insertUser(OTHER_ADMIN_ID, OTHER_ADMIN, ROLE_ADMIN);
        insertParticipant(MEMBER_PARTICIPANT_ID, "Max", "Muster", MEMBER, "AVAILABLE");
        // linked ignoring case, and an inactive participant still counts
        insertParticipant("8003", "Ina", "Aktiv", "Inactive@Test.com", "UNAVAILABLE");
    }

    private void insertUser(String id, String username, String role) {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", id, username);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES (?, 0, ?)", id, id);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, ?)", id, role);
    }

    private void insertParticipant(String id, String firstname, String lastname, String email, String status) {
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, availability_override, date_of_birth) "
                + "VALUES (?, 0, ?, ?, ?, ?, '1980-01-01')", id, firstname, lastname, email, status);
    }

    private HttpHeaders tokenOf(String id, String username, String... authorities) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        var granted = java.util.Arrays.stream(authorities)
                .map(org.springframework.security.core.authority.SimpleGrantedAuthority::new).toList();
        headers.setBearerAuth(jwtUtils.generateJwtToken(new TestingAuthenticationToken(new UserDetailsImpl(id, username, "x", granted), null)));
        return headers;
    }

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> asAdmin(HttpMethod method, String path, Object body) {
        return call(method, path, createHeadersWithToken(UserRole.ROLE_ADMIN), body);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private Map<String, Object> userRow(String id) {
        return jdbcTemplate.queryForMap("SELECT u.username, m.display_name, u.deleted_at, m.deleted_at AS left_at, m.kiosk_pin FROM auth_user u JOIN tenant_membership m ON m.user_id = u.id WHERE u.id = ?", id);
    }

    private int count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }

    private String createAircraft() throws Exception {
        ResponseEntity<String> response = asAdmin(HttpMethod.POST, "maintenance/aircraft", Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response).get("id").asText();
    }

    private String reportDefect(String aircraftId, HttpHeaders reporter, String title) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("title", title);
        body.put("priority", "NORMAL");
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/aircraft/" + aircraftId + "/defects", reporter, body);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response).at("/defect/id").asText();
    }

    private JsonNode defect(String defectId) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.GET, "maintenance/defects/" + defectId, createHeadersWithToken(UserRole.ROLE_USER), null);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return json(response).get("defect");
    }

    // ---- deleting on the users page --------------------------------------------------------------------------------

    @Test
    void testAdministratorsDeleteAUserWhoseRecordsKeepTheirName() throws Exception {
        String aircraft = createAircraft();
        HttpHeaders member = tokenOf(MEMBER_ID, MEMBER, "ROLE_USER");
        String defectId = reportDefect(aircraft, member, "Riss in der Haube");
        Map<String, Object> assign = new HashMap<>();
        assign.put("title", "Riss in der Haube");
        assign.put("priority", "NORMAL");
        assign.put("assigneeIds", Set.of(MEMBER_ID));
        Assertions.assertThat(asAdmin(HttpMethod.PUT, "maintenance/defects/" + defectId, assign).getStatusCode()).isEqualTo(HttpStatus.OK);
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, 'PERMISSION_ALARM_MANAGE')", MEMBER_ID);
        jdbcTemplate.update("UPDATE tenant_membership SET kiosk_pin = 'hash' WHERE user_id = ?", MEMBER_ID);
        Assertions.assertThat(count("SELECT COUNT(*) FROM user_notification WHERE user_id = ?", MEMBER_ID)).isEqualTo(1);

        ResponseEntity<String> deleted = asAdmin(HttpMethod.DELETE, "user/" + MEMBER_ID, null);
        Assertions.assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // the row stays, anonymised, with the participant name
        Map<String, Object> row = userRow(MEMBER_ID);
        Assertions.assertThat((String) row.get("username")).isEqualTo("9001@deleted.invalid");
        Assertions.assertThat(row.get("display_name")).isEqualTo("Muster, Max");
        Assertions.assertThat(row.get("deleted_at")).isNotNull();
        Assertions.assertThat(row.get("left_at")).isNotNull();
        Assertions.assertThat(row.get("kiosk_pin")).isNull();
        Assertions.assertThat(count("SELECT COUNT(*) FROM tenant_membership_role WHERE membership_id = ?", MEMBER_ID)).isZero();
        Assertions.assertThat(count("SELECT COUNT(*) FROM tenant_membership_permission WHERE membership_id = ?", MEMBER_ID)).isZero();
        Assertions.assertThat(count("SELECT COUNT(*) FROM user_notification WHERE user_id = ?", MEMBER_ID)).isZero();

        // what they recorded still shows their name, the assignment stays as history
        JsonNode afterwards = defect(defectId);
        Assertions.assertThat(afterwards.at("/reportedBy/id").asText()).isEqualTo(MEMBER_ID);
        Assertions.assertThat(afterwards.at("/reportedBy/name").asText()).isEqualTo("Muster, Max");
        Assertions.assertThat(afterwards.get("assignees").findValuesAsString("name")).containsExactly("Muster, Max");

        // gone from the users page and from the people a defect can be assigned to
        JsonNode page = json(asAdmin(HttpMethod.GET, "user/page?size=100", null));
        Assertions.assertThat(page.get("content").findValuesAsString("id")).doesNotContain(MEMBER_ID);
        JsonNode searched = json(asAdmin(HttpMethod.GET, "user/page?size=100&search=muster", null));
        Assertions.assertThat(searched.get("content")).isEmpty();
        JsonNode assignable = json(asAdmin(HttpMethod.GET, "maintenance/defects/assignable-users", null));
        Assertions.assertThat(assignable.findValuesAsString("id")).doesNotContain(MEMBER_ID);
        Assertions.assertThat(asAdmin(HttpMethod.PUT, "maintenance/defects/" + defectId, assign).getStatusCode())
                .as("a deleted user may stay assigned").isEqualTo(HttpStatus.OK);

        // an old session of the user no longer works, deleting twice is 404
        Assertions.assertThat(call(HttpMethod.GET, "notifications", member, null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        Assertions.assertThat(asAdmin(HttpMethod.DELETE, "user/" + MEMBER_ID, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void testADeletedUserCannotBeAssignedAnew() throws Exception {
        String aircraft = createAircraft();
        String defectId = reportDefect(aircraft, createHeadersWithToken(UserRole.ROLE_USER), "Reifen platt");
        Assertions.assertThat(asAdmin(HttpMethod.DELETE, "user/" + GHOST_ID, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        Map<String, Object> assign = new HashMap<>();
        assign.put("title", "Reifen platt");
        assign.put("priority", "NORMAL");
        assign.put("assigneeIds", Set.of(GHOST_ID));
        Assertions.assertThat(asAdmin(HttpMethod.PUT, "maintenance/defects/" + defectId, assign).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testRecordsOfADeletedUserWithoutAnyKnownNameShowAnUnknownUser() throws Exception {
        String aircraft = createAircraft();
        String defectId = reportDefect(aircraft, tokenOf(GHOST_ID, GHOST, "ROLE_USER"), "Seil ausgefranst");
        Assertions.assertThat(defect(defectId).at("/reportedBy/name").asText()).as("not deleted: the username").isEqualTo(GHOST);

        Assertions.assertThat(asAdmin(HttpMethod.DELETE, "user/" + GHOST_ID, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        JsonNode reporter = defect(defectId).get("reportedBy");
        Assertions.assertThat(reporter.get("id").asText()).isEqualTo(GHOST_ID);
        Assertions.assertThat(reporter.get("name").isNull()).as("the UI shows 'unknown user'").isTrue();
    }

    @Test
    void testDeletingIsRestricted() {
        Assertions.assertThat(asAdmin(HttpMethod.DELETE, "user/5678", null).getStatusCode()).as("oneself").isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(asAdmin(HttpMethod.DELETE, "user/" + OTHER_ADMIN_ID, null).getStatusCode()).as("another administrator").isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(asAdmin(HttpMethod.DELETE, "user/unknown", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.DELETE, "user/" + GHOST_ID, createHeadersWithToken(UserRole.ROLE_USER), null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "user/" + GHOST_ID, createHeadersWithToken(null), null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        Assertions.assertThat(userRow(GHOST_ID).get("deleted_at")).isNull();
        Assertions.assertThat(userRow(OTHER_ADMIN_ID).get("deleted_at")).isNull();
    }

    @Test
    void testAUserWithParticipantCanBeDeletedAndTheParticipantStays() {
        Assertions.assertThat(asAdmin(HttpMethod.DELETE, "user/" + MEMBER_ID, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(count("SELECT COUNT(*) FROM participant WHERE id = ?", MEMBER_PARTICIPANT_ID)).isEqualTo(1);
    }

    // ---- the daily job ---------------------------------------------------------------------------------------------

    @Test
    void testTheDailyJobDeletesUsersWithoutParticipantExceptAdministrators() {
        // keep the shared test user, it has no participant otherwise
        insertParticipant("8004", "Tim", "Test", "test@test.com", "AVAILABLE");
        jdbcTemplate.update("UPDATE tenant_membership SET display_name = 'Alter Name' WHERE user_id = ?", MEMBER_ID);

        userCleanupJob.deleteUsersWithoutParticipant();

        Assertions.assertThat(userRow(GHOST_ID).get("deleted_at")).as("no participant").isNotNull();
        Assertions.assertThat(userRow(MEMBER_ID).get("deleted_at")).isNull();
        Assertions.assertThat(userRow(MEMBER_ID).get("display_name")).as("refreshed").isEqualTo("Muster, Max");
        Assertions.assertThat(userRow(INACTIVE_ID).get("deleted_at")).as("inactive participant, other case").isNull();
        Assertions.assertThat(userRow(OTHER_ADMIN_ID).get("deleted_at")).as("administrator").isNull();
        Assertions.assertThat(userRow("5678").get("deleted_at")).as("administrator").isNull();
        Assertions.assertThat(userRow("1234").get("deleted_at")).isNull();

        Assertions.assertThat(userService.deleteUsersWithoutParticipant()).as("nothing left to do").isZero();
    }

    // ---- removing participants -------------------------------------------------------------------------------------

    @Test
    void testRemovingAParticipantKeepsPlanEntriesAndRequestsWithTheName() throws Exception {
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('7001', 0, 'Flugleiter', false)");
        jdbcTemplate.update("INSERT INTO plan (id, version, name, description, date_from, date_until, published) "
                + "VALUES ('7100', 0, 'Saison', 'x', '2030-04-01', '2030-10-01', true)");
        jdbcTemplate.update("INSERT INTO plan_entry (id, version, start_time, end_time, service_id, participant_id, plan_id) "
                + "VALUES ('7200', 0, '2030-05-01 09:00:00', '2030-05-01 17:00:00', '7001', ?, '7100')", MEMBER_PARTICIPANT_ID);
        jdbcTemplate.update("INSERT INTO request (id, version, headline, description, type, status, author_user_id, author_name, created_at) "
                + "VALUES ('7300', 0, 'Bug', 'Etwas geht nicht', 'BUG', 'OPEN', ?, 'Muster, Max', CURRENT_TIMESTAMP)", MEMBER_ID);
        jdbcTemplate.update("INSERT INTO date_participant_availability (id, version, date, participant_id, plan_id) "
                + "VALUES ('7400', 0, '2030-05-01', ?, '7100')", MEMBER_PARTICIPANT_ID);

        ResponseEntity<String> removed = asAdmin(HttpMethod.DELETE, "participant/delete/" + MEMBER_PARTICIPANT_ID, null);
        Assertions.assertThat(removed.getStatusCode().is2xxSuccessful()).isTrue();

        Assertions.assertThat(count("SELECT COUNT(*) FROM participant WHERE id = ?", MEMBER_PARTICIPANT_ID)).isZero();
        Assertions.assertThat(count("SELECT COUNT(*) FROM date_participant_availability WHERE id = '7400'")).isZero();
        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT participant_id, participant_name FROM plan_entry WHERE id = '7200'"))
                .containsEntry("PARTICIPANT_ID", null).containsEntry("PARTICIPANT_NAME", "Muster, Max");
        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT author_user_id, author_name FROM request WHERE id = '7300'"))
                .as("a request belongs to the account, not to the member").containsEntry("AUTHOR_USER_ID", MEMBER_ID).containsEntry("AUTHOR_NAME", "Muster, Max");
        Assertions.assertThat(userRow(MEMBER_ID).get("display_name")).as("kept for the user's records").isEqualTo("Muster, Max");

        // the plan, its statistics and the exports still work and show the name
        JsonNode plan = json(asAdmin(HttpMethod.GET, "plan/fetch/7100", null));
        JsonNode entry = plan.get("entries").get(0);
        Assertions.assertThat(entry.get("participant").isNull()).isTrue();
        Assertions.assertThat(entry.get("participantName").asText()).isEqualTo("Muster, Max");
        JsonNode statistics = json(asAdmin(HttpMethod.GET, "statistics/schedule?planId=7100", null));
        Assertions.assertThat(statistics.get("participants").findValuesAsString("name")).contains("Muster, Max");
        ResponseEntity<String> csv = asAdmin(HttpMethod.GET, "plan/download/csv/7100/7001", null);
        Assertions.assertThat(csv.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(csv.getBody()).contains("Muster, Max");
        Assertions.assertThat(asAdmin(HttpMethod.GET, "plan/download/pdf/7100", null).getStatusCode()).isEqualTo(HttpStatus.OK);
        // the bug list is the platform's: only super administrators read entries of others (and those without author)
        Assertions.assertThat(asAdmin(HttpMethod.GET, "request/fetch/7300", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE id = '5678'");
        try {
            JsonNode request = json(asAdmin(HttpMethod.GET, "request/fetch/7300", null));
            Assertions.assertThat(request.get("authorName").asText()).isEqualTo("Muster, Max");
        } finally {
            jdbcTemplate.update("UPDATE auth_user SET super_admin = FALSE WHERE id = '5678'");
        }

        // editing the cell keeps the entry of the removed participant with its name
        Map<String, Object> kept = new HashMap<>();
        kept.put("startTime", "2030-05-01T08:00:00");
        kept.put("endTime", "2030-05-01T16:00:00");
        kept.put("service", Map.of("id", "7001"));
        kept.put("participant", null);
        kept.put("participantName", "Muster, Max");
        ResponseEntity<String> updated = asAdmin(HttpMethod.POST, "plan/updatePlanEntry/7100", List.of(kept));
        Assertions.assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT participant_name FROM plan_entry WHERE plan_id = '7100'", String.class))
                .containsExactly("Muster, Max");

        // the user lost the participant: the job deletes it, its name stays
        insertParticipant("8004", "Tim", "Test", "test@test.com", "AVAILABLE");
        userService.deleteUsersWithoutParticipant();
        Assertions.assertThat(userRow(MEMBER_ID).get("deleted_at")).isNotNull();
        Assertions.assertThat(userRow(MEMBER_ID).get("display_name")).isEqualTo("Muster, Max");
    }
}
