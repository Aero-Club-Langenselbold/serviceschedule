package de.ct.manager.schedule.plugins;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import de.ct.manager.schedule.authentication.LoginRequest;
import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.plugins.vf.VFConnector;
import de.ct.manager.schedule.plugins.vf.VFMember;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** Participant import from the Vereinsflieger member list; Vereinsflieger itself is mocked. */
@SuppressWarnings("null")
class VFMemberImportIntegrationTest extends AbstractIntegrationTest {

    @MockitoBean
    private VFConnector vfConnector;

    @MockitoBean
    private VFApiKeyStore apiKeyStore;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private static final Map<String, String> CREDENTIALS = Map.of("username", "admin@test.de", "password", "vf-passwort", "authSecret", "123456");

    private ResponseEntity<String> importMembers(UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("participant/import/vereinsflieger"), HttpMethod.POST,
                new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-participants.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = "DELETE FROM participant", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testScheduleAdministratorsImportTheMemberList() {
        when(apiKeyStore.isEnabled()).thenReturn(true);
        when(vfConnector.listMembers(any(LoginRequest.class))).thenReturn(List.of(
                new VFMember("1", "Donald", "Duck", "DONALD@angermanagementissues.com", null, null, LocalDate.of(1934, 6, 9), LocalDate.of(1950, 1, 1),
                        null, "Aktiv", List.of(), List.of(), List.of("Windenfahrer")),
                new VFMember("2", "Daisy", "Duck", "daisy@test.de", null, null, LocalDate.of(1940, 1, 1), null, null, "Aktiv", List.of(), List.of(), List.of())));

        ResponseEntity<String> response = importMembers(UserRole.ROLE_ADMIN, CREDENTIALS);

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody())
                .contains("\"newParticipants\":[{")
                .contains("daisy@test.de")
                .contains("\"memberSince\":\"1950-01-01\"")
                .contains("\"attributeMappings\":[{\"kind\":\"FUNCTION\",\"value\":\"Windenfahrer\",\"members\":1,\"service\":null}]")
                .contains("mickey@funwithtests.com");
        verify(vfConnector).listMembers(new LoginRequest("admin@test.de", "vf-passwort", "123456", null));
        // nothing is saved by the import
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("participant/list"), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_ADMIN)), String.class).getBody()).doesNotContain("daisy@test.de");
    }

    @Test
    void testWithoutApiKeyNothingIsSentToVereinsflieger() {
        when(apiKeyStore.isEnabled()).thenReturn(false);

        Assertions.assertThat(importMembers(UserRole.ROLE_ADMIN, CREDENTIALS).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(vfConnector, never()).listMembers(any(LoginRequest.class));
    }

    @Test
    void testMembersMayNotImportAndCredentialsAreRequired() {
        when(apiKeyStore.isEnabled()).thenReturn(true);

        Assertions.assertThat(importMembers(UserRole.ROLE_USER, CREDENTIALS).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(importMembers(UserRole.ROLE_ADMIN, Map.of("username", "admin@test.de")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(vfConnector, never()).listMembers(any(LoginRequest.class));
    }

    @Test
    void testWithoutCredentialsTheSessionOfTheSignInIsUsed() {
        when(apiKeyStore.isEnabled()).thenReturn(true);
        when(vfConnector.listMembers("admin@test.de")).thenReturn(List.of());

        Assertions.assertThat(importMembers(UserRole.ROLE_ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(importMembers(UserRole.ROLE_ADMIN, Map.of()).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(vfConnector, org.mockito.Mockito.times(2)).listMembers("admin@test.de");
        verify(vfConnector, never()).listMembers(any(LoginRequest.class));
    }

    @Test
    void testWithoutUsableSessionTheCredentialsAreAskedFor() {
        when(apiKeyStore.isEnabled()).thenReturn(true);
        when(vfConnector.listMembers("admin@test.de")).thenThrow(new de.ct.manager.schedule.plugins.vf.VFSessionExpiredException("x"));

        Assertions.assertThat(importMembers(UserRole.ROLE_ADMIN, Map.of()).getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_REQUIRED);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-participants-full.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testAllImportedParticipantsAreTakenOverAtOnce() {
        List<Map<String, Object>> participants = List.of(
                // changed: name, entry date and services; keeps id and the range of kept services
                Map.of("firstname", "Donald", "lastname", "Duck-Neu", "email", "donald@angermanagementissues.com",
                        "dateOfBirth", "1934-06-09T00:00:00.000Z", "memberSince", "1950-01-01", "mobileNumber", " 0173 1234567 ", "serviceIds", List.of("5111", "5112")),
                Map.of("firstname", "Daisy", "lastname", "Duck", "email", "daisy@test.de",
                        "dateOfBirth", "1940-01-01T00:00:00.000Z", "serviceIds", List.of("5113")));

        ResponseEntity<String> response = restTemplate.exchange(createURLWithPort("participant/import/accept"), HttpMethod.POST,
                new HttpEntity<>(Map.of("participants", participants), createHeadersWithToken(UserRole.ROLE_ADMIN)), String.class);

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isEqualTo("{\"created\":1,\"updated\":1,\"usersCreated\":2}");
        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT lastname, member_since, mobile_number FROM participant WHERE id = '4711'"))
                .containsEntry("LASTNAME", "Duck-Neu")
                .containsEntry("MOBILE_NUMBER", "0173 1234567")
                .containsEntry("MEMBER_SINCE", java.sql.Date.valueOf("1950-01-01"));
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT service_id FROM participant_service WHERE participant_id = '4711' AND max_assignments IS NULL", String.class))
                .as("kept services keep their range").contains("5111");
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT service_id FROM participant_service WHERE participant_id = '4711'", String.class))
                .containsExactlyInAnyOrder("5111", "5112");
        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT ps.min_assignments, ps.max_assignments, ps.service_id FROM participant p "
                + "JOIN participant_service ps ON ps.participant_id = p.id WHERE p.email = 'daisy@test.de'"))
                .containsEntry("MIN_ASSIGNMENTS", 2).containsEntry("MAX_ASSIGNMENTS", 5).containsEntry("SERVICE_ID", "5113");
    }

    @Test
    void testTakingOverNeedsTheRightAndValidParticipants() {
        Map<String, Object> valid = Map.of("participants", List.of());
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("participant/import/accept"), HttpMethod.POST,
                new HttpEntity<>(valid, createHeadersWithToken(UserRole.ROLE_USER)), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Map<String, Object> body = Map.of("participants", List.of(Map.of("firstname", "", "lastname", "Duck", "email", "x@test.de", "dateOfBirth", "1940-01-01")));
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("participant/import/accept"), HttpMethod.POST,
                new HttpEntity<>(body, createHeadersWithToken(UserRole.ROLE_ADMIN)), String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
