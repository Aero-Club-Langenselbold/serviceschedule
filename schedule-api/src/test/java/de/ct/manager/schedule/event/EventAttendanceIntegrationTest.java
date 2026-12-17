package de.ct.manager.schedule.event;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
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
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.ClubClock;
import tools.jackson.databind.JsonNode;

/** Joining an event, being entered, leaving, the right to vote, the youth and the live signals. */
@Timeout(120)
class EventAttendanceIntegrationTest extends AbstractIntegrationTest {

    private static final String USER = "test@test.com";
    private static final String ADMIN = "admin@test.de";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private Tenants tenants;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private ClubClock clock;
    @Autowired
    private AttendanceService attendance;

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
        for (String table : List.of("club_event_attendee", "club_event", "club_event_voting_status", "club_event_setting", "participant", "member_status")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
    }

    // --- helpers

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private JsonNode ok(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode().is2xxSuccessful()).as(response.toString()).isTrue();
        return objectMapper.readTree(response.getBody());
    }

    private JsonNode admin(HttpMethod method, String path, Object body) {
        return ok(call(method, path, createHeadersWithToken(UserRole.ROLE_ADMIN), body));
    }

    private JsonNode user(HttpMethod method, String path, Object body) {
        return ok(call(method, path, createHeadersWithToken(UserRole.ROLE_USER), body));
    }

    private void expect(HttpStatus status, HttpMethod method, String path, UserRole role, Object body) {
        ResponseEntity<String> response = call(method, path, createHeadersWithToken(role), body);
        Assertions.assertThat(response.getStatusCode()).as(method + " " + path + " " + response.getBody()).isEqualTo(status);
    }

    private void settings(Object... changes) {
        Map<String, Object> settings = new HashMap<>(Map.of("votingStatuses", List.of("Aktiv"), "waitingMonths", 0, "youthVote", "JOINT", "retentionDays", 90));
        for (int i = 0; i < changes.length; i += 2) {
            settings.put((String) changes[i], changes[i + 1]);
        }
        admin(HttpMethod.PUT, "events/settings", settings);
    }

    private String member(String name, String email, LocalDate born, LocalDate since) {
        jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth, member_status, member_since) VALUES (?, 0, ?, 'Eva', ?, ?, ?, 'Aktiv', ?)",
                name, TestTenant.ID, name, email, born, since);
        return name;
    }

    private String member(String name, String email) {
        return member(name, email, LocalDate.of(1980, 1, 1), LocalDate.of(2000, 1, 1));
    }

    private String event(String joinMode, String... steps) {
        String id = admin(HttpMethod.POST, "events", Map.of("name", "Versammlung", "startsAt", clock.today() + "T19:00", "joinMode", joinMode, "description", "Tagesordnung",
                "quorumType", "PERCENT", "quorumValue", 50)).get("id").asString();
        for (String step : steps) {
            admin(HttpMethod.POST, "events/" + id + "/" + step, null);
        }
        return id;
    }

    private String running(String joinMode) {
        return event(joinMode, "publish", "start");
    }

    private String code(String id) {
        return admin(HttpMethod.GET, "events/" + id, null).get("management").get("joinCode").asString();
    }

    private int attendees() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_attendee", Integer.class);
    }

    // --- joining

    @Test
    void testJoiningWithTheCode() {
        member("Ute", "Test@test.com"); // another spelling of the address
        String id = running("CODE");
        String code = code(id);
        Assertions.assertThat(code).matches("[A-HJKMNP-Z2-9]{8}");
        Assertions.assertThat(user(HttpMethod.GET, "events/" + id, null).get("participation").isNull()).isTrue();

        JsonNode joined = user(HttpMethod.POST, "events/join", Map.of("code", " " + code.substring(0, 4).toLowerCase() + "-" + code.substring(4)));
        Assertions.assertThat(joined.get("id").asString()).isEqualTo(id);
        Assertions.assertThat(joined.get("management").isNull()).as("the code stays with the administrators").isTrue();
        JsonNode participation = joined.get("participation");
        Assertions.assertThat(participation.get("description").asString()).isEqualTo("Tagesordnung");
        Assertions.assertThat(participation.get("present").asInt()).isEqualTo(1);
        Assertions.assertThat(participation.get("votingReason").asString()).isEqualTo("ELIGIBLE");

        settings("privacyUrl", "https://verein.de/datenschutz");
        Assertions.assertThat(user(HttpMethod.GET, "events/join", null).toString()).isEqualTo("{\"privacyUrl\":\"https://verein.de/datenschutz\"}");
        // a second tap changes nothing
        user(HttpMethod.POST, "events/join", Map.of("code", code));
        Assertions.assertThat(attendees()).isEqualTo(1);
        JsonNode list = admin(HttpMethod.GET, "events/" + id + "/attendees", null);
        Assertions.assertThat(list.get("attendees").get(0).get("name").asString()).isEqualTo("Ute, Eva");
        Assertions.assertThat(list.get("attendees").get(0).get("selfJoined").asBoolean()).isTrue();
        Assertions.assertThat(list.get("presentVotes").asInt()).isEqualTo(1);
        Assertions.assertThat(list.get("quorum").asInt()).isEqualTo(1);
        // the attendance list is not for participants
        expect(HttpStatus.FORBIDDEN, HttpMethod.GET, "events/" + id + "/attendees", UserRole.ROLE_USER, null);
        expect(HttpStatus.FORBIDDEN, HttpMethod.GET, "events/" + id + "/candidates", UserRole.ROLE_USER, null);

        // without the list as a way in the code is needed
        expect(HttpStatus.FORBIDDEN, HttpMethod.POST, "events/" + id + "/join", UserRole.ROLE_USER, null);
        // a new code makes the former one useless, who joined stays
        String renewed = admin(HttpMethod.POST, "events/" + id + "/code", null).get("management").get("joinCode").asString();
        Assertions.assertThat(renewed).isNotEqualTo(code);
        expect(HttpStatus.NOT_FOUND, HttpMethod.POST, "events/join", UserRole.ROLE_USER, Map.of("code", code));
        Assertions.assertThat(attendees()).isEqualTo(1);
    }

    @Test
    void testJoiningOnlyWhileTheEventIsRunning() {
        member("Ute", USER);
        String id = event("LIST", "publish");
        String code = code(id);
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/join", UserRole.ROLE_USER, Map.of("code", code));
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/join", UserRole.ROLE_USER, null);
        expect(HttpStatus.NOT_FOUND, HttpMethod.POST, "events/" + event("LIST") + "/join", UserRole.ROLE_USER, null);

        admin(HttpMethod.POST, "events/" + id + "/start", null);
        Assertions.assertThat(user(HttpMethod.GET, "events/" + id, null).get("joinFromList").asBoolean()).isTrue();
        Assertions.assertThat(user(HttpMethod.POST, "events/" + id + "/join", null).get("participation").isNull()).isFalse();

        Assertions.assertThat(admin(HttpMethod.POST, "events/" + id + "/end", null).get("management").get("joinCode").isNull()).isTrue();
        expect(HttpStatus.NOT_FOUND, HttpMethod.POST, "events/join", UserRole.ROLE_USER, Map.of("code", code));
        for (String action : List.of("join", "leave")) {
            expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/" + action, UserRole.ROLE_USER, null);
        }
        for (String action : List.of("code", "attendees/recheck")) {
            expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/" + action, UserRole.ROLE_ADMIN, null);
        }
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, "events/" + id + "/youth-representative", UserRole.ROLE_ADMIN, Map.of());
        // participants still see what belongs to the meeting
        Assertions.assertThat(user(HttpMethod.GET, "events/" + id, null).get("participation").get("description").asString()).isEqualTo("Tagesordnung");
        // and it can be deleted with its attendance
        expect(HttpStatus.NO_CONTENT, HttpMethod.DELETE, "events/" + id, UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(attendees()).isZero();
    }

    @Test
    void testNobodyJoinsForSomebodyElse() {
        member("Ute", USER);
        String id = running("LIST");
        UserDetailsImpl user = new UserDetailsImpl("1234", USER, "", List.of());
        HttpHeaders impersonating = new HttpHeaders();
        impersonating.setBearerAuth(jwtUtils.generateImpersonationToken(user, ADMIN, LoginMethod.LOCAL));
        ok(call(HttpMethod.GET, "events/" + id, impersonating, null));
        for (String path : List.of("events/" + id + "/join", "events/" + id + "/leave")) {
            Assertions.assertThat(call(HttpMethod.POST, path, impersonating, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
        Assertions.assertThat(call(HttpMethod.POST, "events/join", impersonating, Map.of("code", code(id))).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        // an account that is no member manages, but does not take part
        expect(HttpStatus.FORBIDDEN, HttpMethod.POST, "events/" + id + "/join", UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(attendees()).isZero();
    }

    @Test
    void testTooManyWrongCodesLock() {
        member("Ute", USER);
        String code = code(running("CODE"));
        for (int i = 0; i < 20; i++) {
            expect(HttpStatus.NOT_FOUND, HttpMethod.POST, "events/join", UserRole.ROLE_USER, Map.of("code", "WRONG"));
        }
        expect(HttpStatus.TOO_MANY_REQUESTS, HttpMethod.POST, "events/join", UserRole.ROLE_USER, Map.of("code", code));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events/join", UserRole.ROLE_USER, Map.of("code", " "));
    }

    @Test
    void testJoiningAtTheSameMoment() throws Exception {
        member("Ute", USER);
        member("Olaf", ADMIN);
        String id = running("LIST");
        int version = admin(HttpMethod.GET, "events/" + id, null).get("management").get("version").asInt();
        List<Callable<HttpStatus>> joins = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            // the token carries the club of this thread
            HttpHeaders headers = createHeadersWithToken(i % 2 == 0 ? UserRole.ROLE_USER : UserRole.ROLE_ADMIN);
            joins.add(() -> HttpStatus.valueOf(call(HttpMethod.POST, "events/" + id + "/join", headers, null).getStatusCode().value()));
        }
        try (var executor = Executors.newFixedThreadPool(8)) {
            for (Future<HttpStatus> join : executor.invokeAll(joins)) {
                Assertions.assertThat(join.get()).isEqualTo(HttpStatus.OK);
            }
        }
        Assertions.assertThat(attendees()).isEqualTo(2);
        // whoever edits the event meanwhile gets no conflict
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id, null).get("management").get("version").asInt()).isEqualTo(version);
    }

    // --- right to vote

    @Test
    void testTheWaitingPeriodEndsOnTheDay() {
        settings("waitingMonths", 6);
        // joined the club so that the six months are over today, and one day later
        member("Heute", "a@test.com", LocalDate.of(1980, 1, 1), clock.today().minusMonths(6));
        LocalDate tooLate = clock.today().minusMonths(6);
        while (!tooLate.plusMonths(6).isAfter(clock.today())) {
            tooLate = tooLate.plusDays(1); // at the end of a month several days end on the same one
        }
        member("Morgen", USER, LocalDate.of(1980, 1, 1), tooLate);
        String id = running("LIST");
        JsonNode participation = user(HttpMethod.POST, "events/" + id + "/join", null).get("participation");
        Assertions.assertThat(participation.get("votingReason").asString()).isEqualTo("WAITING");
        Assertions.assertThat(LocalDate.parse(participation.get("eligibleFrom").asString())).isAfter(clock.today());
        JsonNode list = admin(HttpMethod.POST, "events/" + id + "/attendees", Map.of("participantId", "Heute"));
        Assertions.assertThat(list.get("attendees").get(0).get("votingReason").asString()).isEqualTo("ELIGIBLE");
        Assertions.assertThat(list.get("present").asInt()).isEqualTo(2);
        Assertions.assertThat(list.get("presentVotes").asInt()).isEqualTo(1);

        // a correction of the member list only counts after checking again
        jdbcTemplate.update("UPDATE participant SET member_since = '2000-01-01' WHERE id = 'Morgen'");
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id + "/attendees", null).get("presentVotes").asInt()).isEqualTo(1);
        Assertions.assertThat(admin(HttpMethod.POST, "events/" + id + "/attendees/recheck", null).get("presentVotes").asInt()).isEqualTo(2);
        Assertions.assertThat(user(HttpMethod.GET, "events/" + id, null).get("participation").get("eligibleFrom").isNull()).isTrue();
    }

    @Test
    void testTheCommonVoteOfTheYouth() {
        settings("youthAge", 18);
        LocalDate born = clock.today().minusYears(12);
        member("Jung", USER, born, null);
        member("Leiter", "leiter@test.com");
        String id = running("LIST");
        String path = "events/" + id + "/youth-representative";
        JsonNode alone = user(HttpMethod.POST, "events/" + id + "/join", null).get("participation");
        Assertions.assertThat(alone.get("votingReason").asString()).isEqualTo("YOUTH");
        Assertions.assertThat(alone.get("youthVote").asString()).isEqualTo("JOINT");
        Assertions.assertThat(alone.get("youthRepresentative").isNull()).isTrue();

        // a grown-up with a vote of their own, counted once they are there
        JsonNode chosen = admin(HttpMethod.PUT, path, Map.of("participantId", "Leiter"));
        Assertions.assertThat(chosen.get("votes").asInt()).isEqualTo(2);
        Assertions.assertThat(chosen.get("presentVotes").asInt()).isZero();
        Assertions.assertThat(chosen.get("youthRepresentative").get("present").asBoolean()).isFalse();
        Assertions.assertThat(user(HttpMethod.GET, "events/" + id, null).get("participation").get("youthRepresentative").asString()).isEqualTo("Leiter, Eva");
        Assertions.assertThat(admin(HttpMethod.POST, "events/" + id + "/attendees", Map.of("participantId", "Leiter")).get("presentVotes").asInt()).isEqualTo(2);

        // one of the youth only casts the common one
        JsonNode changed = admin(HttpMethod.PUT, path, Map.of("participantId", "Jung"));
        Assertions.assertThat(changed.get("presentVotes").asInt()).isEqualTo(2);
        Assertions.assertThat(changed.get("attendees").get(0).get("representsYouth").asBoolean()).isTrue();
        Assertions.assertThat(user(HttpMethod.GET, "events/" + id, null).get("participation").get("representsYouth").asBoolean()).isTrue();

        expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, Map.of("participantId", "unknown"));
        settings("youthAge", 18, "youthVote", "NONE");
        expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, Map.of("participantId", "Leiter"));
        Assertions.assertThat(admin(HttpMethod.PUT, path, Map.of()).get("youthRepresentative").isNull()).isTrue();
    }

    // --- entered by the administrator, leaving

    @Test
    void testEnteringAndLeaving() {
        member("Ute", USER);
        member("Olaf", ADMIN);
        String planned = event("CODE", "publish");
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + planned + "/attendees", UserRole.ROLE_ADMIN, Map.of("participantId", "Ute"));
        String id = running("CODE");
        String path = "events/" + id + "/attendees";
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, path, UserRole.ROLE_ADMIN, Map.of("participantId", "unknown"));
        expect(HttpStatus.FORBIDDEN, HttpMethod.POST, path, UserRole.ROLE_USER, Map.of("participantId", "Ute"));
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/leave", UserRole.ROLE_USER, null);

        JsonNode entered = admin(HttpMethod.POST, path, Map.of("participantId", "Ute")).get("attendees").get(0);
        Assertions.assertThat(entered.get("selfJoined").asBoolean()).isFalse();
        Assertions.assertThat(entered.get("addedBy").asString()).isEqualTo("Olaf, Eva");
        JsonNode candidates = admin(HttpMethod.GET, "events/" + id + "/candidates?search=eva ut", null);
        Assertions.assertThat(candidates.toString()).isEqualTo("[{\"id\":\"Ute\",\"name\":\"Ute, Eva\",\"memberStatus\":\"Aktiv\",\"present\":true}]");
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id + "/candidates", null)).hasSize(2);

        // with their own device after all
        user(HttpMethod.POST, "events/join", Map.of("code", code(id)));
        Assertions.assertThat(admin(HttpMethod.GET, path, null).get("attendees").get(0).get("selfJoined").asBoolean()).isTrue();

        JsonNode left = user(HttpMethod.POST, "events/" + id + "/leave", null).get("participation");
        Assertions.assertThat(left.get("leftAt").isNull()).isFalse();
        Assertions.assertThat(left.get("present").asInt()).isZero();
        JsonNode after = admin(HttpMethod.GET, path, null);
        Assertions.assertThat(after.get("attendees")).hasSize(1);
        Assertions.assertThat(after.get("presentVotes").asInt()).isZero();

        String attendee = path + "/" + entered.get("id").asString() + "/left";
        Assertions.assertThat(admin(HttpMethod.PUT, attendee, Map.of("left", false)).get("present").asInt()).isEqualTo(1);
        Assertions.assertThat(admin(HttpMethod.PUT, attendee, Map.of("left", true)).get("present").asInt()).isZero();
        expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, attendee, UserRole.ROLE_ADMIN, Map.of());
        expect(HttpStatus.NOT_FOUND, HttpMethod.PUT, path + "/unknown/left", UserRole.ROLE_ADMIN, Map.of("left", true));
        // an attendee of another event
        expect(HttpStatus.NOT_FOUND, HttpMethod.PUT, "events/" + planned + "/attendees/" + entered.get("id").asString() + "/left", UserRole.ROLE_ADMIN, Map.of("left", true));

        // entered anew they vote outside of the application
        Assertions.assertThat(admin(HttpMethod.POST, path, Map.of("participantId", "Ute")).get("attendees").get(0).get("selfJoined").asBoolean()).isFalse();
        Assertions.assertThat(attendees()).isEqualTo(1);
    }

    @Test
    void testADeletedMemberStaysOnTheList() {
        settings("youthAge", 18);
        member("Ute", USER);
        String id = running("LIST");
        user(HttpMethod.POST, "events/" + id + "/join", null);
        admin(HttpMethod.PUT, "events/" + id + "/youth-representative", Map.of("participantId", "Ute"));
        Assertions.assertThat(call(HttpMethod.DELETE, "participant/delete/Ute", createHeadersWithToken(UserRole.ROLE_ADMIN), null).getStatusCode().is2xxSuccessful()).isTrue();
        JsonNode list = admin(HttpMethod.POST, "events/" + id + "/attendees/recheck", null);
        Assertions.assertThat(list.get("attendees").get(0).get("name").asString()).isEqualTo("Ute, Eva");
        Assertions.assertThat(list.get("presentVotes").asInt()).isEqualTo(1);
        Assertions.assertThat(list.get("youthRepresentative").isNull()).isTrue();
    }

    // --- live

    private BufferedReader stream(String id, UserRole role) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(createURLWithPort("events/" + id + "/stream")))
                .header(HttpHeaders.AUTHORIZATION, createHeadersWithToken(role).getFirst(HttpHeaders.AUTHORIZATION)).build();
        HttpResponse<InputStream> response = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build().send(request, HttpResponse.BodyHandlers.ofInputStream());
        Assertions.assertThat(response.statusCode()).isEqualTo(200);
        BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8));
        Assertions.assertThat(next(reader)).isEqualTo("connected:");
        return reader;
    }

    private static String next(BufferedReader reader) throws Exception {
        String name = null;
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            if (line.startsWith("event:")) {
                name = line.substring("event:".length()).strip();
            } else if (line.startsWith("data:")) {
                return name + ":" + line.substring("data:".length()).strip();
            }
        }
        return null;
    }

    @Test
    void testTheSignals() throws Exception {
        member("Ute", USER);
        member("Max", "max@test.com");
        String draft = event("LIST");
        expect(HttpStatus.NOT_FOUND, HttpMethod.GET, "events/" + draft + "/stream", UserRole.ROLE_USER, null);
        String id = event("LIST", "publish");
        try (BufferedReader outside = stream(id, UserRole.ROLE_USER); BufferedReader manager = stream(id, UserRole.ROLE_ADMIN)) {
            admin(HttpMethod.POST, "events/" + id + "/start", null);
            Assertions.assertThat(next(outside)).isEqualTo("event:");
            Assertions.assertThat(next(manager)).isEqualTo("event:");
            user(HttpMethod.POST, "events/" + id + "/join", null);
            Assertions.assertThat(next(manager)).isEqualTo("attendance:1");
            try (BufferedReader inside = stream(id, UserRole.ROLE_USER)) {
                admin(HttpMethod.POST, "events/" + id + "/attendees", Map.of("participantId", "Max"));
                Assertions.assertThat(next(inside)).isEqualTo("attendance:2");
                admin(HttpMethod.POST, "events/" + id + "/end", null);
                Assertions.assertThat(next(inside)).isEqualTo("event:");
            }
            // how many are there is nothing for other members
            Assertions.assertThat(next(outside)).isEqualTo("event:");
        }
    }
}
