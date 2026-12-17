package de.ct.manager.schedule.event;

import java.util.EnumSet;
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
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import tools.jackson.databind.JsonNode;

/** Managing events, what members see of them, and the settings of the module. */
class EventIntegrationTest extends AbstractIntegrationTest {

    private static final String MEMBER = "1234";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private Tenants tenants;
    @Autowired
    private JwtUtils jwtUtils;

    private Set<ClubModule> modulesBefore;

    @BeforeEach
    void switchOn() {
        modulesBefore = tenants.modules(TestTenant.ID);
        tenants.setModules(TestTenant.ID, EnumSet.allOf(ClubModule.class));
    }

    @AfterEach
    void cleanUp() {
        tenants.setModules(TestTenant.ID, modulesBefore);
        for (String table : List.of("club_event_attendee", "club_event", "club_event_voting_status", "club_event_setting", "participant", "member_status", "tenant_membership_permission")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
    }

    // --- helpers

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode ok(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode().is2xxSuccessful()).as(response.toString()).isTrue();
        return objectMapper.readTree(response.getBody());
    }

    private JsonNode admin(HttpMethod method, String path, Object body) {
        return ok(call(method, path, UserRole.ROLE_ADMIN, body));
    }

    private void expect(HttpStatus status, HttpMethod method, String path, UserRole role, Object body) {
        ResponseEntity<String> response = call(method, path, role, body);
        Assertions.assertThat(response.getStatusCode()).as(method + " " + path + " " + response.getBody()).isEqualTo(status);
    }

    private static Map<String, Object> event(Object... changes) {
        Map<String, Object> event = new HashMap<>(Map.of("name", " Versammlung ", "startsAt", "2027-03-05T19:00", "location", "Vereinsheim", "description", "Geheime Tagesordnung"));
        for (int i = 0; i < changes.length; i += 2) {
            event.put((String) changes[i], changes[i + 1]);
        }
        return event;
    }

    private String create(Object... changes) {
        return admin(HttpMethod.POST, "events", event(changes)).get("id").asString();
    }

    private static Map<String, Object> settings(Object... changes) {
        Map<String, Object> settings = new HashMap<>(Map.of("votingStatuses", List.of("Aktiv"), "waitingMonths", 0, "youthVote", "JOINT", "retentionDays", 90));
        for (int i = 0; i < changes.length; i += 2) {
            settings.put((String) changes[i], changes[i + 1]);
        }
        return settings;
    }

