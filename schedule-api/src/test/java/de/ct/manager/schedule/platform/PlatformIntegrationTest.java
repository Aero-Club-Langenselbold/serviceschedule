package de.ct.manager.schedule.platform;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.adminaccess.Totp;
import tools.jackson.databind.JsonNode;

/** admin@test.de (5678) is super administrator, test@test.com (1234) a member of the first club. */
@SuppressWarnings("null")
class PlatformIntegrationTest extends AbstractIntegrationTest {

    private static final String SUPER = "admin@test.de";
    private static final String USER = "test@test.com";
    private static final String PASSWORD = "correct horse battery";
    private static final Map<String, Object> CLUB = club("Second club", "second-club", "SCHEDULE", "DEFECTS");

    private static Map<String, Object> club(String name, String slug, String... modules) {
        return Map.of("name", name, "shortName", "Second", "slug", slug, "modules", List.of(modules));
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private Tenants tenants;
    @Autowired
    private ClubDeletionJob deletionJob;

    private String originalName;
    private Set<ClubModule> originalModules;

    @BeforeEach
    void makeSuperAdmin() {
        originalModules = tenants.modules(TestTenant.ID);
        tenants.setModules(TestTenant.ID, EnumSet.allOf(ClubModule.class));
        originalName = jdbcTemplate.queryForObject("SELECT name FROM tenant WHERE id = ?", String.class, TestTenant.ID);
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE username = ?", SUPER);
    }

    @AfterEach
    void cleanUp() {
        tenants.setModules(TestTenant.ID, originalModules);
        jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        jdbcTemplate.update("DELETE FROM platform_audit_log");
        jdbcTemplate.update("DELETE FROM tenant_invitation");
        for (String table : List.of("common_settings", "member_status", "winch_book_setting", "winch_rope", "winch_incident_question", "winch_incident_type", "winch_logbook_text")) {
            jdbcTemplate.update("DELETE FROM " + table + " WHERE tenant_id <> ?", TestTenant.ID);
        }
        for (String table : List.of("tenant_membership_role", "tenant_membership_permission")) {
            jdbcTemplate.update("DELETE FROM " + table + " WHERE membership_id IN (SELECT id FROM tenant_membership WHERE tenant_id <> ?)", TestTenant.ID);
        }
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE tenant_id <> ?", TestTenant.ID);
        jdbcTemplate.update("DELETE FROM auth_user WHERE id NOT IN ('1234', '5678')");
        jdbcTemplate.update("UPDATE auth_user SET super_admin = FALSE");
        jdbcTemplate.update("DELETE FROM tenant WHERE id <> ?", TestTenant.ID);
        jdbcTemplate.update("UPDATE tenant SET name = ?, status = 'ACTIVE', deletion_due_at = NULL WHERE id = ?", originalName, TestTenant.ID);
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

    private String token(String username, LoginMethod method) {
        return jwtUtils.generateJwtToken(new UserDetailsImpl("x", username, "", List.of()), method);
    }

    private String admin() {
        return token(SUPER, LoginMethod.ADMIN);
    }

    private JsonNode second(JsonNode clubs) {
        return clubs.get("clubs").valueStream().filter(club -> "second-club".equals(club.get("slug").asString())).findFirst().orElseThrow();
    }

    /** Creates the second club and answers its id. */
    private String create() {
        return second(json(call(HttpMethod.POST, "platform/tenants", admin(), CLUB))).get("id").asString();
    }

    private ResponseEntity<String> invite(String club, String username) {
        return call(HttpMethod.POST, "platform/tenants/" + club + "/administrator", admin(), Map.of("username", username));
    }

    private List<String> log() {
        return json(call(HttpMethod.GET, "platform/audit-log", admin(), null)).get("content").valueStream()
                .map(entry -> entry.get("action").asString() + " " + entry.get("details").asString("")).toList();
    }

    @Test
    void testOnlyForSuperAdministrators() {
        for (String token : List.of(token(USER, LoginMethod.LOCAL), token(USER, LoginMethod.ADMIN))) {
            expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "platform/tenants", token, null));
            expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "platform/tenants", token, CLUB));
            expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, "platform/tenants/" + TestTenant.ID + "/status", token, Map.of("active", false)));
            expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "platform/audit-log", token, null));
            expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "platform/super-admins", token, Map.of("username", USER)));
        }
        expect(HttpStatus.UNAUTHORIZED, call(HttpMethod.GET, "platform/tenants", null, null));
        // administrator of the club, but not of the platform
        jdbcTemplate.update("UPDATE auth_user SET super_admin = FALSE");
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "platform/tenants", admin(), null));
    }

    @Test
    void testANewClubHasItsDefaultsAndTheChosenModules() {
        JsonNode before = json(call(HttpMethod.GET, "platform/tenants", admin(), null));
        Assertions.assertThat(before.get("creation").asString()).isEqualTo("ALLOWED");
        Assertions.assertThat(before.get("clubs")).hasSize(1);
        Assertions.assertThat(before.get("clubs").get(0).get("administered").asBoolean()).isTrue();

        JsonNode club = second(json(call(HttpMethod.POST, "platform/tenants", admin(), CLUB)));
        String id = club.get("id").asString();
        Assertions.assertThat(club.get("status").asString()).isEqualTo("ACTIVE");
        Assertions.assertThat(club.get("administered").asBoolean()).isFalse();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tenant_module WHERE tenant_id = ?", Integer.class, id)).isEqualTo(2);
        Assertions.assertThat(club.get("modules").valueStream().map(JsonNode::asString)).containsExactlyInAnyOrder("SCHEDULE", "DEFECTS");
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT name FROM winch_rope WHERE tenant_id = ?", String.class, id)).containsExactlyInAnyOrder("Seil 1", "Seil 2");
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT text_key FROM winch_logbook_text WHERE tenant_id = ?", String.class, id))
                .containsExactlyInAnyOrderElementsOf(jdbcTemplate.queryForList("SELECT text_key FROM winch_logbook_text WHERE tenant_id = ?", String.class, TestTenant.ID));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_status WHERE tenant_id = ?", Integer.class, id)).isEqualTo(6);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM winch_incident_question WHERE tenant_id = ?", Integer.class, id)).isEqualTo(1);
        Assertions.assertThat(log()).containsExactlyInAnyOrder("CLUB_CREATED second-club", "MODULES_CHANGED +SCHEDULE +DEFECTS");
        // everybody may choose it now
        Assertions.assertThat(json(call(HttpMethod.GET, "public/tenants", null, null)).findValuesAsString("name")).contains("Second club");
    }

    @Test
    void testNamesAndShortAddressesAreUniqueAndValid() {
        create();
        expect(HttpStatus.CONFLICT, call(HttpMethod.POST, "platform/tenants", admin(), club("Third", "second-club", "SCHEDULE")));
        expect(HttpStatus.CONFLICT, call(HttpMethod.POST, "platform/tenants", admin(), club("SECOND CLUB", "third", "SCHEDULE")));
        for (String slug : List.of("", "With Space", "UPPER", "-dash", "ümlaut")) {
            expect(HttpStatus.BAD_REQUEST, call(HttpMethod.POST, "platform/tenants", admin(), club("Third", slug, "SCHEDULE")));
        }
        // nothing is left of a refused one
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tenant", Integer.class)).isEqualTo(2);
        Assertions.assertThat(log()).hasSize(2);
    }

    /** No default: who creates a club decides what it uses. */
    @Test
    void testANewClubNeedsItsModules() {
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.POST, "platform/tenants", admin(), Map.of("name", "Third", "shortName", "Third", "slug", "third")));
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.POST, "platform/tenants", admin(), club("Third", "third")));
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.POST, "platform/tenants", admin(), club("Third", "third", "UNKNOWN")));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tenant", Integer.class)).isEqualTo(1);
        Assertions.assertThat(log()).isEmpty();
    }

    /** Else nobody would get on the platform any more: with several clubs Vereinsflieger does not open it. */
    @Test
    void testAFurtherClubNeedsTheAdminSignIn() {
        for (LoginMethod method : List.of(LoginMethod.VF, LoginMethod.LOCAL)) {
            Assertions.assertThat(json(call(HttpMethod.GET, "platform/tenants", token(SUPER, method), null)).get("creation").asString()).isEqualTo("ADMIN_SIGN_IN");
            expect(HttpStatus.CONFLICT, call(HttpMethod.POST, "platform/tenants", token(SUPER, method), CLUB));
        }
        String id = create();
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "platform/tenants", token(SUPER, LoginMethod.VF), null));

        json(call(HttpMethod.PUT, "platform/tenants/" + id + "/status", admin(), Map.of("active", false)));
        // one active club again, the second one comes back only the same way
        json(call(HttpMethod.GET, "platform/tenants", token(SUPER, LoginMethod.VF), null));
        expect(HttpStatus.CONFLICT, call(HttpMethod.PUT, "platform/tenants/" + id + "/status", token(SUPER, LoginMethod.VF), Map.of("active", true)));
        Assertions.assertThat(second(json(call(HttpMethod.PUT, "platform/tenants/" + id + "/status", admin(), Map.of("active", true)))).get("status").asString()).isEqualTo("ACTIVE");
        Assertions.assertThat(log()).containsExactlyInAnyOrder("CLUB_CREATED second-club", "MODULES_CHANGED +SCHEDULE +DEFECTS", "CLUB_DISABLED ", "CLUB_ENABLED ");
    }

    @Test
    void testRenamesAndDisablesButNeverTheLastActiveClub() {
        expect(HttpStatus.CONFLICT, call(HttpMethod.PUT, "platform/tenants/" + TestTenant.ID + "/status", admin(), Map.of("active", false)));
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.PUT, "platform/tenants/" + TestTenant.ID + "/status", admin(), Map.of()));
        String id = create();
        JsonNode renamed = second(json(call(HttpMethod.PUT, "platform/tenants/" + id, admin(), Map.of("name", " New name ", "shortName", "New"))));
        Assertions.assertThat(renamed.get("name").asString()).isEqualTo("New name");
        expect(HttpStatus.CONFLICT, call(HttpMethod.PUT, "platform/tenants/" + id, admin(), Map.of("name", originalName, "shortName", "New")));
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.PUT, "platform/tenants/unknown", admin(), Map.of("name", "X", "shortName", "X")));
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.PUT, "platform/tenants/unknown/status", admin(), Map.of("active", true)));

        // the members of a disabled club do not get in, the platform stays
        json(call(HttpMethod.PUT, "platform/tenants/" + TestTenant.ID + "/status", admin(), Map.of("active", false)));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "plan/list", token(USER, LoginMethod.LOCAL), null));
        json(call(HttpMethod.GET, "platform/tenants", admin(), null));
    }

    @Test
    void testTheFirstAdministratorComesThroughALink() {
        String id = create();
        JsonNode invited = json(invite(id, "boss@second.de"));
        Assertions.assertThat(second(invited.get("clubs")).get("administered").asBoolean()).isFalse();
        // mistyped the first time: who was invited before is out again and their link void
        String first = invited.get("invitation").get("token").asString();
        String link = json(invite(id, "chief@second.de")).get("invitation").get("token").asString();
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "auth/admin/setup/check", null, Map.of("token", first)));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM auth_user WHERE username = 'boss@second.de'", Integer.class)).isZero();

        JsonNode enrolment = json(call(HttpMethod.POST, "auth/admin/setup/check", null, Map.of("token", link))).get("enrolment");
        JsonNode session = json(call(HttpMethod.POST, "auth/admin/setup", null, Map.of("token", link, "password", PASSWORD, "enrolment", enrolment.get("enrolment").asString(),
                "totp", Totp.codeAt(enrolment.get("secret").asString(), java.time.Instant.now()))));
        Assertions.assertThat(jwtUtils.getTenantFromJwtToken(session.get("token").asString())).isEqualTo(id);
        Assertions.assertThat(session.get("roles").valueStream().map(JsonNode::asString)).containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_USER");
        // only their own club
        Assertions.assertThat(json(call(HttpMethod.GET, "user/page", session.get("token").asString(), null)).get("content").findValuesAsString("username")).containsExactly("chief@second.de");

        // from now on the club decides itself
        Assertions.assertThat(second(json(call(HttpMethod.GET, "platform/tenants", admin(), null))).get("administered").asBoolean()).isTrue();
        expect(HttpStatus.CONFLICT, invite(id, "other@second.de"));
        expect(HttpStatus.CONFLICT, invite(TestTenant.ID, "other@second.de"));
        expect(HttpStatus.BAD_REQUEST, invite(id, "no address"));
        expect(HttpStatus.NOT_FOUND, invite("unknown", "other@second.de"));
        Assertions.assertThat(log()).contains("ADMIN_INVITED boss@second.de", "ADMIN_INVITED chief@second.de");
    }

    @Test
    void testALinkForAnAccountOfAnotherClubNeverResetsItsAccess() {
        jdbcTemplate.update("UPDATE auth_user SET totp_secret = (SELECT 'v1:unreadable') WHERE username = ?", USER);
        String id = create();
        String link = json(invite(id, "TEST@test.com")).get("invitation").get("token").asString();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT purpose FROM tenant_invitation", String.class)).isEqualTo("ADMIN_SETUP");
        Assertions.assertThat(json(call(HttpMethod.POST, "auth/admin/setup/check", null, Map.of("token", link))).get("username").asString()).isEqualTo(USER);
        // the membership in the first club stays as it is
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT role FROM tenant_membership_role WHERE membership_id = '1234'", String.class)).containsExactly("ROLE_USER");
        jdbcTemplate.update("UPDATE auth_user SET totp_secret = NULL");
    }

    @Test
    void testASuperAdministratorMayAdministerTheClubThemselves() {
        String id = create();
        JsonNode invited = json(invite(id, SUPER));
        Assertions.assertThat(invited.get("invitation").isNull()).isTrue();
        Assertions.assertThat(second(invited.get("clubs")).get("administered").asBoolean()).isTrue();
        JsonNode there = json(call(HttpMethod.POST, "auth/switch-tenant/" + id, admin(), null));
        Assertions.assertThat(there.get("roles").toString()).contains("ROLE_ADMIN");
    }

    @Test
    void testSuperAdministratorsAreAppointedByTheirAddress() {
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "platform/super-admins", admin(), Map.of("username", "nobody@test.com")));
        JsonNode admins = json(call(HttpMethod.POST, "platform/super-admins", admin(), Map.of("username", " TEST@test.com ")));
        Assertions.assertThat(admins.findValuesAsString("username")).containsExactly(SUPER, USER);
        Assertions.assertThat(admins.get(1).get("adminAccess").asBoolean()).isFalse();
        // twice changes nothing
        json(call(HttpMethod.PUT, "platform/super-admins/1234", admin(), null));
        json(call(HttpMethod.DELETE, "platform/super-admins/1234", admin(), null));
        Assertions.assertThat(log()).containsExactly("SUPER_ADMIN_REVOKED " + USER, "SUPER_ADMIN_GRANTED " + USER);
    }

    @Test
    void testOnlyTheAccountItselfLearnsThatItsSessionLacksThePlatformRole() {
        String path = "user/me/settings";
        Assertions.assertThat(json(call(HttpMethod.GET, path, token(SUPER, LoginMethod.VF), null)).get("platformRoleWithheld").asBoolean()).isFalse();
        create();
        Assertions.assertThat(json(call(HttpMethod.GET, path, token(SUPER, LoginMethod.VF), null)).get("platformRoleWithheld").asBoolean()).isTrue();
        Assertions.assertThat(json(call(HttpMethod.GET, path, admin(), null)).get("platformRoleWithheld").asBoolean()).isFalse();
        // the password of one club does not tell whose account it is
        Assertions.assertThat(json(call(HttpMethod.GET, path, token(SUPER, LoginMethod.CLUB), null)).get("platformRoleWithheld").asBoolean()).isFalse();
        Assertions.assertThat(json(call(HttpMethod.GET, path, token(USER, LoginMethod.VF), null)).get("platformRoleWithheld").asBoolean()).isFalse();

        // nor does somebody working as them
        String impersonated = json(call(HttpMethod.POST, "user/1234/impersonate", admin(), null)).get("token").asString();
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE id = '1234'");
        Assertions.assertThat(json(call(HttpMethod.GET, path, impersonated, null)).get("platformRoleWithheld").asBoolean()).isFalse();
    }

    private ResponseEntity<String> planDeletion(String club, String name, String token) {
        return call(HttpMethod.POST, "platform/tenants/" + club + "/deletion", token, Map.of("name", name));
    }

    private void disable(String club) {
        json(call(HttpMethod.PUT, "platform/tenants/" + club + "/status", admin(), Map.of("active", false)));
    }

    @Test
    void testADeletionIsPlannedForADisabledClubAndCanBeTakenBack() {
        String id = create();
        expect(HttpStatus.CONFLICT, planDeletion(id, "Second club", admin()));
        disable(id);
        expect(HttpStatus.BAD_REQUEST, planDeletion(id, "Another club", admin()));
        expect(HttpStatus.BAD_REQUEST, planDeletion(id, " ", admin()));
        expect(HttpStatus.CONFLICT, planDeletion(id, "Second club", token(SUPER, LoginMethod.LOCAL)));
        expect(HttpStatus.NOT_FOUND, planDeletion("unknown", "Second club", admin()));
        expect(HttpStatus.FORBIDDEN, planDeletion(id, "Second club", token(USER, LoginMethod.ADMIN)));
        expect(HttpStatus.CONFLICT, call(HttpMethod.DELETE, "platform/tenants/" + id + "/deletion", admin(), null));
        Assertions.assertThat(json(call(HttpMethod.GET, "platform/tenants", token(SUPER, LoginMethod.LOCAL), null)).get("deletionGraceDays").isNull()).isTrue();

        JsonNode planned = json(planDeletion(id, " second CLUB ", admin()));
        Assertions.assertThat(planned.get("deletionGraceDays").asInt()).isEqualTo(30);
        Assertions.assertThat(second(planned).get("status").asString()).isEqualTo("DELETION_PENDING");
        Assertions.assertThat(Duration.between(Instant.now(), Instant.parse(second(planned).get("deletionDueAt").asString())).toHours()).isBetween(30 * 24 - 2L, 30 * 24L);
        // nobody gets in, nothing else is possible and it is not due yet
        expect(HttpStatus.CONFLICT, planDeletion(id, "Second club", admin()));
        expect(HttpStatus.CONFLICT, call(HttpMethod.PUT, "platform/tenants/" + id + "/status", admin(), Map.of("active", true)));
        expect(HttpStatus.CONFLICT, call(HttpMethod.POST, "platform/tenants/" + id + "/impersonate", admin(), null));
        deletionJob.deleteDueClubs();

        JsonNode back = second(json(call(HttpMethod.DELETE, "platform/tenants/" + id + "/deletion", admin(), null)));
        Assertions.assertThat(back.get("status").asString()).isEqualTo("DISABLED");
        Assertions.assertThat(back.get("deletionDueAt").isNull()).isTrue();
        Assertions.assertThat(log()).containsExactly("CLUB_DELETION_CANCELLED ", "CLUB_DELETION_PLANNED ", "CLUB_DISABLED ", "MODULES_CHANGED +SCHEDULE +DEFECTS", "CLUB_CREATED second-club");
    }

    @Test
    void testTheJobDeletesTheClubAndTheAccountsOfNobodyElse() {
        String id = create();
        json(invite(id, "boss@second.de"));
        // also a member of the first club
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, pending) VALUES ('both', 0, ?, '1234', FALSE)", id);
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password, super_admin) VALUES ('super2', 0, 'super@second.de', 'x', TRUE)");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, pending) VALUES ('platform', 0, ?, 'super2', FALSE)", id);
        String worker = tokenOf(workAs(id, admin()));
        json(call(HttpMethod.GET, "user/page", worker, null));
        disable(id);
        json(planDeletion(id, "Second club", admin()));
        String boss = jdbcTemplate.queryForObject("SELECT id FROM auth_user WHERE username = 'boss@second.de'", String.class);

        jdbcTemplate.update("UPDATE tenant SET deletion_due_at = CURRENT_TIMESTAMP - INTERVAL '1' HOUR WHERE id = ?", id);
        deletionJob.deleteDueClubs();

        Assertions.assertThat(tenants.allIds()).containsExactly(TestTenant.ID);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT username FROM auth_user WHERE id = ?", String.class, boss)).endsWith("@deleted.invalid");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM auth_user WHERE id = ? AND deleted_at IS NOT NULL", Integer.class, boss)).isEqualTo(1);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT username FROM auth_user WHERE deleted_at IS NULL", String.class)).containsExactlyInAnyOrder(SUPER, USER, "super@second.de");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tenant_invitation", Integer.class)).isZero();
        // what the log tells about members is gone, the rest keeps the name of the club
        Assertions.assertThat(log()).containsExactly("CLUB_DELETED ", "CLUB_DELETION_PLANNED ", "CLUB_DISABLED ", "CLUB_ENTERED ", "ADMIN_INVITED ", "MODULES_CHANGED +SCHEDULE +DEFECTS", "CLUB_CREATED second-club");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM platform_audit_log WHERE action = 'CLUB_REQUEST'", Integer.class)).isZero();
        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT actor_name, tenant_name FROM platform_audit_log WHERE action = 'CLUB_DELETED'"))
                .containsEntry("ACTOR_NAME", SUPER).containsEntry("TENANT_NAME", "Second club");
        // name and short address are free again
        create();
    }

    private JsonNode workAs(String club, String token) {
        return json(call(HttpMethod.POST, "platform/tenants/" + club + "/impersonate", token, null));
    }

    private static String tokenOf(JsonNode session) {
        return session.get("token").asString();
    }

    /** The log as the administrators of the first club read it: action, details, method and path. */
    private List<String> clubLog(boolean requests) {
        return json(call(HttpMethod.GET, "tenant/current/audit-log?size=100&requests=" + requests, admin(), null)).get("content").valueStream()
                .map(entry -> String.join(" ", entry.get("action").asString(), entry.get("method").asString("-"), entry.get("path").asString("-"), entry.get("details").asString("-")))
                .toList();
    }

    @Test
    void testWorkingAsAClubIsNotedAndEndsWhereItBegan() {
        // a super administrator who is no administrator of the club
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE username = ?", USER);
        String member = token(USER, LoginMethod.ADMIN);
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "user/page", member, null));

        JsonNode session = workAs(TestTenant.ID, member);
        Assertions.assertThat(session.get("asClub").asBoolean()).isTrue();
        Assertions.assertThat(session.get("roles").valueStream().map(JsonNode::asString)).containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN");
        String token = tokenOf(session);
        json(call(HttpMethod.GET, "user/page?search=secret", token, null));
        json(call(HttpMethod.GET, "notifications", token, null));
        // no platform, no other clubs and nobody's way in
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "platform/tenants", token, null));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "auth/tenants", token, null));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "auth/switch-tenant/" + TestTenant.ID, token, null));
        Assertions.assertThat(json(call(HttpMethod.GET, "user/me/settings", token, null)).get("platformRoleWithheld").asBoolean()).isFalse();

        JsonNode back = json(call(HttpMethod.POST, "platform/impersonation/stop", token, null));
        Assertions.assertThat(back.get("asClub").asBoolean()).isFalse();
        Assertions.assertThat(back.get("roles").valueStream().map(JsonNode::asString)).containsExactlyInAnyOrder("ROLE_USER", "ROLE_SUPER_ADMIN");
        Assertions.assertThat(jwtUtils.getTenantFromJwtToken(tokenOf(back))).isEqualTo(TestTenant.ID);
        Assertions.assertThat(jwtUtils.getLoginMethod(tokenOf(back))).isEqualTo(LoginMethod.ADMIN);
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.POST, "platform/impersonation/stop", tokenOf(back), null));

        // the search is not kept, what the pages ask by themselves neither
        Assertions.assertThat(clubLog(true)).containsExactly("CLUB_LEFT - - -", "CLUB_REQUEST GET /user/me/settings -",
                "CLUB_REQUEST POST /auth/switch-tenant/" + TestTenant.ID + " -", "CLUB_REQUEST GET /auth/tenants -", "CLUB_REQUEST GET /platform/tenants -",
                "CLUB_REQUEST GET /user/page -", "CLUB_ENTERED - - -");
        Assertions.assertThat(clubLog(false)).containsExactly("CLUB_LEFT - - -", "CLUB_ENTERED - - -");
        // the platform does not show what happened inside
        Assertions.assertThat(log()).containsExactly("CLUB_LEFT ", "CLUB_ENTERED ");
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "tenant/current/audit-log", tokenOf(back), null));
    }

    @Test
    void testOnlyActiveClubsAndOnlySuperAdministrators() {
        String id = create();
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.POST, "platform/tenants/unknown/impersonate", admin(), null));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "platform/tenants/" + id + "/impersonate", token(USER, LoginMethod.ADMIN), null));

        // from the platform without a club and back again; the data of the first club stays out of reach
        String platform;
        try (var club = TenantContext.enter(null)) {
            platform = token(SUPER, LoginMethod.ADMIN);
        }
        String token = tokenOf(workAs(id, platform));
        Assertions.assertThat(json(call(HttpMethod.GET, "tenant/current", token, null)).get("slug").asString()).isEqualTo("second-club");
        Assertions.assertThat(json(call(HttpMethod.GET, "user/page", token, null)).get("content")).isEmpty();
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.DELETE, "user/1234", token, null));
        Assertions.assertThat(jwtUtils.getTenantFromJwtToken(tokenOf(json(call(HttpMethod.POST, "platform/impersonation/stop", token, null))))).isEmpty();

        // who loses the role, or the club its members, is out at once
        jdbcTemplate.update("UPDATE auth_user SET super_admin = FALSE");
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "user/page", token, null));
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE username = ?", SUPER);
        json(call(HttpMethod.PUT, "platform/tenants/" + id + "/status", admin(), Map.of("active", false)));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "user/page", token, null));
        expect(HttpStatus.CONFLICT, call(HttpMethod.POST, "platform/tenants/" + id + "/impersonate", admin(), null));
    }

    @Test
    void testWorkingAsAMemberOfTheClubIsNotedToo() {
        String token = tokenOf(workAs(TestTenant.ID, admin()));
        JsonNode member = json(call(HttpMethod.POST, "user/1234/impersonate", token, null));
        Assertions.assertThat(member.get("asClub").asBoolean()).isTrue();
        Assertions.assertThat(member.get("username").asString()).isEqualTo(USER);
        json(call(HttpMethod.GET, "plan/mine", tokenOf(member), null));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.GET, "user/page", tokenOf(member), null));
        // WhatsApp is set for the member, never for the super administrator while working as the club
        Map<String, Boolean> whatsApp = Map.of("enabled", true);
        json(call(HttpMethod.PUT, "user/me/whatsapp-notifications", tokenOf(member), whatsApp));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, "user/me/whatsapp-notifications", token, whatsApp));

        JsonNode club = json(call(HttpMethod.POST, "user/impersonation/stop", tokenOf(member), null));
        Assertions.assertThat(club.get("asClub").asBoolean()).isTrue();
        Assertions.assertThat(club.get("username").asString()).isEqualTo(SUPER);
        json(call(HttpMethod.GET, "user/page", tokenOf(club), null));
        json(call(HttpMethod.POST, "platform/impersonation/stop", tokenOf(club), null));
        Assertions.assertThat(clubLog(true)).contains("CLUB_REQUEST GET /plan/mine " + USER);
    }

    @Test
    void testModulesAreSwitchedWithAPreviewOfTheRightsLost() {
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_ALARM_MANAGE'), ('1234', 'PERMISSION_MEMBER_MANAGE')");
        List<String> wanted = EnumSet.complementOf(EnumSet.of(ClubModule.ALARM)).stream().map(Enum::name).toList();
        String path = "platform/tenants/" + TestTenant.ID + "/modules";
        JsonNode lost = json(call(HttpMethod.POST, path + "/preview", admin(), Map.of("modules", wanted)));
        Assertions.assertThat(lost.toString()).isEqualTo("[{\"permission\":\"PERMISSION_ALARM_MANAGE\",\"members\":1}]");
        Assertions.assertThat(tenants.modules(TestTenant.ID)).contains(ClubModule.ALARM);

        JsonNode clubs = json(call(HttpMethod.PUT, path, admin(), Map.of("modules", wanted))).get("clubs");
        Assertions.assertThat(clubs.get(0).get("modules").valueStream().map(JsonNode::asString)).containsExactlyInAnyOrderElementsOf(wanted);
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT permission FROM tenant_membership_permission WHERE membership_id = '1234'", String.class))
                .containsExactly("PERMISSION_MEMBER_MANAGE");
        // who lost the right is only told to the club
        Assertions.assertThat(log()).containsExactly("MODULES_CHANGED -ALARM");
        Assertions.assertThat(clubLog(false)).containsExactlyInAnyOrder("MODULES_CHANGED - - -ALARM", "RIGHT_REVOKED - - " + USER + " PERMISSION_ALARM_MANAGE");
        // the same once more changes nothing
        json(call(HttpMethod.PUT, path, admin(), Map.of("modules", wanted)));
        Assertions.assertThat(log()).hasSize(1);

        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.PUT, path, admin(), Map.of("modules", List.of("UNKNOWN"))));
        expect(HttpStatus.BAD_REQUEST, call(HttpMethod.PUT, path, admin(), Map.of()));
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.PUT, "platform/tenants/unknown/modules", admin(), Map.of("modules", wanted)));
        expect(HttpStatus.FORBIDDEN, call(HttpMethod.PUT, path, token(USER, LoginMethod.ADMIN), Map.of("modules", wanted)));
    }

    @Test
    void testTheModulesOfAnotherClubAreSwitchedWithoutTouchingTheOwn() {
        String id = create();
        json(call(HttpMethod.PUT, "platform/tenants/" + id + "/modules", admin(), Map.of("modules", List.of("SCHEDULE"))));
        Assertions.assertThat(tenants.modules(id)).containsExactly(ClubModule.SCHEDULE);
        Assertions.assertThat(tenants.modules(TestTenant.ID)).hasSize(ClubModule.values().length);
    }

    /** Without a club in the session. */
    @Test
    void testThePlatformNeedsNoClub() {
        String platform;
        try (var club = TenantContext.enter(null)) {
            platform = token(SUPER, LoginMethod.ADMIN);
        }
        Assertions.assertThat(second(json(call(HttpMethod.POST, "platform/tenants", platform, CLUB))).get("name").asString()).isEqualTo("Second club");
        json(call(HttpMethod.GET, "platform/super-admins", platform, null));
        json(call(HttpMethod.GET, "user/me/settings", platform, null));
        json(call(HttpMethod.GET, "request/page?page=0&size=20", platform, null));
        json(call(HttpMethod.GET, "notifications", platform, null));
    }
}
