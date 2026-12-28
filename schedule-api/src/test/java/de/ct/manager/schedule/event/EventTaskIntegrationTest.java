package de.ct.manager.schedule.event;

import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import tools.jackson.databind.JsonNode;

/** The board of an activity, its templates and task categories, and that they never mix with the ones of the maintenance. */
class EventTaskIntegrationTest extends AbstractEventIntegrationTest {

    private String activity;
    private String board;

    /** anna and ben organize the activity, carl is a member. */
    @BeforeEach
    void anActivity() {
        List.of("anna", "ben", "carl").forEach(name -> account(name, false));
        activity = activity();
        board = "events/" + activity;
        admin(HttpMethod.PUT, board + "/organizers", Map.of("userIds", List.of("n-anna", "n-ben")));
        jdbcTemplate.update("DELETE FROM user_notification");
        jdbcTemplate.update("INSERT INTO maintenance_aircraft (id, version, tenant_id, aircraft_type, registration, category, created_at) VALUES ('plane', 0, ?, 'ASK 21', 'D-1234', 'AIRCRAFT', now())", TestTenant.ID);
    }

    @AfterEach
    void forget() {
        forgetAccounts();
        jdbcTemplate.update("UPDATE maintenance_task_checklist_item SET done_by_id = NULL");
        List.of("maintenance_logbook_performer", "maintenance_logbook_entry", "maintenance_task_prerequisite", "maintenance_task_checklist_item", "maintenance_task_history", "maintenance_task_note",
                "maintenance_task_assignee", "maintenance_task", "maintenance_aircraft").forEach(table -> jdbcTemplate.update("DELETE FROM " + table));
    }

    private String task(Object... fields) {
        return as("anna", HttpMethod.POST, board + "/tasks", map(fields)).get("id").asString();
    }

    private String maintenanceTask() {
        return admin(HttpMethod.POST, "maintenance/aircraft/plane/tasks", Map.of("title", "Rumpf", "level", "BEGINNER", "checklist", List.of("a"))).get("id").asString();
    }

    private List<String> notified() {
        return jdbcTemplate.queryForList("SELECT user_id FROM user_notification WHERE type = 'EVENT_TASK_ASSIGNED' ORDER BY user_id", String.class);
    }

    // --- working on tasks

    @Test
    void testATaskGoesThroughTheBoard() {
        String category = admin(HttpMethod.POST, "events/task-categories", Map.of("name", "Verpflegung", "color", "EMERALD")).get(0).get("id").asString();
        JsonNode created = as("anna", HttpMethod.POST, board + "/tasks", map("title", " Grillen ", "description", "Kohle", "documents", List.of(Map.of("url", "example.com/liste")), "durationMinutes", 60,
                "deadline", "2099-01-01", "checklist", List.of("Kohle", "Fleisch"), "taskCategoryId", category, "assigneeIds", List.of("n-ben")));
        String task = board + "/tasks/" + created.get("id").asString();
        Assertions.assertThat(created.get("title").asString()).isEqualTo("Grillen");
        Assertions.assertThat(created.at("/taskCategory/name").asString()).isEqualTo("Verpflegung");
        Assertions.assertThat(created.at("/documents/0/url").asString()).isEqualTo("https://example.com/liste");
        Assertions.assertThat(created.at("/assignees/0/id").asString()).isEqualTo("n-ben");
        for (String field : List.of("aircraftId", "aircraftLabel", "aircraftCategory", "level", "workshopId", "defect", "signedAt")) {
            Assertions.assertThat(created.get(field).isNull()).as(field).isTrue();
        }

        // the checklist drives the status as in the maintenance
        String item = "/checklist/";
        JsonNode detail = as("ben", HttpMethod.PUT, task + item + created.at("/checklist/0/id").asString(), Map.of("done", true));
        Assertions.assertThat(detail.get("status").asString()).isEqualTo("IN_PROGRESS");
        detail = as("ben", HttpMethod.PUT, task + item + created.at("/checklist/1/id").asString(), Map.of("done", true));
        Assertions.assertThat(detail.get("status").asString()).isEqualTo("DONE");
        detail = as("ben", HttpMethod.POST, task + "/reopen", null);
        Assertions.assertThat(as("ben", HttpMethod.PUT, task + "/status", Map.of("status", "OPEN")).get("status").asString()).isEqualTo("OPEN");
        as("ben", HttpMethod.POST, task + "/start", null);
        as("ben", HttpMethod.POST, task + "/reset", null);
        expectAs("ben", HttpStatus.CONFLICT, HttpMethod.POST, task + "/finish", null);

        JsonNode note = as("ben", HttpMethod.POST, task + "/notes", Map.of("content", "Metzger bestellt")).at("/notes/0");
        Assertions.assertThat(note.get("author").get("name").asString()).isEqualTo("ben, Eva");
        // authors and event administrators delete notes, other organizers do not
        expectAs("anna", HttpStatus.FORBIDDEN, HttpMethod.DELETE, task + "/notes/" + note.get("id").asString(), null);
        Assertions.assertThat(admin(HttpMethod.DELETE, task + "/notes/" + note.get("id").asString(), null).get("notes").size()).isZero();

        JsonNode card = as("anna", HttpMethod.GET, board + "/tasks", null).get(0);
        Assertions.assertThat(card.get("checklistTotal").asInt()).isEqualTo(2);
        Assertions.assertThat(card.at("/assignees/0/name").asString()).isEqualTo("ben, Eva");

        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM user_achievement", Integer.class)).as("no trophies of the maintenance").isZero();
        expectAs("anna", HttpStatus.NO_CONTENT, HttpMethod.DELETE, task, null);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_logbook_entry", Integer.class)).as("no entry of the logbook").isZero();
    }

