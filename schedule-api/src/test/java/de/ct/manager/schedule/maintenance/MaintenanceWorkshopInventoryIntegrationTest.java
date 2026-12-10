package de.ct.manager.schedule.maintenance;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.jdbc.Sql;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

@SuppressWarnings("null") // null warnings in assertions are false-positives
@Sql(statements = {
    "DELETE FROM maintenance_inventory_history", "DELETE FROM maintenance_inventory_item_aircraft_type", "DELETE FROM maintenance_inventory_item",
    "DELETE FROM user_notification", "DELETE FROM maintenance_defect_event", "DELETE FROM maintenance_defect_assignee", "DELETE FROM maintenance_defect",
    "DELETE FROM maintenance_task_history", "DELETE FROM maintenance_task_checklist_item", "DELETE FROM maintenance_task",
    "DELETE FROM maintenance_template_checklist_item", "DELETE FROM maintenance_template_aircraft_type", "DELETE FROM maintenance_template",
    "DELETE FROM maintenance_workshop_slot", "DELETE FROM maintenance_aircraft"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MaintenanceWorkshopInventoryIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("maintenance/" + path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private String createAircraft(String type, String registration) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "aircraft", ADMIN, Map.of("category", "AIRCRAFT", "type", type, "registration", registration));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response).get("id").asText();
    }

    private static Map<String, Object> slot(String aircraftId, LocalDate start, LocalDate end) {
        return Map.of("aircraftId", aircraftId, "startDate", start.toString(), "endDate", end.toString());
    }

    private JsonNode aircraft(String id) throws Exception {
        return json(call(HttpMethod.GET, "aircraft/" + id, USER, null));
    }

    // --- workshop schedule

    @Test
    void testAdministratorsPlanAircraftSeveralTimes() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        String ls8 = createAircraft("LS 8", "D-5678");
        LocalDate today = LocalDate.now();

        Assertions.assertThat(call(HttpMethod.POST, "workshop", USER, slot(ask21, today, today.plusDays(7))).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<String> current = call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today.minusDays(3), today.plusDays(4)));
        Assertions.assertThat(current.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Assertions.assertThat(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today.plusDays(30), today.plusDays(40))).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        Assertions.assertThat(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today.minusDays(60), today.minusDays(50))).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        // periods of different aircraft may overlap
        Assertions.assertThat(call(HttpMethod.POST, "workshop", ADMIN, slot(ls8, today, today.plusDays(35))).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        JsonNode slots = json(call(HttpMethod.GET, "workshop", USER, null));
        Assertions.assertThat(slots).hasSize(4);
        Assertions.assertThat(slots.get(0).get("startDate").asText()).isEqualTo(today.minusDays(60).toString());

        // the aircraft shows the period running today, not the past or later ones
        JsonNode workshop = aircraft(ask21).get("workshop");
        Assertions.assertThat(workshop.get("id").asText()).isEqualTo(json(current).get("id").asText());
        Assertions.assertThat(workshop.get("endDate").asText()).isEqualTo(today.plusDays(4).toString());

        Assertions.assertThat(call(HttpMethod.DELETE, "workshop/" + workshop.get("id").asText(), ADMIN, null).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(aircraft(ask21).get("workshop").get("startDate").asText()).isEqualTo(today.plusDays(30).toString());

        // deleting the aircraft removes its periods
        call(HttpMethod.DELETE, "aircraft/" + ask21, ADMIN, null);
        Assertions.assertThat(json(call(HttpMethod.GET, "workshop", USER, null))).hasSize(1);
    }

    @Test
    void testPeriodsOfOneAircraftMustNotOverlapAndBeValid() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        LocalDate start = LocalDate.of(2026, 11, 7);
        String id = json(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, start, start.plusDays(14)))).get("id").asText();

        Assertions.assertThat(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, start.plusDays(14), start.plusDays(20))).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, start.plusDays(10), start.plusDays(5))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "workshop", ADMIN, slot("unknown", start, start)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // moving a period does not collide with itself
        Map<String, Object> moved = new HashMap<>(slot(ask21, start.plusDays(7), start.plusDays(21)));
        moved.put("note", "  Lackierung  ");
        JsonNode updated = json(call(HttpMethod.PUT, "workshop/" + id, ADMIN, moved));
        Assertions.assertThat(updated.get("startDate").asText()).isEqualTo(start.plusDays(7).toString());
        Assertions.assertThat(updated.get("note").asText()).isEqualTo("Lackierung");
        Assertions.assertThat(call(HttpMethod.PUT, "workshop/" + id, USER, moved).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    private JsonNode createTask(String aircraftId, String workshopId, String title, List<String> checklist) throws Exception {
        Map<String, Object> task = new HashMap<>();
        task.put("title", title);
        task.put("level", "BEGINNER");
        task.put("workshopId", workshopId);
        task.put("checklist", checklist);
        ResponseEntity<String> response = call(HttpMethod.POST, "aircraft/" + aircraftId + "/tasks", ADMIN, task);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response);
    }

    private JsonNode workshopOf(String aircraftId, String slotId) throws Exception {
        for (JsonNode slot : json(call(HttpMethod.GET, "workshop?aircraftId=" + aircraftId, USER, null))) {
            if (slot.get("id").asText().equals(slotId)) {
                return slot;
            }
        }
        throw new AssertionError("No workshop period " + slotId);
    }

    @Test
    void testProgressCountsChecklistStepsAndTasksWithoutChecklist() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        LocalDate today = LocalDate.now();
        String visit = json(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today, today.plusDays(7)))).get("id").asText();
        JsonNode task = createTask(ask21, visit, "Ruder schmieren", List.of("Reinigen", "Fetten", "Prüfen"));
        String plain = createTask(ask21, visit, "Haube polieren", List.of()).get("id").asText();

        Assertions.assertThat(aircraft(ask21).get("workshop").get("stepCount").asInt()).isEqualTo(4);
        Assertions.assertThat(aircraft(ask21).get("workshop").get("stepDoneCount").asInt()).isZero();

        call(HttpMethod.PUT, "tasks/" + task.get("id").asText() + "/checklist/" + task.get("checklist").get(0).get("id").asText(), USER, Map.of("done", true));
        call(HttpMethod.PUT, "tasks/" + plain + "/status", USER, Map.of("status", "DONE"));

        JsonNode progress = aircraft(ask21).get("workshop");
        Assertions.assertThat(progress.get("stepCount").asInt()).isEqualTo(4);
        Assertions.assertThat(progress.get("stepDoneCount").asInt()).isEqualTo(2);
        Assertions.assertThat(progress.get("taskCount").asInt()).isEqualTo(2);
        Assertions.assertThat(progress.get("doneCount").asInt()).isEqualTo(1);
    }

    @Test
    void testEveryWorkshopVisitHasItsOwnBoard() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        String ls8 = createAircraft("LS 8", "D-5678");
        LocalDate today = LocalDate.now();
        String spring = json(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today.minusDays(60), today.minusDays(50)))).get("id").asText();
        String autumn = json(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today, today.plusDays(7)))).get("id").asText();
        String other = json(call(HttpMethod.POST, "workshop", ADMIN, slot(ls8, today, today.plusDays(7)))).get("id").asText();

        String done = createTask(ask21, spring, "Reifen wechseln", List.of()).get("id").asText();
        call(HttpMethod.PUT, "tasks/" + done + "/status", USER, Map.of("status", "DONE"));
        JsonNode open = createTask(ask21, autumn, "Reifen prüfen", List.of());
        createTask(ask21, null, "Kratzer ausbessern", List.of());
        Assertions.assertThat(open.get("workshopId").asText()).isEqualTo(autumn);

        JsonNode springBoard = json(call(HttpMethod.GET, "aircraft/" + ask21 + "/tasks?workshopId=" + spring, USER, null));
        Assertions.assertThat(springBoard.findValuesAsString("title")).containsExactly("Reifen wechseln");
        Assertions.assertThat(springBoard.get(0).get("status").asText()).isEqualTo("DONE");
        JsonNode autumnBoard = json(call(HttpMethod.GET, "aircraft/" + ask21 + "/tasks?workshopId=" + autumn, USER, null));
        Assertions.assertThat(autumnBoard.findValuesAsString("title")).containsExactly("Reifen prüfen");
        Assertions.assertThat(autumnBoard.get(0).get("status").asText()).isEqualTo("OPEN");
        Assertions.assertThat(json(call(HttpMethod.GET, "aircraft/" + ask21 + "/tasks", USER, null)).findValuesAsString("title"))
                .containsExactly("Kratzer ausbessern");

        // every bar of the schedule carries the progress of its own visit
        Assertions.assertThat(workshopOf(ask21, spring).get("doneCount").asInt()).isEqualTo(1);
        Assertions.assertThat(workshopOf(ask21, autumn).get("doneCount").asInt()).isZero();
        Assertions.assertThat(json(call(HttpMethod.GET, "workshop?aircraftId=" + ask21, USER, null))).hasSize(2);
        Assertions.assertThat(aircraft(ask21).get("unscheduledTaskCount").asInt()).isEqualTo(1);

        // a task only goes on a visit of its own aircraft
        Map<String, Object> foreign = new HashMap<>(Map.of("title", "Fremd", "level", "BEGINNER", "workshopId", other));
        Assertions.assertThat(call(HttpMethod.POST, "aircraft/" + ask21 + "/tasks", ADMIN, foreign).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.GET, "aircraft/" + ask21 + "/tasks?workshopId=" + other, USER, null).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        // a visit with tasks cannot move to another aircraft
        Assertions.assertThat(call(HttpMethod.PUT, "workshop/" + autumn, ADMIN, slot(ls8, today.plusDays(10), today.plusDays(12))).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // deleting a visit keeps its tasks on the board without period
        Assertions.assertThat(call(HttpMethod.DELETE, "workshop/" + spring, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(json(call(HttpMethod.GET, "aircraft/" + ask21 + "/tasks", USER, null)).findValuesAsString("title"))
                .containsExactlyInAnyOrder("Kratzer ausbessern", "Reifen wechseln");
    }

    @Test
    void testTemplatesAreCreatedOncePerVisit() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        LocalDate today = LocalDate.now();
        String spring = json(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today.minusDays(60), today.minusDays(50)))).get("id").asText();
        String autumn = json(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today, today.plusDays(7)))).get("id").asText();
        String template = json(call(HttpMethod.POST, "templates", ADMIN, Map.of("title", "Rumpf reinigen", "level", "BEGINNER", "category", "AIRCRAFT"))).get("id").asText();

        Map<String, Object> request = new HashMap<>(Map.of("workshopId", spring, "templateIds", List.of(template)));
        Assertions.assertThat(json(call(HttpMethod.POST, "aircraft/" + ask21 + "/import-templates", ADMIN, request)).get("created").asInt()).isEqualTo(1);
        Assertions.assertThat(json(call(HttpMethod.POST, "aircraft/" + ask21 + "/import-templates", ADMIN, request)).get("created").asInt()).isZero();
        request.put("workshopId", autumn);
        Assertions.assertThat(json(call(HttpMethod.POST, "aircraft/" + ask21 + "/import-templates", ADMIN, request)).get("created").asInt()).isEqualTo(1);

        JsonNode board = json(call(HttpMethod.GET, "aircraft/" + ask21 + "/tasks?workshopId=" + autumn, USER, null));
        Assertions.assertThat(board.get(0).get("workshopId").asText()).isEqualTo(autumn);
        Assertions.assertThat(board.get(0).get("templateId").asText()).isEqualTo(template);
    }

    // --- duplicating tasks

    @Test
    void testATaskIsDuplicatedOnItsBoardOpenAndUnticked() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        LocalDate today = LocalDate.now();
        String visit = json(call(HttpMethod.POST, "workshop", ADMIN, slot(ask21, today, today.plusDays(7)))).get("id").asText();
        String defect = json(call(HttpMethod.POST, "aircraft/" + ask21 + "/defects", USER,
                Map.of("title", "Haube gerissen", "priority", "HIGH"))).at("/defect/id").asText();

        Map<String, Object> request = new HashMap<>();
        request.put("title", "Jahresnachprüfung");
        request.put("description", "Nach Handbuch");
        request.put("level", "EXPERIENCED");
        request.put("durationMinutes", 120);
        request.put("deadline", today.plusDays(5).toString());
        request.put("workshopId", visit);
        request.put("defectId", defect);
        request.put("checklist", List.of("Ruder", "Haube"));
        JsonNode original = json(call(HttpMethod.POST, "aircraft/" + ask21 + "/tasks", ADMIN, request));
        String id = original.get("id").asText();
        // finished and signed off: the duplicate must not take over any of it
        call(HttpMethod.PUT, "tasks/" + id + "/status", USER, Map.of("status", "DONE"));
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + id + "/sign", ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.OK);

        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + id + "/duplicate", USER, Map.of("name", "Kopie")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<String> duplicated = call(HttpMethod.POST, "tasks/" + id + "/duplicate", ADMIN, Map.of("name", " Jahresnachprüfung (Kopie) "));
        Assertions.assertThat(duplicated.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode copy = json(duplicated);
        Assertions.assertThat(copy.get("id").asText()).isNotEqualTo(id);
        Assertions.assertThat(copy.get("title").asText()).isEqualTo("Jahresnachprüfung (Kopie)");
        Assertions.assertThat(copy.get("aircraftId").asText()).isEqualTo(ask21);
        Assertions.assertThat(copy.get("workshopId").asText()).isEqualTo(visit);
        Assertions.assertThat(copy.get("description").asText()).isEqualTo("Nach Handbuch");
        Assertions.assertThat(copy.get("level").asText()).isEqualTo("EXPERIENCED");
        Assertions.assertThat(copy.get("durationMinutes").asInt()).isEqualTo(120);
        Assertions.assertThat(copy.get("deadline").asText()).isEqualTo(today.plusDays(5).toString());
        Assertions.assertThat(copy.get("status").asText()).isEqualTo("OPEN");
        Assertions.assertThat(copy.get("signedAt").isNull()).isTrue();
        Assertions.assertThat(copy.get("doneAt").isNull()).isTrue();
        Assertions.assertThat(copy.get("defect").isNull()).isTrue();
        Assertions.assertThat(copy.get("checklist")).hasSize(2);
        Assertions.assertThat(copy.get("checklist").get(0).get("text").asText()).isEqualTo("Ruder");
        Assertions.assertThat(copy.get("checklist").get(1).get("text").asText()).isEqualTo("Haube");
        copy.get("checklist").forEach(item -> Assertions.assertThat(item.get("done").asBoolean()).isFalse());
        Assertions.assertThat(copy.get("history")).hasSize(1);
        Assertions.assertThat(copy.get("history").get(0).get("action").asText()).isEqualTo("CREATED");

        // the copy is on the board of the visit and can be edited, the original stays signed off with its defect
        Assertions.assertThat(json(call(HttpMethod.GET, "aircraft/" + ask21 + "/tasks?workshopId=" + visit, USER, null))).hasSize(2);
        request.put("title", "Zweite Prüfung");
        request.put("defectId", null);
        Assertions.assertThat(json(call(HttpMethod.PUT, "tasks/" + copy.get("id").asText(), ADMIN, request)).get("title").asText())
                .isEqualTo("Zweite Prüfung");
        JsonNode unchanged = json(call(HttpMethod.GET, "tasks/" + id, USER, null));
        Assertions.assertThat(unchanged.get("signedAt").isNull()).isFalse();
        Assertions.assertThat(unchanged.get("defect").get("id").asText()).isEqualTo(defect);
    }

    @Test
    void testATaskWithoutNameKeepsItsTitleAndUnknownTasksAreNotFound() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        String id = createTask(ask21, null, "Reifen wechseln", List.of()).get("id").asText();

        JsonNode copy = json(call(HttpMethod.POST, "tasks/" + id + "/duplicate", ADMIN, null));
        Assertions.assertThat(copy.get("title").asText()).isEqualTo("Reifen wechseln");
        Assertions.assertThat(copy.get("workshopId").isNull()).isTrue();
        Assertions.assertThat(copy.get("checklist")).isEmpty();
        Assertions.assertThat(json(call(HttpMethod.GET, "aircraft/" + ask21 + "/tasks", USER, null))).hasSize(2);

        Assertions.assertThat(call(HttpMethod.POST, "tasks/unknown/duplicate", ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + id + "/duplicate", ADMIN, Map.of("name", "x".repeat(256))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // --- inventory

    private static Map<String, Object> item(String name, String kind, String counting, Integer quantity) {
        Map<String, Object> item = new HashMap<>();
        item.put("name", name);
        item.put("kind", kind);
        item.put("counting", counting);
        item.put("quantity", quantity);
        item.put("category", "SPARE_PART".equals(kind) ? "AIRCRAFT" : null);
        return item;
    }

    @Test
    void testAdministratorsManageItemsAndEveryoneReceivesGoods() throws Exception {
        Map<String, Object> request = item("Politur", "CONSUMABLE", "COUNT", 3);
        request.put("unit", "Dosen");
        request.put("minQuantity", 2);
        request.put("stocks", List.of(Map.of("location", " Regal A ", "quantity", 3)));
        request.put("aircraftTypes", List.of("ASK 21"));

        Assertions.assertThat(call(HttpMethod.POST, "inventory", USER, request).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<String> created = call(HttpMethod.POST, "inventory", ADMIN, request);
        Assertions.assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode politur = json(created);
        String id = politur.get("id").asText();
        Assertions.assertThat(politur.get("stocks").get(0).get("location").asText()).isEqualTo("Regal A");
        Assertions.assertThat(politur.get("quantity").asInt()).isEqualTo(3);
        // without a category a consumable fits everything and keeps no types
        Assertions.assertThat(politur.get("category").isNull()).isTrue();
        Assertions.assertThat(politur.get("aircraftTypes")).isEmpty();
        Assertions.assertThat(politur.get("status").asText()).isEqualTo("OK");

        // the stock is only raised by goods receipts: the amount received is added
        JsonNode received = json(call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 4)));
        Assertions.assertThat(received.get("quantity").asInt()).isEqualTo(7);
        Assertions.assertThat(received.get("status").asText()).isEqualTo("OK");
        Assertions.assertThat(call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 0)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", -1)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        // never above the highest stock
        Assertions.assertThat(call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 999_999)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        // counting in the list is gone
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + id + "/quantity", USER, Map.of("quantity", 2)).getStatusCode().is2xxSuccessful()).isFalse();

        JsonNode history = json(call(HttpMethod.GET, "inventory/" + id + "/history", USER, null));
        Assertions.assertThat(history).hasSize(2);
        Assertions.assertThat(history.get(0).get("action").asText()).isEqualTo("RECEIVED");
        Assertions.assertThat(history.get(0).get("quantity").asInt()).isEqualTo(7);
        Assertions.assertThat(history.get(0).get("change").asInt()).isEqualTo(4);
        Assertions.assertThat(history.get(0).get("actor").get("name").asText()).isEqualTo("test@test.com");
        Assertions.assertThat(history.get(1).get("action").asText()).isEqualTo("CREATED");
        Assertions.assertThat(history.get(1).get("change").isNull()).isTrue();

        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + id, USER, request).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "inventory/" + id, USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "inventory/" + id, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(json(call(HttpMethod.GET, "inventory", USER, null))).isEmpty();
    }

    @Test
    void testSparePartsFitTypesAndLevelsStayInRange() throws Exception {
        Map<String, Object> request = item("Reifenschlauch 4.00-4", "SPARE_PART", "COUNT", 2);
        request.put("aircraftTypes", List.of("ASK 21", "LS 8"));
        JsonNode part = json(call(HttpMethod.POST, "inventory", ADMIN, request));
        Assertions.assertThat(part.get("aircraftTypes")).hasSize(2);
        Assertions.assertThat(part.get("aircraftTypes").get(0).asText()).isEqualTo("ASK 21");

        request.put("aircraftTypes", List.of("ASK 23"));
        JsonNode updated = json(call(HttpMethod.PUT, "inventory/" + part.get("id").asText(), ADMIN, request));
        Assertions.assertThat(updated.get("aircraftTypes")).hasSize(1);
        Assertions.assertThat(updated.get("aircraftTypes").get(0).asText()).isEqualTo("ASK 23");

        // a fill level defaults to "enough" and ends at 2, unit and minimum are dropped
        Map<String, Object> grease = item("Mehrzweckfett", "CONSUMABLE", "LEVEL", null);
        grease.put("unit", "Dosen");
        grease.put("minQuantity", 1);
        JsonNode level = json(call(HttpMethod.POST, "inventory", ADMIN, grease));
        Assertions.assertThat(level.get("quantity").asInt()).isEqualTo(2);
        Assertions.assertThat(level.get("unit").isNull()).isTrue();
        Assertions.assertThat(level.get("minQuantity").isNull()).isTrue();

        String id = level.get("id").asText();
        // a receipt of a fill level raises it, never lowers it or keeps it
        Assertions.assertThat(call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 2)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> low = item("Mehrzweckfett", "CONSUMABLE", "LEVEL", 0);
        String lowId = json(call(HttpMethod.POST, "inventory", ADMIN, low)).get("id").asText();
        JsonNode raised = json(call(HttpMethod.POST, "inventory/" + lowId + "/receipt", USER, Map.of("quantity", 1)));
        Assertions.assertThat(raised.get("status").asText()).isEqualTo("LOW");
        Assertions.assertThat(call(HttpMethod.POST, "inventory/" + lowId + "/receipt", USER, Map.of("quantity", 3)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(json(call(HttpMethod.GET, "inventory/" + lowId + "/history", USER, null)).get(0).get("change").asInt()).isEqualTo(1);
        Assertions.assertThat(call(HttpMethod.POST, "inventory", ADMIN, item("Lack", "CONSUMABLE", "LEVEL", 5)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "inventory", ADMIN, item(" ", "CONSUMABLE", "COUNT", 1)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testAnItemKeepsItsMasterData() throws Exception {
        Map<String, Object> request = item("Motoröl 15W-50", "CONSUMABLE", "COUNT", 4);
        request.put("unit", "l");
        request.put("supplier", " Flugsportbedarf Meier ");
        request.put("supplierPhone", "+49 6184 12345-0");
        request.put("supplierWebsite", "www.flugsport-meier.de/oel");
        request.put("articleNumber", "AS-1550");
        request.put("price", new BigDecimal("12.5"));
        JsonNode created = json(call(HttpMethod.POST, "inventory", ADMIN, request));
        String id = created.get("id").asText();
        Assertions.assertThat(created.get("supplier").asText()).isEqualTo("Flugsportbedarf Meier");
        Assertions.assertThat(created.get("supplierPhone").asText()).isEqualTo("+49 6184 12345-0");
        // a website without scheme becomes https, so it can be linked
        Assertions.assertThat(created.get("supplierWebsite").asText()).isEqualTo("https://www.flugsport-meier.de/oel");
        Assertions.assertThat(created.get("articleNumber").asText()).isEqualTo("AS-1550");
        Assertions.assertThat(created.get("price").decimalValue()).isEqualByComparingTo("12.50");

        // the copy keeps the master data
        JsonNode copy = json(call(HttpMethod.POST, "inventory/" + id + "/duplicate", ADMIN, Map.of("name", "Motoröl (Kopie)")));
        Assertions.assertThat(copy.get("supplier").asText()).isEqualTo("Flugsportbedarf Meier");
        Assertions.assertThat(copy.get("price").decimalValue()).isEqualByComparingTo("12.50");

        // blank values remove it
        request.put("supplier", " ");
        request.put("supplierPhone", null);
        request.put("supplierWebsite", "");
        request.put("articleNumber", null);
        request.put("price", null);
        JsonNode cleared = json(call(HttpMethod.PUT, "inventory/" + id, ADMIN, request));
        Assertions.assertThat(cleared.get("supplier").isNull()).isTrue();
        Assertions.assertThat(cleared.get("supplierWebsite").isNull()).isTrue();
        Assertions.assertThat(cleared.get("price").isNull()).isTrue();

        for (Map.Entry<String, Object> invalid : List.<Map.Entry<String, Object>>of(Map.entry("supplierWebsite", "javascript:alert(1)"), Map.entry("supplierWebsite", "keine website"),
                Map.entry("supplierPhone", "call me"), Map.entry("price", new BigDecimal("-1")), Map.entry("price", new BigDecimal("1.005")))) {
            Map<String, Object> wrong = new HashMap<>(request);
            wrong.put(invalid.getKey(), invalid.getValue());
            Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + id, ADMIN, wrong).getStatusCode()).as(invalid.toString()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Test
    void testAnItemIsDuplicatedWithoutStockAndHistory() throws Exception {
        Map<String, Object> request = item("Reifenschlauch 4.00-4", "SPARE_PART", "COUNT", 5);
        request.put("unit", "Stück");
        request.put("minQuantity", 1);
        request.put("stocks", List.of(Map.of("location", "Regal B", "quantity", 5)));
        request.put("comment", "Nur für Hauptfahrwerk");
        request.put("aircraftTypes", List.of("ASK 21", "LS 8"));
        String id = json(call(HttpMethod.POST, "inventory", ADMIN, request)).get("id").asText();
        call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 4));

        Assertions.assertThat(call(HttpMethod.POST, "inventory/" + id + "/duplicate", USER, Map.of("name", "Kopie")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<String> duplicated = call(HttpMethod.POST, "inventory/" + id + "/duplicate", ADMIN, Map.of("name", "Reifenschlauch 4.00-4 (Kopie)"));
        Assertions.assertThat(duplicated.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode copy = json(duplicated);
        String copyId = copy.get("id").asText();
        Assertions.assertThat(copyId).isNotEqualTo(id);
        Assertions.assertThat(copy.get("name").asText()).isEqualTo("Reifenschlauch 4.00-4 (Kopie)");
        Assertions.assertThat(copy.get("kind").asText()).isEqualTo("SPARE_PART");
        Assertions.assertThat(copy.get("counting").asText()).isEqualTo("COUNT");
        Assertions.assertThat(copy.get("unit").asText()).isEqualTo("Stück");
        Assertions.assertThat(copy.get("minQuantity").asInt()).isEqualTo(1);
        // the same locations, empty
        Assertions.assertThat(copy.get("stocks").toString()).isEqualTo("[{\"location\":\"Regal B\",\"quantity\":0}]");
        Assertions.assertThat(copy.get("comment").asText()).isEqualTo("Nur für Hauptfahrwerk");
        Assertions.assertThat(copy.get("category").asText()).isEqualTo("AIRCRAFT");
        Assertions.assertThat(copy.get("aircraftTypes").toString()).isEqualTo("[\"ASK 21\",\"LS 8\"]");
        // nothing of the copy has been counted yet
        Assertions.assertThat(copy.get("quantity").asInt()).isZero();
        Assertions.assertThat(copy.get("status").asText()).isEqualTo("EMPTY");

        JsonNode history = json(call(HttpMethod.GET, "inventory/" + copyId + "/history", USER, null));
        Assertions.assertThat(history).hasSize(1);
        Assertions.assertThat(history.get(0).get("action").asText()).isEqualTo("CREATED");
        Assertions.assertThat(json(call(HttpMethod.GET, "inventory/" + id + "/history", USER, null))).hasSize(2);

        // the copy is edited on its own, the original keeps its stock
        request.put("name", "Reifenschlauch 5.00-5");
        request.put("quantity", 2);
        Assertions.assertThat(json(call(HttpMethod.PUT, "inventory/" + copyId, ADMIN, request)).get("name").asText()).isEqualTo("Reifenschlauch 5.00-5");
        JsonNode items = json(call(HttpMethod.GET, "inventory", USER, null));
        Assertions.assertThat(items).hasSize(2);
        Assertions.assertThat(items.get(0).get("name").asText()).isEqualTo("Reifenschlauch 4.00-4");
        Assertions.assertThat(items.get(0).get("quantity").asInt()).isEqualTo(9);
    }

    @Test
    void testAnItemWithoutNameKeepsItsNameAndUnknownItemsAreNotFound() throws Exception {
        String id = json(call(HttpMethod.POST, "inventory", ADMIN, item("Mehrzweckfett", "CONSUMABLE", "LEVEL", 1))).get("id").asText();

        JsonNode copy = json(call(HttpMethod.POST, "inventory/" + id + "/duplicate", ADMIN, Map.of("name", "  ")));
        Assertions.assertThat(copy.get("name").asText()).isEqualTo("Mehrzweckfett");
        Assertions.assertThat(copy.get("counting").asText()).isEqualTo("LEVEL");
        Assertions.assertThat(copy.get("quantity").asInt()).isZero();
        Assertions.assertThat(copy.get("category").isNull()).isTrue();
        Assertions.assertThat(json(call(HttpMethod.POST, "inventory/" + id + "/duplicate", ADMIN, null)).get("name").asText()).isEqualTo("Mehrzweckfett");

        Assertions.assertThat(call(HttpMethod.POST, "inventory/unknown/duplicate", ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // --- storage locations

    @Autowired
    private MaintenanceInventoryService inventoryService;

    @Autowired
    private MaintenanceInventoryItemRepository itemRepository;

    private static Map<String, Object> stock(String location, Integer quantity) {
        Map<String, Object> stock = new HashMap<>();
        stock.put("location", location);
        stock.put("quantity", quantity);
        return stock;
    }

    private String stocks(String id) throws Exception {
        StringBuilder result = new StringBuilder();
        json(call(HttpMethod.GET, "inventory", USER, null)).forEach(node -> {
            if (node.get("id").asText().equals(id)) {
                node.get("stocks").forEach(stock -> result.append(stock.get("location").asText()).append('=').append(stock.get("quantity").asInt()).append(' '));
                result.append("total=").append(node.get("quantity").asInt());
            }
        });
        return result.toString();
    }

    @Test
    void testTheStockOfSeveralLocationsAddsUp() throws Exception {
        Map<String, Object> request = item("Motoröl", "CONSUMABLE", "COUNT", 99);
        request.put("stocks", List.of(stock("Regal A", 3), stock("Keller", 5), stock("Anhänger", null)));
        JsonNode oil = json(call(HttpMethod.POST, "inventory", ADMIN, request));
        String id = oil.get("id").asText();
        // the given total is ignored, the locations add up
        Assertions.assertThat(stocks(id)).isEqualTo("Regal A=3 Keller=5 Anhänger=0 total=8");

        // a receipt goes into the chosen location (ignoring case), else into the first one
        call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 4, "location", "keller"));
        call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 1));
        Assertions.assertThat(stocks(id)).isEqualTo("Regal A=4 Keller=9 Anhänger=0 total=13");
        Assertions.assertThat(call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 1, "location", "Dachboden")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // booking out takes from the locations in their order, booking back goes to the first one
        MaintenanceInventoryItem item = itemRepository.findById(id).orElseThrow();
        inventoryService.book(item, 6, null, InventoryHistoryAction.TASK_CONSUMED, InventoryHistoryAction.TASK_RETURNED);
        Assertions.assertThat(stocks(id)).isEqualTo("Regal A=0 Keller=7 Anhänger=0 total=7");
        inventoryService.book(itemRepository.findById(id).orElseThrow(), -2, null, InventoryHistoryAction.TASK_CONSUMED, InventoryHistoryAction.TASK_RETURNED);
        Assertions.assertThat(stocks(id)).isEqualTo("Regal A=2 Keller=7 Anhänger=0 total=9");
        // never below zero
        inventoryService.book(itemRepository.findById(id).orElseThrow(), 20, null, InventoryHistoryAction.TASK_CONSUMED, InventoryHistoryAction.TASK_RETURNED);
        Assertions.assertThat(stocks(id)).isEqualTo("Regal A=0 Keller=0 Anhänger=0 total=0");

        // the same name twice is refused
        request.put("stocks", List.of(stock("Keller", 1), stock(" keller ", 2)));
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + id, ADMIN, request).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + id, ADMIN, Map.of()).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // without locations the given stock counts again
        request.put("stocks", List.of());
        request.put("quantity", 6);
        Assertions.assertThat(json(call(HttpMethod.PUT, "inventory/" + id, ADMIN, request)).get("quantity").asInt()).isEqualTo(6);
        Assertions.assertThat(call(HttpMethod.POST, "inventory/" + id + "/receipt", USER, Map.of("quantity", 1, "location", "Keller")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // a fill level only names its locations
        Map<String, Object> grease = item("Fett", "CONSUMABLE", "LEVEL", 1);
        grease.put("stocks", List.of(stock("Regal A", 7), stock("Winde", null)));
        String greaseId = json(call(HttpMethod.POST, "inventory", ADMIN, grease)).get("id").asText();
        Assertions.assertThat(stocks(greaseId)).isEqualTo("Regal A=0 Winde=0 total=1");
    }

    @Test
    void testAStocktakingCountsEveryLocation() throws Exception {
        Map<String, Object> request = item("Motoröl", "CONSUMABLE", "COUNT", 0);
        request.put("stocks", List.of(stock("Regal A", 3), stock("Keller", 5)));
        String oil = json(call(HttpMethod.POST, "inventory", ADMIN, request)).get("id").asText();

        // locations not counted keep their stock
        JsonNode result = json(call(HttpMethod.POST, "inventory/stocktaking", ADMIN,
                Map.of("counts", List.of(Map.of("itemId", oil, "location", "Keller", "quantity", 2)))));
        Assertions.assertThat(result.get("counted").asInt()).isEqualTo(1);
        Assertions.assertThat(result.get("corrected").asInt()).isEqualTo(1);
        Assertions.assertThat(stocks(oil)).isEqualTo("Regal A=3 Keller=2 total=5");
        JsonNode history = json(call(HttpMethod.GET, "inventory/" + oil + "/history", USER, null));
        Assertions.assertThat(history.get(0).get("action").asText()).isEqualTo("STOCKTAKEN");
        Assertions.assertThat(history.get(0).get("change").asInt()).isEqualTo(-3);

        // stock moved from one shelf to the other is a correction, although the total stays
        result = json(call(HttpMethod.POST, "inventory/stocktaking", ADMIN, Map.of("counts", List.of(
                Map.of("itemId", oil, "location", "Regal A", "quantity", 1), Map.of("itemId", oil, "location", "keller", "quantity", 4)))));
        Assertions.assertThat(result.get("counted").asInt()).isEqualTo(1);
        Assertions.assertThat(result.get("corrected").asInt()).isEqualTo(1);
        Assertions.assertThat(stocks(oil)).isEqualTo("Regal A=1 Keller=4 total=5");

        // per location: without location, an unknown one or a location twice is refused
        for (List<Map<String, Object>> counts : List.of(List.<Map<String, Object>>of(Map.of("itemId", oil, "quantity", 1)),
                List.<Map<String, Object>>of(Map.of("itemId", oil, "location", "Dachboden", "quantity", 1)),
                List.<Map<String, Object>>of(Map.of("itemId", oil, "location", "Keller", "quantity", 1), Map.of("itemId", oil, "location", "Keller", "quantity", 2)))) {
            Assertions.assertThat(call(HttpMethod.POST, "inventory/stocktaking", ADMIN, Map.of("counts", counts)).getStatusCode())
                    .as(counts.toString()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        Assertions.assertThat(stocks(oil)).isEqualTo("Regal A=1 Keller=4 total=5");
    }

    // --- stocktaking

    @Test
    void testMaintenanceAdministratorsTakeStockAndCorrectTheStock() throws Exception {
        String oil = json(call(HttpMethod.POST, "inventory", ADMIN, item("Motoröl", "CONSUMABLE", "COUNT", 10))).get("id").asText();
        String cloth = json(call(HttpMethod.POST, "inventory", ADMIN, item("Putztücher", "CONSUMABLE", "COUNT", 4))).get("id").asText();
        String grease = json(call(HttpMethod.POST, "inventory", ADMIN, item("Fett", "CONSUMABLE", "LEVEL", 2))).get("id").asText();
        String untouched = json(call(HttpMethod.POST, "inventory", ADMIN, item("Lack", "CONSUMABLE", "COUNT", 1))).get("id").asText();

        Map<String, Object> request = Map.of("counts", List.of(Map.of("itemId", oil, "quantity", 7), Map.of("itemId", cloth, "quantity", 4),
                Map.of("itemId", grease, "quantity", 1)));
        Assertions.assertThat(call(HttpMethod.POST, "inventory/stocktaking", USER, request).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<String> response = call(HttpMethod.POST, "inventory/stocktaking", ADMIN, request);
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        JsonNode result = json(response);
        Assertions.assertThat(result.get("counted").asInt()).isEqualTo(3);
        Assertions.assertThat(result.get("corrected").asInt()).isEqualTo(2);
        Map<String, Integer> stock = new java.util.HashMap<>();
        result.get("items").forEach(node -> stock.put(node.get("id").asText(), node.get("quantity").asInt()));
        Assertions.assertThat(stock).containsEntry(oil, 7).containsEntry(cloth, 4).containsEntry(grease, 1).containsEntry(untouched, 1);

        // every counted item has an entry with the correction, also when the stock was right
        JsonNode oilHistory = json(call(HttpMethod.GET, "inventory/" + oil + "/history", USER, null));
        Assertions.assertThat(oilHistory.get(0).get("action").asText()).isEqualTo("STOCKTAKEN");
        Assertions.assertThat(oilHistory.get(0).get("change").asInt()).isEqualTo(-3);
        JsonNode clothHistory = json(call(HttpMethod.GET, "inventory/" + cloth + "/history", USER, null));
        Assertions.assertThat(clothHistory.get(0).get("action").asText()).isEqualTo("STOCKTAKEN");
        Assertions.assertThat(clothHistory.get(0).get("change").asInt()).isZero();
        Assertions.assertThat(json(call(HttpMethod.GET, "inventory/" + untouched + "/history", USER, null))).hasSize(1);

        // unknown items, an item twice, levels out of range and empty requests are refused
        Assertions.assertThat(call(HttpMethod.POST, "inventory/stocktaking", ADMIN, Map.of("counts", List.of(Map.of("itemId", "missing", "quantity", 1))))
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "inventory/stocktaking", ADMIN,
                Map.of("counts", List.of(Map.of("itemId", oil, "quantity", 1), Map.of("itemId", oil, "quantity", 2)))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "inventory/stocktaking", ADMIN, Map.of("counts", List.of(Map.of("itemId", grease, "quantity", 3))))
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "inventory/stocktaking", ADMIN, Map.of("counts", List.of())).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        // nothing of a refused request was saved
        Assertions.assertThat(json(call(HttpMethod.GET, "inventory/" + oil + "/history", USER, null))).hasSize(2);
    }
}
