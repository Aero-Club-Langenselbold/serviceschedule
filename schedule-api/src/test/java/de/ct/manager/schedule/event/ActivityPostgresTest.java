package de.ct.manager.schedule.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.util.PostgresApplication;

/** {@link ActivityIntegrationTest} on PostgreSQL, with two members taking the last place at the same moment. */
@Tag("postgres")
class ActivityPostgresTest extends ActivityIntegrationTest {

    private static final PostgreSQLContainer POSTGRES = PostgresApplication.start();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresApplication.register(registry, POSTGRES);
    }

    @Test
    void testTheLastPlaceIsGivenOnce() throws Exception {
        for (int round = 0; round < 10; round++) {
            String path = "events/" + activity("maxParticipants", 1) + "/registrations/me";
            List<Callable<HttpStatus>> calls = new ArrayList<>();
            for (String name : List.of("anna", "ben", "carl")) {
                // with the club of this thread
                HttpHeaders headers = as(name);
                calls.add(() -> HttpStatus.valueOf(call(HttpMethod.PUT, path, headers, Map.of("status", "ACCEPTED")).getStatusCode().value()));
            }
            List<HttpStatus> answers = new ArrayList<>();
            try (var executor = Executors.newFixedThreadPool(calls.size())) {
                for (Future<HttpStatus> answer : executor.invokeAll(calls)) {
                    answers.add(answer.get());
                }
            }
            Assertions.assertThat(answers).containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT, HttpStatus.CONFLICT);
        }
    }
}
