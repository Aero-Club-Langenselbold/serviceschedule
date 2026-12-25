package de.ct.manager.schedule.logbook;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/**
 * Records of changes in the logbook: changing or deleting a checklist of the operations, discarding the checklist of
 * today, deleting a defect or a task writes a read only entry of the kind CHANGE.
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class LogbookChangesIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    @Autowired
    private Tenants tenants;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String aircraft;

    @BeforeEach
    void createAircraft() throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/aircraft", ADMIN,
                Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        expectStatus(response, HttpStatus.CREATED);
        aircraft = json(response).get("id").asText();
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("maintenance_logbook_performer", "maintenance_logbook_defect", "maintenance_logbook_entry",
                "operations_checklist_item", "operations_checklist", "operations_checklist_template_item", "operations_checklist_template",
                "user_notification", "maintenance_task_checklist_item", "maintenance_task_history", "maintenance_task", "maintenance_defect_event",
                "maintenance_defect_assignee", "maintenance_defect", "maintenance_aircraft")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
    }

    // --- helpers

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        HttpHeaders headers = createHeadersWithToken(role);
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private static void expectStatus(ResponseEntity<String> response, HttpStatus status) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    private void saveTemplate(List<String> items, Boolean approvalRequired) {
        Map<String, Object> body = new HashMap<>();
        body.put("items", items);
        body.put("approvalRequired", approvalRequired);
        expectStatus(call(HttpMethod.PUT, "operations/aircraft/" + aircraft + "/templates/START", ADMIN, body), HttpStatus.OK);
    }

    /** The records of changes of the aircraft, latest first. */
    private List<JsonNode> changes() throws Exception {
        JsonNode page = json(call(HttpMethod.GET, "maintenance/logbook?aircraftId=" + aircraft + "&kind=CHANGE", USER, null));
        List<JsonNode> entries = new ArrayList<>();
        page.get("content").forEach(entries::add);
        return entries;
    }

    private static List<String> lines(JsonNode entry) {
        List<String> lines = new ArrayList<>();
        entry.at("/change/lines").forEach(line -> lines.add(line.get("field").asText() + ": " + text(line.get("before")) + " → " + text(line.get("after"))));
        return lines;
    }

    private static String text(JsonNode value) {
        return value == null || value.isNull() ? "-" : value.asText();
    }

    // --- tests

    @Test
    void testChangingAChecklistIsRecordedWithItsChanges() throws Exception {
        saveTemplate(List.of("Haube prüfen", "Reifen prüfen"), true);
        Assertions.assertThat(changes()).as("a new checklist is no change").isEmpty();

        saveTemplate(List.of("Haube prüfen", "Reifen prüfen"), null);
        Assertions.assertThat(changes()).as("nothing changed").isEmpty();

        saveTemplate(List.of("Reifen prüfen", "Batterie laden"), false);

        List<JsonNode> changes = changes();
        Assertions.assertThat(changes).singleElement().satisfies(entry -> {
            Assertions.assertThat(entry.get("kind").asText()).isEqualTo("CHANGE");
            Assertions.assertThat(entry.at("/change/action").asText()).isEqualTo("CHECKLIST_CHANGED");
            Assertions.assertThat(entry.get("summary").asText()).isEqualTo("START");
            Assertions.assertThat(entry.get("editable").asBoolean()).isFalse();
            Assertions.assertThat(entry.get("deletable").asBoolean()).isFalse();
            Assertions.assertThat(entry.at("/performers/0/name").isMissingNode()).isFalse();
            Assertions.assertThat(lines(entry)).containsExactly("item: Haube prüfen → -", "item: - → Batterie laden", "approvalRequired: true → false");
        });
    }

    @Test
    void testDeletingAChecklistKeepsItsItemsInTheLogbook() throws Exception {
        saveTemplate(List.of("Haube prüfen", "Reifen prüfen"), null);

        expectStatus(call(HttpMethod.DELETE, "operations/aircraft/" + aircraft + "/templates/START", ADMIN, null), HttpStatus.NO_CONTENT);

        Assertions.assertThat(changes()).singleElement().satisfies(entry -> {
            Assertions.assertThat(entry.at("/change/action").asText()).isEqualTo("CHECKLIST_DELETED");
            Assertions.assertThat(lines(entry)).containsExactly("item: Haube prüfen → -", "item: Reifen prüfen → -");
        });
    }

    @Test
    void testADiscardedChecklistOfTodayKeepsWhatWasChecked() throws Exception {
        saveTemplate(List.of("Haube prüfen", "Reifen prüfen"), null);
        JsonNode started = json(call(HttpMethod.POST, "operations/aircraft/" + aircraft + "/checklists/START/today", USER, null));
        String checklistId = started.at("/checklist/id").asText();
        String firstItem = started.at("/items/0/id").asText();
        expectStatus(call(HttpMethod.PUT, "operations/checklists/" + checklistId + "/items/" + firstItem, USER, Map.of("result", "OK")), HttpStatus.OK);
        // the template deleted and created anew: opening today's checklist discards it
        expectStatus(call(HttpMethod.DELETE, "operations/aircraft/" + aircraft + "/templates/START", ADMIN, null), HttpStatus.NO_CONTENT);
        saveTemplate(List.of("Neue Haube prüfen"), null);

        expectStatus(call(HttpMethod.GET, "operations/aircraft/" + aircraft + "/checklists/START/today", USER, null), HttpStatus.OK);

        Assertions.assertThat(changes()).hasSize(2).first().satisfies(entry -> {
            Assertions.assertThat(entry.at("/change/action").asText()).isEqualTo("CHECKLIST_DISCARDED");
            Assertions.assertThat(lines(entry)).containsExactly("item: Haube prüfen → OK", "item: Reifen prüfen → -");
        });
    }

    @Test
    void testDeletingADefectKeepsWhatItWasInTheLogbook() throws Exception {
        ResponseEntity<String> reported = call(HttpMethod.POST, "maintenance/aircraft/" + aircraft + "/defects", USER,
                Map.of("title", "Riss in der Haube", "description", "Hinten links, 3 cm", "priority", "HIGH"));
        expectStatus(reported, HttpStatus.CREATED);
        String defectId = json(reported).at("/defect/id").asText();

        expectStatus(call(HttpMethod.DELETE, "maintenance/defects/" + defectId, ADMIN, null), HttpStatus.NO_CONTENT);

        Assertions.assertThat(changes()).singleElement().satisfies(entry -> {
            Assertions.assertThat(entry.at("/change/action").asText()).isEqualTo("DEFECT_DELETED");
            Assertions.assertThat(entry.get("summary").asText()).isEqualTo("Riss in der Haube");
            Assertions.assertThat(lines(entry)).containsExactly("description: Hinten links, 3 cm → -", "status: OPEN → -", "priority: HIGH → -");
            Assertions.assertThat(entry.get("defects")).isEmpty();
        });
    }

    @Test
    void testDeletingATaskKeepsItsChecklistInTheLogbook() throws Exception {
        Map<String, Object> task = new HashMap<>();
        task.put("title", "Jahresnachprüfung");
        task.put("level", "BEGINNER");
        task.put("checklist", List.of("Ruder prüfen", "Gurte prüfen"));
        ResponseEntity<String> created = call(HttpMethod.POST, "maintenance/aircraft/" + aircraft + "/tasks", ADMIN, task);
        expectStatus(created, HttpStatus.CREATED);
        JsonNode detail = json(created);
        String taskId = detail.get("id").asText();
        String firstItem = detail.at("/checklist/0/id").asText();
        expectStatus(call(HttpMethod.PUT, "maintenance/tasks/" + taskId + "/checklist/" + firstItem, USER, Map.of("done", true)), HttpStatus.OK);

        expectStatus(call(HttpMethod.DELETE, "maintenance/tasks/" + taskId, ADMIN, null), HttpStatus.NO_CONTENT);

        Assertions.assertThat(changes()).singleElement().satisfies(entry -> {
            Assertions.assertThat(entry.at("/change/action").asText()).isEqualTo("TASK_DELETED");
            Assertions.assertThat(entry.get("summary").asText()).isEqualTo("Jahresnachprüfung");
            Assertions.assertThat(lines(entry)).containsExactly("status: IN_PROGRESS → -", "item: Ruder prüfen → DONE", "item: Gurte prüfen → -");
        });
    }

    @Test
    void testRecordsOfChangesCannotBeChangedNorWritten() throws Exception {
        saveTemplate(List.of("Haube prüfen"), null);
        expectStatus(call(HttpMethod.DELETE, "operations/aircraft/" + aircraft + "/templates/START", ADMIN, null), HttpStatus.NO_CONTENT);
        JsonNode entry = changes().getFirst();
        String id = entry.get("id").asText();

        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + id, ADMIN, null), HttpStatus.CONFLICT);
        Map<String, Object> body = new HashMap<>();
        body.put("aircraftId", aircraft);
        body.put("date", entry.get("date").asText());
        body.put("kind", "CHANGE");
        body.put("summary", "Selbst geschrieben");
        body.put("performerIds", List.of("5678"));
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + id, ADMIN, body), HttpStatus.CONFLICT);
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", ADMIN, body), HttpStatus.BAD_REQUEST);
    }

    @Test
    void testTheLogbookIsNoModule() throws Exception {
        saveTemplate(List.of("Haube prüfen"), null);
        List<String> before = jdbcTemplate.queryForList("SELECT module FROM tenant_module WHERE tenant_id = ?", String.class, TestTenant.ID);
        jdbcTemplate.update("DELETE FROM tenant_module WHERE tenant_id = ? AND module <> 'CHECKLISTS'", TestTenant.ID);
        try {
            expectStatus(call(HttpMethod.DELETE, "operations/aircraft/" + aircraft + "/templates/START", ADMIN, null), HttpStatus.NO_CONTENT);

            Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM maintenance_logbook_entry", Integer.class)).isOne();
        } finally {
            tenants.setModules(TestTenant.ID, before.stream().map(ClubModule::valueOf).collect(Collectors.toCollection(() -> EnumSet.noneOf(ClubModule.class))));
        }
    }
}
