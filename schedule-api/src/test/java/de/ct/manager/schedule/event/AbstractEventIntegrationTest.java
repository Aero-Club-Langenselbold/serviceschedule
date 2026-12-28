package de.ct.manager.schedule.event;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import de.ct.manager.schedule.authentication.SignInAttempts;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.ClubClock;
import tools.jackson.databind.JsonNode;

/** Events with members, attendance and polls over HTTP. */
abstract class AbstractEventIntegrationTest extends AbstractIntegrationTest {

    protected static final String USER = "test@test.com";
    protected static final String ADMIN = "admin@test.de";

    @Autowired
    protected JdbcTemplate jdbcTemplate;
    @Autowired
    protected Tenants tenants;
    @Autowired
    protected JwtUtils jwtUtils;
    @Autowired
    protected ClubClock clock;
    @Autowired
    protected AttendanceService attendance;

    private Set<ClubModule> modulesBefore;

    @BeforeEach
    void switchOn() {
        modulesBefore = tenants.modules(TestTenant.ID);
        tenants.setModules(TestTenant.ID, EnumSet.allOf(ClubModule.class));
        settings();
    }

    @AfterEach
    void cleanUp() {
        ((SignInAttempts) ReflectionTestUtils.getField(attendance, "wrongCodes")).clearAll();
        tenants.setModules(TestTenant.ID, modulesBefore);
        for (String table : List.of("user_achievement", "club_event_ballot", "club_event_poll_participation", "club_event_public_vote", "club_event_poll_exclusion", "club_event_poll_option", "club_event_poll",
                "club_event_motion_file", "club_event_motion_mover", "club_event_motion",
                "club_event_attendee", "user_notification", "club_event_registration", "club_event_organizer", "maintenance_task_prerequisite", "maintenance_task_assignee", "maintenance_task_document", "maintenance_task_checklist_item", "maintenance_task_note", "maintenance_task_history", "maintenance_task",
                "maintenance_template_prerequisite", "maintenance_template_event_type", "maintenance_template_document", "maintenance_template_checklist_item", "maintenance_template", "maintenance_task_category",
                "club_event", "club_event_type", "club_event_voting_status", "club_event_setting", "participant", "member_status")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
    }

    // --- helpers

    protected ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    protected JsonNode ok(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode().is2xxSuccessful()).as(response.toString()).isTrue();
        return objectMapper.readTree(response.getBody());
    }

    protected JsonNode admin(HttpMethod method, String path, Object body) {
        return ok(call(method, path, createHeadersWithToken(UserRole.ROLE_ADMIN), body));
    }

    protected JsonNode user(HttpMethod method, String path, Object body) {
        return ok(call(method, path, createHeadersWithToken(UserRole.ROLE_USER), body));
    }

    protected void expect(HttpStatus status, HttpMethod method, String path, UserRole role, Object body) {
        ResponseEntity<String> response = call(method, path, createHeadersWithToken(role), body);
        Assertions.assertThat(response.getStatusCode()).as(method + " " + path + " " + response.getBody()).isEqualTo(status);
    }

    protected void settings(Object... changes) {
        Map<String, Object> settings = new HashMap<>(Map.of("votingStatuses", List.of("Aktiv"), "waitingMonths", 0, "youthVote", "JOINT", "retentionDays", 90));
        for (int i = 0; i < changes.length; i += 2) {
            settings.put((String) changes[i], changes[i + 1]);
        }
        admin(HttpMethod.PUT, "events/settings", settings);
    }

    /** A member with an account of their own, both with this id. */
    protected String account(String id, boolean pending) {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", "n-" + id, id + "@test.com");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, pending) VALUES (?, 0, ?, ?, ?)", "n-" + id, TestTenant.ID, "n-" + id, pending);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_USER')", "n-" + id);
        return member(id, id + "@test.com");
    }

    protected void forgetAccounts() {
        for (String sql : List.of("DELETE FROM user_notification", "DELETE FROM club_event_organizer", "DELETE FROM maintenance_task_assignee", "DELETE FROM maintenance_task_history", "DELETE FROM maintenance_task_note", "DELETE FROM tenant_membership_permission", "DELETE FROM tenant_membership_role WHERE membership_id LIKE 'n-%'",
                "DELETE FROM tenant_membership WHERE id LIKE 'n-%'", "DELETE FROM auth_user WHERE id LIKE 'n-%'")) {
            jdbcTemplate.update(sql);
        }
    }

    /** The session of {@link #account}. */
    protected HttpHeaders as(String id) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(jwtUtils.generateJwtToken(new UserDetailsImpl("n-" + id, id + "@test.com", "", List.of())));
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    protected JsonNode as(String id, HttpMethod method, String path, Object body) {
        return ok(call(method, path, as(id), body));
    }

    protected void expectAs(String id, HttpStatus status, HttpMethod method, String path, Object body) {
        ResponseEntity<String> response = call(method, path, as(id), body);
        Assertions.assertThat(response.getStatusCode()).as(id + " " + method + " " + path + " " + response.getBody()).isEqualTo(status);
    }

    protected static Map<String, Object> map(Object... entries) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put((String) entries[i], entries[i + 1]);
        }
        return map;
    }

    /** An activity in ten days that everybody can register for. */
    protected String activity(Object... changes) {
        Map<String, Object> request = map("kind", "ACTIVITY", "name", "Fliegerlager", "startsAt", clock.today().plusDays(10) + "T10:00", "description", "Zelte mitbringen", "selfRegistration", true);
        request.putAll(map(changes));
        return admin(HttpMethod.POST, "events", request).get("id").asString();
    }

    protected String member(String name, String email, LocalDate born, LocalDate since) {
        jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth, member_status, member_since) VALUES (?, 0, ?, 'Eva', ?, ?, ?, 'Aktiv', ?)",
                name, TestTenant.ID, name, email, born, since);
        return name;
    }

    protected String member(String name, String email) {
        return member(name, email, LocalDate.of(1980, 1, 1), LocalDate.of(2000, 1, 1));
    }

    protected String event(String joinMode, String... steps) {
        String id = admin(HttpMethod.POST, "events", Map.of("name", "Versammlung", "startsAt", clock.today() + "T19:00", "joinMode", joinMode, "description", "Tagesordnung",
                "quorumType", "PERCENT", "quorumValue", 50)).get("id").asString();
        for (String step : steps) {
            admin(HttpMethod.POST, "events/" + id + "/" + step, null);
        }
        return id;
    }

    protected String running(String joinMode) {
        return event(joinMode, "start");
    }

    protected String code(String id) {
        return admin(HttpMethod.GET, "events/" + id, null).get("management").get("joinCode").asString();
    }

    protected int attendees() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_attendee", Integer.class);
    }
}
