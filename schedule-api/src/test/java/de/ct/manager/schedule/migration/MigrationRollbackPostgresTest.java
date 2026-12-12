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
        Map<MigrationVersion, RollbackScripts.Script> rollbacks = new LinkedHashMap<>();
        RollbackScripts.rollbacks().forEach(script -> rollbacks.put(script.version(), script));
        List<String> applied = new ArrayList<>(appliedVersions());
        java.util.Collections.reverse(applied);
        for (String version : applied) {
            MigrationVersion migration = MigrationVersion.fromVersion(version);
            if (!migration.isNewerThan(RollbackScripts.REFERENCE)) {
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
        Assertions.assertThat(appliedVersions()).last().isEqualTo(RollbackScripts.REFERENCE.toString());
    }

    private Flyway flyway(String target) {
        var configuration = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration");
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
