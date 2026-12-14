package de.ct.manager.schedule.authentication;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.plugins.vf.VFConnector;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/**
 * Signing in with several clubs. test@test.com (1234) is a member of the first club and administrator of the other one,
 * admin@test.de (5678) administrator of the first one only; nobody belongs to the third.
 */
@SuppressWarnings("null")
class ClubSignInIntegrationTest extends AbstractIntegrationTest {

    private static final String OTHER = "other-club";
    private static final String THIRD = "third-club";
    private static final String USER = "test@test.com";
    private static final String ADMIN = "admin@test.de";
    private static final String PASSWORD = "Geheim-123";
    private static final String PIN = "123456";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private KioskAuthService kioskAuthService;
    @Autowired
    private VFApiKeyStore vfApiKeyStore;
    @Autowired
    private MembershipService memberships;
    @Autowired
    private UserRepository userRepository;
    @MockitoBean
    private VFConnector vfConnector;

    private String originalHash;

    @BeforeEach
    void threeClubs() {
        kioskAuthService.resetAttempts();
        originalHash = jdbcTemplate.queryForObject("SELECT password FROM auth_user WHERE id = '1234'", String.class);
        jdbcTemplate.update("UPDATE auth_user SET password = ?", passwordEncoder.encode(PASSWORD));
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other'), (?, 'third', 'Third club', 'Third')", OTHER, THIRD);
        jdbcTemplate.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'WINCH'), (?, 'MAINTENANCE')", OTHER, OTHER);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, kiosk_pin) VALUES ('m-other', 0, ?, '1234', ?)", OTHER, passwordEncoder.encode(PIN));
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-other', 'ROLE_ADMIN')");
    }

    @AfterEach
    void cleanUp() {
        kioskAuthService.resetAttempts();
        jdbcTemplate.update("DELETE FROM common_settings");
        jdbcTemplate.update("DELETE FROM participant");
        jdbcTemplate.update("DELETE FROM user_achievement");
        jdbcTemplate.update("DELETE FROM tenant_branding WHERE tenant_id IN (?, ?)", OTHER, THIRD);
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE tenant_id IN (?, ?) OR user_id NOT IN ('1234', '5678')", OTHER, THIRD);
        jdbcTemplate.update("DELETE FROM auth_user WHERE id NOT IN ('1234', '5678')");
        jdbcTemplate.update("UPDATE auth_user SET password = ?, super_admin = FALSE", originalHash);
        jdbcTemplate.update("UPDATE tenant_membership SET deleted_at = NULL, kiosk_pin = NULL");
        jdbcTemplate.update("DELETE FROM tenant WHERE id IN (?, ?)", OTHER, THIRD);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private static void expect(HttpStatus status, ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    private ResponseEntity<String> signIn(String username, String password, String tenant) {
        return call(HttpMethod.POST, "auth/signin" + (tenant == null ? "" : "?tenant=" + tenant), null, Map.of("username", username, "password", password));
    }

    private String clubOf(JsonNode session) {
        return jwtUtils.getTenantFromJwtToken(session.get("token").asString());
    }

    private String token(String username, String tenantId, LoginMethod method) {
        try (var club = TenantContext.enter(tenantId)) {
            return jwtUtils.generateJwtToken(new UserDetailsImpl("x", username, "", List.of()), method);
        }
    }

    private void vereinsflieger(String tenantId) {
        try (var club = TenantContext.enter(tenantId)) {
            vfApiKeyStore.storeSecurityQuestion("Frage " + tenantId, "Blau");
            vfApiKeyStore.store("key-" + tenantId);
        }
    }

    // --- local sign in -----------------------------------------------------------------------------------------------

    @Test
    void testWithOneClubTheSignInLeadsStraightIn() {
        JsonNode session = json(signIn(ADMIN, PASSWORD, null));
        Assertions.assertThat(clubOf(session)).isEqualTo(TestTenant.ID);
        Assertions.assertThat(session.get("roles").toString()).isEqualTo("[\"ROLE_ADMIN\"]");
        Assertions.assertThat(session.has("tenants")).isFalse();
        expect(HttpStatus.OK, call(HttpMethod.GET, "user/page", session.get("token").asString(), null));
    }

    @Test
    void testWithSeveralClubsTheAccountChoosesAmongItsOwn() {
        JsonNode choice = json(signIn(USER, PASSWORD, null));
        Assertions.assertThat(choice.get("token").isNull()).isTrue();
        Assertions.assertThat(choice.get("tenants").findValuesAsString("id")).containsExactly(TestTenant.ID, OTHER);

        JsonNode there = json(signIn(USER, PASSWORD, OTHER));
        Assertions.assertThat(clubOf(there)).isEqualTo(OTHER);
        Assertions.assertThat(there.get("roles").toString()).isEqualTo("[\"ROLE_ADMIN\"]");
        Assertions.assertThat(json(signIn(USER, PASSWORD, TestTenant.ID)).get("roles").toString()).isEqualTo("[\"ROLE_USER\"]");
    }

    @Test
    void testEveryRefusalOfTheLocalSignInLooksTheSame() {
        // only a member of a club that signs in through Vereinsflieger
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id = '1234'");
        vereinsflieger(OTHER);
        try {
            String wrongPassword = signIn(ADMIN, "wrong", null).getBody();
            for (ResponseEntity<String> refused : List.of(signIn("nobody@test.com", PASSWORD, null), signIn(USER, PASSWORD, null), signIn(ADMIN, "wrong", null),
                    // another club, an unknown one
                    signIn(ADMIN, PASSWORD, THIRD), signIn("nobody@test.com", PASSWORD, THIRD), signIn(ADMIN, PASSWORD, "unknown"))) {
                expect(HttpStatus.UNAUTHORIZED, refused);
                Assertions.assertThat(refused.getBody()).isEqualTo(wrongPassword);
            }
        } finally {
            jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id, tenant_id) VALUES ('1234', 0, '1234', ?)", TestTenant.ID);
            jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('1234', 'ROLE_USER')");
        }
    }

    @Test
    void testAnOldSessionDoesNotDecideTheClubOfTheSignIn() {
        String there = token(USER, OTHER, LoginMethod.LOCAL);
        JsonNode session = json(call(HttpMethod.POST, "auth/signin", there, Map.of("username", ADMIN, "password", PASSWORD)));
        Assertions.assertThat(clubOf(session)).isEqualTo(TestTenant.ID);
    }

    // --- Vereinsflieger ----------------------------------------------------------------------------------------------

    @Test
    void testTheVereinsfliegerSignInIsTheOneOfTheChosenClub() {
        vereinsflieger(OTHER);
        Map<String, String> clubs = new HashMap<>();
        when(vfConnector.signIn(any())).thenAnswer(call -> {
            clubs.put("signedIn", TenantContext.current());
            return new UsernamePasswordAuthenticationToken(new UserDetailsImpl("1234", USER, "", List.of()), "x");
        });

        Map<String, String> request = Map.of("username", USER, "password", "vf", "securityAnswer", "blau");
        Assertions.assertThat(clubOf(json(call(HttpMethod.POST, "auth/signin?tenant=" + OTHER, null, request)))).isEqualTo(OTHER);
        Assertions.assertThat(clubs).containsEntry("signedIn", OTHER);

        // the local password opens the other club only, without any choice
        Assertions.assertThat(clubOf(json(signIn(USER, PASSWORD, null)))).isEqualTo(TestTenant.ID);
        expect(HttpStatus.BAD_REQUEST, signIn(USER, PASSWORD, OTHER));
    }

    @Test
    void testTheOptionsAreTheOnesOfTheClub() {
        vereinsflieger(OTHER);
        JsonNode there = json(call(HttpMethod.GET, "auth/login-options?tenant=" + OTHER, null, null));
        Assertions.assertThat(there.get("vfLogin").asBoolean()).isTrue();
        Assertions.assertThat(there.get("securityQuestion").asString()).isEqualTo("Frage " + OTHER);
        Assertions.assertThat(there.get("modules").toString()).isEqualTo("[\"MAINTENANCE\",\"WINCH\"]");
        Assertions.assertThat(json(call(HttpMethod.GET, "auth/login-options?tenant=" + TestTenant.ID, null, null)).get("vfLogin").asBoolean()).isFalse();

        for (String none : List.of("", "?tenant=unknown")) {
            Assertions.assertThat(call(HttpMethod.GET, "auth/login-options" + none, null, null).getBody()).isEqualTo("{\"vfLogin\":false,\"securityQuestion\":null,\"modules\":null}");
        }
    }

    // --- changing the club -------------------------------------------------------------------------------------------

    private List<String> open(String token) {
        return json(call(HttpMethod.GET, "auth/tenants", token, null)).valueStream().filter(club -> club.get("open").asBoolean()).map(club -> club.get("id").asString()).toList();
    }

    @Test
    void testChangesBetweenTheOwnClubs() {
        String here = token(USER, TestTenant.ID, LoginMethod.LOCAL);
        JsonNode clubs = json(call(HttpMethod.GET, "auth/tenants", here, null));
        Assertions.assertThat(clubs.findValuesAsString("id")).containsExactly(TestTenant.ID, OTHER);
        Assertions.assertThat(clubs.findValues("current").toString()).isEqualTo("[true, false]");

        JsonNode there = json(call(HttpMethod.POST, "auth/switch-tenant/" + OTHER, here, null));
        Assertions.assertThat(clubOf(there)).isEqualTo(OTHER);
        Assertions.assertThat(there.get("roles").toString()).isEqualTo("[\"ROLE_ADMIN\"]");
        Assertions.assertThat(jwtUtils.getLoginMethod(there.get("token").asString())).isEqualTo(LoginMethod.LOCAL);

        // where the account is no member looks like a club that does not exist
        ResponseEntity<String> foreign = call(HttpMethod.POST, "auth/switch-tenant/" + THIRD, here, null);
        ResponseEntity<String> unknown = call(HttpMethod.POST, "auth/switch-tenant/unknown", here, null);
        expect(HttpStatus.NOT_FOUND, foreign);
        Assertions.assertThat(foreign.getBody()).isEqualTo(unknown.getBody());
    }

    @Test
    void testEndedMembershipsAndDisabledClubsAreNotOffered() {
        String here = token(USER, TestTenant.ID, LoginMethod.LOCAL);
        jdbcTemplate.update("UPDATE tenant_membership SET deleted_at = CURRENT_TIMESTAMP WHERE id = 'm-other'");
        Assertions.assertThat(open(here)).containsExactly(TestTenant.ID);
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "auth/switch-tenant/" + OTHER, here, null));

        jdbcTemplate.update("UPDATE tenant_membership SET deleted_at = NULL WHERE id = 'm-other'");
        jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED' WHERE id = ?", OTHER);
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "auth/switch-tenant/" + OTHER, here, null));
    }

    @Test
    void testOnlyASufficientSignInOpensAnotherClub() {
        vereinsflieger(OTHER);
        // a local password does not get past Vereinsflieger, the admin sign in does for its administrators
        Assertions.assertThat(open(token(USER, TestTenant.ID, LoginMethod.LOCAL))).containsExactly(TestTenant.ID);
        expect(HttpStatus.CONFLICT, call(HttpMethod.POST, "auth/switch-tenant/" + OTHER, token(USER, TestTenant.ID, LoginMethod.LOCAL), null));
        Assertions.assertThat(open(token(USER, TestTenant.ID, LoginMethod.ADMIN))).containsExactly(TestTenant.ID, OTHER);
        jdbcTemplate.update("UPDATE tenant_membership_role SET role = 'ROLE_USER' WHERE membership_id = 'm-other'");
        Assertions.assertThat(open(token(USER, TestTenant.ID, LoginMethod.ADMIN))).containsExactly(TestTenant.ID);
        // Vereinsflieger only vouches for the members of its own club
        JsonNode own = json(call(HttpMethod.GET, "auth/tenants", token(USER, OTHER, LoginMethod.VF), null));
        Assertions.assertThat(own.findValuesAsString("id")).containsExactly(OTHER);
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "auth/switch-tenant/" + TestTenant.ID, token(USER, OTHER, LoginMethod.VF), null));
    }

    @Test
    void testNeitherKioskNorImpersonationReachTheOtherClubs() {
        UserDetailsImpl user = new UserDetailsImpl("1234", USER, "", List.of());
        for (String token : List.of(jwtUtils.generateKioskToken(user), jwtUtils.generateImpersonationToken(user, ADMIN, LoginMethod.LOCAL))) {
            expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "auth/tenants", token, null));
            expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "auth/switch-tenant/" + OTHER, token, null));
        }
        expect(HttpStatus.UNAUTHORIZED, call(HttpMethod.GET, "auth/tenants", null, null));
        expect(HttpStatus.UNAUTHORIZED, call(HttpMethod.POST, "auth/switch-tenant/" + OTHER, null, null));
    }

    @Test
    void testAVereinsfliegerSessionHoldsNoPlatformRoleOnceThereAreSeveralClubs() {
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE id = '5678'");
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "platform/super-admins", token(ADMIN, TestTenant.ID, LoginMethod.VF), null));
        expect(HttpStatus.OK, call(HttpMethod.GET, "platform/super-admins", token(ADMIN, TestTenant.ID, LoginMethod.ADMIN), null));
        // no member there: nothing is left of the session
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "tenant/current", token(ADMIN, OTHER, LoginMethod.VF), null));

        jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED' WHERE id <> ?", TestTenant.ID);
        expect(HttpStatus.OK, call(HttpMethod.GET, "platform/super-admins", token(ADMIN, TestTenant.ID, LoginMethod.VF), null));
    }

    // --- kiosk -------------------------------------------------------------------------------------------------------

    private ResponseEntity<String> kiosk(String tenant, String pin) {
        return call(HttpMethod.POST, "auth/kiosk/signin" + (tenant == null ? "" : "?tenant=" + tenant), null, Map.of("username", USER, "pin", pin));
    }

    @Test
    void testTheKioskPinAndItsLockBelongToTheClub() {
        JsonNode session = json(kiosk(OTHER, PIN));
        Assertions.assertThat(clubOf(session)).isEqualTo(OTHER);
        Assertions.assertThat(jwtUtils.getLoginMethod(session.get("token").asString())).isEqualTo(LoginMethod.KIOSK);
        for (String tenant : new String[] { TestTenant.ID, THIRD, "unknown", null }) {
            expect(HttpStatus.UNAUTHORIZED, kiosk(tenant, PIN));
        }

        for (int i = 1; i < KioskAuthService.MAX_FAILED_ATTEMPTS; i++) {
            kiosk(TestTenant.ID, PIN);
        }
        expect(HttpStatus.TOO_MANY_REQUESTS, kiosk(TestTenant.ID, PIN));
        expect(HttpStatus.OK, kiosk(OTHER, PIN));
    }

    // --- registration ------------------------------------------------------------------------------------------------

    private void participant(String email, String tenantId, String key) {
        jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth, registration_key) VALUES (?, 0, ?, 'A', 'B', ?, '1990-01-01', ?)",
                tenantId.substring(0, 5) + email.substring(0, 5), tenantId, email, key);
    }

    private ResponseEntity<String> register(String email, String password, String key, String tenant) {
        return call(HttpMethod.POST, "auth/signup" + (tenant == null ? "" : "?tenant=" + tenant), null, Map.of("username", email, "password", password, "registrationKey", key));
    }

    @Test
    void testRegistersInTheClubOfTheKey() {
        participant("newcomer@test.com", OTHER, "4711");
        expect(HttpStatus.BAD_REQUEST, register("newcomer@test.com", PASSWORD, "4711", TestTenant.ID));
        expect(HttpStatus.CONFLICT, register("newcomer@test.com", PASSWORD, "4711", null));
        expect(HttpStatus.OK, register("newcomer@test.com", PASSWORD, "4711", OTHER));
        Assertions.assertThat(clubOf(json(signIn("newcomer@test.com", PASSWORD, null)))).isEqualTo(OTHER);

        vereinsflieger(OTHER);
        participant("later@test.com", OTHER, "4711");
        expect(HttpStatus.CONFLICT, register("later@test.com", PASSWORD, "4711", OTHER));
    }

    @Test
    void testAnAccountJoinsAnotherClubWithItsPasswordAndTheAnswerDoesNotTellAboutIt() {
        participant(ADMIN, OTHER, "4711");
        participant(USER, OTHER, "4711");

        String wrongKey = register(ADMIN, PASSWORD, "wrong", OTHER).getBody();
        for (ResponseEntity<String> refused : List.of(register("nobody@test.com", PASSWORD, "4711", OTHER),
                register(USER, PASSWORD, "4711", OTHER), register(ADMIN, PASSWORD, "wrong", OTHER))) {
            expect(HttpStatus.BAD_REQUEST, refused);
            Assertions.assertThat(refused.getBody()).isEqualTo(wrongKey);
        }
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tenant_membership WHERE user_id = '5678'", Integer.class)).isEqualTo(1);

        expect(HttpStatus.OK, register(ADMIN, PASSWORD, "4711", OTHER));
        JsonNode there = json(signIn(ADMIN, PASSWORD, OTHER));
        Assertions.assertThat(there.get("roles").toString()).isEqualTo("[\"ROLE_USER\"]");
        Assertions.assertThat(json(signIn(ADMIN, PASSWORD, TestTenant.ID)).get("roles").toString()).isEqualTo("[\"ROLE_ADMIN\"]");
    }

    @Test
    void testWithoutThePasswordOfTheAccountTheNewOneOnlyOpensTheClub() {
        participant(ADMIN, OTHER, "4711");
        participant("newcomer@test.com", OTHER, "4711");
        // the same answer as for an address without account
        ResponseEntity<String> joined = register(ADMIN, "Another-123", "4711", OTHER);
        ResponseEntity<String> created = register("newcomer@test.com", "Another-123", "4711", OTHER);
        expect(HttpStatus.OK, joined);
        Assertions.assertThat(joined.getBody()).isEqualTo(created.getBody());

        // the password opens this club and no other one, with and without choosing it
        String there = json(signIn(ADMIN, "Another-123", OTHER)).get("token").asString();
        Assertions.assertThat(jwtUtils.getLoginMethod(there)).isEqualTo(LoginMethod.CLUB);
        Assertions.assertThat(clubOf(json(signIn(ADMIN, "Another-123", null)))).isEqualTo(OTHER);
        expect(HttpStatus.UNAUTHORIZED, signIn(ADMIN, "Another-123", TestTenant.ID));
        Assertions.assertThat(open(there)).containsExactly(OTHER);
        Assertions.assertThat(json(call(HttpMethod.GET, "auth/tenants", there, null))).hasSize(1);
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "auth/switch-tenant/" + TestTenant.ID, there, null));
        // and the one of the account does not open it: whoever made the account is not known here
        ResponseEntity<String> refused = signIn(ADMIN, PASSWORD, OTHER);
        expect(HttpStatus.UNAUTHORIZED, refused);
        Assertions.assertThat(refused.getBody()).isEqualTo(signIn(ADMIN, "wrong", OTHER).getBody());
        Assertions.assertThat(clubOf(json(signIn(ADMIN, PASSWORD, null)))).isEqualTo(TestTenant.ID);

        // nor the platform, and the account keeps its password
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE id = '5678'");
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "platform/super-admins", there, null));
        Assertions.assertThat(clubOf(json(signIn(ADMIN, PASSWORD, TestTenant.ID)))).isEqualTo(TestTenant.ID);
        Assertions.assertThat(json(signIn(ADMIN, PASSWORD, null)).get("tenants")).hasSize(2);
    }

    // --- members the club added (import, users page) -----------------------------------------------------------------

    private void pending(String userId, String username, String tenantId) {
        if (username != null) {
            jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'unusable')", userId, username);
        }
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, pending) VALUES (?, 0, ?, ?, TRUE)", "p-" + userId, tenantId, userId);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_USER')", "p-" + userId);
    }

    private boolean isPending(String userId) {
        return jdbcTemplate.queryForObject("SELECT pending FROM tenant_membership WHERE id = ?", Boolean.class, "p-" + userId);
    }

    @Test
    void testWhoTheClubAddedRegistersAndGetsTheirAccount() {
        participant("newcomer@test.com", OTHER, "4711");
        pending("u-new", "newcomer@test.com", OTHER);
        expect(HttpStatus.UNAUTHORIZED, signIn("newcomer@test.com", PASSWORD, OTHER));
        expect(HttpStatus.BAD_REQUEST, register("newcomer@test.com", PASSWORD, "wrong", OTHER));

        expect(HttpStatus.OK, register("newcomer@test.com", PASSWORD, "4711", OTHER));
        Assertions.assertThat(isPending("u-new")).isFalse();
        // the password of the account, not only of the club
        Assertions.assertThat(jwtUtils.getLoginMethod(json(signIn("newcomer@test.com", PASSWORD, OTHER)).get("token").asString())).isEqualTo(LoginMethod.LOCAL);
        // only once
        expect(HttpStatus.BAD_REQUEST, register("newcomer@test.com", "Another-123", "4711", OTHER));
    }

    @Test
    void testThePasswordOfAnAccountOfAnotherClubIsNeverReplaced() {
        participant(ADMIN, OTHER, "4711");
        pending("5678", null, OTHER);
        expect(HttpStatus.OK, register(ADMIN, "Another-123", "4711", OTHER));
        expect(HttpStatus.UNAUTHORIZED, signIn(ADMIN, "Another-123", TestTenant.ID));
        expect(HttpStatus.OK, signIn(ADMIN, "Another-123", OTHER));
        expect(HttpStatus.OK, signIn(ADMIN, PASSWORD, TestTenant.ID));
    }

    @Test
    void testTheKeyDoesNotOpenAnAccountWithRights() {
        participant("newcomer@test.com", OTHER, "4711");
        pending("u-new", "newcomer@test.com", OTHER);
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('p-u-new', 'PERMISSION_OPERATIONS_MANAGE')");
        expect(HttpStatus.BAD_REQUEST, register("newcomer@test.com", PASSWORD, "4711", OTHER));
        jdbcTemplate.update("DELETE FROM tenant_membership_permission WHERE membership_id = 'p-u-new'");
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('p-u-new', 'ROLE_ADMIN')");
        expect(HttpStatus.BAD_REQUEST, register("newcomer@test.com", PASSWORD, "4711", OTHER));
    }

    /** Otherwise another club could make an account for somebody this club adds later, and get in with its password. */
    @Test
    void testAnAccountFromElsewhereDoesNotOpenAClubThatOnlyAddedTheMember() {
        participant(ADMIN, OTHER, "4711");
        pending("5678", null, OTHER);

        ResponseEntity<String> refused = signIn(ADMIN, PASSWORD, OTHER);
        expect(HttpStatus.UNAUTHORIZED, refused);
        Assertions.assertThat(refused.getBody()).isEqualTo(signIn("nobody@test.com", PASSWORD, OTHER).getBody());
        // not even told about it
        JsonNode here = json(signIn(ADMIN, PASSWORD, null));
        Assertions.assertThat(clubOf(here)).isEqualTo(TestTenant.ID);
        for (LoginMethod method : List.of(LoginMethod.LOCAL, LoginMethod.ADMIN)) {
            String token = token(ADMIN, TestTenant.ID, method);
            Assertions.assertThat(json(call(HttpMethod.GET, "auth/tenants", token, null)).findValuesAsString("id")).containsExactly(TestTenant.ID);
            expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "auth/switch-tenant/" + OTHER, token, null));
        }
        Assertions.assertThat(isPending("5678")).isTrue();

        // the key of the club together with the password of the account does
        expect(HttpStatus.OK, register(ADMIN, PASSWORD, "4711", OTHER));
        Assertions.assertThat(isPending("5678")).isFalse();
        Assertions.assertThat(json(signIn(ADMIN, PASSWORD, OTHER)).get("roles").toString()).isEqualTo("[\"ROLE_USER\"]");
        Assertions.assertThat(open(token(ADMIN, TestTenant.ID, LoginMethod.LOCAL))).containsExactly(TestTenant.ID, OTHER);
    }

    @Test
    void testVereinsfliegerVouchesForTheMemberNotForThePasswordOfTheAccount() {
        pending("5678", null, OTHER);
        User account = userRepository.findByUsername(ADMIN).orElseThrow();
        try (var club = TenantContext.enter(OTHER)) {
            memberships.arriveThroughVereinsflieger(account, "Admin, Anna");
        }
        Assertions.assertThat(isPending("5678")).isFalse();
        expect(HttpStatus.UNAUTHORIZED, signIn(ADMIN, PASSWORD, OTHER));
        Assertions.assertThat(open(token(ADMIN, TestTenant.ID, LoginMethod.LOCAL))).containsExactly(TestTenant.ID);

        // a member the club knows already stays as they are
        try (var club = TenantContext.enter(TestTenant.ID)) {
            memberships.arriveThroughVereinsflieger(account, "Admin, Anna");
        }
        expect(HttpStatus.OK, signIn(ADMIN, PASSWORD, TestTenant.ID));
    }

    // --- public ------------------------------------------------------------------------------------------------------

    @Test
    void testThePublicListShowsTheActiveClubsAndNothingElse() {
        vereinsflieger(OTHER);
        jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED' WHERE id = ?", THIRD);
        JsonNode clubs = json(call(HttpMethod.GET, "public/tenants", null, null));
        Assertions.assertThat(clubs.findValuesAsString("id")).containsExactly(TestTenant.ID, OTHER);
        Assertions.assertThat(clubs.get(0).propertyNames()).containsExactlyInAnyOrder("id", "slug", "name", "shortName", "vfLogin", "primaryColor", "logo", "favicon", "brandingVersion");
        Assertions.assertThat(json(call(HttpMethod.GET, "public/tenants?vf=true", null, null)).findValuesAsString("id")).containsExactly(OTHER);
        Assertions.assertThat(json(call(HttpMethod.GET, "public/tenants?vf=false", null, null)).findValuesAsString("id")).containsExactly(TestTenant.ID);
        // also with a session that is of no use any more
        expect(HttpStatus.OK, call(HttpMethod.GET, "public/tenants", token(ADMIN, OTHER, LoginMethod.LOCAL), null));
    }

    @Test
    void testTheBrandingOfAClub() {
        jdbcTemplate.update("INSERT INTO tenant_branding (tenant_id, primary_color, logo, logo_content_type) VALUES (?, 'sky', ?, 'image/png')", OTHER, new byte[] { 1, 2, 3 });
        Assertions.assertThat(call(HttpMethod.GET, "public/tenants/other/branding", null, null).getBody())
                .isEqualTo("{\"name\":\"Other club\",\"shortName\":\"Other\",\"primaryColor\":\"sky\",\"logo\":true,\"favicon\":false}");
        ResponseEntity<byte[]> logo = restTemplate.getForEntity(createURLWithPort("public/tenants/other/branding/logo"), byte[].class);
        Assertions.assertThat(logo.getBody()).containsExactly(1, 2, 3);
        Assertions.assertThat(logo.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
        Assertions.assertThat(logo.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.GET, "public/tenants/other/branding/favicon", null, null));

        jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED' WHERE id = ?", OTHER);
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.GET, "public/tenants/other/branding", null, null));
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.GET, "public/tenants/unknown/branding", null, null));
    }
}
