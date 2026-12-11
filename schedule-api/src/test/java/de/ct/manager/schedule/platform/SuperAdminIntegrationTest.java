package de.ct.manager.schedule.platform;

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

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.user.UserService;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** admin@test.de (5678) is administrator and super administrator, test@test.com (1234) a member. */
@SuppressWarnings("null")
class SuperAdminIntegrationTest extends AbstractIntegrationTest {

    private static final String USER_ID = "1234";
    private static final String ADMIN_ID = "5678";
    private static final String SUPER_ADMIN_ROLE_ID = "00000000-0000-0000-0000-000000000006";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserService userService;

    @BeforeEach
    void makeAdminSuperAdmin() {
        jdbcTemplate.update("MERGE INTO auth_role (id, name) KEY(id) VALUES (?, 'ROLE_SUPER_ADMIN')", SUPER_ADMIN_ROLE_ID);
        jdbcTemplate.update("INSERT INTO auth_user_roles (user_id, role_id) VALUES (?, ?)", ADMIN_ID, SUPER_ADMIN_ROLE_ID);
    }

    @AfterEach
    void restoreRoles() {
        jdbcTemplate.update("DELETE FROM auth_user_roles WHERE user_id IN (?, ?)", USER_ID, ADMIN_ID);
        jdbcTemplate.update("INSERT INTO auth_user_roles (user_id, role_id) VALUES (?, '00000000-0000-0000-0000-000000000001'), (?, '00000000-0000-0000-0000-000000000002')",
                USER_ID, ADMIN_ID);
        jdbcTemplate.update("UPDATE auth_user SET deleted_at = NULL WHERE id IN (?, ?)", USER_ID, ADMIN_ID);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, String body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) {
        return objectMapper.readTree(response.getBody());
    }

    private void makeUserSuperAdmin() {
        jdbcTemplate.update("INSERT INTO auth_user_roles (user_id, role_id) VALUES (?, ?)", USER_ID, SUPER_ADMIN_ROLE_ID);
    }

