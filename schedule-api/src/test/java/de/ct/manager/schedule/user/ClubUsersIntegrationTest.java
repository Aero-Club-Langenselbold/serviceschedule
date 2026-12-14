package de.ct.manager.schedule.user;

import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/**
 * The users of a club while there are several: leaving it, being added by it. "shared" belongs to both clubs, "single"
 * only to the one of the test, "foreign" only to the other one.
 */
@SuppressWarnings("null")
class ClubUsersIntegrationTest extends AbstractIntegrationTest {

    private static final String OTHER = "other-club";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private UserService userService;
    @Autowired
    private VFApiKeyStore vfApiKeyStore;

    @BeforeEach
    void twoClubs() {
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        for (String id : List.of("shared", "single", "foreign")) {
            jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", id, id + "@test.com");
        }
        member("m-shared", "shared", TestTenant.ID);
        member("m-single", "single", TestTenant.ID);
        member("o-shared", "shared", OTHER);
        member("o-foreign", "foreign", OTHER);
        jdbcTemplate.update("UPDATE tenant_membership SET kiosk_pin = 'pin', password = 'club' WHERE id IN ('m-shared', 'o-shared')");
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("common_settings", "user_notification", "user_achievement", "tenant_invitation", "participant_service", "participant")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id NOT IN ('1234', '5678')");
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id NOT IN ('1234', '5678')");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id NOT IN ('1234', '5678')");
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
    }

    private void member(String id, String userId, String tenantId) {
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES (?, 0, ?, ?)", id, tenantId, userId);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_USER')", id);
    }

    private void participant(String id, String email, String tenantId) {
        jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth) VALUES (?, 0, ?, 'Max', 'Muster', ?, '1990-01-01')", id, tenantId, email);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private ResponseEntity<String> asAdmin(HttpMethod method, String path, Object body) {
        return call(method, path, UserRole.ROLE_ADMIN, body);
    }

    private JsonNode json(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private static void expect(HttpStatus status, ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    private int count(String table, String where) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table + " WHERE " + where, Integer.class);
    }

    private void notification(String id, String userId, String tenantId) {
        jdbcTemplate.update("INSERT INTO user_notification (id, version, user_id, tenant_id, type, created_at) VALUES (?, 0, ?, ?, ?, CURRENT_TIMESTAMP)",
                id, userId, tenantId, tenantId == null ? "REQUEST_CREATED" : "DEFECT_ASSIGNED");
    }

    // --- leaving a club ----------------------------------------------------------------------------------------------

    @Test
    void testWhoLeavesAClubKeepsTheAccountForTheOtherOne() {
        for (String user : List.of("shared", "single")) {
            notification("here-" + user, user, TestTenant.ID);
            notification("none-" + user, user, null);
            jdbcTemplate.update("INSERT INTO user_achievement (id, version, tenant_id, user_id, achievement_key, unlocked_at) VALUES (?, 0, ?, ?, 'KIOSK_PIN_SET', CURRENT_TIMESTAMP)",
                    "a-" + user, TestTenant.ID, user);
        }
        notification("there", "shared", OTHER);
        jdbcTemplate.update("INSERT INTO user_achievement (id, version, tenant_id, user_id, achievement_key, unlocked_at) VALUES ('a-there', 0, ?, 'shared', 'KIOSK_PIN_SET', CURRENT_TIMESTAMP)", OTHER);

        ResponseEntity<String> shared = asAdmin(HttpMethod.DELETE, "user/shared", null);
        ResponseEntity<String> single = asAdmin(HttpMethod.DELETE, "user/single", null);
        // nothing tells the administrator that one of them belongs to another club
        expect(HttpStatus.NO_CONTENT, shared);
        expect(HttpStatus.NO_CONTENT, single);
        Assertions.assertThat(json(asAdmin(HttpMethod.GET, "user/page?size=100", null)).get("content").findValuesAsString("id")).doesNotContain("shared", "single");
        expect(HttpStatus.NOT_FOUND, asAdmin(HttpMethod.DELETE, "user/shared", null));

        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT username, password, deleted_at FROM auth_user WHERE id = 'shared'"))
                .containsEntry("USERNAME", "shared@test.com").containsEntry("PASSWORD", "x").containsEntry("DELETED_AT", null);
        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT kiosk_pin, password, deleted_at FROM tenant_membership WHERE id = 'o-shared'"))
                .containsEntry("KIOSK_PIN", "pin").containsEntry("PASSWORD", "club").containsEntry("DELETED_AT", null);
        Assertions.assertThat(count("tenant_membership", "id = 'm-shared' AND kiosk_pin IS NULL AND password IS NULL AND deleted_at IS NOT NULL")).isOne();
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM user_notification", String.class)).containsExactlyInAnyOrder("there", "none-shared");
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM user_achievement", String.class)).containsExactly("a-there");

        Assertions.assertThat(count("auth_user", "id = 'single' AND username = 'single@deleted.invalid' AND deleted_at IS NOT NULL")).isOne();
    }

    @Test
    void testADisabledClubKeepsItsAccountsToo() {
        jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED' WHERE id = ?", OTHER);
        expect(HttpStatus.NO_CONTENT, asAdmin(HttpMethod.DELETE, "user/shared", null));
        Assertions.assertThat(count("auth_user", "id = 'shared' AND deleted_at IS NULL")).isOne();
    }

    @Test
    void testTheCleanupOnlyEndsTheMembershipOfItsClub() {
        participant("p-there", "shared@test.com", OTHER);
        participant("p-test", "test@test.com", TestTenant.ID);
        userService.deleteUsersWithoutParticipant();
        Assertions.assertThat(count("tenant_membership", "id = 'm-shared' AND deleted_at IS NOT NULL")).isOne();
        Assertions.assertThat(count("tenant_membership", "id IN ('o-shared', 'o-foreign') AND deleted_at IS NULL")).isEqualTo(2);
        Assertions.assertThat(count("auth_user", "id IN ('shared', 'foreign') AND deleted_at IS NULL")).isEqualTo(2);
        Assertions.assertThat(count("auth_user", "id = 'single' AND deleted_at IS NOT NULL")).isOne();
    }

    // --- adding somebody ---------------------------------------------------------------------------------------------

    private ResponseEntity<String> add(String username, boolean admin) {
        return asAdmin(HttpMethod.POST, "user", Map.of("username", username, "admin", admin));
    }

    @Test
    void testAnAdministratorIsAddedWithAndWithoutAccountAlike() {
        JsonNode created = json(add("boss@test.com", true));
        JsonNode joined = json(add("foreign@test.com", true));
        for (JsonNode added : List.of(created, joined)) {
            Assertions.assertThat(added.get("roles").toString()).isEqualTo("[\"ROLE_ADMIN\",\"ROLE_USER\"]");
            Assertions.assertThat(added.get("pending").asBoolean()).isTrue();
            Assertions.assertThat(added.propertyNames()).containsExactlyInAnyOrderElementsOf(created.propertyNames());
        }
        Assertions.assertThat(joined.get("id").asString()).isEqualTo("foreign");
        Assertions.assertThat(count("auth_user", "id = 'foreign' AND password = 'x'")).isOne();
        Assertions.assertThat(json(asAdmin(HttpMethod.GET, "user/admins", null)).findValuesAsString("username"))
                .containsExactly("admin@test.de", "boss@test.com", "foreign@test.com");

        // who is one already, whatever the spelling, or no e-mail address
        expect(HttpStatus.CONFLICT, add("Single@Test.com", true));
        expect(HttpStatus.BAD_REQUEST, add("nobody", true));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "user", UserRole.ROLE_USER, Map.of("username", "x@test.com", "admin", false)));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "user/admins", UserRole.ROLE_USER, null));
    }

    @Test
    void testMembersAreAddedFromTheMemberList() {
        expect(HttpStatus.BAD_REQUEST, add("newcomer@test.com", false));
        // a member of the other club is none here
        participant("p-there", "newcomer@test.com", OTHER);
        expect(HttpStatus.BAD_REQUEST, add("newcomer@test.com", false));

        participant("p-here", "Newcomer@test.com", TestTenant.ID);
        JsonNode added = json(add("newcomer@test.com", false));
        Assertions.assertThat(added.get("username").asString()).isEqualTo("Newcomer@test.com");
        Assertions.assertThat(added.get("fullname").asString()).isEqualTo("Muster, Max");
        Assertions.assertThat(added.get("roles").toString()).isEqualTo("[\"ROLE_USER\"]");
        Assertions.assertThat(added.get("pending").asBoolean()).isTrue();
    }

    @Test
    void testRightsNeedASignInFirstUnlessVereinsfliegerVouchesForIt() {
        participant("p-here", "newcomer@test.com", TestTenant.ID);
        String id = json(add("newcomer@test.com", false)).get("id").asString();
        expect(HttpStatus.CONFLICT, asAdmin(HttpMethod.PUT, "user/" + id + "/permissions", List.of("PERMISSION_ALARM_MANAGE")));
        vfApiKeyStore.store("key");
        expect(HttpStatus.OK, asAdmin(HttpMethod.PUT, "user/" + id + "/permissions", List.of("PERMISSION_ALARM_MANAGE")));
    }

    // --- users of an import ------------------------------------------------------------------------------------------

    private static Map<String, Object> imported(String email) {
        return Map.of("firstname", "Max", "lastname", "Muster", "email", email, "dateOfBirth", "1990-01-01", "serviceIds", List.of());
    }

    @Test
    void testEveryImportedMemberBecomesAUserOnce() {
        participant("p-unchanged", "unchanged@test.com", TestTenant.ID);
        String tooLong = "a".repeat(40) + "@" + "b".repeat(20) + ".de";
        Map<String, Object> request = Map.of("participants",
                List.of(imported("new@test.com"), imported("foreign@test.com"), imported("SINGLE@test.com"), imported(tooLong), imported("no address")),
                "userEmails", List.of("unchanged@test.com"));

        JsonNode result = json(asAdmin(HttpMethod.POST, "participant/import/accept", request));
        // "single" is one already; what cannot be a username does not stop the import
        Assertions.assertThat(result.toString()).isEqualTo("{\"created\":5,\"updated\":0,\"usersCreated\":3}");
        Assertions.assertThat(json(asAdmin(HttpMethod.POST, "participant/import/accept", request)).toString()).isEqualTo("{\"created\":0,\"updated\":5,\"usersCreated\":0}");

        JsonNode users = json(asAdmin(HttpMethod.GET, "user/page?size=100", null)).get("content");
        Assertions.assertThat(users.valueStream().filter(user -> user.get("pending").asBoolean()).map(user -> user.get("username").asString()))
                .containsExactlyInAnyOrder("new@test.com", "foreign@test.com", "unchanged@test.com");
        Assertions.assertThat(count("tenant_membership_role r", "r.role = 'ROLE_ADMIN'")).isOne();
        // the account of the other club is the same and unchanged
        Assertions.assertThat(count("auth_user", "username = 'foreign@test.com'")).isOne();
        Assertions.assertThat(count("auth_user", "id = 'foreign' AND password = 'x'")).isOne();

        expect(HttpStatus.BAD_REQUEST, asAdmin(HttpMethod.POST, "participant/import/accept", Map.of("participants", List.of(), "userEmails", List.of("unknown@test.com"))));
    }

    @Test
    void testWhoNeverSignedInDoesNotCountForTheTrophies() {
        int before = json(asAdmin(HttpMethod.GET, "achievements/leaderboard", null)).findValues("rank").size();
        json(add("boss@test.com", true));
        Assertions.assertThat(json(asAdmin(HttpMethod.GET, "achievements/leaderboard", null)).findValues("rank")).hasSize(before);
    }
}
