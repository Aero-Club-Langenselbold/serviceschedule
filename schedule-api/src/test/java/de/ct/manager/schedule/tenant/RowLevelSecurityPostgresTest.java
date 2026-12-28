package de.ct.manager.schedule.tenant;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.ScheduleApiApplication;
import de.ct.manager.schedule.platform.ModuleService;
import de.ct.manager.schedule.platform.ModuleService.RevokedRight;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserPermission;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.platform.ClubDeletionJob;
import de.ct.manager.schedule.platform.ClubTemplate;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.PostgresApplication;

/**
 * The application on PostgreSQL as in production: with the migrated schema and its own role, for which the row level
 * security applies. Plain JDBC on purpose: it names no club, so only the database keeps the clubs apart. Runs with -Ppostgres.
 */
@Tag("postgres")
class RowLevelSecurityPostgresTest extends AbstractIntegrationTest {

    private static final String OTHER = "other-club";
    /** Tables with a tenant_id on purpose without row level security, see V4.5__row_level_security.sql. */
    private static final List<String> OPEN = List.of("tenant_branding", "tenant_module", "tenant_invitation", "request", "platform_audit_log");

    private static final PostgreSQLContainer POSTGRES = PostgresApplication.start();

    @Autowired
    private ClubTemplate clubTemplate;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresApplication.register(registry, POSTGRES);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Tenants tenants;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private ModuleService moduleService;

    @Autowired
    private ClubDeletionJob deletionJob;

    @BeforeEach
    void anotherClub() throws SQLException {
        asOwner("INSERT INTO tenant (id, slug, name, short_name) VALUES ('" + OTHER + "', 'other', 'Other club', 'Other')",
                "INSERT INTO tenant_module (tenant_id, module) VALUES ('" + OTHER + "', 'CHECKLISTS')",
                "INSERT INTO maintenance_aircraft (id, version, tenant_id, category, registration, aircraft_type, created_at) "
                        + "VALUES ('foreign', 0, '" + OTHER + "', 'AIRCRAFT', 'D-1234', 'ASK 21', now())",
                "INSERT INTO user_notification (id, version, user_id, type, created_at, tenant_id) VALUES "
                        + "('n-foreign', 0, '1234', 'CHECKLIST_SUBMITTED', now(), '" + OTHER + "')");
    }

    @AfterEach
    void cleanUp() throws SQLException {
        asOwner("DELETE FROM tenant WHERE id = '" + OTHER + "'", "DELETE FROM maintenance_aircraft", "DELETE FROM maintenance_inventory_item");
    }

