package de.ct.manager.schedule.util;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the application of a test on PostgreSQL as in production: migrated schema, own role, row level security. */
public final class PostgresApplication {

    /** A password that has to be quoted. */
    public static final String PASSWORD = "it's \\ a %L password";

    private PostgresApplication() {
    }

    /** Started by hand: the context of the test needs it earlier and longer than {@code @Container} offers. */
    public static PostgreSQLContainer start() {
        PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
        postgres.start();
        Runtime.getRuntime().addShutdownHook(new Thread(postgres::stop));
        return postgres;
    }

    public static void register(DynamicPropertyRegistry registry, PostgreSQLContainer postgres) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.datasource.username", () -> "schedule_app");
        registry.add("spring.datasource.password", () -> PASSWORD);
        registry.add("spring.flyway.url", postgres::getJdbcUrl);
        registry.add("spring.flyway.user", postgres::getUsername);
        registry.add("spring.flyway.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.jpa.generate-ddl", () -> "false");
    }
}
