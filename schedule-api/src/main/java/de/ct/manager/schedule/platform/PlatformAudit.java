package de.ct.manager.schedule.platform;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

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
        CLUB_CREATED, CLUB_RENAMED, CLUB_DISABLED, CLUB_ENABLED, ADMIN_INVITED, SUPER_ADMIN_GRANTED, SUPER_ADMIN_REVOKED,
        CLUB_ENTERED, CLUB_LEFT, MODULES_CHANGED, CLUB_DELETION_PLANNED, CLUB_DELETION_CANCELLED,
        /** By the job, in the name of whoever planned it. */
        CLUB_DELETED,
        /** A single request while working as a club; {@code details}: the member they worked as. */
        CLUB_REQUEST,
        /** A member lost a right with a module; {@code details}: username and right. */
        RIGHT_REVOKED
    }

    public record Entry(String id, Instant createdAt, Action action, String actor, String clubName, String details, String method, String path) {
    }

    /** They name members, and the platform shows no data of the clubs: only for the club itself. */
    private static final String OF_THE_CLUB_ONLY = "'CLUB_REQUEST', 'RIGHT_REVOKED'";
    private static final int PATH_LENGTH = 500;

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock = Clock.systemUTC();

    public PlatformAudit(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@code tenantId} {@code null}: not about a club. */
    public void record(Action action, String actor, String tenantId, String details) {
        insert(action, actor, tenantId, details, null, null);
    }

    private void insert(Action action, String actor, String tenantId, String details, String method, String path) {
        jdbcTemplate.update("INSERT INTO platform_audit_log (id, created_at, action, actor_user_id, actor_name, tenant_id, tenant_name, details, method, path) "
                + "VALUES (?, ?, ?, (SELECT id FROM auth_user WHERE username = ?), ?, ?, (SELECT name FROM tenant WHERE id = ?), ?, ?, ?)",
                UUID.randomUUID().toString(), OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC), action.name(), actor, actor, tenantId, tenantId, details, method, path);
    }

    /** The path without its query: what somebody searched for is not noted. */
    public void recordRequest(String actor, String tenantId, String method, String path, String details) {
        insert(Action.CLUB_REQUEST, actor, tenantId, details, method, path.substring(0, Math.min(path.length(), PATH_LENGTH)));
    }

    /** Who planned the deletion of the club last. */
    public String plannerOfDeletion(String tenantId) {
        return jdbcTemplate.queryForList("SELECT actor_name FROM platform_audit_log WHERE tenant_id = ? AND action = 'CLUB_DELETION_PLANNED' ORDER BY created_at DESC LIMIT 1",
                String.class, tenantId).stream().findFirst().orElse("-");
    }

    /** The club is deleted: of its entries only those stay that name none of its members. The single exception of append only. */
    public void forgetMembersOf(String tenantId) {
        jdbcTemplate.update("DELETE FROM platform_audit_log WHERE tenant_id = ? AND action IN (" + OF_THE_CLUB_ONLY + ")", tenantId);
        jdbcTemplate.update("UPDATE platform_audit_log SET details = NULL WHERE tenant_id = ? AND action = 'ADMIN_INVITED'", tenantId);
    }

    /** For the platform, latest first. */
    public Page<Entry> entries(Pageable page) {
        return entries(page, "action NOT IN (" + OF_THE_CLUB_ONLY + ")");
    }

    /** What super administrators did with or in the club, latest first; {@code requests}: also every single request. */
    public Page<Entry> entriesOf(String tenantId, boolean requests, Pageable page) {
        return entries(page, "tenant_id = ?" + (requests ? "" : " AND action <> 'CLUB_REQUEST'"), tenantId);
    }

    private Page<Entry> entries(Pageable page, String condition, Object... parameters) {
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM platform_audit_log WHERE " + condition, Long.class, parameters);
        List<Entry> entries = jdbcTemplate.query("SELECT id, created_at, action, actor_name, tenant_name, details, method, path FROM platform_audit_log WHERE " + condition
                + " ORDER BY created_at DESC, id LIMIT ? OFFSET ?",
                (row, number) -> new Entry(row.getString(1), row.getObject(2, OffsetDateTime.class).toInstant(), Action.valueOf(row.getString(3)), row.getString(4),
                        row.getString(5), row.getString(6), row.getString(7), row.getString(8)),
                Stream.concat(Stream.of(parameters), Stream.of(page.getPageSize(), page.getOffset())).toArray());
        return new PageImpl<>(entries, page, total == null ? 0 : total);
    }
}
