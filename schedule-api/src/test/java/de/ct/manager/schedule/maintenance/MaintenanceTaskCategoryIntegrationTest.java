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

/** Categories of tasks (e.g. Rumpf, Tragflächen): kept by maintenance administrators, optional on tasks and templates. */
@SuppressWarnings("null") // null warnings in assertions are false-positives
@Sql(statements = {
    "DELETE FROM maintenance_task_history", "DELETE FROM maintenance_task_checklist_item", "DELETE FROM maintenance_task",
    "DELETE FROM maintenance_template_checklist_item", "DELETE FROM maintenance_template_aircraft_type", "DELETE FROM maintenance_template",
    "DELETE FROM maintenance_task_category", "DELETE FROM maintenance_aircraft"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MaintenanceTaskCategoryIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("maintenance/" + path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    /** Creates the category and answers its id. */
    private String createCategory(String name) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "task-categories", ADMIN, Map.of("name", name));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        for (JsonNode category : json(response)) {
            if (category.get("name").asText().equals(name.strip())) {
                return category.get("id").asText();
            }
        }
        throw new AssertionError("Category " + name + " missing");
    }

    private String createAircraft() throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "aircraft", ADMIN, Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response).get("id").asText();
    }

    private Map<String, Object> task(String title, String categoryId) {
        Map<String, Object> task = new HashMap<>();
        task.put("title", title);
        task.put("level", "BEGINNER");
        task.put("checklist", List.of("a"));
        task.put("taskCategoryId", categoryId);
        return task;
    }

    private Map<String, Object> template(String title, String categoryId) {
        Map<String, Object> template = task(title, categoryId);
        template.put("category", "AIRCRAFT");
        return template;
    }

    private List<String> names(JsonNode categories) {
        return categories.valueStream().map(category -> category.get("name").asText()).toList();
    }

    @Test
    void testMaintenanceAdministratorsKeepTheCategoriesAndEveryMemberReadsThem() throws Exception {
        Assertions.assertThat(call(HttpMethod.POST, "task-categories", USER, Map.of("name", "Rumpf")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        String fuselage = createCategory(" Rumpf ");
        String wings = createCategory("Tragflächen");
        String trailer = createCategory("Anhänger");

        ResponseEntity<String> read = call(HttpMethod.GET, "task-categories", USER, null);
        Assertions.assertThat(read.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(names(json(read))).containsExactly("Rumpf", "Tragflächen", "Anhänger");

        Assertions.assertThat(call(HttpMethod.PUT, "task-categories/" + wings, USER, Map.of("name", "Flügel")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "task-categories/" + wings, USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.PUT, "task-categories/order", USER, Map.of("ids", List.of(trailer, wings, fuselage))).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        JsonNode renamed = json(call(HttpMethod.PUT, "task-categories/" + wings, ADMIN, Map.of("name", "Flügel")));
        Assertions.assertThat(names(renamed)).containsExactly("Rumpf", "Flügel", "Anhänger");

        JsonNode reordered = json(call(HttpMethod.PUT, "task-categories/order", ADMIN, Map.of("ids", List.of(trailer, wings, fuselage))));
        Assertions.assertThat(names(reordered)).containsExactly("Anhänger", "Flügel", "Rumpf");
        Assertions.assertThat(call(HttpMethod.PUT, "task-categories/order", ADMIN, Map.of("ids", List.of(trailer, wings))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        Assertions.assertThat(call(HttpMethod.DELETE, "task-categories/" + trailer, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(names(json(call(HttpMethod.GET, "task-categories", USER, null)))).containsExactly("Flügel", "Rumpf");
        Assertions.assertThat(call(HttpMethod.DELETE, "task-categories/" + trailer, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void testEveryCategoryHasAColourAndNewOnesGetTheLeastUsedOne() throws Exception {
        String fuselage = createCategory("Rumpf");
        createCategory("Tragflächen");
        ResponseEntity<String> chosen = call(HttpMethod.POST, "task-categories", ADMIN, Map.of("name", "Anhänger", "color", "RED"));
        Assertions.assertThat(chosen.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        createCategory("Leitwerk");
        Assertions.assertThat(json(chosen).valueStream().map(category -> category.get("color").asText()).toList()).containsExactly("BLUE", "ORANGE", "RED");
        JsonNode all = json(call(HttpMethod.GET, "task-categories", USER, null));
        Assertions.assertThat(all.valueStream().map(category -> category.get("color").asText()).toList()).containsExactly("BLUE", "ORANGE", "RED", "EMERALD");

        // renaming without colour keeps it, a colour changes it, an unknown one is refused
        JsonNode renamed = json(call(HttpMethod.PUT, "task-categories/" + fuselage, ADMIN, Map.of("name", "Rumpf und Haube")));
        Assertions.assertThat(renamed.get(0).get("color").asText()).isEqualTo("BLUE");
        JsonNode recoloured = json(call(HttpMethod.PUT, "task-categories/" + fuselage, ADMIN, Map.of("name", "Rumpf und Haube", "color", "violet")));
        Assertions.assertThat(recoloured.get(0).get("color").asText()).isEqualTo("VIOLET");
        Assertions.assertThat(call(HttpMethod.PUT, "task-categories/" + fuselage, ADMIN, Map.of("name", "Rumpf", "color", "TEAL")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // the cards carry the colour
        String aircraft = createAircraft();
        JsonNode task = json(call(HttpMethod.POST, "aircraft/" + aircraft + "/tasks", ADMIN, task("Rumpf polieren", fuselage)));
        Assertions.assertThat(task.get("taskCategory").get("color").asText()).isEqualTo("VIOLET");
        JsonNode board = json(call(HttpMethod.GET, "aircraft/" + aircraft + "/tasks", USER, null));
        Assertions.assertThat(board.get(0).get("taskCategory").get("color").asText()).isEqualTo("VIOLET");
    }

    @Test
    void testNamesAreUniqueIgnoringCase() throws Exception {
        createCategory("Rumpf");
        String wings = createCategory("Tragflächen");

        Assertions.assertThat(call(HttpMethod.POST, "task-categories", ADMIN, Map.of("name", "rumpf ")).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(call(HttpMethod.PUT, "task-categories/" + wings, ADMIN, Map.of("name", "RUMPF")).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(call(HttpMethod.PUT, "task-categories/" + wings, ADMIN, Map.of("name", "tragflächen")).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.POST, "task-categories", ADMIN, Map.of("name", " ")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "task-categories", ADMIN, Map.of("name", "x".repeat(101))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testTasksMayNameACategory() throws Exception {
        String aircraft = createAircraft();
        String fuselage = createCategory("Rumpf");
        String wings = createCategory("Tragflächen");

        JsonNode without = json(call(HttpMethod.POST, "aircraft/" + aircraft + "/tasks", ADMIN, task("Reifen prüfen", null)));
        Assertions.assertThat(without.get("taskCategory").isNull()).isTrue();

        ResponseEntity<String> created = call(HttpMethod.POST, "aircraft/" + aircraft + "/tasks", ADMIN, task("Rumpf polieren", fuselage));
        Assertions.assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String taskId = json(created).get("id").asText();
        Assertions.assertThat(json(created).get("taskCategory").get("name").asText()).isEqualTo("Rumpf");

        JsonNode board = json(call(HttpMethod.GET, "aircraft/" + aircraft + "/tasks", USER, null));
        Assertions.assertThat(board.valueStream().filter(card -> card.get("id").asText().equals(taskId)).findFirst().orElseThrow()
                .get("taskCategory").get("id").asText()).isEqualTo(fuselage);

        JsonNode changed = json(call(HttpMethod.PUT, "tasks/" + taskId, ADMIN, task("Rumpf polieren", wings)));
        Assertions.assertThat(changed.get("taskCategory").get("name").asText()).isEqualTo("Tragflächen");
        JsonNode removed = json(call(HttpMethod.PUT, "tasks/" + taskId, ADMIN, task("Rumpf polieren", null)));
        Assertions.assertThat(removed.get("taskCategory").isNull()).isTrue();

        Assertions.assertThat(call(HttpMethod.PUT, "tasks/" + taskId, ADMIN, task("Rumpf polieren", "unknown")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "aircraft/" + aircraft + "/tasks", ADMIN, task("x", "unknown")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testTasksFromATemplateAndCopiesTakeOverItsCategory() throws Exception {
        String aircraft = createAircraft();
        String fuselage = createCategory("Rumpf");

        ResponseEntity<String> template = call(HttpMethod.POST, "templates", ADMIN, template("Rumpf reinigen", fuselage));
        Assertions.assertThat(template.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Assertions.assertThat(json(template).get("taskCategory").get("name").asText()).isEqualTo("Rumpf");
        Assertions.assertThat(call(HttpMethod.POST, "templates", ADMIN, template("x", "unknown")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        Map<String, Object> body = new HashMap<>();
        body.put("templateIds", List.of(json(template).get("id").asText()));
        Assertions.assertThat(call(HttpMethod.POST, "aircraft/" + aircraft + "/import-templates", ADMIN, body).getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode card = json(call(HttpMethod.GET, "aircraft/" + aircraft + "/tasks", USER, null)).get(0);
        Assertions.assertThat(card.get("taskCategory").get("id").asText()).isEqualTo(fuselage);

        JsonNode copy = json(call(HttpMethod.POST, "tasks/" + card.get("id").asText() + "/duplicate", ADMIN, Map.of("name", "Kopie")));
        Assertions.assertThat(copy.get("taskCategory").get("id").asText()).isEqualTo(fuselage);
    }

    @Test
    void testDeletingACategoryOnlyRemovesItFromTasksAndTemplates() throws Exception {
        String aircraft = createAircraft();
        String fuselage = createCategory("Rumpf");
        String taskId = json(call(HttpMethod.POST, "aircraft/" + aircraft + "/tasks", ADMIN, task("Rumpf polieren", fuselage))).get("id").asText();
        String templateId = json(call(HttpMethod.POST, "templates", ADMIN, template("Rumpf reinigen", fuselage))).get("id").asText();

        JsonNode categories = json(call(HttpMethod.GET, "task-categories", ADMIN, null));
        Assertions.assertThat(categories.get(0).get("taskCount").asLong()).isEqualTo(1);
        Assertions.assertThat(categories.get(0).get("templateCount").asLong()).isEqualTo(1);

        Assertions.assertThat(call(HttpMethod.DELETE, "task-categories/" + fuselage, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode task = json(call(HttpMethod.GET, "tasks/" + taskId, USER, null));
        Assertions.assertThat(task.get("title").asText()).isEqualTo("Rumpf polieren");
        Assertions.assertThat(task.get("taskCategory").isNull()).isTrue();
        JsonNode template = json(call(HttpMethod.GET, "templates", ADMIN, null)).get(0);
        Assertions.assertThat(template.get("id").asText()).isEqualTo(templateId);
        Assertions.assertThat(template.get("taskCategory").isNull()).isTrue();
    }
}
