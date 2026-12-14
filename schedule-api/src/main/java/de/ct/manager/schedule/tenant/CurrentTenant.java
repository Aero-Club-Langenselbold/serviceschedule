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
 * So far there is exactly one club; phase 2 of docs/mandantenfaehigkeit-plan.md takes it from the signed in session.
 */
public class CurrentTenant implements CurrentTenantIdentifierResolver<String>, HibernatePropertiesCustomizer {

    /** The Aero-Club Langenselbold, the owner of all data from before the clubs; created by V4.0__tenant.sql. */
    public static final String LANGENSELBOLD = "7e0a0000-0000-4000-8000-000000000001";

    /** PostgreSQL session variable with the club, read by the row level security (V4.5__row_level_security.sql). */
    public static final String SESSION_VARIABLE = "app.tenant_id";

    /** Default of every tenant_id column: covers the statements that do not name the club. */
    public static final String COLUMN_DEFAULT = "current_setting('" + SESSION_VARIABLE + "')";

    public String id() {
        return LANGENSELBOLD;
    }

    @Override
    public String resolveCurrentTenantIdentifier() {
        return id();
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
