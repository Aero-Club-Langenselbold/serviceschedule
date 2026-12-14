package de.ct.manager.schedule.tenant;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.Assertions;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * The tables the migrations create: every table of a club has a tenant_id that is never null, also collection, join and
 * history tables without entity (row level security needs it). Tables without are global on purpose and listed here.
 */
class TenantColumnsUnitTest {

    private static final String TABLES = "SELECT LOWER(t.table_name) FROM information_schema.tables t WHERE LOWER(t.table_schema) = 'public' "
            + "AND LOWER(t.table_name) <> 'flyway_schema_history' AND ";
    private static final String COLUMN = "EXISTS (SELECT 1 FROM information_schema.columns c WHERE c.table_schema = t.table_schema "
            + "AND c.table_name = t.table_name AND LOWER(c.column_name) = 'tenant_id'";

    @Test
    void testEveryTableOfAClubHasATenantId() throws Exception {
        String url = "jdbc:h2:mem:tenant-columns;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/migration").load().migrate();

        try (Connection connection = DriverManager.getConnection(url, "sa", ""); Statement statement = connection.createStatement()) {
            Assertions.assertThat(query(statement, TABLES + "NOT " + COLUMN + ")")).containsExactlyInAnyOrder(
                "tenant",
                // accounts; the empty tables of their former roles and rights stay until the multi-club work is finished
                "auth_user", "auth_user_aud", "auth_role", "auth_user_roles", "auth_user_permissions", "revinfo",
                // shared by all clubs
                "achievement_text", "country", "state", "holiday", "state_holiday", "request_comment");
            Assertions.assertThat(query(statement, TABLES + COLUMN + " AND c.is_nullable = 'YES')")).containsExactlyInAnyOrder(
                // only note the club: entries of the bug list, its notifications (null), links about an account (null), the log of the platform
                "request", "user_notification", "tenant_invitation", "platform_audit_log");
            Assertions.assertThat(query(statement, "SELECT module FROM tenant_module WHERE tenant_id = '" + TestTenant.ID + "'")).hasSize(10);
            statement.execute("SHUTDOWN");
        }
    }

    private static List<String> query(Statement statement, String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }
}
