package de.ct.manager.schedule.tenant;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;

/**
 * Administrators and member administrators of a club learn nothing about the members and accounts of another one and change
 * nothing there. Everything is done twice: for the address of somebody who is a member with an account of the other club, and
 * for one nobody knows. The answers have to be the same. What else belongs to it: reading ({@link ClubReadsIntegrationTest}),
 * ids ({@link ForeignIdsIntegrationTest}), leaving a club (ClubUsersIntegrationTest), signing in, registering, changing the
 * club while impersonating (ClubSignInIntegrationTest), the admin access (AdminAccessIntegrationTest).
 */
class MemberDataIntegrationTest extends AbstractTwoClubsIntegrationTest {

    /** A member with account of the other club only, whose address has the length of the unknown one. */
    private static final String ELSEWHERE = "elsewhere@test.com";
    private static final String NOWHERE = "nooneever@test.com";
    private static final String HASH = "$2a$10$Q1IgxolRTprePVQ14YA/rOy53I.6/KcWJbYgP98DH21KlogBlKmKi";

    @BeforeEach
    void somebodyOfTheOtherClub() {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('elsewhere', 0, ?, ?)", ELSEWHERE, HASH);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, display_name) VALUES ('m-elsewhere', 0, ?, 'elsewhere', 'Secret, Susi')", OTHER);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-elsewhere', 'ROLE_ADMIN')");
        jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth, member_status, registration_key) "
                + "VALUES ('p-elsewhere', 0, ?, 'Susi', 'Secret', ?, '1977-07-07', 'Secret status', 'secret-key')", OTHER, ELSEWHERE);
        // member administrator here, so without the rights of an administrator
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_MEMBER_MANAGE')");
    }

    @AfterEach
    @Override
    void cleanUp() {
        for (String table : List.of("tenant_membership_permission", "tenant_membership_role")) {
            jdbcTemplate.update("DELETE FROM " + table + " WHERE membership_id IN (SELECT id FROM tenant_membership WHERE user_id NOT IN ('1234', '5678'))");
        }
        jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE user_id NOT IN ('1234', '5678')");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id NOT IN ('1234', '5678')");
        super.cleanUp();
    }

    private ResponseEntity<String> call(UserRole role, HttpMethod method, String path, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    /** The answer without the address it is about and without made up ids, keys and times. */
    private static String neutral(ResponseEntity<String> response) {
        return response.getStatusCode() + " " + String.valueOf(response.getBody()).replace(ELSEWHERE, "ADDRESS").replace(NOWHERE, "ADDRESS")
                .replaceAll("[0-9a-f]{8}-[0-9a-f-]{27}", "ID").replaceAll("\"userId\":\"[^\"]+\"|\"id\":\"elsewhere\"", "\"id\":\"ID\"")
                .replaceAll("\"token\":\"[^\"]+\"", "TOKEN").replaceAll("\"[a-zA-Z]+At\":\"[^\"]+\"", "TIME");
    }

    private ResponseEntity<String> importCsv(String email) {
        HttpHeaders headers = createHeadersWithToken(UserRole.ROLE_USER);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(("header\n1;Neu, Nina;01.01.1990;" + email + ";Aktiv;").getBytes(StandardCharsets.ISO_8859_1)) {
            @Override
            public String getFilename() {
                return "members.csv";
            }
        });
        return restTemplate.exchange(createURLWithPort("participant/import"), HttpMethod.POST, new HttpEntity<>(form, headers), String.class);
    }

    private Map<String, Object> elsewhere() {
        return Map.of("account", jdbcTemplate.queryForMap("SELECT * FROM auth_user WHERE id = 'elsewhere'").toString(),
                "membership", jdbcTemplate.queryForMap("SELECT * FROM tenant_membership WHERE id = 'm-elsewhere'").toString(),
                "roles", jdbcTemplate.queryForList("SELECT role FROM tenant_membership_role WHERE membership_id = 'm-elsewhere'").toString(),
                "member", jdbcTemplate.queryForMap("SELECT * FROM participant WHERE id = 'p-elsewhere'").toString());
    }

    private void assertAlike(ResponseEntity<String> elsewhere, ResponseEntity<String> nowhere, HttpStatus status) {
        Assertions.assertThat(nowhere.getStatusCode()).as(nowhere.getBody()).isEqualTo(status);
        Assertions.assertThat(neutral(elsewhere)).isEqualTo(neutral(nowhere));
        Assertions.assertThat(String.valueOf(elsewhere.getBody())).doesNotContainIgnoringCase("secret");
    }

    @Test
    void testTheMemberListFindsNobodyOfAnotherClub() {
        for (UserRole role : List.of(UserRole.ROLE_USER, UserRole.ROLE_ADMIN)) {
            for (String search : List.of("Secret", "Susi", "elsewhere", ELSEWHERE)) {
                JsonNode found = objectMapper.readTree(call(role, HttpMethod.GET, "participant/page?search=" + search, null).getBody());
                Assertions.assertThat(found.get("totalElements").asInt()).as(role + " " + search).isZero();
            }
            assertAlike(call(role, HttpMethod.GET, "participant/fetchByMail/" + ELSEWHERE, null), call(role, HttpMethod.GET, "participant/fetchByMail/" + NOWHERE, null), HttpStatus.OK);
            // a status only used there is not offered here
            Assertions.assertThat(call(role, HttpMethod.GET, "settings/member-statuses", null).getBody()).doesNotContain("Secret status");
        }
        Assertions.assertThat(call(UserRole.ROLE_ADMIN, HttpMethod.GET, "user/page?search=Susi", null).getBody()).contains("\"totalElements\":0");
    }

    @Test
    void testTheImportComparesWithTheOwnMembersOnly() {
        Map<String, Object> before = elsewhere();

        assertAlike(importCsv(ELSEWHERE), importCsv(NOWHERE), HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(importCsv(ELSEWHERE).getBody()).get("newParticipants")).hasSize(1);

        // taken over, everybody becomes a user: the account of the other club is joined silently
        ResponseEntity<String> elsewhere = call(UserRole.ROLE_USER, HttpMethod.POST, "participant/import/accept", accept(ELSEWHERE));
        assertAlike(elsewhere, call(UserRole.ROLE_USER, HttpMethod.POST, "participant/import/accept", accept(NOWHERE)), HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(elsewhere.getBody()).get("usersCreated").asInt()).isOne();
        assertAlike(importCsv(ELSEWHERE), importCsv(NOWHERE), HttpStatus.OK);

        // the users page shows both alike, with the name and the state of this club
        assertAlike(call(UserRole.ROLE_ADMIN, HttpMethod.GET, "user/page?search=" + ELSEWHERE, null), call(UserRole.ROLE_ADMIN, HttpMethod.GET, "user/page?search=" + NOWHERE, null),
                HttpStatus.OK);
        Assertions.assertThat(elsewhere()).isEqualTo(before);
    }

    private static Map<String, Object> accept(String email) {
        return Map.of("participants", List.of(Map.of("firstname", "Nina", "lastname", "Neu", "email", email, "dateOfBirth", "1990-01-01", "serviceIds", List.of())));
    }

    @Test
    void testAddingChangingInvitingAndRemovingAUserTellsNothing() {
        Map<String, Object> before = elsewhere();
        for (String email : List.of(ELSEWHERE, NOWHERE)) {
            Map<String, Object> member = Map.of("id", "", "firstname", "Nina", "lastname", "Neu", "email", email, "dateOfBirth", "1990-01-01", "participantServices", List.of());
            Assertions.assertThat(call(UserRole.ROLE_USER, HttpMethod.POST, "participant/save", member).getStatusCode()).isEqualTo(HttpStatus.OK);
        }
        ResponseEntity<String> elsewhere = call(UserRole.ROLE_ADMIN, HttpMethod.POST, "user", Map.of("username", ELSEWHERE));
        ResponseEntity<String> nowhere = call(UserRole.ROLE_ADMIN, HttpMethod.POST, "user", Map.of("username", NOWHERE));
        assertAlike(elsewhere, nowhere, HttpStatus.valueOf(nowhere.getStatusCode().value()));
        Assertions.assertThat(nowhere.getStatusCode().is2xxSuccessful()).isTrue();
        String there = "user/" + objectMapper.readTree(elsewhere.getBody()).get("id").asString();
        String here = "user/" + objectMapper.readTree(nowhere.getBody()).get("id").asString();

        for (Object[] change : List.of(new Object[] { HttpMethod.PUT, "/permissions", Set.of("PERMISSION_MEMBER_MANAGE") }, new Object[] { HttpMethod.PUT, "/roles", Set.of("ROLE_ADMIN") },
                new Object[] { HttpMethod.POST, "/admin-invitation", null }, new Object[] { HttpMethod.PUT, "/roles", Set.of() },
                new Object[] { HttpMethod.DELETE, "", null }, new Object[] { HttpMethod.DELETE, "", null })) {
            ResponseEntity<String> answer = call(UserRole.ROLE_ADMIN, (HttpMethod) change[0], there + change[1], change[2]);
            ResponseEntity<String> expected = call(UserRole.ROLE_ADMIN, (HttpMethod) change[0], here + change[1], change[2]);
            Assertions.assertThat(neutral(answer)).as(change[0] + " " + change[1]).isEqualTo(neutral(expected));
        }
        Assertions.assertThat(elsewhere()).isEqualTo(before);
        // nobody depends on the other one any more: only that account is anonymised
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM auth_user WHERE username = ?", Integer.class, NOWHERE)).isZero();
    }

    @Test
    void testOnlyAdministratorsManageUsers() {
        for (String path : List.of("user/page", "user/admins", "tenant/current/export", "tenant/current/audit-log")) {
            Assertions.assertThat(call(UserRole.ROLE_USER, HttpMethod.GET, path, null).getStatusCode()).as(path).isEqualTo(HttpStatus.FORBIDDEN);
        }
        Assertions.assertThat(call(UserRole.ROLE_USER, HttpMethod.POST, "user", Map.of("username", ELSEWHERE)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
