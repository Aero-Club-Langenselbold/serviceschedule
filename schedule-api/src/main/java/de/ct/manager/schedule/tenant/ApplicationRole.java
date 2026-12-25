package de.ct.manager.schedule.tenant;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.springframework.util.StringUtils;

/**
 * Creates the PostgreSQL role the application signs in with ({@code spring.datasource.username}) and gives it its rights:
 * read and write rows, nothing else, so it can neither change the policies of the row level security nor empty a table
 * past them. Flyway runs it as the owner of the tables after every start, so it also covers new tables, a changed password
 * and a dump restored on another server (roles are not part of a dump).
 */
class ApplicationRole implements Callback {

    /** Tables the application only reads and adds to. */
    static final java.util.List<String> APPEND_ONLY = java.util.List.of("flight_ops_event");

    private final String name;
    private final String password;

    ApplicationRole(String name, String password) {
        this.name = name;
        this.password = password;
    }

    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.AFTER_MIGRATE;
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return true;
    }

    @Override
    public String getCallbackName() {
        return "applicationRole";
    }

    @Override
    public void handle(Event event, Context context) {
        Connection connection = context.getConnection();
        try {
            if (!"PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())
                    || name.equals(value(connection, "SELECT current_user"))) {
                // the owner itself is refused by TenantDatabaseConfig as long as the row level security does not apply to it
                return;
            }
            if (value(connection, "SELECT rolname FROM pg_roles WHERE rolname = ?", name) == null) {
                execute(connection, "SELECT format('CREATE ROLE %I LOGIN', ?)", name);
            }
            if (StringUtils.hasLength(password)) {
                execute(connection, "SELECT format('ALTER ROLE %I PASSWORD %L', ?, ?)", name, password);
            }
            execute(connection, "SELECT format('GRANT USAGE ON SCHEMA %I TO %I', current_schema(), ?)", name);
            execute(connection, "SELECT format('GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA %I TO %I', current_schema(), ?)", name);
            execute(connection, "SELECT format('GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA %I TO %I', current_schema(), ?)", name);
            execute(connection, "SELECT format('REVOKE ALL ON flyway_schema_history FROM %I', ?)", name);
            // the events of the flight operations are only ever added: no row is changed or deleted by the application
            // (deleting a club still takes them, the cascade runs as the owner)
            for (String table : APPEND_ONLY) {
                if (value(connection, "SELECT to_regclass(?)::text", table) != null) {
                    execute(connection, "SELECT format('REVOKE UPDATE, DELETE, TRUNCATE ON %I FROM %I', ?, ?)", table, name);
                }
            }
        } catch (SQLException e) {
            // without the statement: it may contain the password
            throw new FlywayException("The database role " + name + " of the application could not be set up (SQL state " + e.getSQLState()
                    + "): spring.flyway.user has to be a superuser or have CREATEROLE");
        }
    }

    /** PostgreSQL builds the statement, so names and the password are quoted correctly. */
    private static void execute(Connection connection, String format, String... parameters) throws SQLException {
        String sql = value(connection, format, parameters);
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static String value(Connection connection, String sql, String... parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setString(i + 1, parameters[i]);
            }
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? row.getString(1) : null;
            }
        }
    }
}