    private static void asOwner(String... statements) throws SQLException {
        try (Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
    }

    private ResponseEntity<String> call(HttpMethod method, String path, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(UserRole.ROLE_ADMIN)), String.class);
    }

    /** The migrations gave the first club its defaults, the template gives them to every later one. */
    @Test
    void testANewClubStartsWithTheDefaultsOfTheFirstOne() {
        String id = "template-club";
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, ?, 'Template club', 'Template')", id, id);
        try {
            try (var club = TenantContext.enter(id)) {
                clubTemplate.apply();
            }
            for (String sql : List.of("SELECT name || position || active || retirement_key || launch_offset FROM winch_rope",
                    "SELECT name || position || active FROM winch_incident_type",
                    "SELECT t.name || q.position || q.question || q.answer_type || q.required FROM winch_incident_question q JOIN winch_incident_type t ON t.id = q.type_id",
                    "SELECT text_key || template FROM winch_logbook_text", "SELECT name || add_to_schedule || default_available || position FROM member_status",
                    "SELECT name || position FROM club_event_type", "SELECT version::text FROM winch_book_setting",
                    "SELECT setting_key || CASE WHEN setting_key = 'alarm_password' THEN '' ELSE setting_value END FROM common_settings "
                            // everybody would know the answer: a club sets its own before it stores a key
                            + "WHERE setting_key NOT LIKE 'security_feature_%'")) {
                List<String> first = jdbcTemplate.queryForList(sql, String.class);
                try (var club = TenantContext.enter(id)) {
                    Assertions.assertThat(jdbcTemplate.queryForList(sql, String.class)).as(sql).isNotEmpty().containsExactlyInAnyOrderElementsOf(first);
                }
            }
        } finally {
            jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", id);
        }
    }

    @Test
    void testEveryTableOfAClubIsProtected() {
        List<String> unprotected = jdbcTemplate.queryForList("""
                SELECT c.relname FROM pg_class c JOIN pg_attribute a ON a.attrelid = c.oid AND a.attname = 'tenant_id'
                WHERE c.relkind = 'r' AND c.relnamespace = 'public'::regnamespace
                AND NOT (c.relrowsecurity AND c.relforcerowsecurity AND EXISTS (SELECT 1 FROM pg_policy p WHERE p.polrelid = c.oid))""", String.class);
        Assertions.assertThat(unprotected).containsExactlyInAnyOrderElementsOf(OPEN);

        // the fixed club is no default any more; without one are the tables whose club may be missing and the open ones
        List<String> otherDefault = jdbcTemplate.queryForList("""
                SELECT table_name FROM information_schema.columns WHERE table_schema = 'public' AND column_name = 'tenant_id'
                AND (column_default IS NULL OR column_default NOT LIKE 'current_setting(''app.tenant_id''%')""", String.class);
        Assertions.assertThat(otherDefault).containsExactlyInAnyOrder("tenant_branding", "tenant_module", "tenant_invitation", "request", "platform_audit_log", "user_notification");
    }

    @Test
    void testTheRoleOfTheApplicationCanOnlyReadAndWriteRows() {
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT current_user", String.class)).isEqualTo("schedule_app");
        for (String sql : List.of("ALTER TABLE participant DISABLE ROW LEVEL SECURITY", "DROP POLICY tenant_isolation ON participant",
                "TRUNCATE participant CASCADE", "CREATE TABLE public.mine (id int)", "SELECT * FROM flyway_schema_history")) {
            Assertions.assertThatThrownBy(() -> jdbcTemplate.execute(sql)).as(sql).hasStackTraceContaining("ERROR: ");
        }
    }

    /** The events of the flight operations are only added: the application can neither change nor delete them, deleting the club still takes them. */
    @Test
    void testTheEventsOfTheFlightOperationsAreOnlyAdded() throws Exception {
        asOwner("INSERT INTO flight_ops_day (id, version, tenant_id, ops_date, running) VALUES ('fd-foreign', 0, '" + OTHER + "', '2026-05-01', false)",
                "INSERT INTO flight_ops_event (id, version, tenant_id, day_id, seq, type, occurred_at, recorded_at) VALUES ('fe-foreign', 0, '" + OTHER
                        + "', 'fd-foreign', 0, 'STARTED', now(), now())",
                "INSERT INTO flight_ops_event (id, version, tenant_id, day_id, seq, type, occurred_at, recorded_at, refers_to_id, voided, comment) VALUES "
                        + "('fe-foreign-c', 0, '" + OTHER + "', 'fd-foreign', 1, 'CORRECTED', now(), now(), 'fe-foreign', true, 'x')");
        try (var club = TenantContext.enter(OTHER)) {
            Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM flight_ops_event", Integer.class)).isEqualTo(2);
            jdbcTemplate.update("INSERT INTO flight_ops_event (id, version, day_id, seq, type, occurred_at, recorded_at) VALUES ('fe-added', 0, 'fd-foreign', 2, 'ENDED', now(), now())");
            for (String sql : List.of("UPDATE flight_ops_event SET comment = 'changed'", "DELETE FROM flight_ops_event", "TRUNCATE flight_ops_event")) {
                Assertions.assertThatThrownBy(() -> jdbcTemplate.execute(sql)).as(sql).hasStackTraceContaining("permission denied");
            }
        }
        // the cascade of deleting the club runs as the owner of the table
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
        try (Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = connection.createStatement(); java.sql.ResultSet rows = statement.executeQuery("SELECT count(*) FROM flight_ops_event")) {
            rows.next();
            Assertions.assertThat(rows.getInt(1)).isZero();
        }
    }

    /** With the rights of the application and the row level security in the way. */
    @Test
    void testTheJobDeletesAClubAndNothingOfTheOthers() throws Exception {
        asOwner("INSERT INTO maintenance_task (id, version, tenant_id, aircraft_id, title, skill_level, status, created_at) VALUES ('t-foreign', 0, '" + OTHER
                + "', 'foreign', 'Task', 'BEGINNER', 'OPEN', now())",
                "INSERT INTO maintenance_aircraft (id, version, tenant_id, category, registration, aircraft_type, created_at) VALUES ('own', 0, '" + TestTenant.ID
                        + "', 'AIRCRAFT', 'D-1234', 'ASK 21', now())",
                "INSERT INTO auth_user (id, version, username, password) VALUES ('u-other', 0, 'member@other.de', 'x')",
                "INSERT INTO tenant_membership (id, version, tenant_id, user_id, pending) VALUES ('m-other', 0, '" + OTHER + "', 'u-other', false), ('m-both', 0, '"
                        + OTHER + "', '1234', false)",
                "UPDATE tenant SET status = 'DELETION_PENDING', deletion_due_at = now() - interval '1 hour' WHERE id = '" + OTHER + "'");
        try {
            deletionJob.deleteDueClubs();

            Assertions.assertThat(tenants.allIds()).containsExactly(TestTenant.ID);
            try (var club = TenantContext.enter(OTHER)) {
                for (String table : List.of("maintenance_aircraft", "maintenance_task", "tenant_membership")) {
                    Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class)).as(table).isZero();
                }
            }
            Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM maintenance_aircraft", String.class)).containsExactly("own");
            Assertions.assertThat(jdbcTemplate.queryForObject("SELECT username FROM auth_user WHERE id = 'u-other'", String.class)).endsWith("@deleted.invalid");
            Assertions.assertThat(jdbcTemplate.queryForObject("SELECT username FROM auth_user WHERE id = '1234'", String.class)).isEqualTo("test@test.com");
        } finally {
            asOwner("DELETE FROM auth_user WHERE id = 'u-other'", "DELETE FROM platform_audit_log");
        }
    }

    /** The catalog of PostgreSQL, its types, and the rights of the application. */
    @Test
    void testTheExportOfAClub() throws Exception {
        asOwner("SET app.tenant_id = '" + TestTenant.ID + "'",
                "INSERT INTO maintenance_aircraft (id, version, category, registration, aircraft_type, created_at) VALUES ('own', 0, 'AIRCRAFT', 'D-1234', 'ASK 21', '2026-05-03 10:00:00+02')",
                "INSERT INTO maintenance_logbook_entry (id, version, aircraft_id, entry_date, kind, summary, created_at) VALUES ('e', 0, 'own', '2026-05-03', 'REPAIR', 'Wheel', now())",
                "INSERT INTO maintenance_logbook_photo (id, version, entry_id, uploaded_at, content_type, size_bytes) VALUES ('ph', 0, 'e', now(), 'image/png', 3)",
                "INSERT INTO maintenance_logbook_photo_content (id, version, photo_id, data) VALUES ('c', 0, 'ph', 'png'::bytea)",
                "INSERT INTO revinfo (rev, revtstmp) VALUES (990099, 1777795200000)",
                "INSERT INTO service_settings_aud (id, rev, revtype, start_time) VALUES ('st', 990099, 1, '09:00')");
        try {
            ResponseEntity<byte[]> response = restTemplate.exchange(createURLWithPort("tenant/current/export"), HttpMethod.GET,
                    new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_ADMIN)), byte[].class);
            Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            Map<String, byte[]> files = ClubExportIntegrationTest.unzip(response.getBody());

            var aircraft = objectMapper.readTree(files.get("data/maintenance_aircraft.json"));
            Assertions.assertThat(aircraft.findValuesAsString("id")).containsExactly("own");
            Assertions.assertThat(aircraft.get(0).get("created_at").asString()).isEqualTo("2026-05-03T08:00:00Z");
            Assertions.assertThat(files.get("files/logbook/ph.png")).asString().isEqualTo("png");
            var history = objectMapper.readTree(files.get("data/service_settings_aud.json")).get(0);
            Assertions.assertThat(history.get("changed_at").asString()).isEqualTo("2026-05-03T08:00:00Z");
            Assertions.assertThat(history.get("start_time").asString()).isEqualTo("09:00");
            // a file for every table of the club that is not withheld
            List<String> expected = jdbcTemplate.queryForList("SELECT table_name FROM information_schema.columns WHERE table_schema = 'public' AND column_name = 'tenant_id'", String.class);
            expected.removeAll(ClubExport.WITHHELD_TABLES);
            expected.removeAll(List.of("winch_photo_content", "maintenance_logbook_photo_content", "club_event_motion_file", "maintenance_aircraft_file_content",
                    "maintenance_defect_photo_content", "maintenance_inventory_photo_content", "operations_document_content"));
            Assertions.assertThat(files.keySet().stream().filter(name -> name.startsWith("data/")))
                    .containsExactlyInAnyOrderElementsOf(expected.stream().map(table -> "data/" + table + ".json").toList());
            files.forEach((name, content) -> Assertions.assertThat(new String(content)).as(name).doesNotContain("foreign", OTHER));

            // the connection goes back to the pool as it was
            Assertions.assertThat(call(HttpMethod.POST, "maintenance/aircraft", Map.of("category", "AIRCRAFT", "registration", "D-5678", "type", "ASK 21")).getStatusCode().is2xxSuccessful()).isTrue();
        } finally {
            asOwner("DELETE FROM service_settings_aud", "DELETE FROM revinfo WHERE rev = 990099");
        }
    }

    @Test
    void testStatementsThatNameNoClubOnlyReachTheCurrentOne() {
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM maintenance_aircraft")).isEmpty();
        Assertions.assertThat(jdbcTemplate.update("UPDATE maintenance_aircraft SET registration = 'D-0000'")).isZero();
        Assertions.assertThat(jdbcTemplate.update("DELETE FROM maintenance_aircraft")).isZero();
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM user_notification WHERE id = 'n-foreign'")).isEmpty();
        Assertions.assertThatThrownBy(() -> jdbcTemplate.update("INSERT INTO maintenance_aircraft (id, version, tenant_id, category, registration, "
                + "aircraft_type, created_at) VALUES ('smuggled', 0, ?, 'AIRCRAFT', 'D-9999', 'ASK 21', now())", OTHER))
                .hasStackTraceContaining("row-level security");
    }

    /** H2 accepts a date parameter without type in "? IS NULL", PostgreSQL answered with an error. */
    @Test
    void testTheDateFiltersOfTheLogbookAndTheArchive() {
        for (String path : List.of("maintenance/logbook", "operations/checklists")) {
            for (String filter : List.of("", "?from=2026-01-01", "?to=2026-12-31", "?from=2026-01-01&to=2026-12-31")) {
                ResponseEntity<String> response = call(HttpMethod.GET, path + filter, null);
                Assertions.assertThat(response.getStatusCode().is2xxSuccessful()).as(path + filter + ": " + response.getBody()).isTrue();
            }
        }
    }

    @Test
    void testARequestAndAJobWorkInTheirOwnClub() throws Exception {
        asOwner("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('m-other', 0, '" + OTHER + "', '5678')",
                "INSERT INTO tenant_membership_role (membership_id, role, tenant_id) VALUES ('m-other', 'ROLE_ADMIN', '" + OTHER + "')");
        org.springframework.http.HttpHeaders there;
        try (var club = TenantContext.enter(OTHER)) {
            there = createHeadersWithToken(UserRole.ROLE_ADMIN);
        }
        // the connections go back to the pool in between, so each request has to bring its club along
        for (int i = 0; i < 3; i++) {
            Assertions.assertThat(restTemplate.exchange(createURLWithPort("maintenance/aircraft"), HttpMethod.GET, new HttpEntity<>(there), String.class).getBody())
                    .contains("\"foreign\"");
            Assertions.assertThat(call(HttpMethod.GET, "maintenance/aircraft", null).getBody()).isEqualTo("[]");
        }

        Map<String, Integer> seen = new java.util.HashMap<>();
        try (var none = TenantContext.enter(null)) {
            Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft", Integer.class)).isZero();
            tenants.forEachActive("Test", () -> seen.put(TenantContext.current(), jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft", Integer.class)));
        }
        Assertions.assertThat(seen).containsExactlyInAnyOrderEntriesOf(Map.of(TestTenant.ID, 0, OTHER, 1));
    }

    /** Every club only shows its own memberships, also to the account they belong to. */
    @Test
    void testTheOwnClubsAreFoundInEveryClubAndCanBeChangedBetween() throws SQLException {
        asOwner("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('m-other', 0, '" + OTHER + "', '5678')",
                "INSERT INTO tenant_membership_role (membership_id, role, tenant_id) VALUES ('m-other', 'ROLE_USER', '" + OTHER + "')");
        org.springframework.http.HttpHeaders headers = createHeadersWithToken(UserRole.ROLE_ADMIN);
        headers.setBearerAuth(jwtUtils.generateJwtToken(new de.ct.manager.schedule.user.UserDetailsImpl("5678", "admin@test.de", "", List.of()), JwtUtils.LoginMethod.LOCAL));

        String clubs = restTemplate.exchange(createURLWithPort("auth/tenants"), HttpMethod.GET, new HttpEntity<>(headers), String.class).getBody();
        Assertions.assertThat(objectMapper.readTree(clubs).findValuesAsString("id")).containsExactly(TestTenant.ID, OTHER);

        ResponseEntity<String> there = restTemplate.exchange(createURLWithPort("auth/switch-tenant/" + OTHER), HttpMethod.POST, new HttpEntity<>(headers), String.class);
        Assertions.assertThat(there.getStatusCode()).as(there.getBody()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(there.getBody()).get("roles").toString()).isEqualTo("[\"ROLE_USER\"]");
        headers.setBearerAuth(objectMapper.readTree(there.getBody()).get("token").asString());
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("maintenance/aircraft"), HttpMethod.GET, new HttpEntity<>(headers), String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void testWithoutAClubNothingIsFoundAndStatementsFailWhenItWasNeverSet() throws SQLException {
        jdbcTemplate.execute((Connection connection) -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SELECT set_config('app.tenant_id', '', false)");
                try (var rows = statement.executeQuery("SELECT count(*) FROM tenant_membership")) {
                    rows.next();
                    Assertions.assertThat(rows.getInt(1)).isZero();
                }
            }
            return null;
        });
        // the next one to use the connection has its club again
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tenant_membership", Integer.class)).isEqualTo(2);

        try (Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "schedule_app", PostgresApplication.PASSWORD);
                Statement statement = connection.createStatement()) {
            Assertions.assertThatThrownBy(() -> statement.executeQuery("SELECT * FROM tenant_membership"))
                    .hasMessageContaining("app.tenant_id");
        }
    }

    @Test
    void testTheApplicationWorksWithItsRole() throws Exception {
        ResponseEntity<String> aircraft = call(HttpMethod.POST, "maintenance/aircraft",
                Map.of("category", "AIRCRAFT", "registration", "D-1234", "type", "ASK 21"));
        Assertions.assertThat(aircraft.getStatusCode().is2xxSuccessful()).as(aircraft.getBody()).isTrue();
        // collection tables, for which Hibernate names no club
        ResponseEntity<String> item = call(HttpMethod.POST, "maintenance/inventory", Map.of("kind", "CONSUMABLE", "name", "Öl", "counting", "COUNT",
                "quantity", 3, "stocks", List.of(Map.of("location", "Regal A", "quantity", 3))));
        Assertions.assertThat(item.getStatusCode().is2xxSuccessful()).as(item.getBody()).isTrue();
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT tenant_id FROM maintenance_inventory_stock", String.class))
                .containsExactly(TestTenant.ID);

        Assertions.assertThat(objectMapper.readTree(call(HttpMethod.GET, "maintenance/aircraft", null).getBody())).hasSize(1);
        Assertions.assertThat(call(HttpMethod.GET, "maintenance/inventory", null).getBody()).contains("Regal A");
        Assertions.assertThat(call(HttpMethod.GET, "user/page", null).getBody()).contains("test@test.com");
        Assertions.assertThat(call(HttpMethod.GET, "maintenance/aircraft/foreign/tasks", null).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void testTheApplicationDoesNotStartAsSuperuser() {
        Assertions.assertThatThrownBy(() -> new SpringApplicationBuilder(ScheduleApiApplication.class)
                .run("--server.port=0", "--spring.datasource.url=" + POSTGRES.getJdbcUrl(), "--spring.datasource.driver-class-name=org.postgresql.Driver",
                        "--spring.datasource.username=" + POSTGRES.getUsername(), "--spring.datasource.password=" + POSTGRES.getPassword(),
                        "--spring.jpa.hibernate.ddl-auto=none", "--spring.jpa.generate-ddl=false"))
                .hasStackTraceContaining("must not be a superuser");
    }

    @Test
    void testSwitchingModulesOnlyConcernsTheOwnClub() throws SQLException {
        asOwner("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('m-other', 0, '" + OTHER + "', '1234')",
                "INSERT INTO tenant_membership_permission (tenant_id, membership_id, permission) VALUES ('" + OTHER + "', 'm-other', 'PERMISSION_OPERATIONS_MANAGE'), "
                        + "('" + TestTenant.ID + "', (SELECT id FROM tenant_membership WHERE user_id = '1234' AND tenant_id = '" + TestTenant.ID + "'), 'PERMISSION_OPERATIONS_MANAGE')");
        Set<ClubModule> before = tenants.modules(TestTenant.ID);
        try {
            Assertions.assertThat(moduleService.setModules(Set.of(ClubModule.SCHEDULE))).containsExactly(new RevokedRight("1234", UserPermission.PERMISSION_OPERATIONS_MANAGE));
            Assertions.assertThat(call(HttpMethod.GET, "operations/overview", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            Assertions.assertThat(call(HttpMethod.GET, "tenant/current", null).getBody()).contains("\"modules\":[\"SCHEDULE\"]");
            Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tenant_membership_permission", Integer.class)).isZero();

            Assertions.assertThat(tenants.modules(OTHER)).containsExactly(ClubModule.CHECKLISTS);
            try (var club = TenantContext.enter(OTHER)) {
                Assertions.assertThat(jdbcTemplate.queryForList("SELECT permission FROM tenant_membership_permission", String.class)).containsExactly("PERMISSION_OPERATIONS_MANAGE");
                Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM user_notification", String.class)).containsExactly("n-foreign");
            }
        } finally {
            moduleService.setModules(before);
        }
    }
}
