package de.ct.manager.schedule.winch;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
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

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/**
 * Winch training: the roles instructor/student (only operations and member administrators, instructors need the service
 * of the winch drivers chosen in the settings of the winch book), students entered in the winch book, the overview and
 * deleting the launches with the student role.
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class WinchTrainingIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;
    private static final String USER_ID = "1234";
    private static final String OTHER_ID = "9999";

    /** test@test.com: winch driver, becomes instructor. */
    private static final String TINA = "wt-tina";
    /** other@test.com: no service. */
    private static final String OTTO = "wt-otto";
    private static final String SVEN = "wt-sven";
    private static final String SARA = "wt-sara";
    /** a winch driver without user, the second instructor */
    private static final String IVO = "wt-ivo";

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('9999', 0, 'other@test.com', 'x')");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES ('9999', 0, '9999')");
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('wt-winch', 0, 'Winde fahren', false), "
                + "('wt-fl', 0, 'Flugleiter', false)");
        // the service of the winch drivers is a setting, its name does not matter
        jdbcTemplate.update("INSERT INTO winch_book_setting (id, version, winch_driver_service_id) VALUES ('winch-book', 0, 'wt-winch')");
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES "
                + "('wt-tina', 0, 'Tina', 'Test', 'TEST@test.com', '1990-01-01'), "
                + "('wt-otto', 0, 'Otto', 'Other', 'other@test.com', '1990-01-01'), "
                + "('wt-sven', 0, 'Sven', 'Schüler', 'sven@example.org', '2005-01-01'), "
                + "('wt-sara', 0, 'Sara', 'Anfang', 'sara@example.org', '2006-01-01'), "
                + "('wt-ivo', 0, 'Ivo', 'Instruktor', 'ivo@example.org', '1970-01-01')");
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES "
                + "('wt-tina', 'wt-winch'), ('wt-ivo', 'wt-winch'), ('wt-otto', 'wt-fl')");
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("winch_book_setting", "maintenance_logbook_material", "maintenance_logbook_performer", "maintenance_logbook_entry",
                "maintenance_aircraft", "winch_training", "participant_winch_role", "winch_launch_count", "winch_day_driver", "winch_day", "winch_rope",
                "winch_incident_type", "participant_service", "participant", "service", "tenant_membership_permission")) {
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

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Europe/Berlin"));
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private static void expectStatus(ResponseEntity<String> response, HttpStatus status) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    private void grant(String userId, String permission) {
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, ?)", userId, permission);
    }

    private JsonNode setRoles(String member, boolean instructor, boolean student) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.PUT, "winch-training/members/" + member + "/roles", ADMIN,
                Map.of("instructor", instructor, "student", student));
        expectStatus(response, HttpStatus.OK);
        return json(response);
    }

    /** Tina and Ivo instruct, Sven and Sara learn. */
    private void setUpRoles() throws Exception {
        setRoles(TINA, true, false);
        setRoles(IVO, true, false);
        setRoles(SVEN, false, true);
        setRoles(SARA, false, true);
    }

    private static Map<String, Object> training(String student, String instructor, int launches) {
        Map<String, Object> body = new HashMap<>();
        body.put("studentId", student);
        body.put("instructorId", instructor);
        body.put("launches", launches);
        return body;
    }

    private static List<String> ids(JsonNode people) {
        List<String> ids = new ArrayList<>();
        people.forEach(person -> ids.add(person.has("member") ? person.get("member").get("id").asText() : person.get("id").asText()));
        return ids;
    }

    private static JsonNode student(JsonNode overview, String id) {
        for (JsonNode student : overview.get("students")) {
            if (student.get("member").get("id").asText().equals(id)) {
                return student;
            }
        }
        throw new AssertionError(id + " is no student in " + overview);
    }

    private void insertEarlierDay(LocalDate date) {
        jdbcTemplate.update("INSERT INTO winch_day (id, version, day_date, remark) VALUES (?, 0, ?, 'Westwind')", "wt-day-" + date, date);
    }

    // --- roles and overview

    @Test
    void testOnlyOperationsAndMemberAdministratorsSeeTheOverviewAndSetTheRoles() throws Exception {
        Map<String, Boolean> student = Map.of("instructor", false, "student", true);
        expectStatus(call(HttpMethod.GET, "winch-training", USER, null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "winch-training/members/" + SVEN + "/roles", USER, student), HttpStatus.FORBIDDEN);

        // neither schedule nor maintenance administrators
        grant(USER_ID, "PERMISSION_SCHEDULE_MANAGE");
        grant(USER_ID, "PERMISSION_MAINTENANCE_MANAGE");
        expectStatus(call(HttpMethod.GET, "winch-training", USER, null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "winch-training/members/" + SVEN + "/roles", USER, student), HttpStatus.FORBIDDEN);

        grant(USER_ID, "PERMISSION_MEMBER_MANAGE");
        expectStatus(call(HttpMethod.GET, "winch-training", USER, null), HttpStatus.OK);
        expectStatus(call(HttpMethod.PUT, "winch-training/members/" + SVEN + "/roles", USER, student), HttpStatus.OK);

        grant(OTHER_ID, "PERMISSION_OPERATIONS_MANAGE");
        expectStatus(call(HttpMethod.GET, "winch-training", other(), null), HttpStatus.OK);
        expectStatus(call(HttpMethod.PUT, "winch-training/members/" + SARA + "/roles", other(), student), HttpStatus.OK);

        expectStatus(call(HttpMethod.GET, "winch-training", ADMIN, null), HttpStatus.OK);
        // never in kiosk sessions, not even of administrators
        expectStatus(call(HttpMethod.GET, "winch-training", kiosk("admin@test.de"), null), HttpStatus.FORBIDDEN);

        expectStatus(call(HttpMethod.PUT, "winch-training/members/unknown/roles", ADMIN, student), HttpStatus.NOT_FOUND);
        Assertions.assertThat(ids(json(call(HttpMethod.GET, "winch-training", ADMIN, null)).get("students"))).containsExactly(SARA, SVEN);
    }

    @Test
    void testAWinchInstructorNeedsTheServiceWinchDriver() throws Exception {
        ResponseEntity<String> refused = call(HttpMethod.PUT, "winch-training/members/" + OTTO + "/roles", ADMIN, Map.of("instructor", true, "student", false));
        expectStatus(refused, HttpStatus.BAD_REQUEST);

        JsonNode overview = setRoles(TINA, true, true);
        Assertions.assertThat(overview.get("winchDriverService").get("id").asText()).isEqualTo("wt-winch");
        Assertions.assertThat(overview.get("winchDriverService").get("name").asText()).isEqualTo("Winde fahren");
        Assertions.assertThat(ids(overview.get("instructors"))).containsExactly(TINA);
        Assertions.assertThat(overview.get("instructors").get(0).get("winchDriver").asBoolean()).isTrue();
        Assertions.assertThat(ids(overview.get("students"))).containsExactly(TINA);
        // every member, with what they are and whether they can become instructors
        JsonNode members = overview.get("members");
        Assertions.assertThat(ids(members)).containsExactly(SARA, IVO, OTTO, SVEN, TINA);
        JsonNode tina = members.get(4);
        Assertions.assertThat(tina.get("instructor").asBoolean()).isTrue();
        Assertions.assertThat(tina.get("student").asBoolean()).isTrue();
        Assertions.assertThat(members.get(2).get("winchDriver").asBoolean()).isFalse();

        // granting again changes nothing, revoking works
        setRoles(TINA, true, true);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM participant_winch_role", Integer.class)).isEqualTo(2);
        overview = setRoles(TINA, false, false);
        Assertions.assertThat(overview.get("instructors")).isEmpty();
        Assertions.assertThat(overview.get("students")).isEmpty();

        // an instructor whose service is taken away keeps the role, but it has no effect any more
        setRoles(TINA, true, false);
        jdbcTemplate.update("DELETE FROM participant_service WHERE participant_id = 'wt-tina'");
        overview = json(call(HttpMethod.GET, "winch-training", ADMIN, null));
        Assertions.assertThat(overview.get("instructors").get(0).get("winchDriver").asBoolean()).isFalse();
        setRoles(SVEN, false, true);
        // without the service she is no winch driver any more, so the winch book is closed to her altogether
        expectStatus(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", USER, training(SVEN, null, 3)), HttpStatus.FORBIDDEN);
        // a winch book administrator still sees her as instructor without effect
        JsonNode today = json(call(HttpMethod.GET, "maintenance/winch/days/today", ADMIN, null));
        Assertions.assertThat(today.get("training").get("instructors")).isEmpty();
    }

    @Test
    void testWinchBookAdministratorsChooseTheServiceOfTheWinchDrivers() throws Exception {
        setRoles(TINA, true, false);
        String path = "maintenance/winch/settings/winch-driver-service";
        Map<String, String> flightDirector = Map.of("serviceId", "wt-fl");
        JsonNode settings = json(call(HttpMethod.GET, "maintenance/winch/settings", USER, null));
        Assertions.assertThat(settings.get("winchDriverService").get("id").asText()).isEqualTo("wt-winch");
        Assertions.assertThat(ids(settings.get("services"))).containsExactly("wt-fl", "wt-winch");

        // winch book administrators only (maintenance or operations), no member administrators
        expectStatus(call(HttpMethod.PUT, path, USER, flightDirector), HttpStatus.FORBIDDEN);
        grant(USER_ID, "PERMISSION_MEMBER_MANAGE");
        expectStatus(call(HttpMethod.PUT, path, USER, flightDirector), HttpStatus.FORBIDDEN);
        grant(OTHER_ID, "PERMISSION_MAINTENANCE_MANAGE");
        expectStatus(call(HttpMethod.PUT, path, other(), Map.of("serviceId", "unknown")), HttpStatus.BAD_REQUEST);

        // another service: Otto drives the winch now, Tina's role has no effect
        ResponseEntity<String> changed = call(HttpMethod.PUT, path, other(), flightDirector);
        expectStatus(changed, HttpStatus.OK);
        Assertions.assertThat(json(changed).get("winchDriverService").get("name").asText()).isEqualTo("Flugleiter");
        JsonNode overview = setRoles(OTTO, true, false);
        Assertions.assertThat(ids(overview.get("instructors"))).containsExactly(OTTO, TINA);
        Assertions.assertThat(overview.get("instructors").get(1).get("winchDriver").asBoolean()).isFalse();

        // none chosen: nobody becomes instructor, the roles have no effect
        Map<String, String> none = new HashMap<>();
        none.put("serviceId", null);
        Assertions.assertThat(json(call(HttpMethod.PUT, path, other(), none)).get("winchDriverService").isNull()).isTrue();
        overview = json(call(HttpMethod.GET, "winch-training", ADMIN, null));
        Assertions.assertThat(overview.get("winchDriverService").isNull()).isTrue();
        Assertions.assertThat(overview.get("instructors").get(0).get("winchDriver").asBoolean()).isFalse();
        expectStatus(call(HttpMethod.PUT, "winch-training/members/" + IVO + "/roles", ADMIN, Map.of("instructor", true, "student", false)),
                HttpStatus.BAD_REQUEST);

        // deleting the chosen service unsets it
        expectStatus(call(HttpMethod.PUT, path, other(), Map.of("serviceId", "wt-winch")), HttpStatus.OK);
        jdbcTemplate.update("DELETE FROM participant_service WHERE service_id = 'wt-winch'");
        jdbcTemplate.update("DELETE FROM service WHERE id = 'wt-winch'");
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/winch/settings", ADMIN, null)).get("winchDriverService").isNull()).isTrue();
    }

    // --- in the winch book

    @Test
    void testInstructorsEnterTheirStudentsWithTheLaunchesOfToday() throws Exception {
        setUpRoles();
        String path = "maintenance/winch/days/" + today() + "/trainings";

        // the instructor enters only for themselves and chooses among the students
        JsonNode section = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null)).get("training");
        Assertions.assertThat(section.get("addable").asBoolean()).isTrue();
        Assertions.assertThat(ids(section.get("instructors"))).containsExactly(TINA);
        Assertions.assertThat(ids(section.get("students"))).containsExactly(SARA, SVEN);
        Assertions.assertThat(section.get("trainings")).isEmpty();
        // winch drivers who do not instruct see the students, but add none
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES ('wt-otto', 'wt-winch')");
        section = json(call(HttpMethod.GET, "maintenance/winch/days/today", other(), null)).get("training");
        Assertions.assertThat(section.get("addable").asBoolean()).isFalse();
        Assertions.assertThat(section.get("students")).isEmpty();
        expectStatus(call(HttpMethod.POST, path, other(), training(SVEN, null, 3)), HttpStatus.FORBIDDEN);

        ResponseEntity<String> added = call(HttpMethod.POST, path, USER, training(SVEN, null, 4));
        expectStatus(added, HttpStatus.OK);
        JsonNode day = json(added);
        JsonNode entry = day.get("training").get("trainings").get(0);
        Assertions.assertThat(entry.get("instructor").get("id").asText()).isEqualTo(TINA);
        Assertions.assertThat(entry.get("instructor").get("name").asText()).isEqualTo("Test, Tina");
        Assertions.assertThat(entry.get("student").get("name").asText()).isEqualTo("Schüler, Sven");
        Assertions.assertThat(entry.get("launches").asInt()).isEqualTo(4);
        Assertions.assertThat(entry.get("editable").asBoolean()).isTrue();
        // the instructor is a winch driver of the day
        Assertions.assertThat(day.get("drivers").get(0).get("id").asText()).isEqualTo(USER_ID);

        // the same student twice for the same instructor, no student, wrong numbers, somebody else as instructor
        expectStatus(call(HttpMethod.POST, path, USER, training(SVEN, null, 2)), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.POST, path, USER, training(OTTO, null, 2)), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, path, USER, training(SARA, null, 0)), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, path, USER, training(SARA, null, 1000)), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, path, USER, training("unknown", null, 2)), HttpStatus.NOT_FOUND);
        expectStatus(call(HttpMethod.POST, path, USER, training(SARA, IVO, 2)), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today().plusDays(1) + "/trainings", USER, training(SARA, null, 2)),
                HttpStatus.BAD_REQUEST);
        // instructors do not enter earlier days
        insertEarlierDay(today().minusDays(3));
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today().minusDays(3) + "/trainings", USER, training(SARA, null, 2)),
                HttpStatus.FORBIDDEN);

        // the instructor corrects and removes; others do not
        String id = entry.get("id").asText();
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/trainings/" + id, other(), Map.of("launches", 5)), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.DELETE, "maintenance/winch/trainings/" + id, other(), null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/trainings/" + id, USER, Map.of("launches", 0)), HttpStatus.BAD_REQUEST);
        ResponseEntity<String> changed = call(HttpMethod.PUT, "maintenance/winch/trainings/" + id, USER, Map.of("launches", 6));
        expectStatus(changed, HttpStatus.OK);
        Assertions.assertThat(json(changed).get("training").get("trainings").get(0).get("launches").asInt()).isEqualTo(6);
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/winch/days/today", other(), null)).get("training").get("trainings").get(0)
                .get("editable").asBoolean()).isFalse();

        // the kiosk works like the regular sign in
        expectStatus(call(HttpMethod.POST, path, kiosk("test@test.com"), training(SARA, null, 1)), HttpStatus.OK);

        ResponseEntity<String> removed = call(HttpMethod.DELETE, "maintenance/winch/trainings/" + id, USER, null);
        expectStatus(removed, HttpStatus.OK);
        JsonNode left = json(removed).get("training").get("trainings");
        Assertions.assertThat(left).hasSize(1);
        Assertions.assertThat(left.get(0).get("student").get("id").asText()).isEqualTo(SARA);
    }

    @Test
    void testWinchBookAdministratorsEnterForEveryInstructorAlsoOnEarlierDays() throws Exception {
        setUpRoles();
        grant(OTHER_ID, "PERMISSION_OPERATIONS_MANAGE");
        LocalDate earlier = today().minusDays(10);

        JsonNode section = json(call(HttpMethod.GET, "maintenance/winch/days/today", other(), null)).get("training");
        Assertions.assertThat(section.get("addable").asBoolean()).isTrue();
        Assertions.assertThat(ids(section.get("instructors"))).containsExactly(IVO, TINA);

        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", other(), training(SVEN, IVO, 3)), HttpStatus.NOT_FOUND);
        insertEarlierDay(earlier);
        ResponseEntity<String> added = call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", other(), training(SVEN, IVO, 3));
        expectStatus(added, HttpStatus.OK);
        // entering for somebody else does not make the administrator a winch driver
        Assertions.assertThat(json(added).get("drivers")).isEmpty();
        // the instructor must instruct (Sara is a student only); the administrator is no instructor either
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", other(), training(SVEN, SARA, 3)), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", other(), training(SARA, OTTO, 3)), HttpStatus.FORBIDDEN);
        // instructors cannot train themselves
        setRoles(IVO, true, true);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", other(), training(IVO, IVO, 3)), HttpStatus.BAD_REQUEST);

        // the entry of an earlier day: administrators only
        String id = json(added).get("training").get("trainings").get(0).get("id").asText();
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/trainings/" + id, USER, Map.of("launches", 4)), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/trainings/" + id, other(), Map.of("launches", 4)), HttpStatus.OK);
    }

    @Test
    void testTheOverviewCountsLaunchesAndDaysOfEveryStudent() throws Exception {
        setUpRoles();
        LocalDate earlier = today().minusDays(7);
        insertEarlierDay(earlier);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", USER, training(SVEN, null, 4)), HttpStatus.OK);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", ADMIN, training(SVEN, IVO, 2)), HttpStatus.OK);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", ADMIN, training(SVEN, TINA, 5)), HttpStatus.OK);

        JsonNode overview = json(call(HttpMethod.GET, "winch-training", ADMIN, null));
        JsonNode sven = student(overview, SVEN);
        Assertions.assertThat(sven.get("launches").asLong()).isEqualTo(11);
        Assertions.assertThat(sven.get("days").asLong()).isEqualTo(2);
        Assertions.assertThat(sven.get("lastDate").asText()).isEqualTo(today().toString());
        Assertions.assertThat(sven.get("entries")).hasSize(3);
        Assertions.assertThat(sven.get("entries").get(2).get("date").asText()).isEqualTo(earlier.toString());
        Assertions.assertThat(sven.get("entries").get(2).get("instructorName").asText()).isEqualTo("Test, Tina");
        JsonNode sara = student(overview, SARA);
        Assertions.assertThat(sara.get("launches").asLong()).isZero();
        Assertions.assertThat(sara.get("days").asLong()).isZero();
        Assertions.assertThat(sara.get("lastDate").isNull()).isTrue();
        // per instructor
        JsonNode tina = overview.get("instructors").get(1);
        Assertions.assertThat(tina.get("member").get("id").asText()).isEqualTo(TINA);
        Assertions.assertThat(tina.get("launches").asLong()).isEqualTo(9);
        Assertions.assertThat(tina.get("days").asLong()).isEqualTo(2);
    }

    private ResponseEntity<String> setTotals(String member, Object role, Object launches, Object days) {
        Map<String, Object> body = new HashMap<>();
        body.put("launches", launches);
        body.put("days", days);
        return role instanceof HttpHeaders headers ? call(HttpMethod.PUT, "winch-training/students/" + member + "/totals", headers, body)
                : call(HttpMethod.PUT, "winch-training/students/" + member + "/totals", (UserRole) role, body);
    }

    @Test
    void testAdministratorsSetTheTotalsOfAStudentTakenOverFromAnEarlierSystem() throws Exception {
        setUpRoles();
        LocalDate earlier = today().minusDays(7);
        insertEarlierDay(earlier);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", ADMIN, training(SVEN, TINA, 5)), HttpStatus.OK);

        // Sven made 40 launches on 12 days in the old system, including the 5 on the day already in the book
        ResponseEntity<String> response = setTotals(SVEN, ADMIN, 40, 12);
        expectStatus(response, HttpStatus.OK);
        JsonNode sven = student(json(response), SVEN);
        Assertions.assertThat(sven.get("launches").asLong()).isEqualTo(40);
        Assertions.assertThat(sven.get("days").asLong()).isEqualTo(12);
        Assertions.assertThat(sven.get("recordedLaunches").asLong()).isEqualTo(5);
        Assertions.assertThat(sven.get("recordedDays").asLong()).isEqualTo(1);
        Assertions.assertThat(sven.get("totalsSetAt").isNull()).isFalse();
        Assertions.assertThat(sven.get("totalsSetBy").get("id").isNull()).isFalse();
        Assertions.assertThat(sven.get("entries")).hasSize(1);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT launch_offset FROM participant_winch_role WHERE participant_id = ? AND role = 'WINCH_STUDENT'",
                Integer.class, SVEN)).isEqualTo(35);

        // later entries count on from the totals; a second day adds one, a second entry on the same day only launches
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", USER, training(SVEN, null, 4)), HttpStatus.OK);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", ADMIN, training(SVEN, IVO, 2)), HttpStatus.OK);
        JsonNode overview = json(call(HttpMethod.GET, "winch-training", ADMIN, null));
        sven = student(overview, SVEN);
        Assertions.assertThat(sven.get("launches").asLong()).isEqualTo(46);
        Assertions.assertThat(sven.get("days").asLong()).isEqualTo(13);
        // the instructors count only what they supervised in the book
        Assertions.assertThat(overview.get("instructors").get(1).get("launches").asLong()).isEqualTo(9);
        // the other students are untouched
        Assertions.assertThat(student(overview, SARA).get("launches").asLong()).isZero();
        Assertions.assertThat(student(overview, SARA).get("totalsSetAt").isNull()).isTrue();
    }

    @Test
    void testResettingTheTotalsOfAStudentKeepsTheEntriesAndCountsAnew() throws Exception {
        setUpRoles();
        LocalDate earlier = today().minusDays(400);
        insertEarlierDay(earlier);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", ADMIN, training(SVEN, TINA, 5)), HttpStatus.OK);

        JsonNode sven = student(json(setTotals(SVEN, ADMIN, 0, 0)), SVEN);
        Assertions.assertThat(sven.get("launches").asLong()).isZero();
        Assertions.assertThat(sven.get("days").asLong()).isZero();
        Assertions.assertThat(sven.get("entries")).hasSize(1);
        Assertions.assertThat(sven.get("lastDate").asText()).isEqualTo(earlier.toString());

        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", USER, training(SVEN, null, 3)), HttpStatus.OK);
        sven = student(json(call(HttpMethod.GET, "winch-training", ADMIN, null)), SVEN);
        Assertions.assertThat(sven.get("launches").asLong()).isEqualTo(3);
        Assertions.assertThat(sven.get("days").asLong()).isEqualTo(1);

        // revoking the student role forgets the totals as well
        setRoles(SVEN, false, false);
        sven = student(setRoles(SVEN, false, true), SVEN);
        Assertions.assertThat(sven.get("launches").asLong()).isZero();
        Assertions.assertThat(sven.get("totalsSetAt").isNull()).isTrue();
    }

    @Test
    void testOnlyTrainingAdministratorsSetValidTotalsOfStudents() throws Exception {
        setUpRoles();
        // members, also winch instructors, and maintenance administrators may not
        expectStatus(setTotals(SVEN, USER, 10, 2), HttpStatus.FORBIDDEN);
        grant(OTHER_ID, "PERMISSION_MAINTENANCE_MANAGE");
        expectStatus(setTotals(SVEN, other(), 10, 2), HttpStatus.FORBIDDEN);
        expectStatus(setTotals(SVEN, kiosk("admin@test.de"), 10, 2), HttpStatus.FORBIDDEN);
        // operations and member administrators may
        jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        grant(OTHER_ID, "PERMISSION_MEMBER_MANAGE");
        expectStatus(setTotals(SVEN, other(), 10, 2), HttpStatus.OK);
        jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        grant(OTHER_ID, "PERMISSION_OPERATIONS_MANAGE");
        expectStatus(setTotals(SVEN, other(), 11, 3), HttpStatus.OK);

        // only students: an instructor or an unknown member is 404
        expectStatus(setTotals(TINA, ADMIN, 10, 2), HttpStatus.NOT_FOUND);
        expectStatus(setTotals("unknown", ADMIN, 10, 2), HttpStatus.NOT_FOUND);
        // every day needs a launch, values within the limits and given
        expectStatus(setTotals(SVEN, ADMIN, 2, 3), HttpStatus.BAD_REQUEST);
        expectStatus(setTotals(SVEN, ADMIN, 5, 0), HttpStatus.BAD_REQUEST);
        expectStatus(setTotals(SVEN, ADMIN, -1, 0), HttpStatus.BAD_REQUEST);
        expectStatus(setTotals(SVEN, ADMIN, 100_000, 1), HttpStatus.BAD_REQUEST);
        expectStatus(setTotals(SVEN, ADMIN, null, 1), HttpStatus.BAD_REQUEST);
        expectStatus(setTotals(SVEN, ADMIN, 10, null), HttpStatus.BAD_REQUEST);
        Assertions.assertThat(student(json(call(HttpMethod.GET, "winch-training", ADMIN, null)), SVEN).get("launches").asLong()).isEqualTo(11);
    }

    @Test
    void testRevokingTheStudentRoleDeletesTheLaunchesAndTheDaysFollow() throws Exception {
        setUpRoles();
        String winch = linkWinch();
        LocalDate earlier = today().minusDays(5);
        // an earlier day with nothing but the student, and today with a launch count as well
        jdbcTemplate.update("INSERT INTO winch_day (id, version, day_date) VALUES ('wt-empty', 0, ?)", earlier);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + earlier + "/trainings", ADMIN, training(SVEN, TINA, 5)), HttpStatus.OK);
        JsonNode rope = json(call(HttpMethod.POST, "maintenance/winch/settings/ropes", ADMIN, Map.of("name", "Seil 1")));
        String ropeId = rope.get("ropes").get(0).get("id").asText();
        expectStatus(call(HttpMethod.POST, "maintenance/winch/ropes/" + ropeId + "/launches", USER, null), HttpStatus.OK);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", USER, training(SVEN, null, 4)), HttpStatus.OK);
        JsonNode day = json(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", USER, training(SARA, null, 2)));

        // the logbook of the winch lists the students of the day
        String entryId = day.get("logbookEntryId").asText();
        String details = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null)).get("details").asText();
        Assertions.assertThat(details).contains("Ausbildung", "• Schüler, Sven – 4 Schlepps (Ausbilder: Test, Tina)", "• Anfang, Sara – 2 Schlepps");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM maintenance_logbook_entry WHERE aircraft_id = ?", Integer.class, winch))
                .isEqualTo(2);

        JsonNode overview = setRoles(SVEN, false, false);
        Assertions.assertThat(ids(overview.get("students"))).containsExactly(SARA);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM winch_training WHERE student_id = ?", Integer.class, SVEN)).isZero();
        // the earlier day had nothing else: gone with its logbook entry; today stays without Sven
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM winch_day WHERE id = 'wt-empty'", Integer.class)).isZero();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM maintenance_logbook_entry WHERE aircraft_id = ?", Integer.class, winch))
                .isEqualTo(1);
        details = json(call(HttpMethod.GET, "maintenance/logbook/" + entryId, USER, null)).get("details").asText();
        Assertions.assertThat(details).contains("Anfang, Sara").doesNotContain("Sven");
        day = json(call(HttpMethod.GET, "maintenance/winch/days/today", USER, null));
        Assertions.assertThat(ids(day.get("training").get("students"))).containsExactly(SARA);

        // granting the role again starts from zero
        overview = setRoles(SVEN, false, true);
        Assertions.assertThat(student(overview, SVEN).get("launches").asLong()).isZero();

        // revoking the instructor role keeps what the instructor entered
        overview = setRoles(TINA, false, false);
        Assertions.assertThat(student(overview, SARA).get("launches").asLong()).isEqualTo(2);
        Assertions.assertThat(student(overview, SARA).get("entries").get(0).get("instructorName").asText()).isEqualTo("Test, Tina");
    }

    @Test
    void testDeletingAMemberDeletesTheirRolesAndLaunchesAndKeepsTheInstructorName() throws Exception {
        setUpRoles();
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", USER, training(SVEN, null, 4)), HttpStatus.OK);
        expectStatus(call(HttpMethod.POST, "maintenance/winch/days/" + today() + "/trainings", ADMIN, training(SARA, IVO, 3)), HttpStatus.OK);

        expectStatus(call(HttpMethod.DELETE, "participant/delete/" + SVEN, ADMIN, null), HttpStatus.OK);
        expectStatus(call(HttpMethod.DELETE, "participant/delete/" + IVO, ADMIN, null), HttpStatus.OK);

        JsonNode overview = json(call(HttpMethod.GET, "winch-training", ADMIN, null));
        Assertions.assertThat(ids(overview.get("students"))).containsExactly(SARA);
        Assertions.assertThat(ids(overview.get("instructors"))).containsExactly(TINA);
        Assertions.assertThat(student(overview, SARA).get("entries").get(0).get("instructorName").asText()).isEqualTo("Instruktor, Ivo");
        JsonNode trainings = json(call(HttpMethod.GET, "maintenance/winch/days/today", ADMIN, null)).get("training").get("trainings");
        Assertions.assertThat(trainings).hasSize(1);
        Assertions.assertThat(trainings.get(0).get("instructor").get("id").isNull()).isTrue();
        Assertions.assertThat(trainings.get(0).get("instructor").get("name").asText()).isEqualTo("Instruktor, Ivo");
    }

    /** Creates the winch as equipment of the defect book and links the winch book to it; answers its id. */
    private String linkWinch() throws Exception {
        ResponseEntity<String> created = call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", "OTHER", "type", "Winde", "registration", "Winde 1"));
        expectStatus(created, HttpStatus.CREATED);
        String winch = json(created).get("id").asText();
        expectStatus(call(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", ADMIN, Map.of("aircraftId", winch)), HttpStatus.OK);
        return winch;
    }
}
