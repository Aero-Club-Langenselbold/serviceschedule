package de.ct.manager.schedule.event;

import org.junit.jupiter.api.Tag;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.util.PostgresApplication;

/** {@link EventTaskIntegrationTest} on PostgreSQL: the check constraints tell apart the tasks of both sides. */
@Tag("postgres")
class EventTaskPostgresTest extends EventTaskIntegrationTest {

    private static final PostgreSQLContainer POSTGRES = PostgresApplication.start();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresApplication.register(registry, POSTGRES);
    }

}
