package de.ct.manager.schedule.migration;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.tenant.TestTenant;

/**
 * Rollback during the tenancy work (docs/mandantenfaehigkeit-plan.md): from the reference point with data, migrate up,
 * run the rollback scripts in reverse order and compare schema and data with the reference point. Runs with -Ppostgres.
 */
@Tag("postgres")
@Testcontainers
class MigrationRollbackPostgresTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    @BeforeEach
    void emptyDatabase() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA public CASCADE");
            statement.execute("CREATE SCHEMA public");
        }
    }

    @Test
    void testRollbackRestoresSchemaAndDataOfTheReference() throws Exception {
        Snapshot reference = migrateToReferenceWithData();

        flyway(null).migrate();
        Assertions.assertThat(appliedVersions()).last().isNotEqualTo(RollbackScripts.REFERENCE.toString());
        rollBackToReference();

        Assertions.assertThat(snapshot()).isEqualTo(reference);
        // and the way up works again from there
        Assertions.assertThat(flyway(null).migrate().success).isTrue();
    }

    @Test
    void testU3_44_superAdministratorsGrantedLaterAreDropped() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("3.44").migrate();

        // the migration made the administrator a super administrator, not the member or the deleted user
        Assertions.assertThat(rolesOf("u-admin")).containsExactly("ROLE_ADMIN", "ROLE_SUPER_ADMIN", "ROLE_USER");
        Assertions.assertThat(rolesOf("u-member")).containsExactly("ROLE_USER");
        // new state: the member becomes super administrator, a new account holds only the platform role
        execute("INSERT INTO auth_user_roles (user_id, role_id) VALUES ('u-member', '00000000-0000-0000-0000-000000000006')",
                "INSERT INTO auth_user (id, version, username, password) VALUES ('u-platform', 0, 'platform@club.de', 'x')",
                "INSERT INTO auth_user_roles (user_id, role_id) VALUES ('u-platform', '00000000-0000-0000-0000-000000000006')");

        rollBackToReference();

        Assertions.assertThat(rolesOf("u-member")).containsExactly("ROLE_USER");
        Assertions.assertThat(rolesOf("u-platform")).containsExactly("ROLE_USER");
        execute("DELETE FROM auth_user_roles WHERE user_id = 'u-platform'", "DELETE FROM auth_user WHERE id = 'u-platform'");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testU3_45_adminAccessesAndLinksAreDroppedThePasswordStays() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("3.45").migrate();

        execute("UPDATE auth_user SET password = 'new-hash', totp_secret = 'v1:secret', totp_last_step = 59000000 WHERE id = 'u-admin'",
                "INSERT INTO tenant_invitation (id, version, user_id, purpose, token_hash, created_by_id, created_at, expires_at, used_at) "
                        + "VALUES ('inv-1', 0, 'u-admin', 'ADMIN_SETUP', 'hash-1', 'u-admin', now(), now(), now())");

        rollBackToReference();

        Assertions.assertThat(query("SELECT password FROM auth_user WHERE id = 'u-admin'")).containsExactly("new-hash");
        execute("UPDATE auth_user SET password = 'admin@club.de' WHERE id = 'u-admin'");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testV3_46_replacesOnlyPasswordsThatAreNoHash() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("3.45").migrate();
        String localHash = passwordOf("u-local");
        execute("INSERT INTO auth_user (id, version, username, password) VALUES ('0b70bcc8-44f7-4c32-b4ae-577a5d0e90f9', 0, 'new@club.de', 'new@club.de')");

        flyway("3.46").migrate();

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        Assertions.assertThat(passwordOf("u-local")).isEqualTo(localHash);
        List<String> replaced = List.of(passwordOf("u-admin"), passwordOf("u-member"), passwordOf("0b70bcc8-44f7-4c32-b4ae-577a5d0e90f9"));
        // a different one for every account, well-formed for the encoder, matching nothing known
        Assertions.assertThat(replaced).doesNotHaveDuplicates().allMatch(hash -> hash.matches("\\$2a\\$10\\$[0-9a-z]{21}e[0-9a-z]{31}"));
        Assertions.assertThat(encoder.matches("admin@club.de", replaced.get(0))).isFalse();
        Assertions.assertThat(encoder.matches("", replaced.get(0))).isFalse();

        // a password set since stays, the replaced ones are back
        execute("UPDATE auth_user SET password = '" + localHash + "' WHERE id = 'u-member'");
        rollBackToReference();
        Assertions.assertThat(passwordOf("u-member")).isEqualTo(localHash);
        execute("UPDATE auth_user SET password = username WHERE id = 'u-member'",
                "DELETE FROM auth_user WHERE id = '0b70bcc8-44f7-4c32-b4ae-577a5d0e90f9'");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testU3_47_pointsInTimeKeepTheirMoment() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("3.47").migrate();

        // read as the wall clock time of the server (UTC), so the moment is the same
        Assertions.assertThat(query("SELECT to_char(granted_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.US') FROM participant_winch_role WHERE id = 'wr-student'"))
            .containsExactly("2026-07-01 22:15:30.123456");
        // new state: a moment written with another offset
        execute("UPDATE auth_user SET deleted_at = TIMESTAMP WITH TIME ZONE '2026-12-01 10:00:00+05' WHERE id = 'u-gone'");

        rollBackToReference();

        Assertions.assertThat(query("SELECT deleted_at::text FROM auth_user WHERE id = 'u-gone'")).containsExactly("2026-12-01 05:00:00");
        execute("UPDATE auth_user SET deleted_at = TIMESTAMP '2026-01-01 10:00:00' WHERE id = 'u-gone'");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testV3_48_plansGetTheDaysThatWereChosen() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        // as the user interface sent them: midnight in Germany, 22:00 UTC in summer and 23:00 in winter
        execute("INSERT INTO plan (id, version, name, date_from, date_until, published) VALUES "
                        + "('plan-shifted', 0, 'Zweites Halbjahr', '2026-06-30 22:00:00', '2026-10-30 23:00:00', true)",
                "INSERT INTO plan_aud (id, rev, revtype, name, date_from, date_until) VALUES "
                        + "('plan-shifted', 1000, 0, 'Zweites Halbjahr', '2026-06-30 22:00:00', NULL)");

        flyway("3.48").migrate();

        String days = "SELECT date_from || ' ' || date_until FROM plan WHERE id = '%s'";
        Assertions.assertThat(query(days.formatted("plan-shifted"))).containsExactly("2026-07-01 2026-10-31");
        Assertions.assertThat(query(days.formatted("plan-1"))).containsExactly("2026-01-01 2026-06-30");
        Assertions.assertThat(query("SELECT date_from::text FROM plan_aud WHERE id = 'plan-shifted'")).containsExactly("2026-07-01");
        execute("INSERT INTO plan (id, version, name, date_from, date_until, published) VALUES ('plan-new', 0, 'Neu', '2027-01-01', '2027-06-30', false)");

        rollBackToReference();

        // the days stay the right ones, at midnight
        Assertions.assertThat(query(days.formatted("plan-shifted"))).containsExactly("2026-07-01 00:00:00 2026-10-31 00:00:00");
        Assertions.assertThat(query(days.formatted("plan-new"))).containsExactly("2027-01-01 00:00:00 2027-06-30 00:00:00");
        execute("DELETE FROM plan WHERE id IN ('plan-shifted', 'plan-new')", "DELETE FROM plan_aud WHERE id = 'plan-shifted'");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testV4_1_theDataBelongsToTheClubAndUniqueIsPerClub() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("4.1").migrate();

        String club = TestTenant.ID;
        Assertions.assertThat(query("SELECT DISTINCT tenant_id FROM participant")).containsExactly(club);
        Assertions.assertThat(query("SELECT DISTINCT tenant_id FROM plan_aud")).containsExactly(club);
        Assertions.assertThat(query("SELECT tenant_id FROM user_notification WHERE id = 'n-defect'")).containsExactly(club);
        Assertions.assertThat(query("SELECT tenant_id FROM user_notification WHERE id = 'n-request'")).containsExactly((String) null);
        // another club may use the same e-mail address, text key and day; deleting it takes all of its data along
        execute("INSERT INTO tenant (id, slug, name, short_name) VALUES ('t-2', 'zweiter', 'Zweiter Verein', 'Zwei')",
                "INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth, tenant_id) VALUES ('p-2', 0, 'Max', 'Member', 'Member@Club.de', '1980-05-01', 't-2')",
                "INSERT INTO winch_logbook_text (tenant_id, text_key, template) VALUES ('t-2', 'SUMMARY', 'x')",
                "INSERT INTO winch_day (id, version, day_date, tenant_id) VALUES ('wd-2', 0, '2026-07-04', 't-2')");
        Assertions.assertThatThrownBy(() -> execute("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES ('p-3', 0, 'Max', 'Member', 'Member@Club.de', '1980-05-01')"))
            .hasMessageContaining("unique_email");

        // there is no way back with the data of a second club, and nothing is changed by trying
        Assertions.assertThatThrownBy(this::rollBackToReference).hasStackTraceContaining("Rollback refused: there is more than one club");
        Assertions.assertThat(appliedVersions()).last().isEqualTo("4.1");

        execute("DELETE FROM tenant WHERE id = 't-2'");
        Assertions.assertThat(query("SELECT id FROM participant WHERE id = 'p-2'")).isEmpty();
        // settings of the winch book that were created anew have another id, the old code needs the fixed one
        execute("UPDATE winch_book_setting SET id = 'new-id'");
        rollBackToReference();
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testV4_2_requestsBelongToTheAccount() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("4.2").migrate();

        String author = "SELECT COALESCE(author_user_id, '-') || ' ' || author_name FROM request WHERE id = '%s'";
        Assertions.assertThat(query(author.formatted("r-member"))).containsExactly("u-member Member, Max");
        Assertions.assertThat(query(author.formatted("r-without-account"))).containsExactly("- Student, Sina");
        Assertions.assertThat(query(author.formatted("r-removed"))).containsExactly("- Fort, Fritz");
        // new state: by an account with and one without member
        execute("INSERT INTO request (id, version, headline, description, author_user_id, author_name, tenant_id) VALUES "
                        + "('r-new', 0, 'Neu', 'x', 'u-member', 'Member, Max', '" + TestTenant.ID + "'), "
                        + "('r-new-local', 0, 'Neu', 'x', 'u-local', 'Lea Local', '" + TestTenant.ID + "')");

        rollBackToReference();

        String member = "SELECT COALESCE(participant_id, '-') || ' ' || COALESCE(author_name, '-') FROM request WHERE id = '%s'";
        Assertions.assertThat(query(member.formatted("r-new"))).containsExactly("p-instructor -");
        Assertions.assertThat(query(member.formatted("r-new-local"))).containsExactly("- Lea Local");
        execute("DELETE FROM request WHERE id IN ('r-new', 'r-new-local')");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testV4_3_rolesRightsPinAndNameBelongToTheMembership() throws Exception {
        migrateToReferenceWithData();
        execute("UPDATE auth_user SET kiosk_pin = 'pin-hash' WHERE id = 'u-member'");
        Snapshot reference = snapshot();
        flyway("4.3").migrate();

        Assertions.assertThat(membershipOf("u-admin")).containsExactly("- Ada Admin active ROLE_ADMIN,ROLE_USER -");
        Assertions.assertThat(membershipOf("u-member")).containsExactly("pin-hash Max Member active ROLE_USER PERMISSION_MAINTENANCE_MANAGE");
        Assertions.assertThat(membershipOf("u-gone")).containsExactly("- Gone ended - -");
        Assertions.assertThat(query("SELECT id FROM auth_user WHERE super_admin")).containsExactly("u-admin");
        // nothing outdated stays in the former places
        Assertions.assertThat(query("SELECT user_id FROM auth_user_roles")).isEmpty();
        Assertions.assertThat(query("SELECT user_id FROM auth_user_permissions")).isEmpty();
        Assertions.assertThat(query("SELECT id FROM auth_user WHERE kiosk_pin IS NOT NULL OR display_name IS NOT NULL")).isEmpty();

        // new state: a new account with a membership of its own id, changed roles, rights, PIN and name
        execute("INSERT INTO auth_user (id, version, username, password) VALUES ('u-new', 0, 'new@club.de', 'x')",
                "INSERT INTO tenant_membership (id, user_id, display_name, kiosk_pin) VALUES ('m-new', 'u-new', 'Nina Neu', 'new-pin')",
                "INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-new', 'ROLE_USER'), ('u-local', 'ROLE_ADMIN')",
                "INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('m-new', 'PERMISSION_ALARM_MANAGE')",
                "DELETE FROM tenant_membership_permission WHERE membership_id = 'u-member'",
                "UPDATE tenant_membership SET kiosk_pin = NULL, display_name = 'Max Neumann' WHERE user_id = 'u-member'");

        rollBackToReference();

        Assertions.assertThat(query("SELECT display_name || ' ' || kiosk_pin FROM auth_user WHERE id = 'u-new'")).containsExactly("Nina Neu new-pin");
        Assertions.assertThat(rolesOf("u-new")).containsExactly("ROLE_USER");
        Assertions.assertThat(query("SELECT permission FROM auth_user_permissions")).containsExactly("PERMISSION_ALARM_MANAGE");
        Assertions.assertThat(rolesOf("u-local")).containsExactly("ROLE_ADMIN", "ROLE_USER");
        Assertions.assertThat(query("SELECT display_name || COALESCE(kiosk_pin, '') FROM auth_user WHERE id = 'u-member'")).containsExactly("Max Neumann");
        execute("DELETE FROM auth_user WHERE id = 'u-new'",
                "DELETE FROM auth_user_roles WHERE user_id = 'u-local' AND role_id = '00000000-0000-0000-0000-000000000002'",
                "INSERT INTO auth_user_permissions (user_id, permission) VALUES ('u-member', 'PERMISSION_MAINTENANCE_MANAGE')",
                "UPDATE auth_user SET display_name = 'Max Member', kiosk_pin = 'pin-hash' WHERE id = 'u-member'");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testU4_4_theOldCodeGetsTheApiKeyInItsFormat() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("4.4").migrate();

        // new state: the application has bound one value to the club, another one could not be read and stayed
        execute("INSERT INTO common_settings (id, version, setting_key, setting_value, legacy_value) VALUES "
                        + "('s-key', 0, 'vf_api_key', 'v2:bound', 'v1:former'), ('s-old', 0, 'other_key', 'v1:unread', NULL)");
        rollBackToReference();

        Assertions.assertThat(query("SELECT setting_value FROM common_settings WHERE id IN ('s-key', 's-old') ORDER BY id"))
                .containsExactly("v1:former", "v1:unread");
        execute("DELETE FROM common_settings WHERE id IN ('s-key', 's-old')");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testU4_5_theRoleOfTheApplicationLosesItsRights() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("4.5").migrate();
        execute("DROP ROLE IF EXISTS schedule_app", "CREATE ROLE schedule_app", "GRANT SELECT ON ALL TABLES IN SCHEMA public TO schedule_app");

        rollBackToReference();

        // it would see the rows of every club without the policies
        Assertions.assertThat(query("SELECT has_table_privilege('schedule_app', 'participant', 'SELECT')")).containsExactly("f");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testV4_6_commentsKeepTheNameOfTheirAuthor() throws Exception {
        migrateToReferenceWithData();
        execute("INSERT INTO request_comment (id, version, request_id, author_id, content, created_at) VALUES "
                + "('c-member', 0, 'r-member', 'u-member', 'x', now()), ('c-admin', 0, 'r-member', 'u-admin', 'x', now()), "
                + "('c-gone', 0, 'r-member', 'u-gone', 'x', now()), ('c-nobody', 0, 'r-member', NULL, 'x', now())");
        Snapshot reference = snapshot();
        flyway("4.6").migrate();

        // the member, else the name kept with the (also ended) membership
        Assertions.assertThat(query("SELECT id || ' ' || COALESCE(author_name, '-') FROM request_comment WHERE id LIKE 'c-%' ORDER BY id"))
                .containsExactly("c-admin Ada Admin", "c-gone Gone", "c-member Member, Max", "c-nobody -");
        execute("INSERT INTO request_comment (id, version, request_id, author_id, author_name, content, created_at) VALUES "
                + "('c-new', 0, 'r-member', 'u-admin', 'Ada Admin', 'x', now())");

        rollBackToReference();

        execute("DELETE FROM request_comment WHERE id = 'c-new'");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testU4_7_whoNeverSignedInCanRegisterInTheOldVersion() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        String[] added = { "INSERT INTO auth_user (id, version, username, password) VALUES ('u-pending', 0, 'pending@club.de', 'x'), ('u-boss', 0, 'boss@club.de', 'x')",
                "SET app.tenant_id = '" + TestTenant.ID + "'",
                "INSERT INTO tenant_membership (id, version, user_id, display_name, pending) VALUES ('m-pending', 0, 'u-pending', 'Paula Pending', true), ('m-boss', 0, 'u-boss', 'Bo Boss', true)",
                "INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-pending', 'ROLE_USER'), ('m-boss', 'ROLE_ADMIN')",
                "UPDATE tenant_membership SET password = 'club' WHERE user_id = 'u-member'" };
        String[] removed = { "DELETE FROM auth_user WHERE id IN ('u-pending', 'u-boss')" };

        flyway("4.7").migrate();
        execute(added);
        rollBackToReference();
        // the old code refuses to register an existing account; administrators have their link
        Assertions.assertThat(query("SELECT username || CASE WHEN deleted_at IS NULL THEN '' ELSE ' gone' END FROM auth_user WHERE id IN ('u-pending', 'u-boss') ORDER BY id"))
                .containsExactly("boss@club.de", "upending@deleted.invalid gone");
        Assertions.assertThat(rolesOf("u-pending")).isEmpty();
        execute(removed);
        Assertions.assertThat(snapshot()).isEqualTo(reference);

        // with Vereinsflieger they sign in to it as it is
        flyway("4.7").migrate();
        execute(added);
        execute("SET app.tenant_id = '" + TestTenant.ID + "'",
                "INSERT INTO common_settings (id, version, setting_key, setting_value, legacy_value) VALUES ('s-key', 0, 'vf_api_key', 'v2:bound', 'v1:former')");
        rollBackToReference();
        Assertions.assertThat(query("SELECT username FROM auth_user WHERE id = 'u-pending' AND deleted_at IS NULL")).containsExactly("pending@club.de");
        Assertions.assertThat(rolesOf("u-pending")).containsExactly("ROLE_USER");
        execute(removed);
        execute("DELETE FROM common_settings WHERE id = 's-key'");
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testU4_8_dropsTheLogOfThePlatform() throws Exception {
        Snapshot reference = migrateToReferenceWithData();
        flyway("4.8").migrate();
        execute("INSERT INTO platform_audit_log (id, created_at, action, actor_user_id, actor_name, tenant_id, tenant_name) "
                + "VALUES ('log', now(), 'CLUB_RENAMED', 'u-admin', 'admin@club.de', '" + TestTenant.ID + "', 'Club')");
        rollBackToReference();
        Assertions.assertThat(snapshot()).isEqualTo(reference);
    }

    @Test
    void testU4_9_keepsTheEntriesTheFormerLogKnows() throws Exception {
        migrateToReferenceWithData();
        flyway("4.8").migrate();
        String known = "INSERT INTO platform_audit_log (id, created_at, action, actor_name) VALUES ('known', now(), 'CLUB_RENAMED', 'admin@club.de')";
        execute(known);
        Snapshot before = snapshot();
        flyway("4.9").migrate();
        for (String action : List.of("CLUB_ENTERED", "CLUB_LEFT", "CLUB_REQUEST", "MODULES_CHANGED", "RIGHT_REVOKED")) {
            execute("INSERT INTO platform_audit_log (id, created_at, action, actor_name, method, path) VALUES ('" + action + "', now(), '" + action
                    + "', 'admin@club.de', 'GET', '/user/page')");
        }
        rollBackTo("4.8");
        Assertions.assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void testU4_10_keepsTheEntriesTheFormerLogKnows() throws Exception {
        migrateToReferenceWithData();
        flyway("4.9").migrate();
        execute("INSERT INTO platform_audit_log (id, created_at, action, actor_name) VALUES ('known', now(), 'CLUB_DISABLED', 'admin@club.de')");
        Snapshot before = snapshot();
        flyway("4.10").migrate();
        for (String action : List.of("CLUB_DELETION_PLANNED", "CLUB_DELETION_CANCELLED", "CLUB_DELETED")) {
            execute("INSERT INTO platform_audit_log (id, created_at, action, actor_name) VALUES ('" + action + "', now(), '" + action + "', 'admin@club.de')");
        }
        rollBackTo("4.9");
        Assertions.assertThat(snapshot()).isEqualTo(before);
    }

    /** No foreign key between the tables of a club may keep its deletion from working, and no row may be left. */
    @Test
    void testDeletingAClubTakesEveryRowOfIt() throws Exception {
        migrateToReferenceWithData();
        flyway(null).migrate();
        try (Connection connection = connect()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("scripts/rollback/new-state-data.sql"));
        }
        String requests = query("SELECT count(*)::text FROM request").getFirst();
        String accounts = query("SELECT count(*)::text FROM auth_user").getFirst();
        // the winch book refers to its ropes and incident types with ON DELETE RESTRICT
        String rope = query("SELECT id FROM winch_rope WHERE active LIMIT 1").getFirst();
        String club = "SET app.tenant_id = '" + TestTenant.ID + "'; ";
        execute(club + "INSERT INTO winch_launch_count (id, version, day_id, rope_id, launches) VALUES ('wl-1', 0, 'wd-1', '" + rope + "', 3)");
        execute(club + "INSERT INTO winch_rope_day (id, version, day_id, rope_id, remark) VALUES ('wr-1', 0, 'wd-1', '" + rope + "', 'Remark')");
        execute(club + "INSERT INTO winch_incident (id, version, day_id, rope_id, type_id, created_at) VALUES ('wi-1', 0, 'wd-1', '" + rope
                + "', (SELECT id FROM winch_incident_type LIMIT 1), now())");
        execute(club + "INSERT INTO winch_photo (id, version, day_id, rope_id, content_type, size_bytes) VALUES ('wp-1', 0, 'wd-1', '" + rope + "', 'image/png', 1)");
        execute("DELETE FROM tenant");

        Assertions.assertThat(query("SELECT conrelid::regclass || ' ' || conname FROM pg_constraint c JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY (c.conkey) "
                + "WHERE c.contype = 'f' AND c.confrelid = 'tenant'::regclass AND c.confdeltype <> 'c'"))
                .containsExactlyInAnyOrder("request fk_request_tenant", "platform_audit_log fk_platform_audit_log_tenant");
        List<String> left = new ArrayList<>();
        for (String table : query("SELECT table_name FROM information_schema.columns WHERE table_schema = 'public' AND column_name = 'tenant_id'")) {
            if (!"0".equals(query("SELECT count(*)::text FROM " + table + " WHERE tenant_id IS NOT NULL").getFirst())) {
                left.add(table);
            }
        }
        Assertions.assertThat(left).isEmpty();
        // the bug list and the accounts are not part of the club
        Assertions.assertThat(query("SELECT count(*)::text FROM request")).containsExactly(requests);
        Assertions.assertThat(query("SELECT count(*)::text FROM auth_user")).containsExactly(accounts);
    }

    /** PIN, name, whether it is active, roles and rights. */
    private List<String> membershipOf(String userId) throws SQLException {
        return query("SELECT COALESCE(m.kiosk_pin, '-') || ' ' || m.display_name || CASE WHEN m.deleted_at IS NULL THEN ' active ' ELSE ' ended ' END "
                + "|| COALESCE((SELECT string_agg(role, ',' ORDER BY role) FROM tenant_membership_role WHERE membership_id = m.id), '-') || ' ' "
                + "|| COALESCE((SELECT string_agg(permission, ',' ORDER BY permission) FROM tenant_membership_permission WHERE membership_id = m.id), '-') "
                + "FROM tenant_membership m WHERE m.user_id = '" + userId + "' AND m.tenant_id = '" + TestTenant.ID + "'");
    }

    private String passwordOf(String userId) throws SQLException {
        return query("SELECT password FROM auth_user WHERE id = '" + userId + "'").getFirst();
    }

    private Snapshot migrateToReferenceWithData() throws Exception {
        flyway(RollbackScripts.REFERENCE.toString()).migrate();
        try (Connection connection = connect()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("scripts/rollback/reference-data.sql"));
        }
        return snapshot();
    }

    /** What scripts/db-rollback.sh does: every applied version after the reference, newest first, each in one transaction. */
    private void rollBackToReference() throws Exception {
        rollBackTo(RollbackScripts.REFERENCE.getVersion());
    }

    private void rollBackTo(String target) throws Exception {
        Map<MigrationVersion, RollbackScripts.Script> rollbacks = new LinkedHashMap<>();
        RollbackScripts.rollbacks().forEach(script -> rollbacks.put(script.version(), script));
        List<String> applied = new ArrayList<>(appliedVersions());
        java.util.Collections.reverse(applied);
        for (String version : applied) {
            MigrationVersion migration = MigrationVersion.fromVersion(version);
            if (!migration.isNewerThan(target)) {
                break;
            }
            RollbackScripts.Script script = rollbacks.get(migration);
            Assertions.assertThat(script).as("rollback script of " + version).isNotNull();
            try (Connection connection = connect()) {
                connection.setAutoCommit(false);
                ScriptUtils.executeSqlScript(connection, script.resource());
                connection.commit();
            }
        }
        Assertions.assertThat(appliedVersions()).last().isEqualTo(target);
    }

    private Flyway flyway(String target) {
        var configuration = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration", "classpath:db/vendor/postgresql");
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private void execute(String... statements) throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
    }

    private List<String> appliedVersions() throws SQLException {
        return query("SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank");
    }

    private List<String> rolesOf(String userId) throws SQLException {
        return query("SELECT r.name FROM auth_user_roles ur JOIN auth_role r ON r.id = ur.role_id WHERE ur.user_id = '" + userId + "' ORDER BY r.name");
    }

    private List<String> query(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (Connection connection = connect(); Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }

    /** Schema (pg_dump) and the rows of every table but the Flyway history, whose versions are compared instead. */
    private record Snapshot(String schema, Map<String, List<String>> rows, List<String> versions) {
    }

    private Snapshot snapshot() throws Exception {
        var dump = POSTGRES.execInContainer("pg_dump", "-U", POSTGRES.getUsername(), "--schema-only", "--no-owner", "--no-privileges",
                "--exclude-table=flyway_schema_history", POSTGRES.getDatabaseName());
        Assertions.assertThat(dump.getExitCode()).as(dump.getStderr()).isZero();
        // pg_dump prints a random token for \restrict since 17.6
        String schema = dump.getStdout().replaceAll("(?m)^\\\\(un)?restrict .*$", "");

        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String table : query("SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                + "AND table_name <> 'flyway_schema_history' ORDER BY table_name")) {
            rows.put(table, rowsOf(table));
        }
        return new Snapshot(schema, rows, appliedVersions());
    }

    private List<String> rowsOf(String table) throws SQLException {
        List<String> rows = new ArrayList<>();
        try (Connection connection = connect(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("SELECT * FROM \"" + table + "\"")) {
            ResultSetMetaData meta = result.getMetaData();
            while (result.next()) {
                StringBuilder row = new StringBuilder();
                for (int column = 1; column <= meta.getColumnCount(); column++) {
                    row.append(meta.getColumnName(column)).append('=').append(result.getString(column)).append(';');
                }
                rows.add(row.toString());
            }
        }
        rows.sort(null);
        return rows;
    }
}