    private void member(String name, String status, String born, String since) {
        jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth, member_status, member_since) VALUES (?, 0, ?, 'Eva', ?, ?, ?, ?, ?)",
                name, TestTenant.ID, name, name + "@test.com", java.sql.Date.valueOf(born), status, since == null ? null : java.sql.Date.valueOf(since));
    }

    // --- events

    @Test
    void testAnEventGoesThroughItsStatuses() {
        JsonNode created = admin(HttpMethod.POST, "events", event());
        String path = "events/" + created.get("id").asString();
        Assertions.assertThat(created.get("status").asString()).isEqualTo("DRAFT");
        Assertions.assertThat(created.get("name").asString()).isEqualTo("Versammlung");
        Assertions.assertThat(created.get("startsAt").asString()).isEqualTo("2027-03-05T19:00:00");
        Assertions.assertThat(created.get("management").get("joinMode").asString()).isEqualTo("CODE");

        expect(HttpStatus.CONFLICT, HttpMethod.POST, path + "/start", UserRole.ROLE_ADMIN, null);
        expect(HttpStatus.CONFLICT, HttpMethod.POST, path + "/end", UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(admin(HttpMethod.POST, path + "/publish", null).get("status").asString()).isEqualTo("PLANNED");
        expect(HttpStatus.CONFLICT, HttpMethod.POST, path + "/publish", UserRole.ROLE_ADMIN, null);

        JsonNode running = admin(HttpMethod.POST, path + "/start", null);
        Assertions.assertThat(running.get("status").asString()).isEqualTo("RUNNING");
        Assertions.assertThat(running.get("management").get("startedAt").isNull()).isFalse();
        expect(HttpStatus.CONFLICT, HttpMethod.DELETE, path, UserRole.ROLE_ADMIN, null);
        JsonNode changed = admin(HttpMethod.PUT, path, event("version", running.get("management").get("version").asInt(), "proceedings", "Ruhig"));
        Assertions.assertThat(changed.get("management").get("proceedings").asString()).isEqualTo("Ruhig");

        JsonNode ended = admin(HttpMethod.POST, path + "/end", null);
        Assertions.assertThat(ended.get("status").asString()).isEqualTo("ENDED");
        Assertions.assertThat(ended.get("management").get("endedAt").isNull()).isFalse();
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, event("version", ended.get("management").get("version").asInt()));
        expect(HttpStatus.CONFLICT, HttpMethod.POST, path + "/start", UserRole.ROLE_ADMIN, null);

        expect(HttpStatus.NO_CONTENT, HttpMethod.DELETE, path, UserRole.ROLE_ADMIN, null);
        expect(HttpStatus.NOT_FOUND, HttpMethod.GET, path, UserRole.ROLE_ADMIN, null);
    }

    @Test
    void testInvalidEventsAreRefused() {
        for (Object[] change : new Object[][] { { "name", " " }, { "name", "x".repeat(151) }, { "startsAt", null }, { "endsAt", "2027-03-05T19:00" }, { "quorumType", "COUNT" },
                { "quorumValue", 5 }, { "joinMode", "PUBLIC" } }) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events", UserRole.ROLE_ADMIN, event(change));
        }
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events", UserRole.ROLE_ADMIN, event("quorumType", "PERCENT", "quorumValue", 101));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event", Integer.class)).isZero();
    }

    @Test
    void testAnOutdatedVersionIsRefused() {
        String path = "events/" + create();
        admin(HttpMethod.PUT, path, event("version", 0, "name", "Neu"));
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, event("version", 0, "name", "Alt"));
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, event("name", "Alt"));
        Assertions.assertThat(admin(HttpMethod.GET, path, null).get("name").asString()).isEqualTo("Neu");
    }

    // --- rights

    @Test
    void testMembersSeeOnlyNameTimeAndPlaceOfPublishedEvents() {
        String draft = create("name", "Entwurf");
        String planned = create();
        admin(HttpMethod.POST, "events/" + planned + "/publish", null);

        JsonNode list = ok(call(HttpMethod.GET, "events", UserRole.ROLE_USER, null));
        Assertions.assertThat(list.toString()).isEqualTo("[{\"id\":\"" + planned
                + "\",\"name\":\"Versammlung\",\"startsAt\":\"2027-03-05T19:00:00\",\"endsAt\":null,\"location\":\"Vereinsheim\",\"status\":\"PLANNED\"}]");
        Assertions.assertThat(admin(HttpMethod.GET, "events", null)).hasSize(2);

        JsonNode detail = ok(call(HttpMethod.GET, "events/" + planned, UserRole.ROLE_USER, null));
        Assertions.assertThat(detail.get("management").isNull()).isTrue();
        Assertions.assertThat(detail.toString()).doesNotContain("Geheime");
        // a draft answers like an unknown event
        ResponseEntity<String> hidden = call(HttpMethod.GET, "events/" + draft, UserRole.ROLE_USER, null);
        Assertions.assertThat(hidden.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(hidden.getBody()).isEqualTo(call(HttpMethod.GET, "events/unknown", UserRole.ROLE_USER, null).getBody());
    }

    @Test
    void testOnlyEventAdministratorsManage() {
        String path = "events/" + create();
        Object[][] calls = { { HttpMethod.POST, "events", event() }, { HttpMethod.PUT, path, event("version", 0) }, { HttpMethod.POST, path + "/publish", null },
                { HttpMethod.POST, path + "/start", null }, { HttpMethod.POST, path + "/end", null }, { HttpMethod.DELETE, path, null }, { HttpMethod.GET, "events/settings", null },
                { HttpMethod.PUT, "events/settings", settings() } };
        for (Object[] call : calls) {
            expect(HttpStatus.FORBIDDEN, (HttpMethod) call[0], (String) call[1], UserRole.ROLE_USER, call[2]);
        }
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, 'PERMISSION_EVENT_MANAGE')", MEMBER);
        expect(HttpStatus.OK, HttpMethod.PUT, "events/settings", UserRole.ROLE_USER, settings());
        for (String action : List.of("publish", "start", "end")) {
            expect(HttpStatus.OK, HttpMethod.POST, path + "/" + action, UserRole.ROLE_USER, null);
        }
        expect(HttpStatus.NO_CONTENT, HttpMethod.DELETE, path, UserRole.ROLE_USER, null);
    }

    @Test
    void testKioskSessionsDoNotGetHere() {
        HttpHeaders kiosk = new HttpHeaders();
        kiosk.setBearerAuth(jwtUtils.generateKioskToken(new UserDetailsImpl(MEMBER, "test@test.com", "", List.of())));
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("events"), HttpMethod.GET, new HttpEntity<>(kiosk), String.class).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    // --- settings

    @Test
    void testTheDefaultsOfTheSettings() {
        JsonNode defaults = admin(HttpMethod.GET, "events/settings", null);
        Assertions.assertThat(defaults.get("retentionDays").asInt()).isEqualTo(90);
        Assertions.assertThat(defaults.get("waitingMonths").asInt()).isZero();
        Assertions.assertThat(defaults.get("youthAge").isNull()).isTrue();
        Assertions.assertThat(defaults.get("votes").asInt()).isZero();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_setting", Integer.class)).as("reading stores nothing").isZero();

        JsonNode management = admin(HttpMethod.GET, "events/" + create(), null).get("management");
        Assertions.assertThat(management.get("noVotingStatus").asBoolean()).isTrue();
        Assertions.assertThat(management.get("noPrivacyUrl").asBoolean()).isTrue();
        Assertions.assertThat(management.get("quorum").isNull()).isTrue();
    }

    @Test
    void testTheSettingsDecideAboutTheQuorum() {
        member("Alt", "Aktiv", "1970-01-01", "2000-01-01");
        member("Neu", "aktiv", "1980-01-01", "2026-12-01");
        member("Ohne", "Aktiv", "1980-01-01", null);
        member("Jung", "Aktiv", "2015-01-01", null);
        member("Foerdernd", "Fördernd", "1980-01-01", "2000-01-01");

        JsonNode saved = admin(HttpMethod.PUT, "events/settings", settings("votingStatuses", List.of("AKTIV", " Aktiv ", "Ehrenmitglied"), "waitingMonths", 3, "youthAge", 18,
                "retentionDays", null, "privacyUrl", "www.verein.de/datenschutz"));
        Assertions.assertThat(saved.get("privacyUrl").asString()).isEqualTo("https://www.verein.de/datenschutz");
        Assertions.assertThat(saved.get("retentionDays").isNull()).isTrue();
        Assertions.assertThat(saved.get("withoutEntryDate").toString()).isEqualTo("[\"Ohne, Eva\"]");
        Map<String, Boolean> voting = new HashMap<>();
        saved.get("statuses").forEach(status -> voting.put(status.get("name").asString().toLowerCase(), status.get("voting").asBoolean()));
        Assertions.assertThat(voting).containsOnly(Map.entry("aktiv", true), Map.entry("fördernd", false), Map.entry("ehrenmitglied", true));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_voting_status", Integer.class)).isEqualTo(2);

        // in March the new member has waited long enough; the youth is one vote
        JsonNode march = admin(HttpMethod.POST, "events", event("startsAt", "2027-03-01T19:00", "quorumType", "PERCENT", "quorumValue", 50)).get("management");
        Assertions.assertThat(march.get("votes").asInt()).isEqualTo(3);
        Assertions.assertThat(march.get("quorum").asInt()).isEqualTo(2);
        Assertions.assertThat(march.get("noVotingStatus").asBoolean()).isFalse();
        JsonNode february = admin(HttpMethod.POST, "events", event("startsAt", "2027-02-28T19:00", "quorumType", "PERCENT", "quorumValue", 50)).get("management");
        Assertions.assertThat(february.get("votes").asInt()).isEqualTo(2);

        // saved again: one row, nothing left of the former statuses
        admin(HttpMethod.PUT, "events/settings", settings("votingStatuses", List.of()));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_voting_status", Integer.class)).isZero();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_setting", Integer.class)).isEqualTo(1);
    }

    @Test
    void testInvalidSettingsAreRefused() {
        for (Object[] change : new Object[][] { { "waitingMonths", 121 }, { "waitingMonths", null }, { "youthAge", 0 }, { "youthVote", null }, { "retentionDays", 0 },
                { "votingStatuses", List.of(" ") }, { "votingStatuses", null }, { "privacyUrl", "javascript:alert(1)" } }) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, "events/settings", UserRole.ROLE_ADMIN, settings(change));
        }
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_setting", Integer.class)).isZero();
    }
}
