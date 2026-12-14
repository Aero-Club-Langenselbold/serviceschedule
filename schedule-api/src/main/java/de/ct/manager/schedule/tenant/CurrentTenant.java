package de.ct.manager.schedule.tenant;

import java.util.Map;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;

/**
 * The club (tenant) whose data the running code works on. Hibernate asks it for every session: it filters the entities
 * of a club ({@link AbstractTenantEntity}) and sets their club when they are saved. Plain JDBC, native queries and global
 * tables that only note the club have to use {@link #id()} themselves. {@link TenantDataSource} passes it on to PostgreSQL,
 * whose row level security keeps the clubs apart once more.
 * <p>
 * The club comes from the {@link TenantContext}.
 */
public class CurrentTenant implements CurrentTenantIdentifierResolver<String>, HibernatePropertiesCustomizer {

    private static final String NONE = "";

    /** PostgreSQL session variable with the club, read by the row level security (V4.5__row_level_security.sql). */
    public static final String SESSION_VARIABLE = "app.tenant_id";

    /** Default of every tenant_id column: covers the statements that do not name the club. */
    public static final String COLUMN_DEFAULT = "current_setting('" + SESSION_VARIABLE + "')";

    /** The club; an error without one, there is no club to fall back to. */
    public String id() {
        String id = TenantContext.current();
        if (id == null) {
            throw new IllegalStateException("No club is set, see TenantContext");
        }
        return id;
    }

    /**
     * The club or {@link #NONE}, which is the id of none: no data of a club is found with it and none can be saved. For
     * what also works without a club: global tables, sessions of the platform, the start of the application.
     */
    public String idOrNone() {
        String id = TenantContext.current();
        return id == null ? NONE : id;
    }

    @Override
    public String resolveCurrentTenantIdentifier() {
        return idOrNone();
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }

    @Override
    public void customize(Map<String, Object> hibernateProperties) {
        hibernateProperties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}
