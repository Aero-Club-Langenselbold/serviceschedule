package de.ct.manager.schedule.tenant;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * The clubs of the installation. Only active ones are worked for: the members of a disabled club, or one about to be
 * deleted, do not get in and no job runs for it. Plain JDBC, as an entity would make the tests' Hibernate schema recreate
 * the table without the club of the migration.
 */
@Slf4j
@Component
public class Tenants {

    private static final String ACTIVE = "SELECT id FROM tenant WHERE status = 'ACTIVE'";

    private final JdbcTemplate jdbcTemplate;

    public Tenants(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean isActive(String id) {
        return id != null && !jdbcTemplate.queryForList(ACTIVE + " AND id = ?", String.class, id).isEmpty();
    }

    public List<String> activeIds() {
        return jdbcTemplate.queryForList(ACTIVE + " ORDER BY slug", String.class);
    }

    /** The active clubs that use the module (a value of {@code tenant_module.module}). */
    public List<String> activeIdsWithModule(String module) {
        return jdbcTemplate.queryForList(ACTIVE + " AND id IN (SELECT tenant_id FROM tenant_module WHERE module = ?) ORDER BY slug", String.class, module);
    }

    /**
     * The club of somebody who is not signed in yet: the only one there is. With several, nobody is guessed into one;
     * the sign in has to name it then (phase 3 of docs/mandantenfaehigkeit-plan.md).
     */
    public Optional<String> onlyActive() {
        List<String> ids = activeIds();
        return ids.size() == 1 ? Optional.of(ids.getFirst()) : Optional.empty();
    }

    /** Runs the task for every active club, one after another; a failure in one club does not keep it from the others. */
    public void forEachActive(String task, Runnable work) {
        for (String id : activeIds()) {
            try (var club = TenantContext.enter(id)) {
                work.run();
            } catch (RuntimeException e) {
                log.error("{} failed for the club {}", task, id, e);
            }
        }
    }
}
