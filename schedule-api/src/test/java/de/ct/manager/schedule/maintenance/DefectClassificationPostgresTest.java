package de.ct.manager.schedule.maintenance;

import org.junit.jupiter.api.Tag;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.util.PostgresApplication;

/** {@link DefectClassificationIntegrationTest} on PostgreSQL, which refuses names H2 accepts (e.g. with the character 0). */
@Tag("postgres")
class DefectClassificationPostgresTest extends DefectClassificationIntegrationTest {

    private static final PostgreSQLContainer POSTGRES = PostgresApplication.start();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresApplication.register(registry, POSTGRES);
    }
}
