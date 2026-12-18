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
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import de.ct.manager.schedule.authentication.SignInAttempts;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.TestTenant;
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
                "club_event_attendee", "club_event", "club_event_voting_status", "club_event_setting", "participant", "member_status")) {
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
