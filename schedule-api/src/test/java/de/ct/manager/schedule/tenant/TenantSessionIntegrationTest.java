package de.ct.manager.schedule.tenant;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserCleanupJob;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

/** The club of a request: from the token of the session, the passphrase of the alarm system or, before the sign in, the only one. */
class TenantSessionIntegrationTest extends AbstractIntegrationTest {

    private static final String OTHER = "other-club";
    private static final String USER = "test@test.com";
    private static final String ADMIN = "admin@test.de";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private Tenants tenants;
    @Autowired
    private TenantStartTasks startTasks;
    @Autowired
    private UserCleanupJob cleanupJob;
    @Value("${app.jwtSecret}")
    private String jwtSecret;

    /** test@test.com is a plain member of the first club and administrator of the other one, admin@test.de only a member of the first. */
    @BeforeEach
    void twoClubs() {
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        jdbcTemplate.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'ALARM'), (?, 'MAINTENANCE')", OTHER, OTHER);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('m-other', 0, ?, '1234')", OTHER);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-other', 'ROLE_ADMIN')");
        aircraft("mine", TestTenant.ID);
        aircraft("theirs", OTHER);
    }

    private void aircraft(String id, String tenantId) {
        jdbcTemplate.update("INSERT INTO maintenance_aircraft (id, version, tenant_id, category, registration, aircraft_type, created_at) "
                + "VALUES (?, 0, ?, 'AIRCRAFT', 'D-1234', 'ASK 21', CURRENT_TIMESTAMP)", id, tenantId);
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("alarm", "user_notification", "maintenance_aircraft", "request", "common_settings")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE tenant_id = ? OR user_id NOT IN ('1234', '5678')", OTHER);
        jdbcTemplate.update("DELETE FROM auth_user WHERE id NOT IN ('1234', '5678')");
        jdbcTemplate.update("UPDATE tenant_membership SET deleted_at = NULL");
        // the cleanup job also anonymises the account of the tests, which has no participant
        jdbcTemplate.update("UPDATE auth_user SET super_admin = FALSE, deleted_at = NULL");
        jdbcTemplate.update("UPDATE auth_user SET username = ? WHERE id = '1234'", USER);
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
        jdbcTemplate.update("UPDATE tenant SET status = 'ACTIVE'");
    }

    private static UserDetailsImpl details(String username) {
        return new UserDetailsImpl("x", username, "", List.of());
    }

    private String token(String username, String tenantId) {
        try (var club = TenantContext.enter(tenantId)) {
            return jwtUtils.generateJwtToken(details(username), JwtUtils.LoginMethod.LOCAL);
        }
    }

    private ResponseEntity<String> call(HttpMethod method, String path, String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private void assertNoAccess(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(response.getBody()).contains("\"code\":\"TENANT_ACCESS\"");
    }

    @Test
    void testDataAndRightsAreTheOnesOfTheClubInTheToken() throws Exception {
        String here = token(USER, TestTenant.ID);
        String there = token(USER, OTHER);

        Assertions.assertThat(objectMapper.readTree(call(HttpMethod.GET, "maintenance/aircraft", here, null).getBody()).findValuesAsString("id")).containsExactly("mine");
        Assertions.assertThat(objectMapper.readTree(call(HttpMethod.GET, "maintenance/aircraft", there, null).getBody()).findValuesAsString("id")).containsExactly("theirs");
        Assertions.assertThat(call(HttpMethod.GET, "user/page", here, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.GET, "user/page", there, null).getStatusCode()).isEqualTo(HttpStatus.OK);

        call(HttpMethod.POST, "maintenance/aircraft", there, Map.of("category", "AIRCRAFT", "registration", "D-NEW", "type", "LS 4"));
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT tenant_id FROM maintenance_aircraft WHERE registration = 'D-NEW'", String.class)).containsExactly(OTHER);
    }

    @Test
    void testWithoutMembershipInTheClubOrWithADisabledClubTheSessionIsRefused() {
        assertNoAccess(call(HttpMethod.GET, "maintenance/aircraft", token(ADMIN, OTHER), null));
        assertNoAccess(call(HttpMethod.GET, "maintenance/aircraft", token(USER, "unknown"), null));

        jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED' WHERE id = ?", OTHER);
        assertNoAccess(call(HttpMethod.GET, "maintenance/aircraft", token(USER, OTHER), null));
        jdbcTemplate.update("UPDATE tenant_membership SET deleted_at = CURRENT_TIMESTAMP WHERE user_id = '1234' AND tenant_id = ?", TestTenant.ID);
        assertNoAccess(call(HttpMethod.GET, "maintenance/aircraft", token(USER, TestTenant.ID), null));

        // a missing right is something else, and the way back in stays open
        Assertions.assertThat(call(HttpMethod.GET, "user/page", token(ADMIN, TestTenant.ID), null).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.GET, "auth/login-options", token(USER, OTHER), null).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void testTokensFromBeforeTheClubsSignInAgain() {
        String old = Jwts.builder().subject(USER).expiration(new java.util.Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret))).compact();
        Assertions.assertThat(call(HttpMethod.GET, "maintenance/aircraft", old, null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void testASuperAdminWithoutMembershipHasThePlatformButNoClub() throws Exception {
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE id = '5678'");
        for (String tenantId : new String[] { OTHER, null }) {
            String platform = token(ADMIN, tenantId);
            Assertions.assertThat(call(HttpMethod.GET, "platform/super-admins", platform, null).getStatusCode()).isEqualTo(HttpStatus.OK);
            Assertions.assertThat(call(HttpMethod.GET, "maintenance/aircraft", platform, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            Assertions.assertThat(call(HttpMethod.GET, "user/page", platform, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
        // neither on the kiosk nor for somebody working as them
        try (var club = TenantContext.enter(OTHER)) {
            assertNoAccess(call(HttpMethod.GET, "maintenance/aircraft", jwtUtils.generateKioskToken(details(ADMIN)), null));
            assertNoAccess(call(HttpMethod.GET, "maintenance/aircraft", jwtUtils.generateImpersonationToken(details(ADMIN), USER, JwtUtils.LoginMethod.LOCAL), null));
        }
    }

    @Test
    void testNobodyIsGuessedIntoAClub() {
        Assertions.assertThat(tenants.onlyActive()).isEmpty();
        jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED' WHERE id = ?", OTHER);
        Assertions.assertThat(tenants.onlyActive()).contains(TestTenant.ID);
    }

    private ResponseEntity<String> alarm(String passphrase, String rfid) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Alarm-Passphrase", passphrase);
        return restTemplate.exchange(createURLWithPort("alarm/save"), HttpMethod.POST,
                new HttpEntity<>(Map.of("timestamp", "2026-03-01T10:00:00", "rfidId", rfid, "status", 0), headers), String.class);
    }

    private void passphrase(String tenantId, String value) {
        jdbcTemplate.update("INSERT INTO common_settings (id, version, tenant_id, setting_key, setting_value) VALUES (?, 0, ?, 'alarm_password', ?)",
                "alarm-" + value + tenantId.charAt(0), tenantId, value);
    }

    @Test
    void testThePassphraseTellsTheClubOfTheAlarmSystem() {
        passphrase(TestTenant.ID, "ours");
        passphrase(OTHER, "theirs");

        Assertions.assertThat(alarm("theirs", "a").getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT tenant_id FROM alarm", String.class)).containsExactly(OTHER);
        Assertions.assertThat(alarm("wrong", "b").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        jdbcTemplate.update("DELETE FROM tenant_module WHERE tenant_id = ?", OTHER);
        Assertions.assertThat(alarm("theirs", "c").getStatusCode()).as("without the module").isEqualTo(HttpStatus.UNAUTHORIZED);
        Assertions.assertThat(alarm("ours", "d").getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void testTheSamePassphraseInTwoClubsOpensNeither() {
        passphrase(TestTenant.ID, "same");
        passphrase(OTHER, "same");
        Assertions.assertThat(alarm("same", "a").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM alarm", Integer.class)).isZero();
    }

    @Test
    void testNotificationsAreTheOnesOfTheClubAndOfTheBugList() throws Exception {
        for (String[] row : new String[][] { { "n-here", TestTenant.ID }, { "n-there", OTHER } }) {
            jdbcTemplate.update("INSERT INTO user_notification (id, version, user_id, type, created_at, tenant_id) "
                    + "VALUES (?, 0, '1234', 'CHECKLIST_SUBMITTED', CURRENT_TIMESTAMP, ?)", row[0], row[1]);
        }
        String here = token(USER, TestTenant.ID);

        String list = call(HttpMethod.GET, "notifications", here, null).getBody();
        Assertions.assertThat(list).contains("n-here").doesNotContain("n-there").contains("\"unreadCount\":1");
        Assertions.assertThat(call(HttpMethod.PUT, "notifications/n-there/read", here, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        call(HttpMethod.PUT, "notifications/read-all", here, null);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM user_notification WHERE read_at IS NULL", String.class)).containsExactly("n-there");
    }

    @Test
    void testJobsRunForEveryActiveClubAndOneFailingDoesNotStopTheOthers() {
        List<String> visited = new ArrayList<>();
        tenants.forEachActive("Test", () -> {
            visited.add(TenantContext.current());
            throw new IllegalStateException("fails in every club");
        });
        Assertions.assertThat(visited).containsExactlyInAnyOrder(TestTenant.ID, OTHER);
        Assertions.assertThat(TenantContext.current()).isEqualTo(TestTenant.ID);

        jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED' WHERE id = ?", OTHER);
        Assertions.assertThat(tenants.activeIds()).containsExactly(TestTenant.ID);
    }

    @Test
    void testTheCleanupEndsTheMembershipsOfEveryClub() {
        for (String[] row : new String[][] { { "g-here", TestTenant.ID }, { "g-there", OTHER } }) {
            jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", row[0], row[0] + "@test.com");
            jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES (?, 0, ?, ?)", row[0], row[1], row[0]);
        }
        // has to find its clubs itself
        try (var none = TenantContext.enter(null)) {
            cleanupJob.deleteUsersWithoutParticipant();
            startTasks.run();
        }
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM tenant_membership WHERE deleted_at IS NOT NULL", String.class)).contains("g-here", "g-there");
    }
}
