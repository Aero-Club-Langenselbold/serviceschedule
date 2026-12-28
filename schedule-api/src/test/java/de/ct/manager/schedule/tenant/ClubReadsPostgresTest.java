package de.ct.manager.schedule.tenant;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.PostgresApplication;

/** {@link ClubReadsIntegrationTest} as in production, so every GET endpoint also answers on PostgreSQL. Runs with -Ppostgres. */
@Tag("postgres")
class ClubReadsPostgresTest extends ClubReadsIntegrationTest {

    private static final PostgreSQLContainer POSTGRES = PostgresApplication.start();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresApplication.register(registry, POSTGRES);
        // fewer connections than requests at once, so each one is used by both clubs
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
    }

    private static void asOwner(List<String> statements) {
        try (Connection connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("SET session_replication_role = replica"); // in any order
            for (String sql : statements) {
                statement.execute(sql);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The fixture brings its own ropes, incident types and settings instead of the ones of the migrations. */
    @Override
    protected List<String> tables() {
        asOwner(List.of("DELETE FROM winch_incident_question", "DELETE FROM winch_incident_type", "DELETE FROM winch_rope",
                "DELETE FROM common_settings WHERE setting_key IN ('min_participation_count', 'alarm_password')"));
        return jdbcTemplate.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                + "AND table_name <> 'flyway_schema_history' ORDER BY table_name", String.class);
    }

    @AfterEach
    @Override
    void cleanUp() {
        List<String> statements = new ArrayList<>(emptyBefore.stream().map(table -> "DELETE FROM " + table).toList());
        jdbcTemplate.queryForList("SELECT table_name FROM information_schema.columns WHERE table_schema = 'public' AND column_name = 'tenant_id'", String.class)
                .forEach(table -> statements.add("DELETE FROM " + table + " WHERE tenant_id = '" + OTHER + "'"));
        statements.add("DELETE FROM tenant WHERE id = '" + OTHER + "'");
        statements.add("DELETE FROM tenant_membership_role WHERE membership_id = 'a-member'");
        statements.add("DELETE FROM tenant_membership WHERE id IN ('a-member', 'a-pilot')");
        statements.add("DELETE FROM auth_user WHERE id IN ('a-user', 'b-user', 'a-pilot', 'b-pilot')");
        statements.add("DELETE FROM common_settings WHERE id LIKE 'a-%'");
        asOwner(statements);
    }

    /** Both clubs at once over the same few connections: neither ever gets an answer of the other one. */
    @Test
    void testRequestsOfSeveralClubsAtOnceStayApart() throws Exception {
        everythingInTheOtherClub();
        HttpHeaders here = createHeadersWithToken(UserRole.ROLE_ADMIN);
        HttpHeaders there;
        try (var club = TenantContext.enter(OTHER)) {
            there = createHeadersWithToken(UserRole.ROLE_ADMIN);
        }
        List<Callable<Void>> requests = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            boolean own = i % 2 == 0;
            String path = i % 4 < 2 ? "participant/list" : "plan/fetch/" + (own ? "a-plan" : "b-plan");
            requests.add(() -> {
                ResponseEntity<String> response = restTemplate.exchange(createURLWithPort(path), HttpMethod.GET, new HttpEntity<>(own ? here : there), String.class);
                Assertions.assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(200);
                Assertions.assertThat(response.getBody()).contains(own ? "Person-a" : "Person-b").doesNotContain(own ? "Person-b" : "Person-a");
                return null;
            });
        }
        try (ExecutorService executor = Executors.newFixedThreadPool(16)) {
            for (Future<Void> result : executor.invokeAll(requests)) {
                result.get();
            }
        }
    }
}
