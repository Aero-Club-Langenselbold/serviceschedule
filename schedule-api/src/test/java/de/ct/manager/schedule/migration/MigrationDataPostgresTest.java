package de.ct.manager.schedule.migration;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.Assertions;
import org.flywaydb.core.Flyway;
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
 * What the migrations do with existing data on PostgreSQL: from V3.43 with data as a club had it then. Runs with -Ppostgres.
 */
@Tag("postgres")
@Testcontainers
class MigrationDataPostgresTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    /** The version the data of scripts/migration/data-v3.43.sql belongs to. */
    private static final String DATA_VERSION = "3.43";

    @BeforeEach
    void emptyDatabase() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA public CASCADE");
            statement.execute("CREATE SCHEMA public");
        }
    }

    /** Databases before V3.46 held the e-mail address instead of a hash. */
    @Test
    void testV3_46_replacesOnlyPasswordsThatAreNoHash() throws Exception {
        migrateWithData("3.45");
        String localHash = passwordOf("u-local");

        flyway("3.46").migrate();

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        Assertions.assertThat(passwordOf("u-local")).isEqualTo(localHash);
        List<String> replaced = List.of(passwordOf("u-admin"), passwordOf("u-member"));
        // a different one for every account, well-formed for the encoder, matching nothing known
        Assertions.assertThat(replaced).doesNotHaveDuplicates().allMatch(hash -> hash.matches("\\$2a\\$10\\$[0-9a-z]{21}e[0-9a-z]{31}"));
        Assertions.assertThat(encoder.matches("admin@club.de", replaced.get(0))).isFalse();
        Assertions.assertThat(encoder.matches("", replaced.get(0))).isFalse();
    }

    @Test
    void testV3_47_pointsInTimeKeepTheirMoment() throws Exception {
        migrateWithData("3.47");
        // read as the wall clock time of the server (UTC), so the moment is the same
        Assertions.assertThat(query("SELECT to_char(granted_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.US') FROM participant_winch_role WHERE id = 'wr-student'"))
            .containsExactly("2026-07-01 22:15:30.123456");
    }

    @Test
    void testV3_48_plansGetTheDaysThatWereChosen() throws Exception {
        migrateWithData("3.47");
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
    }

    @Test
    void testV4_1_theDataBelongsToTheClubAndUniqueIsPerClub() throws Exception {
        migrateWithData("4.1");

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
        execute("DELETE FROM tenant WHERE id = 't-2'");
        Assertions.assertThat(query("SELECT id FROM participant WHERE id = 'p-2'")).isEmpty();
    }

    @Test
    void testV4_2_requestsBelongToTheAccount() throws Exception {
        migrateWithData("4.2");

        String author = "SELECT COALESCE(author_user_id, '-') || ' ' || author_name FROM request WHERE id = '%s'";
        Assertions.assertThat(query(author.formatted("r-member"))).containsExactly("u-member Member, Max");
        Assertions.assertThat(query(author.formatted("r-without-account"))).containsExactly("- Student, Sina");
        Assertions.assertThat(query(author.formatted("r-removed"))).containsExactly("- Fort, Fritz");
    }

    @Test
    void testV4_3_rolesRightsPinAndNameBelongToTheMembership() throws Exception {
        migrateWithData(DATA_VERSION);
        execute("UPDATE auth_user SET kiosk_pin = 'pin-hash' WHERE id = 'u-member'");
        flyway("4.3").migrate();

        Assertions.assertThat(membershipOf("u-admin")).containsExactly("- Ada Admin active ROLE_ADMIN,ROLE_USER -");
        Assertions.assertThat(membershipOf("u-member")).containsExactly("pin-hash Max Member active ROLE_USER PERMISSION_MAINTENANCE_MANAGE");
        Assertions.assertThat(membershipOf("u-gone")).containsExactly("- Gone ended - -");
        Assertions.assertThat(query("SELECT id FROM auth_user WHERE super_admin")).containsExactly("u-admin");
    }

    @Test
    void testV4_6_commentsKeepTheNameOfTheirAuthor() throws Exception {
        migrateWithData(DATA_VERSION);
        execute("INSERT INTO request_comment (id, version, request_id, author_id, content, created_at) VALUES "
                + "('c-member', 0, 'r-member', 'u-member', 'x', now()), ('c-admin', 0, 'r-member', 'u-admin', 'x', now()), "
                + "('c-gone', 0, 'r-member', 'u-gone', 'x', now()), ('c-nobody', 0, 'r-member', NULL, 'x', now())");
        flyway("4.6").migrate();

        // the member, else the name kept with the (also ended) membership
        Assertions.assertThat(query("SELECT id || ' ' || COALESCE(author_name, '-') FROM request_comment WHERE id LIKE 'c-%' ORDER BY id"))
                .containsExactly("c-admin Ada Admin", "c-gone Gone", "c-member Member, Max", "c-nobody -");
    }

    /** Only what was empty or replaced goes; rights, names and authors are in their new places. */
    @Test
    void testV4_11_dropsWhatWasOnlyKeptForTheWayBack() throws Exception {
        migrateWithData("4.10");
        String club = "SET app.tenant_id = '" + TestTenant.ID + "'";
        execute(club, "INSERT INTO common_settings (id, version, setting_key, setting_value, legacy_value) VALUES ('s-key', 0, 'vf_api_key', 'v2:bound', 'v1:former')");
        List<String> authors = query("SELECT id || COALESCE(author_user_id, '-') || COALESCE(author_name, '-') FROM request ORDER BY id");

        flyway("4.11").migrate();

        Assertions.assertThat(query("SELECT setting_value FROM common_settings WHERE id = 's-key'")).containsExactly("v2:bound");
        Assertions.assertThat(query("SELECT id || COALESCE(author_user_id, '-') || COALESCE(author_name, '-') FROM request ORDER BY id")).isEqualTo(authors);
        Assertions.assertThat(membershipOf("u-member")).containsExactly("- Max Member active ROLE_USER PERMISSION_MAINTENANCE_MANAGE");
        Assertions.assertThat(query("SELECT table_name || '.' || column_name FROM information_schema.columns WHERE table_schema = 'public' AND (table_name IN ('auth_role', 'auth_user_roles', "
                + "'auth_user_permissions') OR column_name = 'legacy_value' OR (table_name = 'auth_user' AND column_name IN ('kiosk_pin', 'display_name')) "
                + "OR (table_name = 'request' AND column_name = 'participant_id'))")).isEmpty();
    }

    /** The application can no longer read the former format, so the key must not be lost silently. */
    @Test
    void testV4_11_refusesAnApiKeyThatWasNeverConverted() throws Exception {
        migrateWithData("4.10");
        execute("SET app.tenant_id = '" + TestTenant.ID + "'",
                "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('s-key', 0, 'vf_api_key', 'v1:former')");

        Assertions.assertThatThrownBy(() -> flyway(null).migrate()).hasStackTraceContaining("start the version of V4.10");
        // nothing changed: the version before starts with it, and afterwards it works
        Assertions.assertThat(appliedVersions()).last().isEqualTo("4.10");
        execute("UPDATE common_settings SET setting_value = 'v2:bound', legacy_value = 'v1:former' WHERE id = 's-key'");
        Assertions.assertThat(flyway(null).migrate().success).isTrue();
    }

    @Test
    void testV4_12_existingPlansStayOpen() throws Exception {
        migrateWithData("4.12");
        Assertions.assertThat(query("SELECT DISTINCT closed::text FROM plan")).containsExactly("false");
    }

    @Test
    void testV4_20_whoJoinedByThemselvesCannotBeRemoved() throws Exception {
        migrateWithData("4.19");
        execute("SET app.tenant_id = '" + TestTenant.ID + "'; INSERT INTO club_event (id, version, name, starts_at, last_activity_at) VALUES ('ev', 0, 'x', now(), now()); "
                + "INSERT INTO club_event_attendee (id, version, event_id, name, voting_reason, joined_at, self_joined) VALUES ('joined', 0, 'ev', 'x', 'STATUS', now(), true), "
                + "('entered', 0, 'ev', 'y', 'STATUS', now(), false)");
        flyway(null).migrate();
        Assertions.assertThat(query("SELECT id || ever_self_joined FROM club_event_attendee ORDER BY id")).containsExactly("enteredfalse", "joinedtrue");
    }

    @Test
    void testV4_24_draftsBecomePlannedEvents() throws Exception {
        migrateWithData("4.23");
        execute("SET app.tenant_id = '" + TestTenant.ID + "'; INSERT INTO club_event (id, version, name, starts_at, last_activity_at) VALUES ('draft', 0, 'x', now(), now())");
        flyway(null).migrate();
        Assertions.assertThat(query("SELECT id || ':' || status FROM club_event ORDER BY id")).containsExactly("draft:PLANNED");
        execute("SET app.tenant_id = '" + TestTenant.ID + "'; INSERT INTO club_event (id, version, name, starts_at, last_activity_at) VALUES ('new', 0, 'y', now(), now())");
        Assertions.assertThat(query("SELECT status FROM club_event WHERE id = 'new'")).containsExactly("PLANNED");
        Assertions.assertThatThrownBy(() -> execute("UPDATE club_event SET status = 'DRAFT' WHERE id = 'new'")).hasMessageContaining("club_event_status_check");
    }

    @Test
    void testV4_28_theFirstClubGetsTheLogoItWasShownWith() throws Exception {
        migrateWithData("4.28");
        byte[] delivered = java.nio.file.Files.readAllBytes(java.nio.file.Path.of("../schedule-ui/assets/logo.png"));
        Assertions.assertThat(query("SELECT logo_content_type || ':' || encode(sha256(logo), 'hex') || ':' || version FROM tenant_branding WHERE tenant_id = '" + TestTenant.ID + "'"))
                .containsExactly("image/png:" + java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(delivered)) + ":1");
    }

    @Test
    void testV4_28_keepsALogoUploadedBefore() throws Exception {
        migrateWithData("4.27");
        execute("UPDATE tenant_branding SET logo = '\\x01'::bytea, logo_content_type = 'image/jpeg' WHERE tenant_id = '" + TestTenant.ID + "'");
        flyway(null).migrate();
        Assertions.assertThat(query("SELECT logo_content_type || encode(logo, 'hex') FROM tenant_branding")).containsExactly("image/jpeg01");
    }

    @Test
    void testV4_32_categoriesGetTheColoursInTheirOrder() throws Exception {
        migrateWithData("4.31");
        String club = "SET app.tenant_id = '" + TestTenant.ID + "'; ";
        execute(club + "INSERT INTO maintenance_task_category (id, version, name, position) VALUES ('c0', 0, 'Rumpf', 0), ('c1', 0, 'Fahrwerk', 1), "
                + "('c11', 0, 'Anhänger', 11), ('c13', 0, 'Leitwerk', 13)");
        flyway(null).migrate();
        Assertions.assertThat(query("SELECT id || ':' || color FROM maintenance_task_category ORDER BY position"))
                .containsExactly("c0:BLUE", "c1:ORANGE", "c11:STONE", "c13:ORANGE");
    }

    @Test
    void testV4_40_everyClubGetsTheClassificationsAndVeryLowBecomesLow() throws Exception {
        migrateWithData("4.39");
        execute("UPDATE maintenance_defect SET priority = 'VERY_LOW' WHERE id = 'd-1'");
        flyway(null).migrate();
        Assertions.assertThat(query("SELECT priority FROM maintenance_defect WHERE id = 'd-1'")).containsExactly("LOW");
        Assertions.assertThat(query("SELECT tenant_id || ':' || name || ':' || priority FROM maintenance_defect_classification ORDER BY position"))
                .containsExactly(TestTenant.ID + ":Lackschäden:LOW", TestTenant.ID + ":Unklar:HIGH", TestTenant.ID + ":Piloteninfos:NORMAL");
        Assertions.assertThatThrownBy(() -> execute("UPDATE maintenance_defect SET priority = 'VERY_LOW' WHERE id = 'd-1'")).isInstanceOf(SQLException.class);
    }

    @Test
    void testV4_61_eventsStayMeetingsAndEveryClubGetsTheTypes() throws Exception {
        migrateWithData("4.60");
        String club = "SET app.tenant_id = '" + TestTenant.ID + "'; ";
        execute(club + "INSERT INTO club_event (id, version, name, starts_at, last_activity_at, join_code, quorum_type, quorum_value) VALUES ('ev', 0, 'x', now(), now(), 'ABCD2345', 'COUNT', 5)",
                club + "INSERT INTO club_event_setting (id, version, waiting_months, retention_days) VALUES ('evs', 0, 0, 30)");
        flyway(null).migrate();
        Assertions.assertThat(query("SELECT kind || ':' || join_code || ':' || self_registration FROM club_event")).containsExactly("MEETING:ABCD2345:false");
        Assertions.assertThat(query("SELECT retention_days || ':' || COALESCE(activity_retention_days::text, 'never') FROM club_event_setting")).containsExactly("30:never");
        Assertions.assertThat(query("SELECT tenant_id || ':' || name FROM club_event_type ORDER BY position"))
                .containsExactly(TestTenant.ID + ":Fliegerlager", TestTenant.ID + ":Fly-In", TestTenant.ID + ":Fest");
        // meetings have no registrations, activities no votes
        String activity = club + "INSERT INTO club_event (id, version, name, starts_at, last_activity_at, kind, %s) VALUES ('no', 0, 'x', now(), now(), %s)";
        for (String[] invalid : new String[][] { { "max_participants", "'MEETING', 5" }, { "cancelled_at", "'MEETING', now()" }, { "self_registration", "'MEETING', true" },
                { "join_code", "'ACTIVITY', 'X'" }, { "status", "'ACTIVITY', 'RUNNING'" }, { "max_participants", "'ACTIVITY', 0" } }) {
            Assertions.assertThatThrownBy(() -> execute(activity.formatted(invalid[0], invalid[1]))).as(String.join(" ", invalid)).isInstanceOf(SQLException.class);
        }
    }

    @Test
    void testV4_63_tasksTemplatesAndCategoriesStayTheOnesOfTheMaintenance() throws Exception {
        migrateWithData("4.62");
        String club = "SET app.tenant_id = '" + TestTenant.ID + "'; ";
        execute(club + "INSERT INTO maintenance_aircraft (id, version, aircraft_type, registration) VALUES ('plane', 0, 'ASK 21', 'D-9')",
                club + "INSERT INTO maintenance_task (id, version, aircraft_id, title, skill_level, status, created_at) VALUES ('t', 0, 'plane', 'x', 'BEGINNER', 'OPEN', now())",
                club + "INSERT INTO maintenance_template (id, version, title, skill_level, category) VALUES ('tpl', 0, 'x', 'BEGINNER', 'AIRCRAFT')",
                club + "INSERT INTO maintenance_task_category (id, version, name, position, color) VALUES ('c', 0, 'Rumpf', 0, 'BLUE')",
                club + "INSERT INTO club_event (id, version, name, starts_at, last_activity_at, kind) VALUES ('party', 0, 'x', now(), now(), 'ACTIVITY')");
        flyway(null).migrate();
        Assertions.assertThat(query("SELECT scope FROM maintenance_template WHERE id = 'tpl' UNION ALL SELECT scope FROM maintenance_task_category WHERE id = 'c'"))
                .containsExactly("EQUIPMENT", "EQUIPMENT");
        // the same name once per list
        execute(club + "INSERT INTO maintenance_task_category (id, version, name, position, color, scope) VALUES ('c2', 0, 'Rumpf', 0, 'BLUE', 'EVENT')");
        execute(club + "INSERT INTO maintenance_task (id, version, event_id, title, status, created_at) VALUES ('t2', 0, 'party', 'x', 'OPEN', now())");
        for (String invalid : List.of("INSERT INTO maintenance_task_category (id, version, name, position, color, scope) VALUES ('c3', 0, 'Rumpf', 0, 'BLUE', 'EVENT')",
                "UPDATE maintenance_task SET event_id = 'party' WHERE id = 't'", "UPDATE maintenance_task SET skill_level = NULL WHERE id = 't'",
                "UPDATE maintenance_task SET event_id = NULL WHERE id = 't2'", "UPDATE maintenance_task SET skill_level = 'BEGINNER' WHERE id = 't2'",
                "UPDATE maintenance_task SET signed_at = now() WHERE id = 't2'", "UPDATE maintenance_template SET category = NULL WHERE id = 'tpl'",
                "UPDATE maintenance_template SET scope = 'EVENT' WHERE id = 'tpl'")) {
            Assertions.assertThatThrownBy(() -> execute(club + invalid)).as(invalid).isInstanceOf(SQLException.class);
        }
        // the board goes with its activity, the maintenance stays
        execute("DELETE FROM club_event WHERE id = 'party'");
        Assertions.assertThat(query("SELECT id FROM maintenance_task WHERE id IN ('t', 't2')")).containsExactly("t");
    }

    /** No foreign key between the tables of a club may keep its deletion from working, and no row may be left. */
    @Test
    void testV4_57_ropesBelongWhereTheyLieInTheFirstDirection() throws Exception {
        migrateWithData("4.56");
        String club = "SET app.tenant_id = '" + TestTenant.ID + "'; ";
        execute(club + "INSERT INTO operations_direction (id, version, name, position) VALUES ('d-0', 0, '18', 0), ('d-1', 0, '25', 1), ('d-2', 0, '07', 2)",
                club + "INSERT INTO winch_rope_position (id, version, name, position) VALUES ('p-l', 0, 'links', 0), ('p-r', 0, 'rechts', 1)",
                club + "INSERT INTO winch_rope (id, version, name, position, active, retirement_key) VALUES ('r-a', 0, 'Dorfseil', 5, true, ''), ('r-b', 0, 'Kinzigseil', 6, true, '')",
                club + "INSERT INTO operations_direction_rope (id, version, direction_id, rope_id, rope_position_id) VALUES "
                        + "('o-1', 0, 'd-1', 'r-a', 'p-l'), ('o-2', 0, 'd-1', 'r-b', 'p-r'), ('o-3', 0, 'd-2', 'r-a', 'p-r'), ('o-4', 0, 'd-2', 'r-b', 'p-l')",
                "UPDATE operations_setting SET rope_positions_follow_direction = true WHERE tenant_id = '" + TestTenant.ID + "'");

        flyway("4.57").migrate();

        Assertions.assertThat(query("SELECT id || ' ' || rope_position_id FROM winch_rope WHERE rope_position_id IS NOT NULL ORDER BY id"))
                .containsExactly("r-a p-l", "r-b p-r");
    }

    @Test
    void testV4_70_failingSourcesFailSinceTheirLastError() throws Exception {
        migrateWithData("4.69");
        String club = "SET app.tenant_id = '" + TestTenant.ID + "'; ";
        execute(club + "INSERT INTO flight_prep_interface (id, kind, last_error, last_error_at) VALUES ('i-1', 'DWD', 'INVALID', '2026-12-01 10:00:00+00'), ('i-2', 'OPENAIP', NULL, NULL)");
        flyway("4.70").migrate();
        Assertions.assertThat(query("SELECT id || ' ' || (failing_since = last_error_at)::text || ' ' || failure_reported FROM flight_prep_interface WHERE failing_since IS NOT NULL"))
            .containsExactly("i-1 true false");
    }

    @Test
    void testV4_71_aircraftTakenOverBelongToTheOnesOfTheClub() throws Exception {
        migrateWithData("4.70");
        String club = "SET app.tenant_id = '" + TestTenant.ID + "'; ";
        execute(club + "INSERT INTO maintenance_aircraft (id, version, category, aircraft_type, registration) VALUES ('ac-1', 0, 'AIRCRAFT', 'LS 4', 'D-4711'), ('ac-2', 0, 'VEHICLE', 'Lepo', 'D-0002')");
        execute(club + "INSERT INTO flight_prep_aircraft (id, aircraft_type, registration, glide_ratio, deviations) VALUES ('fp-1', 'LS4', 'd-4711', 40, '[]'), ('fp-2', 'ASK 21', 'D-0002', 34, '[]')");
        flyway("4.71").migrate();
        Assertions.assertThat(query("SELECT id || ' ' || coalesce(aircraft_id, '-') || ' ' || coalesce(registration, '-') || ' ' || coalesce(aircraft_type, '-') || ' ' || glide_ratio FROM flight_prep_aircraft ORDER BY id"))
            .containsExactly("fp-1 ac-1 - - 40.0", "fp-2 - D-0002 ASK 21 34.0");
    }

    @Test
    void testV4_72_everybodyKeepsGettingWhatsApp() throws Exception {
        migrateWithData("4.71");
        flyway("4.72").migrate();
        Assertions.assertThat(query("SELECT DISTINCT whatsapp_notifications FROM auth_user")).containsExactly("t");
    }

    @Test
    void testDeletingAClubTakesEveryRowOfIt() throws Exception {
        migrateWithData(null);
        try (Connection connection = connect()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("scripts/migration/data-current.sql"));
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

    /** The data of V3.43 (the last version before the clubs), migrated to this version. */
    private void migrateWithData(String version) throws Exception {
        flyway(DATA_VERSION).migrate();
        try (Connection connection = connect()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("scripts/migration/data-v3.43.sql"));
        }
        flyway(version).migrate();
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

    private List<String> query(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (Connection connection = connect(); Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }
}
