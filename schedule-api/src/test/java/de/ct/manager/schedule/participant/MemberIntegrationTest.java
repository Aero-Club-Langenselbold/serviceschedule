package de.ct.manager.schedule.participant;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import tools.jackson.databind.JsonNode;

/**
 * Members and the service plans: member statuses (settings), the right "Mitglieder-Admin", the default answer of a
 * member, the import (status, services, changes) and the availability matrix of a plan.
 */
@SuppressWarnings("null")
class MemberIntegrationTest extends AbstractIntegrationTest {

    /** test@test.com, a member (ROLE_USER) */
    private static final String USER_ID = "1234";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        // Hibernate recreates the schema of the tests: the statuses of the migration are not there
        jdbcTemplate.update("INSERT INTO member_status (id, version, name, add_to_schedule, default_available, position) VALUES "
                + "('ms-1', 0, 'Aktiv', true, true, 0), ('ms-2', 0, 'Passiv', true, false, 1), ('ms-3', 0, 'Foerdernd', false, false, 2)");
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES "
                + "('m-sv1', 0, 'Windenfahrer', false), ('m-sv2', 0, 'Kuechendienst', true)");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM date_participant_availability");
        jdbcTemplate.update("DELETE FROM service_date");
        jdbcTemplate.update("DELETE FROM plan");
        jdbcTemplate.update("DELETE FROM participant_service");
        jdbcTemplate.update("DELETE FROM participant");
        jdbcTemplate.update("DELETE FROM service");
        jdbcTemplate.update("DELETE FROM member_status");
        jdbcTemplate.update("DELETE FROM tenant_membership_permission WHERE membership_id = ?", USER_ID);
        jdbcTemplate.update("DELETE FROM common_settings WHERE id = 'm-min'");
    }

    private void grant(String permission) {
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, ?)", USER_ID, permission);
    }

    private void member(String id, String firstname, String email, String status, String override, String... serviceIds) {
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth, member_status, availability_override) "
                + "VALUES (?, 0, ?, 'Muster', ?, '1980-01-01', ?, ?)", id, firstname, email, status, override);
        for (String serviceId : serviceIds) {
            jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id, min_assignments, max_assignments) VALUES (?, ?, 2, 5)", id, serviceId);
        }
    }

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private JsonNode byEmail(JsonNode participants, String email) {
        for (JsonNode participant : participants) {
            if (participant.get("email").asText().equals(email)) {
                return participant;
            }
        }
        throw new AssertionError("no participant " + email);
    }

    // --- member statuses

    @Test
    void testScheduleAdministratorsMaintainTheMemberStatuses() {
        member("m-1", "Eva", "eva@test.de", "Ehrenmitglied", null);

        JsonNode saved = json(call(HttpMethod.PUT, "settings/member-statuses", UserRole.ROLE_ADMIN, Map.of("statuses", List.of(
                Map.of("name", "Aktiv", "addToSchedule", true, "defaultAvailable", false),
                Map.of("name", "Schnupper", "addToSchedule", true, "defaultAvailable", true)))));

        Assertions.assertThat(saved.findValuesAsString("name")).containsExactly("Aktiv", "Schnupper", "Ehrenmitglied");
        Assertions.assertThat(saved.get(0).get("id").asText()).isEqualTo("ms-1");
        Assertions.assertThat(saved.get(0).get("defaultAvailable").asBoolean()).isFalse();
        // a status only members have is listed, not configured
        Assertions.assertThat(saved.get(2).get("configured").asBoolean()).isFalse();
        Assertions.assertThat(saved.get(2).get("members").asLong()).isEqualTo(1);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_status", Long.class)).isEqualTo(2);
    }

    @Test
    void testDuplicateOrBlankStatusesAreRefused() {
        Assertions.assertThat(call(HttpMethod.PUT, "settings/member-statuses", UserRole.ROLE_ADMIN, Map.of("statuses", List.of(
                Map.of("name", "Aktiv", "addToSchedule", true, "defaultAvailable", true),
                Map.of("name", " AKTIV ", "addToSchedule", false, "defaultAvailable", false)))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "settings/member-statuses", UserRole.ROLE_ADMIN, Map.of("statuses", List.of(
                Map.of("name", "", "addToSchedule", true, "defaultAvailable", true)))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_status", Long.class)).isEqualTo(3);
    }

    @Test
    void testMemberAdministratorsReadTheStatusesButDoNotChangeThem() {
        Assertions.assertThat(call(HttpMethod.GET, "settings/member-statuses", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        grant("PERMISSION_MEMBER_MANAGE");

        Assertions.assertThat(json(call(HttpMethod.GET, "settings/member-statuses", UserRole.ROLE_USER, null)).findValuesAsString("name"))
                .containsExactly("Aktiv", "Passiv", "Foerdernd");
        Assertions.assertThat(call(HttpMethod.PUT, "settings/member-statuses", UserRole.ROLE_USER, Map.of("statuses", List.of())).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    // --- member list

    @Test
    void testMemberAdministratorsManageTheMemberList() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null);
        Assertions.assertThat(call(HttpMethod.GET, "participant/list", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.GET, "participant/page", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        grant("PERMISSION_MEMBER_MANAGE");

        Assertions.assertThat(json(call(HttpMethod.GET, "participant/list", UserRole.ROLE_USER, null)).findValuesAsString("email")).containsExactly("anna@test.de");
        Assertions.assertThat(json(call(HttpMethod.GET, "participant/page", UserRole.ROLE_USER, null)).get("totalElements").asLong()).isEqualTo(1);
        // the member administrator edits a member
        JsonNode anna = json(call(HttpMethod.GET, "participant/fetch/m-1", UserRole.ROLE_USER, null));
        Map<String, Object> edited = objectMapper.convertValue(anna, Map.class);
        edited.put("memberStatus", "Passiv");
        Assertions.assertThat(json(call(HttpMethod.POST, "participant/save", UserRole.ROLE_USER, edited)).get("memberStatus").asText()).isEqualTo("Passiv");
    }

    @Test
    void testTheDefaultAnswerComesFromTheStatusUnlessTheMemberOverridesIt() {
        member("m-1", "Anna", "anna@test.de", "aktiv", null, "m-sv1");
        member("m-2", "Paul", "paul@test.de", "Passiv", null, "m-sv1");
        member("m-3", "Petra", "petra@test.de", "Passiv", "AVAILABLE", "m-sv1");
        member("m-4", "Anton", "anton@test.de", "Aktiv", "UNAVAILABLE", "m-sv1");
        member("m-5", "Eva", "eva@test.de", "Ehrenmitglied", null, "m-sv1");

        JsonNode list = json(call(HttpMethod.GET, "participant/list", UserRole.ROLE_ADMIN, null));

        Assertions.assertThat(byEmail(list, "anna@test.de").get("defaultAvailability").asText()).isEqualTo("AVAILABLE");
        Assertions.assertThat(byEmail(list, "paul@test.de").get("defaultAvailability").asText()).isEqualTo("UNAVAILABLE");
        Assertions.assertThat(byEmail(list, "petra@test.de").get("defaultAvailability").asText()).isEqualTo("AVAILABLE");
        Assertions.assertThat(byEmail(list, "anton@test.de").get("defaultAvailability").asText()).isEqualTo("UNAVAILABLE");
        Assertions.assertThat(byEmail(list, "eva@test.de").get("defaultAvailability").asText()).isEqualTo("UNAVAILABLE");
        // the members' own availability page reads it, too
        member("m-6", "Max", "Test@test.com", "Aktiv", null, "m-sv1");
        Assertions.assertThat(json(call(HttpMethod.GET, "participant/fetchByMail/Test@test.com", UserRole.ROLE_USER, null))
                .get("defaultAvailability").asText()).isEqualTo("AVAILABLE");
    }

    /** Nobody reads the data of others or answers for them without a right, and the answer tells nothing about them. */
    @Test
    void testMembersOnlyReadAndAnswerForThemselves() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1");
        member("m-6", "Max", "Test@test.com", "Aktiv", null, "m-sv1");
        for (String email : List.of("anna@test.de", "nobody@test.de")) {
            Assertions.assertThat(call(HttpMethod.GET, "participant/fetchByMail/" + email, UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            Assertions.assertThat(call(HttpMethod.GET, "participant/fetchByMail/" + email, UserRole.ROLE_ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        jdbcTemplate.update("INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('m-min', 0, 'min_participation_count', '0')");
        jdbcTemplate.update("INSERT INTO plan (id, version, name, date_from, date_until, published) VALUES ('m-pl', 0, 'Saison', '2099-03-01', '2099-10-31', true)");
        jdbcTemplate.update("INSERT INTO plan_entry (id, version, plan_id, service_id, participant_id, start_time, end_time) "
                + "VALUES ('m-pe', 0, 'm-pl', 'm-sv1', 'm-1', '2099-05-01 09:00:00', '2099-05-01 12:00:00')");
        try {
            java.util.function.Function<String, Map<String, Object>> answer = id -> Map.of("date", "2099-05-01", "participant", Map.of("id", id));
            Assertions.assertThat(call(HttpMethod.POST, "plan/participantAvailability/save/m-pl", UserRole.ROLE_ADMIN, List.of(answer.apply("m-1"))).getStatusCode())
                    .isEqualTo(HttpStatus.OK);
            for (List<Map<String, Object>> others : List.of(List.of(answer.apply("m-1")), List.of(answer.apply("m-6"), answer.apply("m-1")), List.of(answer.apply("unknown")))) {
                Assertions.assertThat(call(HttpMethod.POST, "plan/participantAvailability/save/m-pl", UserRole.ROLE_USER, others).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            }
            Assertions.assertThat(call(HttpMethod.POST, "plan/participantAvailability/save/m-pl", UserRole.ROLE_USER, List.of(answer.apply("m-6"))).getStatusCode())
                    .isEqualTo(HttpStatus.OK);
            Assertions.assertThat(jdbcTemplate.queryForList("SELECT participant_id FROM date_participant_availability", String.class)).containsExactlyInAnyOrder("m-1", "m-6");

            // every member reads the plans: names, but neither the key to register with nor private data
            for (String path : List.of("plan/fetch/m-pl", "plan/list", "plan/participantAvailability/fetch/m-pl")) {
                String body = call(HttpMethod.GET, path, UserRole.ROLE_USER, null).getBody();
                Assertions.assertThat(body).as(path).contains("Anna").doesNotContain("registrationKey", "dateOfBirth", "anna@test.de", "memberStatus", "mobileNumber", "phoneNumber");
            }
        } finally {
            jdbcTemplate.update("DELETE FROM date_participant_availability");
            jdbcTemplate.update("DELETE FROM plan_entry");
            jdbcTemplate.update("DELETE FROM plan");
            jdbcTemplate.update("DELETE FROM common_settings WHERE id = 'm-min'");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAMemberLeftWithoutServicesLosesTheOverride() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", "UNAVAILABLE", "m-sv1");
        Map<String, Object> anna = objectMapper.convertValue(json(call(HttpMethod.GET, "participant/fetch/m-1", UserRole.ROLE_ADMIN, null)), Map.class);

        // keeps the override while on the plans
        anna.put("memberStatus", "  Passiv ");
        JsonNode saved = json(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, anna));
        Assertions.assertThat(saved.get("availabilityOverride").asText()).isEqualTo("UNAVAILABLE");
        Assertions.assertThat(saved.get("memberStatus").asText()).isEqualTo("Passiv");

        anna = objectMapper.convertValue(saved, Map.class);
        anna.put("participantServices", List.of());
        // like the member list: "services" is a read only view of participantServices, setting it would add them again
        anna.remove("services");
        saved = json(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, anna));
        Assertions.assertThat(saved.get("availabilityOverride").isNull()).isTrue();
        // a service added later starts with the default of the status
        Assertions.assertThat(saved.get("defaultAvailability").asText()).isEqualTo("UNAVAILABLE");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTheRangeOfServicesIsSavedPerKindOfService() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1", "m-sv2");
        Map<String, Object> anna = objectMapper.convertValue(json(call(HttpMethod.GET, "participant/fetch/m-1", UserRole.ROLE_ADMIN, null)), Map.class);
        anna.remove("services");
        List<Map<String, Object>> services = (List<Map<String, Object>>) anna.get("participantServices");
        Assertions.assertThat(services).allSatisfy(ps -> {
            Assertions.assertThat(ps).containsEntry("minAssignments", 2).containsEntry("maxAssignments", 5).doesNotContainKey("autoAssign");
        });
        // the former limits of the member are gone
        Assertions.assertThat(anna).doesNotContainKeys("minAssignments", "maxAssignments");

        // winch 3 to 5, kitchen only on request (0/0)
        services.forEach(ps -> {
            boolean winch = ((Map<String, Object>) ps.get("service")).get("id").equals("m-sv1");
            ps.put("minAssignments", winch ? 3 : 0);
            ps.put("maxAssignments", winch ? 5 : 0);
        });
        JsonNode saved = json(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, anna));
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT service_id, min_assignments, max_assignments FROM participant_service WHERE participant_id = 'm-1' ORDER BY service_id"))
            .extracting(row -> row.get("SERVICE_ID") + ":" + row.get("MIN_ASSIGNMENTS") + "-" + row.get("MAX_ASSIGNMENTS"))
            .containsExactly("m-sv1:3-5", "m-sv2:0-0");

        // no maximum = no limit (saved again with the version of the answer)
        anna = objectMapper.convertValue(saved, Map.class);
        anna.remove("services");
        ((List<Map<String, Object>>) anna.get("participantServices")).forEach(ps -> ps.put("maxAssignments", null));
        Assertions.assertThat(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, anna).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT max_assignments FROM participant_service WHERE participant_id = 'm-1'", Integer.class))
            .containsOnlyNulls();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSavingAnOutdatedMemberKeepsTheServices() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1", "m-sv2");
        Map<String, Object> stale = objectMapper.convertValue(json(call(HttpMethod.GET, "participant/fetch/m-1", UserRole.ROLE_ADMIN, null)), Map.class);
        stale.remove("services");
        // somebody else saves the member in between
        Map<String, Object> other = objectMapper.convertValue(json(call(HttpMethod.GET, "participant/fetch/m-1", UserRole.ROLE_ADMIN, null)), Map.class);
        other.remove("services");
        other.put("firstname", "Anne");
        Assertions.assertThat(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, other).getStatusCode()).isEqualTo(HttpStatus.OK);

        stale.put("participantServices", List.of(((List<Object>) stale.get("participantServices")).get(0)));
        Assertions.assertThat(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, stale).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        // nothing of the outdated save arrived, the services are all still there
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT service_id FROM participant_service WHERE participant_id = 'm-1' ORDER BY service_id", String.class))
            .containsExactly("m-sv1", "m-sv2");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT firstname FROM participant WHERE id = 'm-1'", String.class)).isEqualTo("Anne");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnUnknownServiceKeepsTheServices() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1");
        Map<String, Object> anna = objectMapper.convertValue(json(call(HttpMethod.GET, "participant/fetch/m-1", UserRole.ROLE_ADMIN, null)), Map.class);
        anna.remove("services");
        anna.put("participantServices", List.of(Map.of("service", Map.of("id", "unknown"), "minAssignments", 1, "maxAssignments", 2)));
        Assertions.assertThat(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, anna).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT service_id FROM participant_service WHERE participant_id = 'm-1'", String.class))
            .containsExactly("m-sv1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAnInvalidRangeIsRefused() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1");
        Map<String, Object> anna = objectMapper.convertValue(json(call(HttpMethod.GET, "participant/fetch/m-1", UserRole.ROLE_ADMIN, null)), Map.class);
        anna.remove("services");
        Map<String, Object> winch = ((List<Map<String, Object>>) anna.get("participantServices")).get(0);

        for (Object[] range : new Object[][] {{4, 3}, {-1, 3}, {0, 100}, {100, null}}) {
            winch.put("minAssignments", range[0]);
            winch.put("maxAssignments", range[1]);
            Assertions.assertThat(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, anna).getStatusCode())
                .as("range %s-%s", range[0], range[1]).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        // nothing changed
        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT min_assignments, max_assignments FROM participant_service WHERE participant_id = 'm-1'"))
            .containsEntry("MIN_ASSIGNMENTS", 2).containsEntry("MAX_ASSIGNMENTS", 5);

        winch.put("minAssignments", 99);
        winch.put("maxAssignments", 99);
        Assertions.assertThat(call(HttpMethod.POST, "participant/save", UserRole.ROLE_ADMIN, anna).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void testTheRangeIsSetForEveryMemberWithTheService() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1", "m-sv2");
        member("m-2", "Bert", "bert@test.de", "Aktiv", null, "m-sv1");
        member("m-3", "Carl", "carl@test.de", "Aktiv", null, "m-sv2");

        ResponseEntity<String> response = call(HttpMethod.PUT, "participant/service-range", UserRole.ROLE_USER,
            Map.of("serviceId", "m-sv1", "minAssignments", 3, "maxAssignments", 4));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, 'PERMISSION_MEMBER_MANAGE')", USER_ID);
        response = call(HttpMethod.PUT, "participant/service-range", UserRole.ROLE_USER,
            Map.of("serviceId", "m-sv1", "minAssignments", 3, "maxAssignments", 4));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(response).get("updated").asInt()).isEqualTo(2);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT participant_id, service_id, min_assignments, max_assignments FROM participant_service ORDER BY participant_id, service_id"))
            .extracting(row -> row.get("PARTICIPANT_ID") + "|" + row.get("SERVICE_ID") + ":" + row.get("MIN_ASSIGNMENTS") + "-" + row.get("MAX_ASSIGNMENTS"))
            .containsExactly("m-1|m-sv1:3-4", "m-1|m-sv2:2-5", "m-2|m-sv1:3-4", "m-3|m-sv2:2-5");

        // no limit and only on request
        java.util.HashMap<String, Object> unlimited = new java.util.HashMap<>(Map.of("serviceId", "m-sv2", "minAssignments", 1));
        unlimited.put("maxAssignments", null);
        Assertions.assertThat(call(HttpMethod.PUT, "participant/service-range", UserRole.ROLE_ADMIN, unlimited).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT max_assignments FROM participant_service WHERE service_id = 'm-sv2'", Integer.class)).containsOnlyNulls();

        // unknown service, invalid ranges
        Assertions.assertThat(call(HttpMethod.PUT, "participant/service-range", UserRole.ROLE_ADMIN,
            Map.of("serviceId", "nope", "minAssignments", 1, "maxAssignments", 2)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "participant/service-range", UserRole.ROLE_ADMIN,
            Map.of("serviceId", "m-sv1", "minAssignments", 5, "maxAssignments", 4)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "participant/service-range", UserRole.ROLE_ADMIN,
            Map.of("serviceId", "m-sv1", "maxAssignments", 4)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT min_assignments FROM participant_service WHERE service_id = 'm-sv1'", Integer.class)).containsOnly(3);
    }

    @Test
    void testImportedServicesGetTheDefaultRangeOfTheSettings() {
        jdbcTemplate.update("INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES "
            + "('m-dmin', 0, 'default_min_assignments', '1'), ('m-dmax', 0, 'default_max_assignments', '3')");
        try {
            JsonNode created = importCsv("\"1\";\"Aktiv, Anna\";\"01.01.1990\";\"anna@test.de\";\"aktiv\";\"Windenfahrer\"").get("newParticipants");
            Assertions.assertThat(byEmail(created, "anna@test.de").get("participantServices").findValuesAsString("minAssignments")).containsOnly("1");
            Assertions.assertThat(byEmail(created, "anna@test.de").get("participantServices").findValuesAsString("maxAssignments")).containsOnly("3");

            call(HttpMethod.POST, "participant/import/accept", UserRole.ROLE_ADMIN, Map.of("participants", List.of(Map.of("firstname", "Bert",
                "lastname", "Neu", "email", "bert@test.de", "dateOfBirth", "1990-01-01T00:00:00.000Z", "serviceIds", List.of("m-sv1")))));
            Assertions.assertThat(jdbcTemplate.queryForMap("SELECT min_assignments, max_assignments FROM participant_service"))
                .containsEntry("MIN_ASSIGNMENTS", 1).containsEntry("MAX_ASSIGNMENTS", 3);
        } finally {
            jdbcTemplate.update("DELETE FROM common_settings WHERE id IN ('m-dmin', 'm-dmax')");
        }
    }

    @Test
    void testAcceptingAnImportKeepsTheRangeOfKeptServicesAndGivesNewOnesTheDefault() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1");
        jdbcTemplate.update("UPDATE participant_service SET min_assignments = 1, max_assignments = 1 WHERE participant_id = 'm-1'");

        Map<String, Object> anna = Map.of("firstname", "Anna", "lastname", "Muster", "email", "anna@test.de",
            "dateOfBirth", "1980-01-01T00:00:00.000Z", "serviceIds", List.of("m-sv1", "m-sv2"));
        Map<String, Object> bert = Map.of("firstname", "Bert", "lastname", "Neu", "email", "bert@test.de",
            "dateOfBirth", "1990-01-01T00:00:00.000Z", "serviceIds", List.of("m-sv1"));
        Assertions.assertThat(call(HttpMethod.POST, "participant/import/accept", UserRole.ROLE_ADMIN, Map.of("participants", List.of(anna, bert)))
            .getStatusCode()).isEqualTo(HttpStatus.OK);

        Assertions.assertThat(jdbcTemplate.queryForList("SELECT p.email, ps.service_id, ps.min_assignments, ps.max_assignments FROM participant_service ps "
                + "JOIN participant p ON p.id = ps.participant_id ORDER BY p.email, ps.service_id"))
            .extracting(row -> row.get("EMAIL") + "|" + row.get("SERVICE_ID") + ":" + row.get("MIN_ASSIGNMENTS") + "-" + row.get("MAX_ASSIGNMENTS"))
            .containsExactly("anna@test.de|m-sv1:1-1", "anna@test.de|m-sv2:2-5", "bert@test.de|m-sv1:2-5");
    }

    // --- import

    private JsonNode importCsv(String... rows) {
        StringBuilder csv = new StringBuilder("\"MitgliedsNr\";\"Name\";\"Geburtsdatum\";\"Mailadresse\";\"Mitgliedsstatus\";\"Funktionen\"\n");
        for (String row : rows) {
            csv.append(row).append('\n');
        }
        HttpHeaders headers = createHeadersWithToken(UserRole.ROLE_ADMIN);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(csv.toString().getBytes(StandardCharsets.ISO_8859_1)) {
            @Override
            public String getFilename() {
                return "members.csv";
            }
        });
        return json(restTemplate.exchange(createURLWithPort("participant/import"), HttpMethod.POST, new HttpEntity<>(body, headers), String.class));
    }

    @Test
    void testEveryMemberIsImportedButOnlyStatusesOnThePlansGetServices() {
        JsonNode diff = importCsv(
                "\"1\";\"Aktiv, Anna\";\"01.01.1990\";\"anna@test.de\";\"aktiv\";\"Windenfahrer\"",
                "\"2\";\"Goenner, Gerd\";\"01.01.1960\";\"gerd@test.de\";\"Foerdernd\";\"Windenfahrer\"",
                "\"3\";\"Ehre, Emil\";\"01.01.1950\";\"emil@test.de\";\"Ehrenmitglied\";\"\"");

        JsonNode created = diff.get("newParticipants");
        Assertions.assertThat(created.findValuesAsString("email")).containsExactly("anna@test.de", "gerd@test.de", "emil@test.de");
        Assertions.assertThat(created.findValuesAsString("memberStatus")).containsExactly("aktiv", "Foerdernd", "Ehrenmitglied");
        Assertions.assertThat(byEmail(created, "anna@test.de").get("services").findValuesAsString("servicename"))
                .containsExactlyInAnyOrder("Windenfahrer", "Kuechendienst");
        Assertions.assertThat(byEmail(created, "gerd@test.de").get("services")).isEmpty();
        Assertions.assertThat(byEmail(created, "emil@test.de").get("services")).isEmpty();
        // every service with the default range of 2 to 5 per plan
        Assertions.assertThat(byEmail(created, "anna@test.de").get("participantServices").findValuesAsString("minAssignments")).containsOnly("2");
        Assertions.assertThat(byEmail(created, "anna@test.de").get("participantServices").findValuesAsString("maxAssignments")).containsOnly("5");
        // nothing is saved by the import
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM participant", Long.class)).isZero();
    }

    @Test
    void testChangesMadeInTheMemberListShowUpInTheImport() {
        // edited in the member list: status "Passiv" and the service "Windenfahrer" removed by hand
        member("m-1", "Anna", "anna@test.de", "Passiv", null, "m-sv2");
        member("m-2", "Bert", "bert@test.de", "Aktiv", null, "m-sv1", "m-sv2");

        JsonNode diff = importCsv(
                "\"1\";\"Muster, Anna\";\"01.01.1980\";\"anna@test.de\";\"Aktiv\";\"Windenfahrer\"",
                "\"2\";\"Muster, Bert\";\"01.01.1980\";\"bert@test.de\";\"AKTIV\";\"Windenfahrer\"");

        Assertions.assertThat(diff.get("updatedParticipants").findValuesAsString("email")).containsExactly("anna@test.de");
        // the status is compared ignoring case
        Assertions.assertThat(diff.get("unchangedParticipants").findValuesAsString("email")).containsExactly("bert@test.de");
        JsonNode change = diff.get("changes").get(0);
        Assertions.assertThat(change.get("email").asText()).isEqualTo("anna@test.de");
        Assertions.assertThat(change.get("fields").valueStream().map(JsonNode::asText).toList()).containsExactly("memberStatus", "services");
        Assertions.assertThat(change.get("existing").get("memberStatus").asText()).isEqualTo("Passiv");
        Assertions.assertThat(change.get("existing").get("services").findValuesAsString("servicename")).containsExactly("Kuechendienst");
    }

    @Test
    void testTakingOverAnImportSetsTheStatusAndReplacesTheServices() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", "UNAVAILABLE", "m-sv1");
        member("m-2", "Gerd", "gerd@test.de", "Aktiv", "AVAILABLE", "m-sv1");

        JsonNode result = json(call(HttpMethod.POST, "participant/import/accept", UserRole.ROLE_ADMIN, Map.of("participants", List.of(
                Map.of("firstname", "Anna", "lastname", "Muster", "email", "anna@test.de", "dateOfBirth", "1980-01-01",
                        "memberStatus", "Passiv", "serviceIds", List.of("m-sv2")),
                Map.of("firstname", "Gerd", "lastname", "Muster", "email", "gerd@test.de", "dateOfBirth", "1980-01-01",
                        "memberStatus", "Foerdernd", "serviceIds", List.of()),
                Map.of("firstname", "Neu", "lastname", "Ling", "email", "neu@test.de", "dateOfBirth", "1990-01-01",
                        "serviceIds", List.of("m-sv2"))))));

        Assertions.assertThat(result.get("created").asInt()).isEqualTo(1);
        Assertions.assertThat(result.get("updated").asInt()).isEqualTo(2);
        Map<String, Object> anna = jdbcTemplate.queryForMap("SELECT member_status, availability_override FROM participant WHERE id = 'm-1'");
        Assertions.assertThat(anna).containsEntry("MEMBER_STATUS", "Passiv").containsEntry("AVAILABILITY_OVERRIDE", "UNAVAILABLE");
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT service_id FROM participant_service WHERE participant_id = 'm-1'", String.class))
                .containsExactly("m-sv2");
        // left the plans: no services, no override
        Map<String, Object> gerd = jdbcTemplate.queryForMap("SELECT member_status, availability_override FROM participant WHERE id = 'm-2'");
        Assertions.assertThat(gerd).containsEntry("MEMBER_STATUS", "Foerdernd");
        Assertions.assertThat(gerd.get("AVAILABILITY_OVERRIDE")).isNull();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM participant_service WHERE participant_id = 'm-2'", Long.class)).isZero();
        // a status the import does not know stays unknown
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT member_status FROM participant WHERE email = 'neu@test.de'", String.class)).isNull();
    }

    @Test
    void testMemberAdministratorsImport() {
        Assertions.assertThat(call(HttpMethod.POST, "participant/import/accept", UserRole.ROLE_USER, Map.of("participants", List.of()))
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        grant("PERMISSION_MEMBER_MANAGE");

        Assertions.assertThat(json(call(HttpMethod.POST, "participant/import/accept", UserRole.ROLE_USER, Map.of("participants", List.of())))
                .get("created").asInt()).isZero();
    }

    // --- availability matrix

    private void plan() {
        jdbcTemplate.update("INSERT INTO plan (id, version, name, description, date_from, date_until, published) "
                + "VALUES ('m-pl', 0, 'Saison', NULL, '2026-05-01', '2026-05-31', false)");
        jdbcTemplate.update("INSERT INTO service_date (id, version, date, service_id, plan_id, mandatory_assignees, start_time, end_time) VALUES "
                + "('m-sd1', 0, '2026-05-09', 'm-sv1', 'm-pl', 1, '09:00:00', '18:00:00'), "
                + "('m-sd2', 0, '2026-05-02', 'm-sv1', 'm-pl', 1, '09:00:00', '18:00:00'), "
                + "('m-sd3', 0, '2026-05-02', 'm-sv2', 'm-pl', 1, '09:00:00', '18:00:00')");
    }

    @Test
    void testTheAvailabilityMatrixListsOnlyMembersOnThePlans() {
        plan();
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1");
        member("m-2", "Paul", "paul@test.de", "Passiv", null, "m-sv1", "m-sv2");
        // not on the plans (any more), although they answered once
        member("m-3", "Gerd", "gerd@test.de", "Foerdernd", null);
        jdbcTemplate.update("INSERT INTO date_participant_availability (id, version, date, requested_service_id, participant_id, plan_id) VALUES "
                + "('m-a1', 0, '2026-05-02', NULL, 'm-1', 'm-pl'), "
                + "('m-a2', 0, '2026-05-09', 'm-sv2', 'm-2', 'm-pl'), "
                + "('m-a3', 0, '2026-05-09', NULL, 'm-3', 'm-pl')");

        JsonNode matrix = json(call(HttpMethod.GET, "plan/availabilities/m-pl", UserRole.ROLE_ADMIN, null));

        Assertions.assertThat(matrix.get("dates")).hasSize(2);
        Assertions.assertThat(matrix.get("participants").findValuesAsString("id")).containsExactly("m-1", "m-2");
        JsonNode paul = matrix.get("participants").get(1);
        Assertions.assertThat(paul.get("defaultAvailability").asText()).isEqualTo("UNAVAILABLE");
        Assertions.assertThat(paul.get("serviceIds").valueStream().map(JsonNode::asText).toList()).containsExactlyInAnyOrder("m-sv1", "m-sv2");
        Assertions.assertThat(paul.has("email")).isFalse();
        Assertions.assertThat(matrix.get("participants").get(0).get("defaultAvailability").asText()).isEqualTo("AVAILABLE");
        JsonNode answers = matrix.get("availabilities");
        Assertions.assertThat(answers.findValuesAsString("participantId")).containsExactlyInAnyOrder("m-1", "m-2");
        Assertions.assertThat(answers.findValues("requestedServiceId").stream().map(node -> node.isNull() ? null : node.asText()).toList())
                .containsExactlyInAnyOrder(null, "m-sv2");
    }

    @Test
    void testTheAvailabilityMatrixIsForScheduleAdministrators() {
        plan();
        Assertions.assertThat(call(HttpMethod.GET, "plan/availabilities/m-pl", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.GET, "plan/availabilities/unknown", UserRole.ROLE_ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void testSavingAnswersReplacesOnlyTheOnesOfTheGivenMembers() {
        plan();
        jdbcTemplate.update("INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('m-min', 0, 'min_participation_count', '0')");
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1");
        member("m-2", "Paul", "paul@test.de", "Passiv", null, "m-sv1");
        jdbcTemplate.update("INSERT INTO date_participant_availability (id, version, date, requested_service_id, participant_id, plan_id) VALUES "
                + "('m-a1', 0, '2026-05-02', NULL, 'm-1', 'm-pl'), "
                + "('m-a2', 0, '2026-05-09', NULL, 'm-2', 'm-pl')");

        ResponseEntity<String> response = call(HttpMethod.POST, "plan/participantAvailability/save/m-pl", UserRole.ROLE_ADMIN, List.of(
                Map.of("date", "2026-05-09", "participant", Map.of("id", "m-1"), "requestedService", Map.of("id", "m-sv1")),
                Map.of("date", "2026-05-02", "participant", Map.of("id", "m-1"))));

        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM date_participant_availability WHERE participant_id = 'm-1'", Long.class)).isEqualTo(2);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM date_participant_availability WHERE participant_id = 'm-1' AND requested_service_id = 'm-sv1'",
                Long.class)).isEqualTo(1);
        // Paul's answer stays
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM date_participant_availability WHERE participant_id = 'm-2'", Long.class)).isEqualTo(1);
    }

    @Test
    void testTheMemberListHidesTheChosenStatusesIgnoringCaseAndSpaces() {
        member("m-1", "Anna", "anna@test.de", "Aktiv", null, "m-sv1");
        member("m-2", "Paul", "paul@test.de", "Passiv", null);
        member("m-3", "Fritz", "fritz@test.de", "Foerdernd", null);
        member("m-4", "Frida", "frida@test.de", " foerdernd ", null);
        member("m-5", "Otto", "otto@test.de", null, null);
        grant("PERMISSION_MEMBER_MANAGE");

        Assertions.assertThat(firstnames("/participant/page?sort=firstname,asc", UserRole.ROLE_USER))
                .containsExactly("Anna", "Frida", "Fritz", "Otto", "Paul");
        Assertions.assertThat(firstnames("/participant/page?sort=firstname,asc&hideStatus=FOERDERND", UserRole.ROLE_USER))
                .containsExactly("Anna", "Otto", "Paul");
        Assertions.assertThat(firstnames("/participant/page?sort=firstname,asc&hideStatus=Foerdernd&hideStatus=passiv&hideNoStatus=true", UserRole.ROLE_USER))
                .containsExactly("Anna");
        // together with the search; an unknown status hides nothing
        Assertions.assertThat(firstnames("/participant/page?sort=firstname,asc&search=fr&hideStatus=Foerdernd", UserRole.ROLE_USER)).isEmpty();
        Assertions.assertThat(firstnames("/participant/page?sort=firstname,asc&hideStatus=Ehrenmitglied", UserRole.ROLE_USER)).hasSize(5);
        // the total counts only the shown members (paging)
        JsonNode page = json(call(HttpMethod.GET, "/participant/page?size=2&hideStatus=Foerdernd", UserRole.ROLE_USER, null));
        Assertions.assertThat(page.get("totalElements").asInt()).isEqualTo(3);
    }

    private List<String> firstnames(String path, UserRole role) {
        JsonNode page = json(call(HttpMethod.GET, path, role, null));
        List<String> names = new java.util.ArrayList<>();
        page.get("content").forEach(node -> names.add(node.get("firstname").asString()));
        return names;
    }
}
