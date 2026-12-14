package de.ct.manager.schedule.platform;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * The log of the platform ({@code platform_audit_log}): what super administrators did, append only. Written in the
 * transaction of the action. Plain JDBC, like {@link de.ct.manager.schedule.tenant.Tenants}.
 */
@Service
public class PlatformAudit {

    /** Translated by the user interface ({@code platform.log.actions.*}); check constraint in the migration. */
    public enum Action {
        CLUB_CREATED, CLUB_RENAMED, CLUB_DISABLED, CLUB_ENABLED, ADMIN_INVITED, SUPER_ADMIN_GRANTED, SUPER_ADMIN_REVOKED
    }

    public record Entry(String id, Instant createdAt, Action action, String actor, String clubName, String details) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock = Clock.systemUTC();

    public PlatformAudit(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@code tenantId} {@code null}: not about a club. */
    public void record(Action action, String actor, String tenantId, String details) {
        jdbcTemplate.update("INSERT INTO platform_audit_log (id, created_at, action, actor_user_id, actor_name, tenant_id, tenant_name, details) "
                + "VALUES (?, ?, ?, (SELECT id FROM auth_user WHERE username = ?), ?, ?, (SELECT name FROM tenant WHERE id = ?), ?)",
                UUID.randomUUID().toString(), OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC), action.name(), actor, actor, tenantId, tenantId, details);
    }

    /** Latest first. */
    public Page<Entry> entries(Pageable page) {
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM platform_audit_log", Long.class);
        List<Entry> entries = jdbcTemplate.query("SELECT id, created_at, action, actor_name, tenant_name, details FROM platform_audit_log "
                + "ORDER BY created_at DESC, id LIMIT ? OFFSET ?",
                (row, number) -> new Entry(row.getString(1), row.getObject(2, OffsetDateTime.class).toInstant(), Action.valueOf(row.getString(3)), row.getString(4),
                        row.getString(5), row.getString(6)),
                page.getPageSize(), page.getOffset());
        return new PageImpl<>(entries, page, total == null ? 0 : total);
    }
}
