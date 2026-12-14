package de.ct.manager.schedule.tenant;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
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

    /** Also the disabled clubs and the ones about to be deleted. */
    public List<String> allIds() {
        return jdbcTemplate.queryForList("SELECT id FROM tenant ORDER BY slug", String.class);
    }

    public List<String> activeIds() {
        return jdbcTemplate.queryForList(ACTIVE + " ORDER BY slug", String.class);
    }

    /** The active clubs that use the module. */
    public List<String> activeIdsWithModule(ClubModule module) {
        return jdbcTemplate.queryForList(ACTIVE + " AND id IN (SELECT tenant_id FROM tenant_module WHERE module = ?) ORDER BY slug", String.class, module.name());
    }

    /**
     * A club as it presents itself to everybody; {@code logo} and {@code favicon}: whether it has its own ({@link #picture}),
     * {@code brandingVersion} counts the changes of the branding.
     */
    public record Tenant(String id, String slug, String name, String shortName, String primaryColor, boolean logo, boolean favicon, int brandingVersion) {
    }

    private static final String TENANT = "SELECT t.id, t.slug, t.name, t.short_name, b.primary_color, b.logo_content_type, b.favicon_content_type, b.version "
            + "FROM tenant t LEFT JOIN tenant_branding b ON b.tenant_id = t.id WHERE ";
    private static final RowMapper<Tenant> TO_TENANT = (row, number) -> new Tenant(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
            row.getString(5), row.getString(6) != null, row.getString(7) != null, row.getInt(8));

    public Optional<Tenant> find(String id) {
        return jdbcTemplate.query(TENANT + "t.id = ?", TO_TENANT, id).stream().findFirst();
    }

    public Optional<Tenant> findActiveBySlug(String slug) {
        return jdbcTemplate.query(TENANT + "t.status = 'ACTIVE' AND t.slug = ?", TO_TENANT, slug).stream().findFirst();
    }

    /** The active clubs by name. */
    public List<Tenant> active() {
        return jdbcTemplate.query(TENANT + "t.status = 'ACTIVE' ORDER BY t.name", TO_TENANT);
    }

    /** Check constraint of {@code tenant}. */
    public enum Status {
        ACTIVE, DISABLED, DELETION_PENDING
    }

    /** {@code deletionDueAt}: only with {@link Status#DELETION_PENDING}. */
    public record ManagedTenant(Tenant tenant, Status status, Instant deletionDueAt) {
    }

    /** Every club by name, also the ones that are not active: for the platform. */
    public List<ManagedTenant> all() {
        Map<String, Status> status = new HashMap<>();
        Map<String, Instant> due = new HashMap<>();
        jdbcTemplate.query("SELECT id, status, deletion_due_at FROM tenant", row -> {
            status.put(row.getString(1), Status.valueOf(row.getString(2)));
            OffsetDateTime dueAt = row.getObject(3, OffsetDateTime.class);
            due.put(row.getString(1), dueAt == null ? null : dueAt.toInstant());
        });
        return jdbcTemplate.query(TENANT + "1 = 1 ORDER BY t.name", TO_TENANT).stream().filter(tenant -> status.containsKey(tenant.id()))
                .map(tenant -> new ManagedTenant(tenant, status.get(tenant.id()), due.get(tenant.id()))).toList();
    }

    public boolean isSlugTaken(String slug) {
        return !jdbcTemplate.queryForList("SELECT id FROM tenant WHERE slug = ?", String.class, slug).isEmpty();
    }

    /** Only the club itself with the delivered branding; what it starts with: {@code PlatformClubService}. */
    public void create(String id, String slug, String name, String shortName) {
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, ?, ?, ?)", id, slug, name, shortName);
        requireBranding(id);
    }

    public void rename(String id, String name, String shortName) {
        jdbcTemplate.update("UPDATE tenant SET name = ?, short_name = ?, version = version + 1 WHERE id = ?", name, shortName, id);
    }

    public void setStatus(String id, Status status) {
        jdbcTemplate.update("UPDATE tenant SET status = ?, version = version + 1 WHERE id = ?", status.name(), id);
    }

    /** Only for a disabled club, {@code false} otherwise; {@link #setStatus} never touches the deletion. */
    public boolean planDeletion(String id, Instant dueAt) {
        return jdbcTemplate.update("UPDATE tenant SET status = 'DELETION_PENDING', deletion_due_at = ?, version = version + 1 WHERE id = ? AND status = 'DISABLED'",
                atUtc(dueAt), id) > 0;
    }

    /** The club is disabled again as before; {@code false} if it was not about to be deleted (any more). */
    public boolean cancelDeletion(String id) {
        return jdbcTemplate.update("UPDATE tenant SET status = 'DISABLED', deletion_due_at = NULL, version = version + 1 WHERE id = ? AND status = 'DELETION_PENDING'", id) > 0;
    }

    public List<String> dueForDeletion(Instant now) {
        return jdbcTemplate.queryForList("SELECT id FROM tenant WHERE status = 'DELETION_PENDING' AND deletion_due_at <= ? ORDER BY slug", String.class, atUtc(now));
    }

    /** Everything of the club goes with it ({@code ON DELETE CASCADE}); {@code false} if it is not due, e.g. cancelled meanwhile. */
    public boolean delete(String id, Instant now) {
        return jdbcTemplate.update("DELETE FROM tenant WHERE id = ? AND status = 'DELETION_PENDING' AND deletion_due_at <= ?", id, atUtc(now)) > 0;
    }

    private static OffsetDateTime atUtc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** Whether several clubs share the installation: then one club no longer vouches for an account everywhere. */
    public boolean isShared() {
        return activeIds().size() > 1;
    }

    public boolean isNameTaken(String name, String exceptId) {
        return !jdbcTemplate.queryForList("SELECT id FROM tenant WHERE LOWER(name) = LOWER(?) AND id <> ?", String.class, name, exceptId).isEmpty();
    }

    public void saveProfile(String id, String name, String shortName, String primaryColor) {
        rename(id, name, shortName);
        requireBranding(id);
        jdbcTemplate.update("UPDATE tenant_branding SET primary_color = ?, version = version + 1 WHERE tenant_id = ?", primaryColor, id);
    }

    /** {@code content} {@code null}: back to the delivered picture. */
    public void savePicture(String id, PictureKind kind, byte[] content, String contentType) {
        requireBranding(id);
        jdbcTemplate.update("UPDATE tenant_branding SET " + kind.column + " = ?, " + kind.column + "_content_type = ?, version = version + 1 WHERE tenant_id = ?",
                content, contentType, id);
    }

    private void requireBranding(String id) {
        jdbcTemplate.update("INSERT INTO tenant_branding (tenant_id) SELECT id FROM tenant WHERE id = ? AND NOT EXISTS (SELECT 1 FROM tenant_branding WHERE tenant_id = ?)", id, id);
    }

    public enum PictureKind {
        LOGO("logo"), FAVICON("favicon");

        private final String column;

        PictureKind(String column) {
            this.column = column;
        }
    }

    public record Picture(byte[] content, String contentType) {
    }

    /** A picture of the club's own, empty while it uses the delivered one. */
    public Optional<Picture> picture(String id, PictureKind kind) {
        return jdbcTemplate.query("SELECT " + kind.column + ", " + kind.column + "_content_type FROM tenant_branding WHERE tenant_id = ? AND " + kind.column + " IS NOT NULL",
                (row, number) -> new Picture(row.getBytes(1), row.getString(2)), id).stream().findFirst();
    }

    /** The modules the club uses, none for an unknown one. */
    public Set<ClubModule> modules(String id) {
        Set<ClubModule> modules = EnumSet.noneOf(ClubModule.class);
        jdbcTemplate.queryForList("SELECT module FROM tenant_module WHERE tenant_id = ?", String.class, id).forEach(module -> modules.add(ClubModule.valueOf(module)));
        return modules;
    }

    /** Only stores them; what follows from it: {@code ModuleService}. */
    public void setModules(String id, Set<ClubModule> modules) {
        jdbcTemplate.update("DELETE FROM tenant_module WHERE tenant_id = ?", id);
        modules.forEach(module -> jdbcTemplate.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, ?)", id, module.name()));
    }

    /**
     * The club of somebody who signs in without naming one: the only one there is. With several, nobody is guessed into
     * one.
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