    @Test
    void testSuperAdminsAreListedOnlyForSuperAdmins() {
        ResponseEntity<String> list = call(HttpMethod.GET, "platform/super-admins", createHeadersWithToken(UserRole.ROLE_ADMIN), null);

        Assertions.assertThat(list.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = json(list);
        Assertions.assertThat(body).hasSize(1);
        Assertions.assertThat(body.get(0).get("id").asText()).isEqualTo(ADMIN_ID);
        Assertions.assertThat(body.get(0).get("username").asText()).isEqualTo("admin@test.de");
        Assertions.assertThat(body.get(0).has("password")).isFalse();

        Assertions.assertThat(call(HttpMethod.GET, "platform/super-admins", createHeadersWithToken(UserRole.ROLE_USER), null).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.PUT, "platform/super-admins/" + USER_ID, createHeadersWithToken(UserRole.ROLE_USER), null).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void testAnAdministratorWithoutThePlatformRoleIsNoSuperAdmin() {
        jdbcTemplate.update("DELETE FROM auth_user_roles WHERE role_id = ?", SUPER_ADMIN_ROLE_ID);

        Assertions.assertThat(call(HttpMethod.GET, "platform/super-admins", createHeadersWithToken(UserRole.ROLE_ADMIN), null).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void testGrantAndRevokeButNeverTheLastOne() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);

        ResponseEntity<String> granted = call(HttpMethod.PUT, "platform/super-admins/" + USER_ID, admin, null);
        Assertions.assertThat(granted.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(granted)).hasSize(2);
        // idempotent
        Assertions.assertThat(json(call(HttpMethod.PUT, "platform/super-admins/" + USER_ID, admin, null))).hasSize(2);

        // the new one may act at once (authorities are read on every request) and revoke the other one
        HttpHeaders user = createHeadersWithToken(UserRole.ROLE_USER);
        ResponseEntity<String> revoked = call(HttpMethod.DELETE, "platform/super-admins/" + ADMIN_ID, user, null);
        Assertions.assertThat(revoked.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(revoked)).hasSize(1);
        Assertions.assertThat(json(revoked).get(0).get("id").asText()).isEqualTo(USER_ID);
        // the administrator of the club stays one
        Assertions.assertThat(call(HttpMethod.GET, "user/page", admin, null).getStatusCode()).isEqualTo(HttpStatus.OK);

        // the last one keeps the role
        ResponseEntity<String> last = call(HttpMethod.DELETE, "platform/super-admins/" + USER_ID, user, null);
        Assertions.assertThat(last.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(json(call(HttpMethod.GET, "platform/super-admins", user, null))).hasSize(1);
    }

    @Test
    void testUnknownOrDeletedAccountsAreNotFound() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        Assertions.assertThat(call(HttpMethod.PUT, "platform/super-admins/unknown", admin, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.DELETE, "platform/super-admins/unknown", admin, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void testThePlatformRoleGivesNoRightsInTheClub() {
        makeUserSuperAdmin();
        HttpHeaders user = createHeadersWithToken(UserRole.ROLE_USER);

        Assertions.assertThat(call(HttpMethod.GET, "platform/super-admins", user, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.GET, "user/page", user, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.GET, "service/list", user, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void testTheUsersPageNeitherShowsNorAssignsNorDropsThePlatformRole() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);

        Assertions.assertThat(json(call(HttpMethod.GET, "user/roles", admin, null)).toString()).isEqualTo("[\"ROLE_ADMIN\"]");

        JsonNode page = json(call(HttpMethod.GET, "user/page?search=admin@", admin, null)).get("content");
        Assertions.assertThat(page.get(0).get("roles").toString()).isEqualTo("[\"ROLE_ADMIN\"]");

        // saving the roles of a super administrator keeps the platform role
        ResponseEntity<String> saved = call(HttpMethod.PUT, "user/" + ADMIN_ID + "/roles", admin, "[\"ROLE_ADMIN\"]");
        Assertions.assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(call(HttpMethod.GET, "platform/super-admins", admin, null))).hasSize(1);

        // and it cannot be assigned there
        call(HttpMethod.PUT, "user/" + USER_ID + "/roles", admin, "[\"ROLE_SUPER_ADMIN\"]");
        Assertions.assertThat(json(call(HttpMethod.GET, "platform/super-admins", admin, null))).hasSize(1);
    }

    @Test
    void testSuperAdminsCannotBeDeletedNorImpersonated() {
        makeUserSuperAdmin();
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);

        Assertions.assertThat(call(HttpMethod.POST, "user/" + USER_ID + "/impersonate", admin, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.DELETE, "user/" + USER_ID, admin, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testAnImpersonationNeverCarriesThePlatformRole() {
        ResponseEntity<String> impersonation = call(HttpMethod.POST, "user/" + USER_ID + "/impersonate", createHeadersWithToken(UserRole.ROLE_ADMIN), null);
        Assertions.assertThat(impersonation.getStatusCode()).isEqualTo(HttpStatus.OK);
        HttpHeaders asUser = new HttpHeaders();
        asUser.setContentType(MediaType.APPLICATION_JSON);
        asUser.setBearerAuth(json(impersonation).get("token").asText());

        // the impersonated member becomes super administrator meanwhile
        makeUserSuperAdmin();

        Assertions.assertThat(call(HttpMethod.GET, "platform/super-admins", asUser, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.GET, "platform/super-admins", createHeadersWithToken(UserRole.ROLE_USER), null).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void testTheCleanupKeepsSuperAdminsWithoutParticipant() {
        makeUserSuperAdmin();

        userService.deleteUsersWithoutParticipant();

        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT deleted_at FROM auth_user WHERE id = ?", java.sql.Timestamp.class, USER_ID)).isNull();
    }

    @Test
    void testBootstrapOnlyWhileThereIsNone() {
        Assertions.assertThat(userService.bootstrapSuperAdmin("test@test.com")).isFalse();

        jdbcTemplate.update("DELETE FROM auth_user_roles WHERE role_id = ?", SUPER_ADMIN_ROLE_ID);
        Assertions.assertThat(userService.bootstrapSuperAdmin("unknown@test.com")).isFalse();
        Assertions.assertThat(userService.bootstrapSuperAdmin(" TEST@test.com ")).isTrue();
        Assertions.assertThat(userService.getSuperAdmins()).extracting(UserService.SuperAdmin::username).containsExactly("test@test.com");
        Assertions.assertThat(userService.bootstrapSuperAdmin("admin@test.de")).isFalse();
    }
}