    @Test
    void testTheOrderOfTasks() {
        String first = task("title", "Platz mähen");
        String second = task("title", "Zelt aufbauen", "prerequisiteIds", List.of(first));
        expectAs("anna", HttpStatus.CONFLICT, HttpMethod.POST, board + "/tasks/" + second + "/start", null);
        expectAs("anna", HttpStatus.BAD_REQUEST, HttpMethod.PUT, board + "/tasks/" + first, map("title", "Platz mähen", "prerequisiteIds", List.of(second)));
        as("anna", HttpMethod.PUT, board + "/tasks/" + first + "/status", Map.of("status", "DONE"));
        as("anna", HttpMethod.POST, board + "/tasks/" + second + "/start", null);

        // only tasks of the same activity
        String other = admin(HttpMethod.POST, "events/" + activity() + "/tasks", Map.of("title", "x")).get("id").asString();
        for (String foreign : List.of(other, maintenanceTask())) {
            expectAs("anna", HttpStatus.BAD_REQUEST, HttpMethod.PUT, board + "/tasks/" + second, map("title", "x", "prerequisiteIds", List.of(foreign)));
        }
    }

    @Test
    void testAssigneesAreOrganizersAndHearOfIt() {
        String task = task("title", "Zelt", "assigneeIds", List.of("n-anna", "n-ben"));
        Assertions.assertThat(notified()).as("not who assigned it").containsExactly("n-ben");
        JsonNode item = as("ben", HttpMethod.GET, "notifications", null).at("/items/0");
        Assertions.assertThat(item.at("/event/task").toString()).isEqualTo("{\"id\":\"" + task + "\",\"title\":\"Zelt\"}");
        Assertions.assertThat(item.at("/event/id").asString()).isEqualTo(activity);

        for (String id : List.of("n-carl", "5678", "unknown")) {
            expectAs("anna", HttpStatus.BAD_REQUEST, HttpMethod.PUT, board + "/tasks/" + task, map("title", "x", "assigneeIds", List.of(id)));
        }
        // null keeps them and tells nobody again
        Assertions.assertThat(as("anna", HttpMethod.PUT, board + "/tasks/" + task, map("title", "Zelte")).get("assignees").size()).isEqualTo(2);
        Assertions.assertThat(notified()).containsExactly("n-ben");
        JsonNode copy = as("anna", HttpMethod.POST, board + "/tasks/" + task + "/duplicate", Map.of("name", "Zelte (Kopie)"));
        Assertions.assertThat(copy.get("title").asString()).isEqualTo("Zelte (Kopie)");
        Assertions.assertThat(copy.get("assignees").size()).isZero();

        as("anna", HttpMethod.PUT, board + "/tasks/" + task, map("title", "Zelte", "assigneeIds", List.of("n-anna")));
        Assertions.assertThat(notified()).as("taken back before it was read").isEmpty();
        // no organizer any more, no assignee either
        admin(HttpMethod.PUT, board + "/organizers", Map.of("userIds", List.of("n-ben")));
        Assertions.assertThat(admin(HttpMethod.GET, board + "/tasks/" + task, null).get("assignees").size()).isZero();
    }

