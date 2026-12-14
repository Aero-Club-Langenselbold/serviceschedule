package de.ct.manager.schedule.tenant;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Tells PostgreSQL the {@link CurrentTenant} on every connection taken from the pool, for the row level security. On the
 * connection and not in the transaction, because lazy loading and plain JDBC also read outside of transactions. Nothing
 * is left over from the previous user of the connection: it is set anew every time, without a club to an empty value that
 * matches no row.
 */
class TenantDataSource extends DelegatingDataSource {

    private final CurrentTenant currentTenant;

    TenantDataSource(DataSource target, CurrentTenant currentTenant) {
        super(target);
        this.currentTenant = currentTenant;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return forCurrentTenant(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return forCurrentTenant(super.getConnection(username, password));
    }

    private Connection forCurrentTenant(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT set_config(?, ?, false)")) {
            String tenantId = currentTenant.id();
            statement.setString(1, CurrentTenant.SESSION_VARIABLE);
            statement.setString(2, tenantId == null ? "" : tenantId);
            statement.execute();
            if (!connection.getAutoCommit()) {
                // a rollback would bring back the club of the previous user of the connection
                connection.commit();
            }
            return connection;
        } catch (SQLException | RuntimeException e) {
            connection.close();
            throw e;
        }
    }
}
