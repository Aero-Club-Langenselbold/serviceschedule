package de.ct.manager.schedule.plan;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import tools.jackson.databind.JsonNode;

/** Schedule administrators close a generated plan, nothing changes it afterwards. */
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE) // keeps the users of the base class
class PlanClosingIntegrationTest extends AbstractIntegrationTest {

    /** Entries on 1, 2 and 3 January 2020. */
    private static final String PLAN = "6000";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        HttpHeaders headers = createHeadersWithToken(role);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(createURLWithPort(path.startsWith("/") ? path.substring(1) : "plan/" + path), method, new HttpEntity<>(body, headers), String.class);
    }

    private HttpStatus statusOf(HttpMethod method, String path, Object body) {
        return HttpStatus.valueOf(call(method, path, UserRole.ROLE_ADMIN, body).getStatusCode().value());
    }

    private void publish() {
        jdbcTemplate.update("UPDATE plan SET published = TRUE WHERE id = ?", PLAN);
    }

    private JsonNode plan() {
        return objectMapper.readTree(call(HttpMethod.GET, "fetch/" + PLAN, UserRole.ROLE_ADMIN, null).getBody());
    }

    /** Every value of the plan by its path, entries and service dates by their id: they are sets, so their order may differ between two answers. */
    private Map<String, JsonNode> planContent() {
        Map<String, JsonNode> content = new TreeMap<>();
        plan().properties().forEach(field -> {
            if (field.getValue().isArray()) {
                content.put(field.getKey() + ".size", objectMapper.valueToTree(field.getValue().size()));
                field.getValue().forEach(item -> content.put(field.getKey() + "." + item.get("id").asString(), item));
            } else {
                content.put(field.getKey(), field.getValue());
            }
        });
        return content;
    }

    private Map<String, Object> planBody(String name) {
        return Map.of("id", PLAN, "version", 0, "name", name, "dateFrom", "2020-01-01", "dateUntil", "2020-07-01", "published", true, "closed", true);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testOnlyScheduleAdministratorsCloseAndOnlyAGeneratedPlan() {
        Assertions.assertThat(plan().get("closed").asBoolean()).isFalse();
        Assertions.assertThat(call(HttpMethod.POST, "close/" + PLAN, UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(statusOf(HttpMethod.POST, "close/unknown", null)).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(statusOf(HttpMethod.POST, "close/" + PLAN, null)).as("without assignment").isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(plan().get("closed").asBoolean()).isFalse();

        publish();
        Assertions.assertThat(statusOf(HttpMethod.POST, "close/" + PLAN, null)).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(plan().get("closed").asBoolean()).isTrue();
        Assertions.assertThat(statusOf(HttpMethod.POST, "close/" + PLAN, null)).as("once more").isEqualTo(HttpStatus.OK);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testNothingChangesAClosedPlan() {
        publish();
        jdbcTemplate.update("INSERT INTO service_date (id, version, date, start_time, end_time, mandatory_assignees, service_id, plan_id) "
                + "VALUES ('date-closed', 0, '2020-01-05', '10:00', '18:00', 1, '5114', ?)", PLAN);
        jdbcTemplate.update("INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('min', 0, 'min_participation_count', '1')");
        call(HttpMethod.PUT, PLAN + "/day-comments/2020-01-02", UserRole.ROLE_ADMIN, Map.of("comment", "Kept"));
        Assertions.assertThat(statusOf(HttpMethod.POST, "close/" + PLAN, null)).isEqualTo(HttpStatus.OK);
        Map<String, JsonNode> before = planContent();

        Map<String, Object> entry = Map.of("startTime", "2020-01-01T10:00:00", "endTime", "2020-01-01T12:00:00", "service", Map.of("id", "5111"), "participant", Map.of("id", "4712"));
        Map<String, Object> answer = Map.of("date", "2020-01-05", "participant", Map.of("id", "4711"));
        Assertions.assertThat(statusOf(HttpMethod.POST, "generate/" + PLAN, null)).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(statusOf(HttpMethod.POST, "save", planBody("Renamed"))).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(statusOf(HttpMethod.POST, "updatePlanEntry/" + PLAN, List.of(entry))).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(statusOf(HttpMethod.POST, "serviceDates/save/" + PLAN, List.of())).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(statusOf(HttpMethod.DELETE, "serviceDates/delete/date-closed", null)).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(statusOf(HttpMethod.PUT, PLAN + "/day-comments/2020-01-02", Map.of("comment", "Changed"))).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(statusOf(HttpMethod.POST, "participantAvailability/save/" + PLAN, List.of(answer))).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(statusOf(HttpMethod.DELETE, "delete/" + PLAN, null)).isEqualTo(HttpStatus.CONFLICT);
        // its service dates would go with the service
        Assertions.assertThat(statusOf(HttpMethod.DELETE, "/service/delete/5114", null)).isEqualTo(HttpStatus.CONFLICT);

        Assertions.assertThat(planContent()).isEqualTo(before);
        Assertions.assertThat(call(HttpMethod.GET, PLAN + "/day-comments", UserRole.ROLE_USER, null).getBody()).contains("Kept").doesNotContain("Changed");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM date_participant_availability WHERE plan_id = ?", Integer.class, PLAN)).isZero();
        // everybody still reads it
        Assertions.assertThat(call(HttpMethod.GET, "download/pdf/" + PLAN, UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    /** Only the endpoint closes a plan, which is for good. */
    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testSavingAPlanDoesNotCloseIt() {
        Assertions.assertThat(statusOf(HttpMethod.POST, "save", planBody("Renamed"))).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(plan().get("name").asString()).isEqualTo("Renamed");
        Assertions.assertThat(plan().get("closed").asBoolean()).isFalse();
    }
}