    // --- who gets in, and what is on which board

    @Test
    void testMembersDoNotSeeTheBoard() {
        String task = task("title", "Geheim", "checklist", List.of("a"));
        String path = board + "/tasks";
        for (Object[] call : new Object[][] { { "GET", path, null }, { "POST", path, Map.of("title", "x") }, { "GET", path + "/" + task, null }, { "PUT", path + "/" + task, Map.of("title", "x") },
                { "DELETE", path + "/" + task, null }, { "POST", path + "/" + task + "/duplicate", Map.of() }, { "POST", path + "/" + task + "/start", null },
                { "POST", path + "/" + task + "/reset", null }, { "POST", path + "/" + task + "/finish", null }, { "POST", path + "/" + task + "/reopen", null },
                { "PUT", path + "/" + task + "/status", Map.of("status", "DONE") }, { "PUT", path + "/" + task + "/checklist/x", Map.of("done", true) },
                { "POST", path + "/" + task + "/notes", Map.of("content", "x") }, { "DELETE", path + "/" + task + "/notes/x", null }, { "GET", board + "/task-templates", null },
                { "POST", board + "/import-templates", Map.of("templateIds", List.of("x")) }, { "GET", "events/task-templates", null }, { "POST", "events/task-templates", Map.of("title", "x") },
                { "PUT", "events/task-templates/x", Map.of("title", "x") }, { "DELETE", "events/task-templates/x", null }, { "POST", "events/task-categories", Map.of("name", "x") },
                { "PUT", "events/task-categories/x", Map.of("name", "x") }, { "PUT", "events/task-categories/order", Map.of("ids", List.of()) }, { "DELETE", "events/task-categories/x", null } }) {
            expectAs("carl", HttpStatus.FORBIDDEN, HttpMethod.valueOf((String) call[0]), (String) call[1], call[2]);
        }
    }

