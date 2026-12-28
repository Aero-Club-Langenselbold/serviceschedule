package de.ct.manager.schedule.flightops;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.ClubClock;

/**
 * The flight operations of a day: test@test.com and other@test.com are flight directors (service "Betriebsleiter"),
 * admin@test.de an administrator (operations administrator through the hierarchy); events are only added.
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class FlightOpsIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ClubClock clock;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('9999', 0, 'other@test.com', 'x')");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES ('9999', 0, '9999')");
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('fo-bl', 0, 'Betriebsleiter', false)");
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES "
                + "('fo-tina', 0, 'Tina', 'Test', 'test@test.com', '1990-01-01'), ('fo-otto', 0, 'Otto', 'Other', 'other@test.com', '1990-01-01')");
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES ('fo-tina', 'fo-bl'), ('fo-otto', 'fo-bl')");
        jdbcTemplate.update("INSERT INTO operations_role_service (id, version, role, service_id) VALUES ('fo-role', 0, 'FLIGHT_DIRECTOR', 'fo-bl')");
        jdbcTemplate.update("INSERT INTO operations_direction (id, version, name, position) VALUES ('fo-25', 0, '25', 0), ('fo-07', 0, '07', 1)");
        jdbcTemplate.update("INSERT INTO operations_sector (id, version, name, position) VALUES ('fo-north', 0, 'Nord', 0), ('fo-south', 0, 'Süd', 1)");
        jdbcTemplate.update("INSERT INTO operations_contact (id, version, kind, name, phone, position) VALUES ('fo-112', 0, 'EMERGENCY', 'Rettungsdienst', '112', 0)");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("UPDATE maintenance_logbook_entry SET flight_ops_day_id = NULL");
        for (String table : List.of("maintenance_logbook_performer", "maintenance_logbook_entry", "flight_ops_event", "flight_ops_day", "operations_contact",
                "operations_sector", "operations_direction", "operations_role_service", "participant_service", "participant", "service")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id = '9999'");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id = '9999'");
    }

    // --- helpers

    private HttpHeaders other() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(jwtUtils.generateJwtToken(new TestingAuthenticationToken(new UserDetailsImpl("9999", "other@test.com", "x", List.of()), null)));
        return headers;
    }

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, Object body) {
        return restTemplate.exchange(createURLWithPort("operations/flight/" + path), method, new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return call(method, path, createHeadersWithToken(role), body);
    }

    private JsonNode ok(HttpMethod method, String path, HttpHeaders headers, Object body) throws Exception {
        ResponseEntity<String> response = call(method, path, headers, body);
        expectStatus(response, HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private JsonNode ok(HttpMethod method, String path, UserRole role, Object body) throws Exception {
        return ok(method, path, createHeadersWithToken(role), body);
    }

    private static void expectStatus(ResponseEntity<?> response, HttpStatus status) {
        Assertions.assertThat(response.getStatusCode()).as(String.valueOf(response.getBody())).isEqualTo(status);
    }

    private static Map<String, Object> release(String sector, Object lower, Object upper) {
        Map<String, Object> request = new HashMap<>();
        request.put("sectorId", sector);
        request.put("lower", lower);
        request.put("upper", upper);
        request.put("contact", "Langen Information, Herr Meier");
        return request;
    }

    private static Map<String, Object> altitude(int value, String unit) {
        return Map.of("value", value, "unit", unit);
    }

    private static List<String> types(JsonNode day) {
        return day.get("events").valueStream().map(event -> event.get("type").asString()).toList();
    }

    private Integer count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class);
    }

    // --- tests

    @Test
    void testEveryMemberReadsOnlyFlightDirectorsRunTheOperations() throws Exception {
        JsonNode today = ok(HttpMethod.GET, "today", USER, null);
        Assertions.assertThat(today.get("exists").asBoolean()).isFalse();
        Assertions.assertThat(today.get("operable").asBoolean()).isTrue();
        Assertions.assertThat(today.at("/contacts/0/name").asString()).isEqualTo("Rettungsdienst");

        jdbcTemplate.update("DELETE FROM operations_role_service");
        today = ok(HttpMethod.GET, "today", USER, null);
        Assertions.assertThat(today.get("operable").asBoolean()).isFalse();
        Assertions.assertThat(today.get("contacts").isNull()).isTrue();
        Assertions.assertThat(today.get("documents").isNull()).isTrue();
        expectStatus(call(HttpMethod.POST, "today/start", USER, Map.of()), HttpStatus.FORBIDDEN);
        // operations administrators run them themselves
        ok(HttpMethod.POST, "today/start", ADMIN, Map.of());
        Assertions.assertThat(ok(HttpMethod.GET, "today", USER, null).get("running").asBoolean()).isTrue();
    }

    @Test
    void testADayFromTheStartToTheEnd() throws Exception {
        JsonNode day = ok(HttpMethod.POST, "today/start", USER, Map.of("directionId", "fo-25"));
        Assertions.assertThat(types(day)).containsExactly("STARTED", "DIRECTOR_TAKEN_OVER", "DIRECTION_SET");
        Assertions.assertThat(day.get("running").asBoolean()).isTrue();
        Assertions.assertThat(day.get("isDirector").asBoolean()).isTrue();
        Assertions.assertThat(day.get("direction").asString()).isEqualTo("25");
        expectStatus(call(HttpMethod.POST, "today/start", USER, Map.of()), HttpStatus.CONFLICT);

        day = ok(HttpMethod.POST, "today/releases", USER, release("fo-north", null, altitude(75, "FL")));
        day = ok(HttpMethod.POST, "today/releases", USER, release("fo-south", altitude(1500, "FT_MSL"), altitude(4500, "FT_MSL")));
        Assertions.assertThat(day.get("openReleases").valueStream().map(release -> release.get("sector").asString()).toList()).containsExactly("Nord", "Süd");
        Assertions.assertThat(day.at("/openReleases/0/upper/unit").asString()).isEqualTo("FL");
        Assertions.assertThat(day.at("/openReleases/0/lower").isNull()).isTrue();
        // released already, unknown, upside down, too high
        expectStatus(call(HttpMethod.POST, "today/releases", USER, release("fo-north", null, altitude(75, "FL"))), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.POST, "today/releases", USER, release("unknown", null, altitude(75, "FL"))), HttpStatus.BAD_REQUEST);
        jdbcTemplate.update("INSERT INTO operations_sector (id, version, name, position) VALUES ('fo-west', 0, 'West', 2)");
        expectStatus(call(HttpMethod.POST, "today/releases", USER, release("fo-west", altitude(80, "FL"), altitude(5000, "FT_MSL"))), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "today/releases", USER, release("fo-west", null, altitude(700, "FL"))), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "today/releases", USER, Map.of("sectorId", "fo-west", "upper", altitude(70, "FL"), "contact", " ")), HttpStatus.BAD_REQUEST);

        String north = day.at("/openReleases/0/grantId").asString();
        day = ok(HttpMethod.POST, "today/releases/" + north + "/withdraw", USER, Map.of("contact", "Langen Information"));
        Assertions.assertThat(day.get("openReleases").size()).isEqualTo(1);
        expectStatus(call(HttpMethod.POST, "today/releases/" + north + "/withdraw", USER, Map.of("contact", "x")), HttpStatus.NOT_FOUND);

        day = ok(HttpMethod.POST, "today/direction", USER, Map.of("directionId", "fo-07"));
        Assertions.assertThat(day.get("direction").asString()).isEqualTo("07");
        expectStatus(call(HttpMethod.POST, "today/direction", USER, Map.of("directionId", "fo-07")), HttpStatus.CONFLICT);
        // a time in the future
        expectStatus(call(HttpMethod.POST, "today/direction", USER, Map.of("directionId", "fo-25", "occurredAt", Instant.now().plusSeconds(3600).toString())),
                HttpStatus.BAD_REQUEST);

        // ending withdraws the open release first
        day = ok(HttpMethod.POST, "today/end", USER, Map.of());
        Assertions.assertThat(day.get("running").asBoolean()).isFalse();
        Assertions.assertThat(day.get("openReleases").size()).isZero();
        JsonNode withdrawal = day.get("events").get(day.get("events").size() - 2);
        Assertions.assertThat(withdrawal.get("type").asString()).isEqualTo("SECTOR_WITHDRAWN");
        Assertions.assertThat(withdrawal.get("automatic").asBoolean()).isTrue();
        Assertions.assertThat(withdrawal.get("sector").asString()).isEqualTo("Süd");
        Assertions.assertThat(types(day).getLast()).isEqualTo("ENDED");
        expectStatus(call(HttpMethod.POST, "today/direction", USER, Map.of("directionId", "fo-25")), HttpStatus.CONFLICT);

        // the logbook has the day without equipment, read only
        JsonNode entries = objectMapper.readTree(restTemplate.exchange(createURLWithPort("maintenance/logbook?kind=FLIGHT_OPS"), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(USER)), String.class).getBody());
        Assertions.assertThat(entries.get("totalElements").asInt()).isEqualTo(1);
        JsonNode entry = entries.at("/content/0");
        Assertions.assertThat(entry.get("summary").asString()).isEqualTo("25 / 07");
        Assertions.assertThat(entry.get("aircraftId").isNull()).isTrue();
        Assertions.assertThat(entry.get("flightOpsDate").asString()).isEqualTo(clock.today().toString());
        Assertions.assertThat(entry.get("editable").asBoolean()).isFalse();
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("maintenance/logbook/" + entry.get("id").asString()), HttpMethod.DELETE,
                new HttpEntity<>(createHeadersWithToken(ADMIN)), String.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // the minutes, for every member
        ResponseEntity<byte[]> pdf = restTemplate.exchange(createURLWithPort("operations/flight/days/" + clock.today() + "/protocol?lang=de"), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(USER)), byte[].class);
        expectStatus(pdf, HttpStatus.OK);
        String text = text(pdf.getBody());
        Assertions.assertThat(text).contains("Protokoll des Flugbetriebs", "Betriebsrichtung 25", "Sektor Nord freigegeben, GND bis FL 75, durch Langen",
                "Freigabe des Sektors Süd automatisch zurückgezogen", "Flugbetrieb beendet");
        expectStatus(restTemplate.exchange(createURLWithPort("operations/flight/days/2020-01-01/protocol"), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(USER)), byte[].class), HttpStatus.NOT_FOUND);
    }

    @Test
    void testOnlyTheResponsibleFlightDirectorEntersAfterATakeover() throws Exception {
        ok(HttpMethod.POST, "today/start", USER, Map.of());
        expectStatus(call(HttpMethod.POST, "today/direction", other(), Map.of("directionId", "fo-25")), HttpStatus.CONFLICT);
        JsonNode day = ok(HttpMethod.POST, "today/take-over", other(), Map.of());
        Assertions.assertThat(day.at("/director/name").asString()).isEqualTo("Other, Otto");
        expectStatus(call(HttpMethod.POST, "today/take-over", other(), Map.of()), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.POST, "today/direction", USER, Map.of("directionId", "fo-25")), HttpStatus.CONFLICT);
        day = ok(HttpMethod.POST, "today/direction", other(), Map.of("directionId", "fo-25"));
        Assertions.assertThat(day.get("events").get(day.get("events").size() - 1).get("recordedBy").asString()).isEqualTo("Other, Otto");
        // both are performers of the logbook entry
        Assertions.assertThat(count("SELECT COUNT(*) FROM maintenance_logbook_performer")).isEqualTo(2);
    }

    /** other@test.com and admin@test.de are flight instructors. */
    private void instructors() {
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('fo-fi', 0, 'Fluglehrer', false)");
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES ('fo-ada', 0, 'Ada', 'Admin', 'admin@test.de', '1990-01-01')");
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES ('fo-ada', 'fo-fi'), ('fo-otto', 'fo-fi')");
        jdbcTemplate.update("INSERT INTO operations_role_service (id, version, role, service_id) VALUES ('fo-role-fi', 0, 'FLIGHT_INSTRUCTOR', 'fo-fi')");
    }

    private static Map<String, Object> instructors(String first, String second) {
        Map<String, Object> request = new HashMap<>();
        request.put("instructorId", first);
        request.put("secondInstructorId", second);
        return request;
    }

    @Test
    void testTheFlightInstructorsOfTheDayChange() throws Exception {
        instructors();
        String admin = jdbcTemplate.queryForObject("SELECT id FROM auth_user WHERE username = 'admin@test.de'", String.class);
        String tina = jdbcTemplate.queryForObject("SELECT id FROM auth_user WHERE username = 'test@test.com'", String.class);
        expectStatus(call(HttpMethod.POST, "today/start", USER, Map.of("instructorId", tina)), HttpStatus.BAD_REQUEST);
        JsonNode day = ok(HttpMethod.POST, "today/start", USER, Map.of("instructorId", "9999", "directionId", "fo-25"));
        Assertions.assertThat(types(day)).containsExactly("STARTED", "DIRECTOR_TAKEN_OVER", "INSTRUCTOR_SET", "DIRECTION_SET");
        Assertions.assertThat(day.at("/instructor/name").asString()).isEqualTo("Other, Otto");
        Assertions.assertThat(day.get("secondInstructor").isNull()).isTrue();
        Assertions.assertThat(day.get("instructors").valueStream().map(person -> person.get("name").asString()).toList()).containsExactly("Admin, Ada", "Other, Otto");

        // no flight instructor, the same twice, a second one alone, nothing changed, not the responsible flight director
        expectStatus(call(HttpMethod.POST, "today/instructors", USER, instructors(tina, null)), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "today/instructors", USER, instructors("9999", "9999")), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "today/instructors", USER, instructors(null, admin)), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "today/instructors", USER, instructors("9999", null)), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.POST, "today/instructors", other(), instructors(admin, null)), HttpStatus.CONFLICT);

        // a second one, then they swap; who is it already stays without the role
        day = ok(HttpMethod.POST, "today/instructors", USER, instructors("9999", admin));
        Assertions.assertThat(day.at("/secondInstructor/name").asString()).isEqualTo("Admin, Ada");
        jdbcTemplate.update("DELETE FROM participant_service WHERE participant_id = 'fo-ada'");
        day = ok(HttpMethod.POST, "today/instructors", USER, instructors(null, null));
        Assertions.assertThat(day.get("instructor").isNull()).isTrue();
        Assertions.assertThat(day.get("secondInstructor").isNull()).isTrue();
        expectStatus(call(HttpMethod.POST, "today/instructors", USER, instructors(admin, null)), HttpStatus.BAD_REQUEST);
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES ('fo-ada', 'fo-fi')");
        ok(HttpMethod.POST, "today/instructors", USER, instructors("9999", admin));
        day = ok(HttpMethod.POST, "today/instructors", USER, instructors(admin, "9999"));
        Assertions.assertThat(day.at("/instructor/name").asString()).isEqualTo("Admin, Ada");
        Assertions.assertThat(day.at("/secondInstructor/name").asString()).isEqualTo("Other, Otto");

        // corrections: another one, or taken back; the same one twice is never shown
        String second = day.get("events").get(day.get("events").size() - 1).get("id").asString();
        String first = day.get("events").get(day.get("events").size() - 2).get("id").asString();
        String path = "days/" + clock.today() + "/events/";
        expectStatus(call(HttpMethod.POST, path + first + "/correct", USER, Map.of("comment", "x", "instructorId", tina)), HttpStatus.BAD_REQUEST);
        day = ok(HttpMethod.POST, path + first + "/correct", USER, Map.of("comment", "Falsch gewählt", "instructorId", "9999"));
        Assertions.assertThat(day.at("/instructor/name").asString()).isEqualTo("Other, Otto");
        Assertions.assertThat(day.get("secondInstructor").isNull()).isTrue();
        day = ok(HttpMethod.POST, path + second + "/correct", USER, Map.of("comment", "War nicht da", "voided", true));
        Assertions.assertThat(day.at("/secondInstructor/name").asString()).isEqualTo("Admin, Ada");

        // starting again keeps them, members without rights see them but no list to choose from
        ok(HttpMethod.POST, "today/end", USER, Map.of());
        day = ok(HttpMethod.POST, "today/start", USER, Map.of("instructorId", admin));
        Assertions.assertThat(day.at("/instructor/name").asString()).isEqualTo("Admin, Ada");
        Assertions.assertThat(day.get("secondInstructor").isNull()).as("the second one is the first one now").isTrue();
        jdbcTemplate.update("DELETE FROM operations_role_service WHERE id = 'fo-role'");
        day = ok(HttpMethod.GET, "today", USER, null);
        Assertions.assertThat(day.at("/instructor/name").asString()).isEqualTo("Admin, Ada");
        Assertions.assertThat(day.get("instructors").size()).isZero();

        String text = text(restTemplate.exchange(createURLWithPort("operations/flight/days/" + clock.today() + "/protocol?lang=de"), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(USER)), byte[].class).getBody());
        Assertions.assertThat(text).contains("Fluglehrer: Other, Otto", "Zweiter Fluglehrer: Admin, Ada", "Kein Fluglehrer mehr", "Kein zweiter Fluglehrer mehr");
    }

    @Test
    void testCorrectionsAreNewEventsOnTheDayByFlightDirectorsLaterByAdministrators() throws Exception {
        JsonNode day = ok(HttpMethod.POST, "today/start", USER, Map.of("directionId", "fo-25"));
        day = ok(HttpMethod.POST, "today/releases", USER, release("fo-north", null, altitude(75, "FL")));
        String direction = day.at("/events/2/id").asString();
        String grant = day.at("/openReleases/0/grantId").asString();
        String date = clock.today().toString();

        Map<String, Object> correction = new HashMap<>(Map.of("directionId", "fo-07", "comment", "Falsche Richtung gewählt"));
        day = ok(HttpMethod.POST, "days/" + date + "/events/" + direction + "/correct", other(), correction);
        Assertions.assertThat(day.get("direction").asString()).isEqualTo("07");
        Assertions.assertThat(day.at("/events/2/direction").asString()).isEqualTo("25");
        Assertions.assertThat(day.at("/events/2/correctedById").asString()).isNotEmpty();
        Assertions.assertThat(types(day).getLast()).isEqualTo("CORRECTED");
        // without reason
        expectStatus(call(HttpMethod.POST, "days/" + date + "/events/" + direction + "/correct", USER, Map.of("directionId", "fo-25")), HttpStatus.BAD_REQUEST);

        day = ok(HttpMethod.POST, "days/" + date + "/events/" + grant + "/correct", USER, Map.of("voided", true, "comment", "Versehentlich eingetragen"));
        Assertions.assertThat(day.get("openReleases").size()).isZero();
        expectStatus(call(HttpMethod.POST, "days/" + date + "/events/" + grant + "/correct", USER, Map.of("voided", true, "comment", "x")), HttpStatus.CONFLICT);
        String started = day.at("/events/0/id").asString();
        expectStatus(call(HttpMethod.POST, "days/" + date + "/events/" + started + "/correct", USER, Map.of("comment", "x")), HttpStatus.BAD_REQUEST);
        Assertions.assertThat(count("SELECT COUNT(*) FROM flight_ops_event")).isEqualTo(6);

        // a day later only operations administrators correct
        jdbcTemplate.update("UPDATE flight_ops_day SET ops_date = ?", clock.today().minusDays(1));
        jdbcTemplate.update("UPDATE flight_ops_event SET occurred_at = occurred_at - INTERVAL '1' DAY");
        String yesterday = clock.today().minusDays(1).toString();
        expectStatus(call(HttpMethod.POST, "days/" + yesterday + "/events/" + direction + "/correct", USER, correction), HttpStatus.FORBIDDEN);
        Assertions.assertThat(ok(HttpMethod.GET, "days/" + yesterday, USER, null).get("correctable").asBoolean()).isFalse();
        ok(HttpMethod.POST, "days/" + yesterday + "/events/" + direction + "/correct", ADMIN, Map.of("comment", "Doch 25", "directionId", "fo-25"));
    }

    @Test
    void testOperationsStillRunningEndWithTheDay() throws Exception {
        ok(HttpMethod.POST, "today/start", USER, Map.of());
        ok(HttpMethod.POST, "today/releases", USER, release("fo-north", null, altitude(75, "FL")));
        LocalDate yesterday = clock.today().minusDays(1);
        jdbcTemplate.update("UPDATE flight_ops_day SET ops_date = ?", yesterday);
        jdbcTemplate.update("UPDATE flight_ops_event SET occurred_at = occurred_at - INTERVAL '1' DAY");

        // the first access of the next day ends them
        JsonNode today = ok(HttpMethod.GET, "today", USER, null);
        Assertions.assertThat(today.get("running").asBoolean()).isFalse();
        JsonNode day = ok(HttpMethod.GET, "days/" + yesterday, USER, null);
        Assertions.assertThat(day.get("running").asBoolean()).isFalse();
        Assertions.assertThat(day.get("openReleases").size()).isZero();
        Assertions.assertThat(types(day)).containsExactly("STARTED", "DIRECTOR_TAKEN_OVER", "SECTOR_GRANTED", "SECTOR_WITHDRAWN", "AUTO_ENDED");
        JsonNode end = day.get("events").get(4);
        Assertions.assertThat(end.get("recordedBy").isNull()).isTrue();
        Assertions.assertThat(Instant.parse(end.get("occurredAt").asString()).atZone(clock.zone()).toLocalDate()).isEqualTo(yesterday);
        expectStatus(call(HttpMethod.GET, "days/" + yesterday.minusDays(1), USER, null), HttpStatus.NOT_FOUND);
    }

    @Test
    void testTheDirectionNamesTheRopesButTheirPositionKeepsWhatIsCounted() throws Exception {
        jdbcTemplate.update("INSERT INTO winch_rope (id, version, name, position, active, launch_offset, retirement_key) VALUES "
                + "('fo-fabric', 0, 'Stoffseil', 0, TRUE, 0, ''), ('fo-steel', 0, 'Stahlseil', 1, TRUE, 0, '')");
        jdbcTemplate.update("INSERT INTO winch_rope_position (id, version, name, position) VALUES ('fo-left', 0, 'links', 0), ('fo-right', 0, 'rechts', 1)");
        jdbcTemplate.update("UPDATE winch_rope SET rope_position_id = CASE id WHEN 'fo-fabric' THEN 'fo-left' ELSE 'fo-right' END WHERE id IN ('fo-fabric', 'fo-steel')");
        jdbcTemplate.update("INSERT INTO operations_direction_rope (id, version, direction_id, rope_id, rope_position_id) VALUES "
                + "('fo-r1', 0, 'fo-07', 'fo-fabric', 'fo-right'), ('fo-r2', 0, 'fo-07', 'fo-steel', 'fo-left')");
        jdbcTemplate.update("INSERT INTO winch_incident_type (id, version, name, position, active) VALUES ('fo-break', 0, 'Seilriss', 0, TRUE)");
        try {
            // the names stay while they do not follow the direction
            ok(HttpMethod.POST, "today/start", USER, Map.of("directionId", "fo-07"));
            JsonNode ropes = ok(HttpMethod.GET, "today", USER, null).get("ropes");
            Assertions.assertThat(ropes.valueStream().map(rope -> rope.get("name").asString() + ":" + rope.get("position").asString()).toList())
                    .containsExactly("Stoffseil:links", "Stahlseil:rechts");

            jdbcTemplate.update("UPDATE operations_setting SET rope_positions_follow_direction = TRUE");
            ropes = ok(HttpMethod.GET, "today", USER, null).get("ropes");
            Assertions.assertThat(ropes.valueStream().map(rope -> rope.get("name").asString() + ":" + rope.get("position").asString()).toList())
                    .containsExactly("Stahlseil:links", "Stoffseil:rechts");

            // the winch book shows it and an incident keeps it
            ResponseEntity<String> incident = restTemplate.exchange(createURLWithPort("maintenance/winch/incidents"), HttpMethod.POST,
                    new HttpEntity<>(Map.of("ropeId", "fo-fabric", "typeId", "fo-break"), createHeadersWithToken(ADMIN)), String.class);
            expectStatus(incident, HttpStatus.CREATED);
            JsonNode fabric = objectMapper.readTree(incident.getBody()).get("ropes").valueStream()
                    .filter(rope -> rope.at("/rope/id").asString().equals("fo-fabric")).findFirst().orElseThrow();
            Assertions.assertThat(fabric.get("position").asString()).isEqualTo("links");
            Assertions.assertThat(fabric.at("/incidents/0/ropePosition").asString()).isEqualTo("links");

            ok(HttpMethod.POST, "today/direction", USER, Map.of("directionId", "fo-25"));
            JsonNode day = objectMapper.readTree(restTemplate.exchange(createURLWithPort("maintenance/winch/days/today"), HttpMethod.GET,
                    new HttpEntity<>(createHeadersWithToken(ADMIN)), String.class).getBody());
            fabric = day.get("ropes").valueStream().filter(rope -> rope.at("/rope/id").asString().equals("fo-fabric")).findFirst().orElseThrow();
            // no names in direction 25: the ropes go by their own, still at their positions
            Assertions.assertThat(places(day.get("ropes"), "/rope/name")).containsExactly("Stoffseil:links", "Stahlseil:rechts");
            Assertions.assertThat(fabric.at("/incidents/0/ropePosition").asString()).isEqualTo("links");
            Assertions.assertThat(day.at("/direction/name").isNull()).isTrue();
            Assertions.assertThat(day.at("/direction/flightDirector").asString()).isEqualTo("25");

            // the direction of the winch driver goes before the one of the flight director, also when that is set later
            day = winchDirection("fo-07");
            Assertions.assertThat(day.at("/direction/id").asString()).isEqualTo("fo-07");
            Assertions.assertThat(day.at("/direction/name").asString()).isEqualTo("07");
            Assertions.assertThat(day.at("/direction/setBy/id").isNull()).isFalse();
            Assertions.assertThat(places(day.get("ropes"), "/rope/name")).containsExactly("Stahlseil:links", "Stoffseil:rechts");
            JsonNode flight = ok(HttpMethod.GET, "today", USER, null);
            Assertions.assertThat(flight.get("direction").asString()).isEqualTo("25");
            Assertions.assertThat(flight.get("winchDirection").asString()).isEqualTo("07");
            Assertions.assertThat(places(flight.get("ropes"), "/name")).containsExactly("Stahlseil:links", "Stoffseil:rechts");
            winchDirection("fo-25");
            flight = ok(HttpMethod.POST, "today/direction", USER, Map.of("directionId", "fo-07"));
            Assertions.assertThat(places(flight.get("ropes"), "/name")).containsExactly("Stoffseil:links", "Stahlseil:rechts");

            // a launch counted on the left stays on the left when the direction and so the names change
            day = launch("fo-fabric");
            Assertions.assertThat(launches(day)).containsExactly("links:Stoffseil:1", "rechts:Stahlseil:0");
            day = winchDirection("fo-07");
            Assertions.assertThat(launches(day)).containsExactly("links:Stahlseil:1", "rechts:Stoffseil:0");
            Assertions.assertThat(launches(launch("fo-fabric"))).containsExactly("links:Stahlseil:2", "rechts:Stoffseil:0");
            // the settings and the statistics name the position
            JsonNode settings = objectMapper.readTree(restTemplate.exchange(createURLWithPort("maintenance/winch/settings"), HttpMethod.GET,
                    new HttpEntity<>(createHeadersWithToken(ADMIN)), String.class).getBody());
            Assertions.assertThat(settings.at("/ropes/0/ropePosition").asString()).isEqualTo("links");
            Assertions.assertThat(settings.at("/ropes/0/launchTotal").asInt()).isEqualTo(2);
            JsonNode statistics = objectMapper.readTree(restTemplate.exchange(createURLWithPort("statistics/winch"), HttpMethod.GET,
                    new HttpEntity<>(createHeadersWithToken(ADMIN)), String.class).getBody());
            Assertions.assertThat(statistics.at("/ropes/0/rope/name").asString()).isEqualTo("links (Stoffseil / Stahlseil)");
            Assertions.assertThat(statistics.at("/ropes/0/launches").asInt()).isEqualTo(2);
            // an earlier day keeps the names of its direction
            jdbcTemplate.update("UPDATE winch_day SET day_date = ?", clock.today().minusDays(3));
            day = objectMapper.readTree(restTemplate.exchange(createURLWithPort("maintenance/winch/days/" + clock.today().minusDays(3)), HttpMethod.GET,
                    new HttpEntity<>(createHeadersWithToken(ADMIN)), String.class).getBody());
            Assertions.assertThat(launches(day)).containsExactly("links:Stahlseil:2");
            jdbcTemplate.update("UPDATE winch_day SET day_date = ?", clock.today());

            // taken back: the one of the flight director counts again
            day = winchDirection(null);
            Assertions.assertThat(day.at("/direction/name").isNull()).isTrue();
            Assertions.assertThat(places(day.get("ropes"), "/rope/name")).containsExactly("Stahlseil:links", "Stoffseil:rechts");
            Assertions.assertThat(ok(HttpMethod.GET, "today", USER, null).get("winchDirection").isNull()).isTrue();
        } finally {
            jdbcTemplate.update("UPDATE operations_setting SET rope_positions_follow_direction = FALSE");
            for (String table : List.of("winch_incident_answer", "winch_incident_material", "winch_incident", "winch_day_driver", "winch_rope_day", "winch_launch_count", "winch_day",
                    "operations_direction_rope", "winch_incident_type", "winch_rope", "winch_rope_position")) {
                jdbcTemplate.update("DELETE FROM " + table);
            }
        }
    }

    @Test
    void testTheWinchDriverSetsTheDirectionWithoutFlightOperations() throws Exception {
        try {
            JsonNode day = winchDirection("fo-07");
            Assertions.assertThat(day.get("exists").asBoolean()).isTrue();
            Assertions.assertThat(day.get("drivers").size()).isEqualTo(1);
            Assertions.assertThat(day.at("/direction/flightDirector").isNull()).isTrue();
            Assertions.assertThat(day.at("/direction/options").valueStream().map(option -> option.get("name").asString()).toList()).containsExactly("25", "07");

            // unknown directions change nothing, only winch drivers and winch book administrators set one
            expectStatus(putWinchDirection(ADMIN, "unknown"), HttpStatus.BAD_REQUEST);
            expectStatus(putWinchDirection(USER, "fo-25"), HttpStatus.FORBIDDEN);
            Assertions.assertThat(ok(HttpMethod.GET, "today", USER, null).get("winchDirection").asString()).isEqualTo("07");

            // the page goes with its last entry
            Assertions.assertThat(winchDirection(null).get("exists").asBoolean()).isFalse();
            Assertions.assertThat(count("SELECT COUNT(*) FROM winch_day")).isZero();
        } finally {
            jdbcTemplate.update("DELETE FROM winch_day_driver");
            jdbcTemplate.update("DELETE FROM winch_day");
        }
    }

    private ResponseEntity<String> putWinchDirection(UserRole role, String directionId) {
        Map<String, Object> body = new HashMap<>();
        body.put("directionId", directionId);
        return restTemplate.exchange(createURLWithPort("maintenance/winch/direction"), HttpMethod.PUT,
                new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode winchDirection(String directionId) throws Exception {
        ResponseEntity<String> response = putWinchDirection(ADMIN, directionId);
        expectStatus(response, HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private JsonNode launch(String ropeId) throws Exception {
        return objectMapper.readTree(restTemplate.exchange(createURLWithPort("maintenance/winch/ropes/" + ropeId + "/launches"), HttpMethod.POST,
                new HttpEntity<>(createHeadersWithToken(ADMIN)), String.class).getBody());
    }

    private static List<String> launches(JsonNode day) {
        return day.get("ropes").valueStream().map(rope -> rope.get("position").asString() + ":" + rope.at("/rope/name").asString() + ":" + rope.get("launches").asInt()).toList();
    }

    private static List<String> places(JsonNode ropes, String name) {
        return ropes.valueStream().map(rope -> rope.at(name).asString() + ":" + rope.get("position").asString()).toList();
    }

    private static String text(byte[] content) throws IOException {
        StringBuilder text = new StringBuilder();
        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(content)))) {
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                text.append(PdfTextExtractor.getTextFromPage(pdf.getPage(page))).append(' ');
            }
        }
        return text.toString().replaceAll("\\s+", " ");
    }
}
