package de.ct.manager.schedule.migration;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.flywaydb.core.api.MigrationVersion;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Migrations and their rollback scripts after the reference point of the tenancy work (docs/mandantenfaehigkeit-plan.md,
 * "Rollback während der Umsetzung"): every migration newer than {@link #REFERENCE} needs
 * {@code db/rollback/U<version>__<name>.sql}.
 */
final class RollbackScripts {

    /** The last migration before the first one of the tenancy work (git tag pre-tenancy). */
    static final MigrationVersion REFERENCE = MigrationVersion.fromVersion("3.43");

    private static final Pattern FILE = Pattern.compile("([VU])([0-9.]+)__(.+)\\.sql");

    record Script(MigrationVersion version, String name, Resource resource) {
    }

    private RollbackScripts() {
    }

    static List<Script> migrationsAfterReference() throws IOException {
        List<Script> migrations = new ArrayList<>(scripts("classpath:db/migration/V*.sql", "V"));
        migrations.addAll(scripts("classpath:db/vendor/postgresql/V*.sql", "V"));
        migrations.sort(Comparator.comparing(Script::version));
        return migrations;
    }

    static List<Script> rollbacks() throws IOException {
        return scripts("classpath:db/rollback/U*.sql", "U");
    }

    private static List<Script> scripts(String pattern, String prefix) throws IOException {
        List<Script> scripts = new ArrayList<>();
        for (Resource resource : new PathMatchingResourcePatternResolver().getResources(pattern)) {
            Matcher matcher = FILE.matcher(resource.getFilename());
            if (matcher.matches() && matcher.group(1).equals(prefix)) {
                MigrationVersion version = MigrationVersion.fromVersion(matcher.group(2));
                if (version.isNewerThan(REFERENCE)) {
                    scripts.add(new Script(version, matcher.group(3), resource));
                }
            }
        }
        scripts.sort(Comparator.comparing(Script::version));
        return scripts;
    }
}
