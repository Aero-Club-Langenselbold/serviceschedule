package de.ct.manager.schedule.maintenance;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.jdbc.Sql;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The order of tasks: nobody works on a task before the ones it waits for are done. */
@SuppressWarnings("null") // null warnings in assertions are false-positives
@Sql(statements = {
    "DELETE FROM maintenance_logbook_performer", "DELETE FROM maintenance_logbook_entry",
    "DELETE FROM maintenance_task_prerequisite", "DELETE FROM maintenance_task_history", "DELETE FROM maintenance_task_checklist_item",
    "DELETE FROM maintenance_task", "DELETE FROM maintenance_template_prerequisite", "DELETE FROM maintenance_template_checklist_item",
    "DELETE FROM maintenance_template_aircraft_type", "DELETE FROM maintenance_template", "DELETE FROM maintenance_aircraft"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MaintenanceTaskPrerequisiteIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("maintenance/" + path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode json(ResponseEntity<String> response, HttpStatus expected) throws Exception {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(expected);
        return objectMapper.readTree(response.getBody());
    }

    private String aircraft(String registration) throws Exception {
        return json(call(HttpMethod.POST, "aircraft", ADMIN, Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", registration)), HttpStatus.CREATED)
                .get("id").asText();
    }

    /** prerequisites null = not sent. */
    private Map<String, Object> body(String title, List<String> prerequisites) {
        Map<String, Object> body = new HashMap<>(Map.of("title", title, "level", "BEGINNER", "checklist", List.of("a", "b")));
        body.put("prerequisiteIds", prerequisites);
        return body;
    }

    private String task(String aircraft, String title, String... prerequisites) throws Exception {
        return json(call(HttpMethod.POST, "aircraft/" + aircraft + "/tasks", ADMIN, body(title, List.of(prerequisites))), HttpStatus.CREATED).get("id").asText();
    }

    private void move(String task, String status, HttpStatus expected) {
        Assertions.assertThat(call(HttpMethod.PUT, "tasks/" + task + "/status", USER, Map.of("status", status)).getStatusCode()).isEqualTo(expected);
    }

    private JsonNode read(String task) throws Exception {
        return json(call(HttpMethod.GET, "tasks/" + task, USER, null), HttpStatus.OK);
    }

    private ResponseEntity<String> tick(String task, int step, boolean done) throws Exception {
        return call(HttpMethod.PUT, "tasks/" + task + "/checklist/" + read(task).get("checklist").get(step).get("id").asText(), USER, Map.of("done", done));
    }

    private List<String> prerequisites(JsonNode task) {
        return task.get("prerequisites").valueStream().map(other -> other.get("title").asText()).toList();
    }

    @Test
    void testATaskWaitsUntilEveryPrerequisiteIsDone() throws Exception {
        String aircraft = aircraft("D-1234");
        String remove = task(aircraft, "Sitzwanne ausbauen");
        String clean = task(aircraft, "Boden reinigen");
        String install = task(aircraft, "Sitzwanne einbauen", remove, clean);

        // whichever way it is tried, also by administrators, and nothing changes
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + install + "/start", USER, null).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + install + "/start", ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        move(install, "IN_PROGRESS", HttpStatus.CONFLICT);
        move(install, "DONE", HttpStatus.CONFLICT);
        Assertions.assertThat(tick(install, 0, true).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        JsonNode blocked = read(install);
        Assertions.assertThat(blocked.get("status").asText()).isEqualTo("OPEN");
        Assertions.assertThat(blocked.get("checklist").get(0).get("done").asBoolean()).isFalse();
        Assertions.assertThat(blocked.get("history").size()).isEqualTo(1);

        // in progress is not done, and one of two is not enough
        move(remove, "IN_PROGRESS", HttpStatus.OK);
        move(install, "IN_PROGRESS", HttpStatus.CONFLICT);
        move(remove, "DONE", HttpStatus.OK);
        move(install, "IN_PROGRESS", HttpStatus.CONFLICT);

        for (JsonNode card : json(call(HttpMethod.GET, "aircraft/" + aircraft + "/tasks", USER, null), HttpStatus.OK)) {
            Assertions.assertThat(prerequisites(card)).isEqualTo(card.get("id").asText().equals(install) ? List.of("Boden reinigen", "Sitzwanne ausbauen") : List.of());
        }

        // done is enough, it need not be signed off
        move(clean, "DONE", HttpStatus.OK);
        move(install, "DONE", HttpStatus.OK);
    }

    @Test
    void testReopeningAPrerequisiteHoldsTheTasksAfterIt() throws Exception {
        String aircraft = aircraft("D-1234");
        String remove = task(aircraft, "Sitzwanne ausbauen");
        String install = task(aircraft, "Sitzwanne einbauen", remove);
        move(remove, "DONE", HttpStatus.OK);
        Assertions.assertThat(tick(install, 0, true).getStatusCode()).isEqualTo(HttpStatus.OK);

        move(remove, "IN_PROGRESS", HttpStatus.OK);
        Assertions.assertThat(tick(install, 1, true).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + install + "/finish", USER, null).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        // back is always possible
        Assertions.assertThat(tick(install, 0, false).getStatusCode()).isEqualTo(HttpStatus.OK);
        move(install, "OPEN", HttpStatus.OK);

        move(remove, "DONE", HttpStatus.OK);
        move(install, "DONE", HttpStatus.OK);
        move(remove, "OPEN", HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + install + "/sign", ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        move(remove, "DONE", HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + install + "/sign", ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void testOnlyMaintenanceAdministratorsSetTheOrder() throws Exception {
        String aircraft = aircraft("D-1234");
        String first = task(aircraft, "A");
        String second = task(aircraft, "B", first);

        Assertions.assertThat(call(HttpMethod.PUT, "tasks/" + second, USER, body("B", List.of())).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        // not sent: kept
        Assertions.assertThat(prerequisites(json(call(HttpMethod.PUT, "tasks/" + second, ADMIN, body("B", null)), HttpStatus.OK))).containsExactly("A");
        // the same one again, then another one instead, then none
        String third = task(aircraft, "C");
        Assertions.assertThat(prerequisites(json(call(HttpMethod.PUT, "tasks/" + second, ADMIN, body("B", List.of(first))), HttpStatus.OK))).containsExactly("A");
        Assertions.assertThat(prerequisites(json(call(HttpMethod.PUT, "tasks/" + second, ADMIN, body("B", List.of(third))), HttpStatus.OK))).containsExactly("C");
        Assertions.assertThat(prerequisites(json(call(HttpMethod.PUT, "tasks/" + second, ADMIN, body("B", List.of())), HttpStatus.OK))).isEmpty();
        move(second, "IN_PROGRESS", HttpStatus.OK);
    }

    @Test
    void testAnOrderNobodyCouldWorkOffIsRefused() throws Exception {
        String aircraft = aircraft("D-1234");
        String first = task(aircraft, "A");
        String second = task(aircraft, "B", first);
        String third = task(aircraft, "C", second);
        String elsewhere = task(aircraft("D-5678"), "D");

        for (String wrong : List.of(first, second, third, elsewhere, "unknown")) {
            Assertions.assertThat(call(HttpMethod.PUT, "tasks/" + first, ADMIN, body("Geändert", List.of(wrong))).getStatusCode()).as(wrong).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        Assertions.assertThat(read(first).get("title").asText()).isEqualTo("A");
        Assertions.assertThat(call(HttpMethod.POST, "aircraft/" + aircraft + "/tasks", ADMIN, body("E", List.of(elsewhere))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(json(call(HttpMethod.GET, "aircraft/" + aircraft + "/tasks", USER, null), HttpStatus.OK).size()).isEqualTo(3);
        // over two ways to the same task is no circle
        Assertions.assertThat(prerequisites(json(call(HttpMethod.PUT, "tasks/" + third, ADMIN, body("C", List.of(first, second))), HttpStatus.OK))).containsExactly("A", "B");
    }

    @Test
    void testCopiesWaitTooAndDeletedTasksHoldNobody() throws Exception {
        String aircraft = aircraft("D-1234");
        String remove = task(aircraft, "Sitzwanne ausbauen");
        String install = task(aircraft, "Sitzwanne einbauen", remove);
        JsonNode copy = json(call(HttpMethod.POST, "tasks/" + install + "/duplicate", ADMIN, Map.of("name", "Kopie")), HttpStatus.CREATED);
        Assertions.assertThat(prerequisites(copy)).containsExactly("Sitzwanne ausbauen");

        Assertions.assertThat(call(HttpMethod.DELETE, "tasks/" + remove, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(prerequisites(read(install))).isEmpty();
        move(install, "DONE", HttpStatus.OK);
        task(aircraft, "Danach", install);
        // the aircraft takes its tasks and their order along
        Assertions.assertThat(call(HttpMethod.DELETE, "aircraft/" + aircraft, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    private Map<String, Object> templateBody(String title, List<String> prerequisites) {
        Map<String, Object> body = body(title, prerequisites);
        body.put("category", "AIRCRAFT");
        return body;
    }

    private String template(String title, String... prerequisites) throws Exception {
        return json(call(HttpMethod.POST, "templates", ADMIN, templateBody(title, List.of(prerequisites))), HttpStatus.CREATED).get("id").asText();
    }

    /** Creates tasks from the templates and answers the prerequisites of every task on the board by its title. */
    private Map<String, List<String>> importTemplates(String aircraft, String... templates) throws Exception {
        json(call(HttpMethod.POST, "aircraft/" + aircraft + "/import-templates", ADMIN, Map.of("templateIds", List.of(templates))), HttpStatus.OK);
        Map<String, List<String>> board = new HashMap<>();
        for (JsonNode card : json(call(HttpMethod.GET, "aircraft/" + aircraft + "/tasks", USER, null), HttpStatus.OK)) {
            board.put(card.get("title").asText(), prerequisites(card));
        }
        return board;
    }

    private String taskId(String aircraft, String title) throws Exception {
        for (JsonNode card : json(call(HttpMethod.GET, "aircraft/" + aircraft + "/tasks", USER, null), HttpStatus.OK)) {
            if (card.get("title").asText().equals(title)) {
                return card.get("id").asText();
            }
        }
        throw new AssertionError(title + " missing");
    }

    @Test
    void testTemplatesKeepTheirOrder() throws Exception {
        String first = template("A");
        String second = template("B", first);
        String third = template("C", second);

        for (String wrong : List.of(first, third, "unknown")) {
            Assertions.assertThat(call(HttpMethod.PUT, "templates/" + first, ADMIN, templateBody("Neu", List.of(wrong))).getStatusCode()).as(wrong).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        // not sent: kept
        Assertions.assertThat(prerequisites(json(call(HttpMethod.PUT, "templates/" + third, ADMIN, templateBody("C", null)), HttpStatus.OK))).containsExactly("B");
        Assertions.assertThat(prerequisites(json(call(HttpMethod.PUT, "templates/" + third, ADMIN, templateBody("C", List.of(first, second))), HttpStatus.OK))).containsExactly("A", "B");
        Assertions.assertThat(call(HttpMethod.DELETE, "templates/" + second, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        JsonNode templates = json(call(HttpMethod.GET, "templates", ADMIN, null), HttpStatus.OK);
        Assertions.assertThat(templates.get(0).get("title").asText()).isEqualTo("A");
        Assertions.assertThat(prerequisites(templates.get(0))).isEmpty();
        Assertions.assertThat(prerequisites(templates.get(1))).containsExactly("A");
    }

    @Test
    void testTasksTakeOverTheOrderOfTheirTemplates() throws Exception {
        String remove = template("Ausbauen");
        String paint = template("Lackieren", remove);
        String install = template("Einbauen", paint);

        String all = aircraft("D-1111");
        Assertions.assertThat(importTemplates(all, install, paint, remove))
                .isEqualTo(Map.of("Ausbauen", List.of(), "Lackieren", List.of("Ausbauen"), "Einbauen", List.of("Lackieren")));
        move(taskId(all, "Einbauen"), "IN_PROGRESS", HttpStatus.CONFLICT);

        // the step between is not on the board: the order holds without it, and with it once it comes
        String some = aircraft("D-2222");
        Assertions.assertThat(importTemplates(some, install, remove)).isEqualTo(Map.of("Ausbauen", List.of(), "Einbauen", List.of("Ausbauen")));
        Assertions.assertThat(importTemplates(some, paint))
                .isEqualTo(Map.of("Ausbauen", List.of(), "Lackieren", List.of("Ausbauen"), "Einbauen", List.of("Ausbauen", "Lackieren")));

        // changing the templates leaves the tasks as they are
        Assertions.assertThat(call(HttpMethod.PUT, "templates/" + install, ADMIN, templateBody("Einbauen", List.of())).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.DELETE, "templates/" + remove, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(prerequisites(read(taskId(all, "Einbauen")))).containsExactly("Lackieren");
        Assertions.assertThat(prerequisites(read(taskId(all, "Lackieren")))).containsExactly("Ausbauen");
    }

    @Test
    void testTemplatesAddedLaterHoldOnlyOpenTasksAndNeverMakeACircle() throws Exception {
        String remove = template("Ausbauen");
        String install = template("Einbauen", remove);

        String started = aircraft("D-1111");
        importTemplates(started, install);
        move(taskId(started, "Einbauen"), "IN_PROGRESS", HttpStatus.OK);
        Assertions.assertThat(importTemplates(started, remove)).isEqualTo(Map.of("Ausbauen", List.of(), "Einbauen", List.of()));

        // Einbauen comes before Prüfen by hand, Ausbauen after Prüfen by template
        String check = template("Prüfen");
        String circle = aircraft("D-2222");
        importTemplates(circle, install, check);
        Assertions.assertThat(call(HttpMethod.PUT, "tasks/" + taskId(circle, "Prüfen"), ADMIN, body("Prüfen", List.of(taskId(circle, "Einbauen")))).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.PUT, "templates/" + remove, ADMIN, templateBody("Ausbauen", List.of(check))).getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, List<String>> board = importTemplates(circle, remove);
        Assertions.assertThat(board.get("Prüfen")).containsExactly("Einbauen");
        // one of the two orders of the template is left out
        Assertions.assertThat(board.get("Ausbauen").size() + board.get("Einbauen").size()).isEqualTo(1);
    }
}
