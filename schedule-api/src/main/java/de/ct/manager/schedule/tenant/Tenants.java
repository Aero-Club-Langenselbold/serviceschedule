package de.ct.manager.schedule.tenant;

import java.util.EnumSet;
import java.util.List;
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

    public List<String> activeIds() {
        return jdbcTemplate.queryForList(ACTIVE + " ORDER BY slug", String.class);
    }

    /** The active clubs that use the module. */
    public List<String> activeIdsWithModule(ClubModule module) {
        return jdbcTemplate.queryForList(ACTIVE + " AND id IN (SELECT tenant_id FROM tenant_module WHERE module = ?) ORDER BY slug", String.class, module.name());
    }

    /** A club as it presents itself to everybody; {@code logo} and {@code favicon}: whether it has its own ({@link #picture}). */
    public record Tenant(String id, String slug, String name, String shortName, String primaryColor, boolean logo, boolean favicon) {
    }

    private static final String TENANT = "SELECT t.id, t.slug, t.name, t.short_name, b.primary_color, b.logo_content_type, b.favicon_content_type "
            + "FROM tenant t LEFT JOIN tenant_branding b ON b.tenant_id = t.id WHERE ";
    private static final RowMapper<Tenant> TO_TENANT = (row, number) -> new Tenant(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
            row.getString(5), row.getString(6) != null, row.getString(7) != null);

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

    /** Whether several clubs share the installation: then one club no longer vouches for an account everywhere. */
    public boolean isShared() {
        return activeIds().size() > 1;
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