    /** Every endpoint of a task of the maintenance: a task of an event is unknown there, also to administrators. */
    @Test
    void testTheMaintenanceDoesNotKnowTasksOfEvents() {
        JsonNode detail = as("anna", HttpMethod.POST, board + "/tasks", map("title", "Geheim", "checklist", List.of("a")));
        String path = "maintenance/tasks/" + detail.get("id").asString();
        Map<String, Object> request = Map.of("title", "x", "level", "BEGINNER");
        for (Object[] call : new Object[][] { { "GET", "", null }, { "PUT", "", request }, { "DELETE", "", null }, { "POST", "/duplicate", Map.of() }, { "POST", "/start", null }, { "POST", "/reset", null },
                { "POST", "/finish", null }, { "POST", "/reopen", null }, { "POST", "/sign", null }, { "DELETE", "/sign", null }, { "PUT", "/status", Map.of("status", "DONE") },
                { "PUT", "/checklist/" + detail.at("/checklist/0/id").asString(), Map.of("done", true) }, { "POST", "/notes", Map.of("content", "x") }, { "DELETE", "/notes/x", null },
                { "POST", "/materials", Map.of("itemId", "x", "quantity", 1) }, { "PUT", "/materials/x", Map.of("quantity", 1) }, { "DELETE", "/materials/x", null } }) {
            expect(HttpStatus.NOT_FOUND, HttpMethod.valueOf((String) call[0]), path + call[1], UserRole.ROLE_ADMIN, call[2]);
        }
        Assertions.assertThat(admin(HttpMethod.GET, "maintenance/aircraft/plane/tasks", null).size()).isZero();
        Assertions.assertThat(admin(HttpMethod.GET, "maintenance/aircraft", null).get(0).get("unscheduledTaskCount").asInt()).isZero();
        Assertions.assertThat(admin(HttpMethod.GET, "statistics/maintenance", null).toString()).doesNotContain("Geheim");
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "maintenance/aircraft/plane/tasks", UserRole.ROLE_ADMIN,
                Map.of("title", "x", "level", "BEGINNER", "prerequisiteIds", List.of(detail.get("id").asString())));
        Assertions.assertThat(as("anna", HttpMethod.GET, board + "/tasks/" + detail.get("id").asString(), null).get("history").size()).as("untouched").isOne();
    }

    @Test
    void testABoardOnlyKnowsItsOwnTasks() {
        String other = activity();
        String ofOther = admin(HttpMethod.POST, "events/" + other + "/tasks", map("title", "x", "checklist", List.of("a"))).get("id").asString();
        for (String foreign : List.of(maintenanceTask(), ofOther)) {
            String path = board + "/tasks/" + foreign;
            for (Object[] call : new Object[][] { { "GET", "", null }, { "PUT", "", Map.of("title", "x") }, { "DELETE", "", null }, { "POST", "/duplicate", Map.of() }, { "POST", "/start", null },
                    { "POST", "/reset", null }, { "POST", "/finish", null }, { "POST", "/reopen", null }, { "PUT", "/status", Map.of("status", "DONE") }, { "PUT", "/checklist/x", Map.of("done", true) },
                    { "POST", "/notes", Map.of("content", "x") }, { "DELETE", "/notes/x", null } }) {
                expect(HttpStatus.NOT_FOUND, HttpMethod.valueOf((String) call[0]), path + call[1], UserRole.ROLE_ADMIN, call[2]);
            }
        }
        Assertions.assertThat(as("anna", HttpMethod.GET, board + "/tasks", null).size()).isZero();
    }

    @Test
    void testTemplatesAndCategoriesOfBothKeepApart() {
        String eventCategory = admin(HttpMethod.POST, "events/task-categories", Map.of("name", "Rumpf")).get(0).get("id").asString();
        // the same name in both lists
        String category = admin(HttpMethod.POST, "maintenance/task-categories", Map.of("name", "Rumpf")).get(0).get("id").asString();
        Assertions.assertThat(category).isNotEqualTo(eventCategory);
        String eventTemplate = admin(HttpMethod.POST, "events/task-templates", Map.of("title", "Zelt")).get("id").asString();
        Map<String, Object> request = map("title", "Rumpf", "level", "BEGINNER", "category", "AIRCRAFT");
        String template = admin(HttpMethod.POST, "maintenance/templates", request).get("id").asString();
        Assertions.assertThat(admin(HttpMethod.GET, "events/task-templates", null).size()).isOne();
        Assertions.assertThat(admin(HttpMethod.GET, "maintenance/templates", null).size()).isOne();

        expect(HttpStatus.NOT_FOUND, HttpMethod.PUT, "events/task-templates/" + template, UserRole.ROLE_ADMIN, Map.of("title", "x"));
        expect(HttpStatus.NOT_FOUND, HttpMethod.DELETE, "events/task-templates/" + template, UserRole.ROLE_ADMIN, null);
        expect(HttpStatus.NOT_FOUND, HttpMethod.PUT, "maintenance/templates/" + eventTemplate, UserRole.ROLE_ADMIN, request);
        expect(HttpStatus.NOT_FOUND, HttpMethod.DELETE, "maintenance/templates/" + eventTemplate, UserRole.ROLE_ADMIN, null);
        for (String[] pair : new String[][] { { "events", category }, { "maintenance", eventCategory } }) {
            String path = pair[0] + "/task-categories/";
            expect(HttpStatus.NOT_FOUND, HttpMethod.PUT, path + pair[1], UserRole.ROLE_ADMIN, Map.of("name", "x"));
            expect(HttpStatus.NOT_FOUND, HttpMethod.DELETE, path + pair[1], UserRole.ROLE_ADMIN, null);
            expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path + "order", UserRole.ROLE_ADMIN, Map.of("ids", List.of(pair[1])));
        }
        // and as references
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "maintenance/aircraft/plane/import-templates", UserRole.ROLE_ADMIN, Map.of("templateIds", List.of(eventTemplate)));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, board + "/import-templates", UserRole.ROLE_ADMIN, Map.of("templateIds", List.of(template)));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, board + "/tasks", UserRole.ROLE_ADMIN, Map.of("title", "x", "taskCategoryId", category));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events/task-templates", UserRole.ROLE_ADMIN, Map.of("title", "x", "taskCategoryId", category));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events/task-templates", UserRole.ROLE_ADMIN, Map.of("title", "x", "prerequisiteIds", List.of(template)));
        request.put("taskCategoryId", eventCategory);
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "maintenance/templates", UserRole.ROLE_ADMIN, request);
        request.put("taskCategoryId", null);
        request.put("prerequisiteIds", List.of(eventTemplate));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "maintenance/templates", UserRole.ROLE_ADMIN, request);
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "maintenance/aircraft/plane/tasks", UserRole.ROLE_ADMIN, Map.of("title", "x", "level", "BEGINNER", "taskCategoryId", eventCategory));
    }

    /** The events need no other module. */
    @Test
    void testTheBoardWorksWithoutTheMaintenance() {
        tenants.setModules(TestTenant.ID, java.util.Set.of(de.ct.manager.schedule.tenant.ClubModule.EVENTS));
        String task = task("title", "Zelt", "checklist", List.of("a"));
        as("anna", HttpMethod.PUT, board + "/tasks/" + task + "/status", Map.of("status", "DONE"));
        admin(HttpMethod.POST, "events/task-categories", Map.of("name", "Verpflegung"));
        admin(HttpMethod.POST, "events/task-templates", Map.of("title", "Zelt"));
        Assertions.assertThat(as("anna", HttpMethod.GET, board + "/task-templates", null).size()).isOne();
    }

    // --- templates

    @Test
    void testImportingTemplates() {
        JsonNode types = admin(HttpMethod.PUT, "events/types", Map.of("types", List.of(Map.of("name", "Fest"), Map.of("name", "Fly-In"))));
        String fest = types.get(0).get("id").asString();
        String flyIn = types.get(1).get("id").asString();
        String category = admin(HttpMethod.POST, "events/task-categories", Map.of("name", "Aufbau")).get(0).get("id").asString();
        String all = admin(HttpMethod.POST, "events/task-templates", map("title", "Platz mähen", "checklist", List.of("Tanken", "Mähen"), "taskCategoryId", category, "durationMinutes", 90,
                "documents", List.of(Map.of("title", "Plan", "url", "https://example.com/plan")))).get("id").asString();
        String forFest = admin(HttpMethod.POST, "events/task-templates", map("title", "Zelt", "typeIds", List.of(fest), "prerequisiteIds", List.of(all))).get("id").asString();
        String forFlyIn = admin(HttpMethod.POST, "events/task-templates", map("title", "Funk", "typeIds", List.of(flyIn))).get("id").asString();
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events/task-templates", UserRole.ROLE_ADMIN, map("title", "x", "typeIds", List.of("unknown")));

        // without a type only the ones for every type fit
        Assertions.assertThat(as("anna", HttpMethod.GET, board + "/task-templates", null).valueStream().map(template -> template.get("title").asString()).toList()).containsExactly("Platz mähen");
        jdbcTemplate.update("UPDATE club_event SET type_id = ? WHERE id = ?", fest, activity);
        Assertions.assertThat(as("anna", HttpMethod.GET, board + "/task-templates", null).size()).isEqualTo(2);
        expectAs("anna", HttpStatus.BAD_REQUEST, HttpMethod.POST, board + "/import-templates", Map.of("templateIds", List.of(all, forFlyIn)));

        Assertions.assertThat(as("anna", HttpMethod.POST, board + "/import-templates", Map.of("templateIds", List.of(all, forFest))).get("created").asInt()).isEqualTo(2);
        Assertions.assertThat(as("anna", HttpMethod.POST, board + "/import-templates", Map.of("templateIds", List.of(all, forFest))).get("created").asInt()).as("already there").isZero();
        JsonNode cards = as("anna", HttpMethod.GET, board + "/tasks", null);
        Assertions.assertThat(cards.get(0).at("/taskCategory/name").asString()).isEqualTo("Aufbau");
        Assertions.assertThat(cards.get(0).get("checklistTotal").asInt()).isEqualTo(2);
        Assertions.assertThat(cards.get(1).at("/prerequisites/0/title").asString()).isEqualTo("Platz mähen");

        // the documents are the ones of the template and stay when it goes
        String task = board + "/tasks/" + cards.get(0).get("id").asString();
        Assertions.assertThat(as("anna", HttpMethod.GET, task, null).at("/templateDocuments/0/title").asString()).isEqualTo("Plan");
        expect(HttpStatus.NO_CONTENT, HttpMethod.DELETE, "events/task-templates/" + all, UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(as("anna", HttpMethod.GET, task, null).at("/documents/0/title").asString()).isEqualTo("Plan");
        // a deleted type
        admin(HttpMethod.PUT, "events/types", Map.of("types", List.of()));
        Assertions.assertThat(admin(HttpMethod.GET, "events/task-templates", null).valueStream().allMatch(template -> template.get("types").isEmpty())).isTrue();
    }
}
