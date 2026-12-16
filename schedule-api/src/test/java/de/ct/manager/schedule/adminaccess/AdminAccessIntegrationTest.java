package de.ct.manager.schedule.adminaccess;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.user.UserService;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** admin@test.de (5678) and second@test.de (9999) are administrators, test@test.com (1234) a member. */
@SuppressWarnings("null")
class AdminAccessIntegrationTest extends AbstractIntegrationTest {

    private static final String USER = "test@test.com";
    private static final String ADMIN = "admin@test.de";
    private static final String SECOND = "second@test.de";
    private static final String USER_ID = "1234";
    private static final String ADMIN_ID = "5678";
    private static final String SECOND_ID = "9999";
    private static final String ROLE_USER = "ROLE_USER";
    private static final String ROLE_ADMIN = "ROLE_ADMIN";
    private static final String ROLE_SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    private static final String PASSWORD = "correct horse battery";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AdminAccessService service;

    @Autowired
    private UserService userService;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private VFApiKeyStore vfApiKeyStore;

    private String originalHash;
    private Instant now;

    @BeforeEach
    void prepare() {
        originalHash = jdbcTemplate.queryForObject("SELECT password FROM auth_user WHERE id = ?", String.class, ADMIN_ID);
        // an account of the Vereinsflieger sign in: no usable password
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, ?)", SECOND_ID, SECOND, SECOND);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES (?, 0, ?)", SECOND_ID, SECOND_ID);
        grant(SECOND_ID, ROLE_ADMIN);
        service.resetAttempts();
        // as precise as the database, which rounds: otherwise an expiry may be read back a little later
        setTime(Instant.now().truncatedTo(ChronoUnit.MICROS));
    }

    @AfterEach
    void cleanUp() {
        service.resetAttempts();
        service.setClock(Clock.systemUTC());
        jdbcTemplate.update("DELETE FROM tenant_invitation");
        jdbcTemplate.update("DELETE FROM tenant_membership_role");
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id = 'm-other'");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id = ?", SECOND_ID);
        jdbcTemplate.update("UPDATE auth_user SET totp_secret = NULL, totp_last_step = NULL, super_admin = FALSE, password = ?", originalHash);
        grant(USER_ID, ROLE_USER);
        grant(ADMIN_ID, ROLE_ADMIN);
        jdbcTemplate.update("DELETE FROM common_settings");
    }

    private void grant(String userId, String role) {
        if (ROLE_SUPER_ADMIN.equals(role)) {
            jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE id = ?", userId);
            return;
        }
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, ?)", userId, role);
    }

    private void setTime(Instant instant) {
        now = instant;
        service.setClock(Clock.fixed(instant, ZoneOffset.UTC));
    }

    private void nextCode() {
        setTime(now.plusSeconds(30));
    }

    private ResponseEntity<String> call(HttpMethod method, String path, String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body == null ? null : objectMapper.writeValueAsString(body), headers), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private void expect(HttpStatus status, ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    private String session(String username, LoginMethod method) {
        return jwtUtils.generateJwtToken(new UserDetailsImpl("x", username, "", java.util.List.of()), method);
    }

    private ResponseEntity<String> signIn(String username, String password, String code) {
        return call(HttpMethod.POST, "auth/admin/signin", null, Map.of("username", username, "password", password, "totp", code));
    }

    /** Sets up the own access of a Vereinsflieger session; answers the secret. */
    private String setUp(String username) {
        String token = session(username, LoginMethod.VF);
        JsonNode enrolment = json(call(HttpMethod.POST, "user/me/admin-access/enrolment", token, null));
        String secret = enrolment.get("secret").asText();
        JsonNode status = json(call(HttpMethod.PUT, "user/me/admin-access", token,
                Map.of("password", PASSWORD, "enrolment", enrolment.get("enrolment").asText(), "totp", Totp.codeAt(secret, now))));
        Assertions.assertThat(status.get("configured").asBoolean()).isTrue();
        nextCode();
        return secret;
    }

    private String invite(String creator, String userId) {
        return json(call(HttpMethod.POST, "user/" + userId + "/admin-invitation", session(creator, LoginMethod.VF), null)).get("token").asText();
    }

    private ResponseEntity<String> check(String link) {
        return call(HttpMethod.POST, "auth/admin/setup/check", null, Map.of("token", link));
    }

    private ResponseEntity<String> complete(String link, String password, JsonNode enrolment) {
        return call(HttpMethod.POST, "auth/admin/setup", null, Map.of("token", link, "password", password,
                "enrolment", enrolment.get("enrolment").asText(), "totp", Totp.codeAt(enrolment.get("secret").asText(), now)));
    }

    // --- sign in -----------------------------------------------------------------------------------------------------

    @Test
    void testSignInOpensAFullAdministratorSession() {
        String secret = setUp(SECOND);

        JsonNode body = json(signIn("Second@Test.de", PASSWORD, Totp.codeAt(secret, now)));

        Assertions.assertThat(body.get("username").asText()).isEqualTo(SECOND);
        Assertions.assertThat(body.get("roles")).extracting(JsonNode::asText).containsExactly("ROLE_ADMIN");
        String token = body.get("token").asText();
        Assertions.assertThat(jwtUtils.getLoginMethod(token)).isEqualTo(LoginMethod.ADMIN);
        expect(HttpStatus.OK, call(HttpMethod.GET, "user/page", token, null));
        // stored encrypted
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT totp_secret FROM auth_user WHERE id = ?", String.class, SECOND_ID))
                .startsWith("v1:").doesNotContain(secret);
    }

    @Test
    void testEveryCodeWorksOnceAndOlderOnesNoMore() {
        String secret = setUp(SECOND);
        String code = Totp.codeAt(secret, now);
        String older = Totp.codeAt(secret, now.minusSeconds(30));

        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, code));
        expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, PASSWORD, code));
        expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, PASSWORD, older));
        nextCode();
        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
    }

    @Test
    void testTheCodeOfTheSetupIsUsedUpToo() {
        String secret = setUp(SECOND);
        expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now.minusSeconds(30))));
    }

    @Test
    void testEveryRefusalLooksTheSame() {
        String secret = setUp(SECOND);
        String code = Totp.codeAt(secret, now);

        ResponseEntity<String> wrongPassword = signIn(SECOND, "wrong password", code);
        ResponseEntity<String> wrongCode = signIn(SECOND, PASSWORD, "000000".equals(code) ? "111111" : "000000");
        ResponseEntity<String> unknown = signIn("nobody@test.de", PASSWORD, code);
        ResponseEntity<String> withoutAccess = signIn(ADMIN, PASSWORD, code);
        ResponseEntity<String> member = signIn(USER, PASSWORD, code);
        // the role is gone, password and code are right
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id = ?", SECOND_ID);
        ResponseEntity<String> formerAdministrator = signIn(SECOND, PASSWORD, code);

        for (ResponseEntity<String> refused : java.util.List.of(wrongPassword, wrongCode, unknown, withoutAccess, member, formerAdministrator)) {
            expect(HttpStatus.UNAUTHORIZED, refused);
            Assertions.assertThat(refused.getBody()).isEqualTo(wrongPassword.getBody());
        }
    }

    @Test
    void testSuperAdministratorsGetInWithoutClubRole() {
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id = ?", SECOND_ID);
        grant(SECOND_ID, ROLE_SUPER_ADMIN);
        String secret = setUp(SECOND);
        JsonNode body = json(signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
        Assertions.assertThat(body.get("roles")).extracting(JsonNode::asText).containsExactly("ROLE_SUPER_ADMIN");
    }

    @Test
    void testLocksTheAccountAfterFiveFailures() {
        String secret = setUp(SECOND);
        for (int i = 0; i < AdminAccessService.MAX_FAILED_ATTEMPTS; i++) {
            expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, "wrong", "000000"));
        }
        expect(HttpStatus.TOO_MANY_REQUESTS, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
        // unknown accounts are locked the same way
        for (int i = 0; i < AdminAccessService.MAX_FAILED_ATTEMPTS; i++) {
            expect(HttpStatus.UNAUTHORIZED, signIn("nobody@test.de", "wrong", "000000"));
        }
        expect(HttpStatus.TOO_MANY_REQUESTS, signIn("nobody@test.de", "wrong", "000000"));

        setTime(now.plus(AdminAccessService.LOCK_DURATION).plusSeconds(1));
        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
    }

    @Test
    void testLimitsTheFailuresPerAddress() {
        String secret = setUp(SECOND);
        for (int i = 0; i < AdminAccessService.MAX_FAILED_ATTEMPTS_PER_ADDRESS; i++) {
            expect(HttpStatus.UNAUTHORIZED, signIn("guess" + i + "@test.de", "wrong", "000000"));
        }
        expect(HttpStatus.TOO_MANY_REQUESTS, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
    }

    @Test
    void testWorksWithAVereinsfliegerKeyThatCannotBeRead() {
        String secret = setUp(SECOND);
        vfApiKeyStore.storeSecurityQuestion("Question?", "Answer");
        jdbcTemplate.update("INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('vf', 0, 'vf_api_key', 'v1:damaged')");
        Assertions.assertThat(vfApiKeyStore.isUnreadable()).isTrue();

        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
    }

    // --- several clubs -----------------------------------------------------------------------------------------------

    private static final String OTHER = "other-club";

    /** second@test.de is administrator of both clubs, admin@test.de of the first one. */
    private void anotherClub() {
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('m-other', 0, ?, ?)", OTHER, SECOND_ID);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-other', 'ROLE_ADMIN')");
    }

    private ResponseEntity<String> signIn(String username, String password, String code, String tenant) {
        return call(HttpMethod.POST, "auth/admin/signin?tenant=" + tenant, null, Map.of("username", username, "password", password, "totp", code));
    }

    private String clubOf(JsonNode session) {
        return jwtUtils.getTenantFromJwtToken(session.get("token").asText());
    }

    @Test
    void testSignsInToTheChosenClubOnly() {
        String secret = setUp(SECOND);
        String adminSecret = setUp(ADMIN);
        anotherClub();

        Assertions.assertThat(clubOf(json(signIn(SECOND, PASSWORD, Totp.codeAt(secret, now), OTHER)))).isEqualTo(OTHER);
        nextCode();
        Assertions.assertThat(clubOf(json(signIn(SECOND, PASSWORD, Totp.codeAt(secret, now), TestTenant.ID)))).isEqualTo(TestTenant.ID);
        nextCode();
        // without a club only super administrators, who then have the platform
        ResponseEntity<String> refused = signIn(SECOND, PASSWORD, Totp.codeAt(secret, now));
        expect(HttpStatus.UNAUTHORIZED, refused);
        Assertions.assertThat(signIn(ADMIN, PASSWORD, Totp.codeAt(adminSecret, now), OTHER).getBody()).isEqualTo(refused.getBody());
        grant(ADMIN_ID, ROLE_SUPER_ADMIN);
        JsonNode platform = json(signIn(ADMIN, PASSWORD, Totp.codeAt(adminSecret, now)));
        Assertions.assertThat(clubOf(platform)).isEmpty();
        Assertions.assertThat(platform.get("roles")).extracting(JsonNode::asText).containsExactly(ROLE_SUPER_ADMIN);
        expect(HttpStatus.OK, call(HttpMethod.GET, "platform/super-admins", platform.get("token").asText(), null));
    }

    @Test
    void testALockOnlyCountsInItsClub() {
        String secret = setUp(SECOND);
        anotherClub();
        for (int i = 0; i < AdminAccessService.MAX_FAILED_ATTEMPTS; i++) {
            expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, "wrong", "000000", OTHER));
        }
        expect(HttpStatus.TOO_MANY_REQUESTS, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now), OTHER));
        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now), TestTenant.ID));
    }

    @Test
    void testALinkLeadsIntoItsClub() {
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        String link = invite(ADMIN, SECOND_ID);
        JsonNode info = json(check(link));
        Assertions.assertThat(info.get("changeable").asBoolean()).isTrue();
        JsonNode session = json(complete(link, PASSWORD, info.get("enrolment")));
        Assertions.assertThat(clubOf(session)).isEqualTo(TestTenant.ID);
        Assertions.assertThat(session.get("roles")).extracting(JsonNode::asText).containsExactly(ROLE_ADMIN);
    }

    /** Otherwise the administrators of one club would get into the other ones through the account. */
    @Test
    void testNeitherALinkNorVereinsfliegerSetThePasswordOfAnAccountOtherClubsDependOn() {
        anotherClub();
        String link = invite(ADMIN, SECOND_ID);
        Assertions.assertThat(json(check(link)).get("changeable").asBoolean()).isFalse();

        String token = session(SECOND, LoginMethod.VF);
        Assertions.assertThat(json(call(HttpMethod.GET, "user/me/admin-access", token, null)).get("passwordRequired").asBoolean()).isTrue();
        JsonNode enrolment = json(call(HttpMethod.POST, "user/me/admin-access/enrolment", token, null));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, "user/me/admin-access", token, Map.of("password", PASSWORD, "enrolment", enrolment.get("enrolment").asText(),
                "totp", Totp.codeAt(enrolment.get("secret").asText(), now))));

        // a super administrator can
        grant(ADMIN_ID, ROLE_SUPER_ADMIN);
        String reset = json(call(HttpMethod.POST, "user/" + SECOND_ID + "/admin-invitation", session(ADMIN, LoginMethod.ADMIN), null)).get("token").asText();
        JsonNode info = json(check(reset));
        Assertions.assertThat(info.get("changeable").asBoolean()).isTrue();
        Assertions.assertThat(clubOf(json(complete(reset, PASSWORD, info.get("enrolment"))))).isEqualTo(TestTenant.ID);

        // and reset it: such a link names no club
        String second = json(call(HttpMethod.POST, "user/" + SECOND_ID + "/admin-invitation", session(ADMIN, LoginMethod.ADMIN), null)).get("token").asText();
        nextCode();
        Assertions.assertThat(clubOf(json(complete(second, PASSWORD, json(check(second)).get("enrolment"))))).isIn(TestTenant.ID, OTHER);
    }

    /** Whoever made the account first, maybe in another club, must not get into the club that adds its owner later. */
    @Test
    void testAnAccessFromElsewhereOpensTheClubOnlyWithItsLink() {
        String secret = setUp(SECOND);
        anotherClub();
        jdbcTemplate.update("UPDATE tenant_membership SET pending = TRUE WHERE id = 'm-other'");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('m-other-admin', 0, ?, ?)", OTHER, ADMIN_ID);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-other-admin', 'ROLE_ADMIN')");

        ResponseEntity<String> refused = signIn(SECOND, PASSWORD, Totp.codeAt(secret, now), OTHER);
        expect(HttpStatus.UNAUTHORIZED, refused);
        Assertions.assertThat(refused.getBody()).isEqualTo(signIn(SECOND, "wrong", "000000", OTHER).getBody());
        nextCode();
        // came through Vereinsflieger: the same
        jdbcTemplate.update("UPDATE tenant_membership SET pending = FALSE, password = 'unusable' WHERE id = 'm-other'");
        expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now), OTHER));
        nextCode();

        // a link of another club or for somebody else does not help
        String elsewhere = invite(ADMIN, SECOND_ID);
        expect(HttpStatus.UNAUTHORIZED, signInWithLink(PASSWORD, secret, elsewhere));
        nextCode();
        String link;
        try (var club = TenantContext.enter(OTHER)) {
            expect(HttpStatus.UNAUTHORIZED, signInWithLink(PASSWORD, secret, invite(SECOND, ADMIN_ID)));
            nextCode();
            service.resetAttempts();
            link = invite(ADMIN, SECOND_ID);
        }
        JsonNode info = json(check(link));
        Assertions.assertThat(info.get("changeable").asBoolean()).isFalse();
        Assertions.assertThat(info.get("tenantId").asText()).isEqualTo(OTHER);

        // the link alone neither, and it stays for the right password
        expect(HttpStatus.UNAUTHORIZED, signInWithLink("wrong", secret, link));
        Assertions.assertThat(clubOf(json(signInWithLink(PASSWORD, secret, link)))).isEqualTo(OTHER);
        nextCode();
        expect(HttpStatus.NOT_FOUND, check(link));
        // from now on without
        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now), OTHER));
    }

    private ResponseEntity<String> signInWithLink(String password, String secret, String link) {
        return call(HttpMethod.POST, "auth/admin/signin?tenant=" + OTHER, null, Map.of("username", SECOND, "password", password, "totp", Totp.codeAt(secret, now), "invitation", link));
    }

    // --- own access --------------------------------------------------------------------------------------------------

    @Test
    void testTheFirstSetupAsksForThePasswordOnlyAfterALocalSignIn() {
        jdbcTemplate.update("UPDATE auth_user SET password = ? WHERE id = ?", passwordEncoder.encode("local password"), ADMIN_ID);
        Assertions.assertThat(json(call(HttpMethod.GET, "user/me/admin-access", session(ADMIN, LoginMethod.VF), null)).get("passwordRequired").asBoolean()).isFalse();
        String token = session(ADMIN, LoginMethod.LOCAL);
        Assertions.assertThat(json(call(HttpMethod.GET, "user/me/admin-access", token, null)).get("passwordRequired").asBoolean()).isTrue();

        JsonNode enrolment = json(call(HttpMethod.POST, "user/me/admin-access/enrolment", token, null));
        Map<String, String> request = new HashMap<>(Map.of("password", PASSWORD, "enrolment", enrolment.get("enrolment").asText(),
                "totp", Totp.codeAt(enrolment.get("secret").asText(), now)));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, "user/me/admin-access", token, request));
        request.put("currentPassword", "local password");
        expect(HttpStatus.OK, call(HttpMethod.PUT, "user/me/admin-access", token, request));
    }

    @Test
    void testChangingNeedsCurrentPasswordAndCode() {
        String secret = setUp(SECOND);
        String token = session(SECOND, LoginMethod.VF);
        Map<String, String> request = new HashMap<>(Map.of("password", "another long password"));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, "user/me/admin-access", token, request));
        request.put("currentPassword", PASSWORD);
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, "user/me/admin-access", token, request));
        request.put("currentTotp", Totp.codeAt(secret, now));
        expect(HttpStatus.OK, call(HttpMethod.PUT, "user/me/admin-access", token, request));

        // the code was used up, the authenticator stays
        expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, "another long password", Totp.codeAt(secret, now)));
        nextCode();
        expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
        expect(HttpStatus.OK, signIn(SECOND, "another long password", Totp.codeAt(secret, now)));

        // only the authenticator
        nextCode();
        JsonNode enrolment = json(call(HttpMethod.POST, "user/me/admin-access/enrolment", token, null));
        String newSecret = enrolment.get("secret").asText();
        expect(HttpStatus.OK, call(HttpMethod.PUT, "user/me/admin-access", token, Map.of("enrolment", enrolment.get("enrolment").asText(),
                "totp", Totp.codeAt(newSecret, now), "currentPassword", "another long password", "currentTotp", Totp.codeAt(secret, now))));
        nextCode();
        expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, "another long password", Totp.codeAt(secret, now)));
        expect(HttpStatus.OK, signIn(SECOND, "another long password", Totp.codeAt(newSecret, now)));
    }

    @Test
    void testRefusesWeakPasswordsWrongCodesAndForeignOrExpiredSetups() {
        String token = session(SECOND, LoginMethod.VF);
        JsonNode enrolment = json(call(HttpMethod.POST, "user/me/admin-access/enrolment", token, null));
        String blob = enrolment.get("enrolment").asText();
        String code = Totp.codeAt(enrolment.get("secret").asText(), now);

        for (String weak : new String[] { "short", "Second@test.de", "ä".repeat(37) }) {
            expect(HttpStatus.BAD_REQUEST, call(HttpMethod.PUT, "user/me/admin-access", token, Map.of("password", weak, "enrolment", blob, "totp", code)));
        }
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.PUT, "user/me/admin-access", token, Map.of("password", PASSWORD)));
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.PUT, "user/me/admin-access", token, Map.of("password", PASSWORD, "enrolment", blob, "totp", "12345")));
        // the setup of one account is worthless for another one
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.PUT, "user/me/admin-access", session(ADMIN, LoginMethod.VF),
                Map.of("password", PASSWORD, "enrolment", blob, "totp", code)));
        setTime(now.plus(Duration.ofMinutes(31)));
        expect(HttpStatus.GONE, call(HttpMethod.PUT, "user/me/admin-access", token, Map.of("password", PASSWORD, "enrolment", blob,
                "totp", Totp.codeAt(enrolment.get("secret").asText(), now))));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM auth_user WHERE totp_secret IS NOT NULL", Integer.class)).isZero();
    }

    @Test
    void testMembersHaveNoAdminAccess() {
        String token = session(USER, LoginMethod.VF);
        Assertions.assertThat(json(call(HttpMethod.GET, "user/me/admin-access", token, null)).get("eligible").asBoolean()).isFalse();
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "user/me/admin-access/enrolment", token, null));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, "user/me/admin-access", token, Map.of("password", PASSWORD)));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "user/" + SECOND_ID + "/admin-invitation", token, null));
        expect(HttpStatus.UNAUTHORIZED, call(HttpMethod.GET, "user/me/admin-access", null, null));
    }

    @Test
    void testNothingIsChangedWhileWorkingAsAnotherUser() {
        // the user became an administrator in the meantime
        grant(USER_ID, ROLE_ADMIN);
        String token = jwtUtils.generateImpersonationToken(new UserDetailsImpl(USER_ID, USER, "", java.util.List.of()), ADMIN, LoginMethod.VF);
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "user/me/admin-access", token, null));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "user/me/admin-access/enrolment", token, null));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, "user/me/admin-access", token, Map.of("password", PASSWORD)));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "user/" + SECOND_ID + "/admin-invitation", token, null));
    }

    @Test
    void testImpersonationKeepsTheSignInMethodOfTheAdministrator() {
        String token = json(call(HttpMethod.POST, "user/" + USER_ID + "/impersonate", session(ADMIN, LoginMethod.LOCAL), null)).get("token").asText();
        String back = json(call(HttpMethod.POST, "user/impersonation/stop", token, null)).get("token").asText();
        Assertions.assertThat(jwtUtils.getLoginMethod(back)).isEqualTo(LoginMethod.LOCAL);
    }

    // --- links -------------------------------------------------------------------------------------------------------

    @Test
    void testALinkSetsUpTheAccessOnceAndSignsIn() {
        String link = invite(ADMIN, SECOND_ID);
        // only the hash is stored
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT token_hash FROM tenant_invitation", String.class)).hasSize(64).isNotEqualTo(link);

        JsonNode info = json(check(link));
        Assertions.assertThat(info.get("username").asText()).isEqualTo(SECOND);
        Assertions.assertThat(info.get("reset").asBoolean()).isFalse();
        Assertions.assertThat(info.get("changeable").asBoolean()).isTrue();
        Assertions.assertThat(info.get("enrolment").get("uri").asText()).startsWith("otpauth://totp/").contains("second%40test.de");
        // a weak password does not use the link up
        expect(HttpStatus.BAD_REQUEST, complete(link, "short", info.get("enrolment")));

        String token = json(complete(link, PASSWORD, info.get("enrolment"))).get("token").asText();
        expect(HttpStatus.OK, call(HttpMethod.GET, "user/page", token, null));

        expect(HttpStatus.NOT_FOUND, check(link));
        expect(HttpStatus.NOT_FOUND, complete(link, PASSWORD, info.get("enrolment")));
        nextCode();
        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, Totp.codeAt(info.get("enrolment").get("secret").asText(), now)));
    }

    @Test
    void testLinksExpireAndANewOneVoidsTheOneBefore() {
        String first = invite(ADMIN, SECOND_ID);
        String second = invite(ADMIN, SECOND_ID);
        expect(HttpStatus.NOT_FOUND, check(first));
        expect(HttpStatus.OK, check(second));
        expect(HttpStatus.NOT_FOUND, check("unknown"));
        setTime(now.plus(AdminAccessService.INVITATION_VALIDITY));
        expect(HttpStatus.NOT_FOUND, check(second));
    }

    @Test
    void testALinkOfAnAdministratorNeverChangesAnExistingAccess() {
        String before = invite(ADMIN, SECOND_ID);
        String secret = setUp(SECOND);
        // setting up the access voided the open link
        expect(HttpStatus.NOT_FOUND, check(before));

        // creating one looks the same as for an account without access
        JsonNode info = json(check(invite(ADMIN, SECOND_ID)));
        Assertions.assertThat(info.get("changeable").asBoolean()).isFalse();
        Assertions.assertThat(info.get("enrolment").isNull()).isTrue();

        expect(HttpStatus.CONFLICT, call(HttpMethod.POST, "auth/admin/setup", null,
                Map.of("token", invite(ADMIN, SECOND_ID), "password", "taken over by me", "enrolment", "v1:x", "totp", "123456")));
        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
    }

    @Test
    void testAnAdministratorCannotTakeOverASuperAdministrator() {
        grant(SECOND_ID, ROLE_SUPER_ADMIN);
        JsonNode info = json(check(invite(ADMIN, SECOND_ID)));
        Assertions.assertThat(info.get("changeable").asBoolean()).isFalse();
    }

    @Test
    void testSuperAdministratorsResetAnAccess() {
        String secret = setUp(SECOND);
        grant(ADMIN_ID, ROLE_SUPER_ADMIN);
        String link = invite(ADMIN, SECOND_ID);
        JsonNode info = json(check(link));
        Assertions.assertThat(info.get("reset").asBoolean()).isTrue();
        // the access stays until the link is used
        expect(HttpStatus.OK, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));

        expect(HttpStatus.OK, complete(link, "a completely new one", info.get("enrolment")));
        nextCode();
        expect(HttpStatus.UNAUTHORIZED, signIn(SECOND, PASSWORD, Totp.codeAt(secret, now)));
        expect(HttpStatus.OK, signIn(SECOND, "a completely new one", Totp.codeAt(info.get("enrolment").get("secret").asText(), now)));
    }

    @Test
    void testLinksAreVoidOnceTheRolesAreGone() {
        setUp(SECOND);
        grant(ADMIN_ID, ROLE_SUPER_ADMIN);
        String reset = invite(ADMIN, SECOND_ID);
        // no super administrator any more: the link resets nothing
        jdbcTemplate.update("UPDATE auth_user SET super_admin = FALSE WHERE id = ?", ADMIN_ID);
        Assertions.assertThat(json(check(reset)).get("changeable").asBoolean()).isFalse();
        // neither administrator
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id = ?", ADMIN_ID);
        expect(HttpStatus.NOT_FOUND, check(reset));
        grant(ADMIN_ID, ROLE_ADMIN);
        // the invited one is no administrator any more
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id = ?", SECOND_ID);
        expect(HttpStatus.NOT_FOUND, check(reset));
    }

    @Test
    void testLinksOnlyForOtherAdministrators() {
        String token = session(ADMIN, LoginMethod.VF);
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.POST, "user/" + USER_ID + "/admin-invitation", token, null));
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.POST, "user/" + ADMIN_ID + "/admin-invitation", token, null));
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "user/unknown/admin-invitation", token, null));
        // an administrator learns nothing about the platform role, super administrators may invite each other
        grant(USER_ID, ROLE_SUPER_ADMIN);
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.POST, "user/" + USER_ID + "/admin-invitation", token, null));
        grant(ADMIN_ID, ROLE_SUPER_ADMIN);
        expect(HttpStatus.OK, call(HttpMethod.POST, "user/" + USER_ID + "/admin-invitation", token, null));
    }

    /** From the platform page: the creator works without a club, the invited one belongs to none. */
    @Test
    void testSuperAdministratorsInviteEachOtherWithoutAClub() {
        grant(ADMIN_ID, ROLE_SUPER_ADMIN);
        grant(SECOND_ID, ROLE_SUPER_ADMIN);
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id = ?", SECOND_ID);
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id = ?", SECOND_ID);
        String inClub = session(ADMIN, LoginMethod.ADMIN);
        String platformOnly;
        try (var none = TenantContext.enter(null)) {
            platformOnly = session(ADMIN, LoginMethod.ADMIN);
        }

        for (String creator : java.util.List.of(inClub, platformOnly)) {
            jdbcTemplate.update("UPDATE auth_user SET totp_secret = NULL, totp_last_step = NULL WHERE id = ?", SECOND_ID);
            String link = json(call(HttpMethod.POST, "user/" + SECOND_ID + "/admin-invitation", creator, null)).get("token").asText();
            JsonNode info = json(check(link));
            Assertions.assertThat(info.get("changeable").asBoolean()).isTrue();
            JsonNode session = json(complete(link, PASSWORD, info.get("enrolment")));
            expect(HttpStatus.OK, call(HttpMethod.GET, "platform/super-admins", session.get("token").asText(), null));
            nextCode();
        }
    }

    @Test
    void testDeletingAUserRemovesTheAccess() {
        setUp(SECOND);
        invite(ADMIN, SECOND_ID);
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id = ?", SECOND_ID);
        grant(SECOND_ID, ROLE_USER);

        userService.deleteUser(SECOND_ID, ADMIN);

        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT totp_secret, totp_last_step FROM auth_user WHERE id = ?", SECOND_ID);
        Assertions.assertThat(row.values()).containsOnlyNulls();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tenant_invitation", Integer.class)).isZero();
    }

    @Test
    void testTheSecretIsNeverPartOfAnotherAnswer() {
        setUp(SECOND);
        String token = createHeadersWithToken(UserRole.ROLE_ADMIN).getFirst(HttpHeaders.AUTHORIZATION).substring(7);
        Assertions.assertThat(json(call(HttpMethod.GET, "user/page", token, null)).toString()).doesNotContainIgnoringCase("totp").doesNotContain("configured");
        User user = new User(SECOND, "x");
        user.setTotpSecret("v1:secret");
        Assertions.assertThat(user.toString()).doesNotContain("v1:secret");
    }
}
