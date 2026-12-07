package de.ct.manager.schedule.maintenance;

import java.util.ArrayList;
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

/** Material of the inventory recorded on tasks and defects. */
@SuppressWarnings("null") // null warnings in assertions are false-positives
@Sql(statements = {
    "DELETE FROM maintenance_material_usage",
    "DELETE FROM maintenance_inventory_history", "DELETE FROM maintenance_inventory_item_aircraft_type", "DELETE FROM maintenance_inventory_item",
    "DELETE FROM user_notification", "DELETE FROM maintenance_defect_event", "DELETE FROM maintenance_defect_assignee", "DELETE FROM maintenance_defect",
    "DELETE FROM maintenance_task_history", "DELETE FROM maintenance_task_note", "DELETE FROM maintenance_task_checklist_item", "DELETE FROM maintenance_task",
    "DELETE FROM maintenance_aircraft", "DELETE FROM user_achievement"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MaintenanceMaterialIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("maintenance/" + path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private String create(String path, Map<String, Object> body) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, path, ADMIN, body);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode created = json(response);
        return (created.has("events") ? created.get("defect") : created).get("id").asText();
    }

    private String item(String name, String kind, String counting, Integer quantity, List<String> aircraftTypes) throws Exception {
        Map<String, Object> item = new HashMap<>();
        item.put("name", name);
        item.put("kind", kind);
        item.put("counting", counting);
        item.put("quantity", quantity);
        item.put("unit", "COUNT".equals(counting) ? "l" : null);
        item.put("category", "SPARE_PART".equals(kind) ? "AIRCRAFT" : null);
        item.put("aircraftTypes", aircraftTypes);
        return create("inventory", item);
    }

    private String task(String aircraftId) throws Exception {
        return create("aircraft/" + aircraftId + "/tasks", Map.of("title", "Ölwechsel", "level", "BEGINNER"));
    }

    private String defect(String aircraftId) throws Exception {
        return create("aircraft/" + aircraftId + "/defects", Map.of("title", "Reifen platt", "priority", "NORMAL"));
    }

    private static Map<String, Object> usage(String itemId, Integer quantity) {
        Map<String, Object> body = new HashMap<>();
        body.put("itemId", itemId);
        body.put("quantity", quantity);
        return body;
    }

    private int stock(String itemId) throws Exception {
        for (JsonNode item : json(call(HttpMethod.GET, "inventory", USER, null))) {
            if (item.get("id").asText().equals(itemId)) {
                return item.get("quantity").asInt();
            }
        }
        throw new AssertionError("Item " + itemId + " not found");
    }

    private List<String> stockHistory(String itemId) throws Exception {
        List<String> history = new ArrayList<>();
        json(call(HttpMethod.GET, "inventory/" + itemId + "/history", USER, null))
                .forEach(entry -> history.add(entry.get("action").asText() + ":" + entry.get("quantity").asInt()));
        return history;
    }

    @Test
    void testMaterialOfTaskIsBookedOutOfAndBackIntoTheStock() throws Exception {
        String aircraft = create("aircraft", Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        String oil = item("Motoröl", "CONSUMABLE", "COUNT", 10, null);
        String grease = item("Fett", "CONSUMABLE", "LEVEL", 2, null);
        String task = task(aircraft);

        JsonNode detail = json(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage(oil, 3)));
        Assertions.assertThat(detail.get("materials")).hasSize(1);
        JsonNode line = detail.get("materials").get(0);
        Assertions.assertThat(line.get("name").asText()).isEqualTo("Motoröl");
        Assertions.assertThat(line.get("unit").asText()).isEqualTo("l");
        Assertions.assertThat(line.get("quantity").asInt()).isEqualTo(3);
        Assertions.assertThat(line.get("editable").asBoolean()).isTrue();
        Assertions.assertThat(detail.get("history").get(0).get("action").asText()).isEqualTo("MATERIAL_ADDED");
        Assertions.assertThat(stock(oil)).isEqualTo(7);

        // LEVEL items are only noted, a quantity is ignored
        detail = json(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage(grease, 5)));
        Assertions.assertThat(detail.get("materials").get(1).get("quantity").isNull()).isTrue();
        Assertions.assertThat(stock(grease)).isEqualTo(2);

        String lineId = line.get("id").asText();
        detail = json(call(HttpMethod.PUT, "tasks/" + task + "/materials/" + lineId, USER, Map.of("quantity", 5)));
        Assertions.assertThat(detail.get("materials").get(0).get("quantity").asInt()).isEqualTo(5);
        Assertions.assertThat(stock(oil)).isEqualTo(5);
        detail = json(call(HttpMethod.PUT, "tasks/" + task + "/materials/" + lineId, ADMIN, Map.of("quantity", 4)));
        Assertions.assertThat(stock(oil)).isEqualTo(6);
        Assertions.assertThat(stockHistory(oil)).containsExactly("TASK_RETURNED:6", "TASK_CONSUMED:5", "TASK_CONSUMED:7", "CREATED:10");

        String greaseLine = detail.get("materials").get(1).get("id").asText();
        Assertions.assertThat(call(HttpMethod.PUT, "tasks/" + task + "/materials/" + greaseLine, USER, Map.of("quantity", 1)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        detail = json(call(HttpMethod.DELETE, "tasks/" + task + "/materials/" + greaseLine, USER, null));
        Assertions.assertThat(detail.get("materials")).hasSize(1);

        // a signed off task is locked
        call(HttpMethod.POST, "tasks/" + task + "/start", USER, null);
        call(HttpMethod.POST, "tasks/" + task + "/finish", USER, null);
        detail = json(call(HttpMethod.POST, "tasks/" + task + "/sign", ADMIN, null));
        Assertions.assertThat(detail.get("materials").get(0).get("editable").asBoolean()).isFalse();
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage(oil, 1)).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(call(HttpMethod.DELETE, "tasks/" + task + "/materials/" + lineId, ADMIN, null).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // deleting the task books its material back
        Assertions.assertThat(call(HttpMethod.DELETE, "tasks/" + task, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(stock(oil)).isEqualTo(10);
        Assertions.assertThat(stockHistory(oil).get(0)).isEqualTo("TASK_RETURNED:10");
    }

    @Test
    void testOnlyTheRecorderAndAdministratorsChangeMaterial() throws Exception {
        String aircraft = create("aircraft", Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        String oil = item("Motoröl", "CONSUMABLE", "COUNT", 10, null);
        String task = task(aircraft);

        String lineId = json(call(HttpMethod.POST, "tasks/" + task + "/materials", ADMIN, usage(oil, 2))).get("materials").get(0).get("id").asText();
        JsonNode asUser = json(call(HttpMethod.GET, "tasks/" + task, USER, null));
        Assertions.assertThat(asUser.get("materials").get(0).get("editable").asBoolean()).isFalse();
        Assertions.assertThat(call(HttpMethod.PUT, "tasks/" + task + "/materials/" + lineId, USER, Map.of("quantity", 1)).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "tasks/" + task + "/materials/" + lineId, USER, null).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(stock(oil)).isEqualTo(8);
    }

    @Test
    void testInvalidMaterialIsRejected() throws Exception {
        String aircraft = create("aircraft", Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        String oil = item("Motoröl", "CONSUMABLE", "COUNT", 10, null);
        String wheel = item("Rad LS 8", "SPARE_PART", "COUNT", 1, List.of("LS 8"));
        String task = task(aircraft);

        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage(oil, null)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage(oil, 0)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage("unknown", 1)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage(wheel, 1)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "tasks/" + task + "/materials/unknown", USER, Map.of("quantity", 1)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        // a line of another task is not found through this one
        String other = task(aircraft);
        String lineId = json(call(HttpMethod.POST, "tasks/" + other + "/materials", USER, usage(oil, 1))).get("materials").get(0).get("id").asText();
        Assertions.assertThat(call(HttpMethod.DELETE, "tasks/" + task + "/materials/" + lineId, USER, null).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(stock(oil)).isEqualTo(9);
    }

    @Test
    void testSparePartsFitOnlyTheirCategory() throws Exception {
        String winch = create("aircraft", Map.of("category", "OTHER", "type", "Winde", "registration", "Winde 1"));
        String aircraftPart = item("Batterie", "SPARE_PART", "COUNT", 2, null);
        Map<String, Object> request = new HashMap<>(Map.of("name", "Sollbruchstelle", "kind", "SPARE_PART", "counting", "COUNT", "quantity", 5,
                "category", "OTHER"));
        String winchPart = create("inventory", request);
        String task = task(winch);

        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage(aircraftPart, 1)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + task + "/materials", USER, usage(winchPart, 1)).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        // spare parts need a category, consumables may go without one
        request.remove("category");
        Assertions.assertThat(call(HttpMethod.POST, "inventory", ADMIN, request).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        request.put("kind", "CONSUMABLE");
        Assertions.assertThat(json(call(HttpMethod.POST, "inventory", ADMIN, request)).get("category").isNull()).isTrue();
    }

    @Test
    void testConsumablesOfACategoryFitOnlyIt() throws Exception {
        String winch = create("aircraft", Map.of("category", "OTHER", "type", "Winde", "registration", "Winde 1"));
        String glider = create("aircraft", Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        Map<String, Object> request = new HashMap<>(Map.of("name", "Seilfett", "kind", "CONSUMABLE", "counting", "COUNT", "quantity", 5,
                "category", "OTHER", "aircraftTypes", List.of(" Winde ")));
        JsonNode created = json(call(HttpMethod.POST, "inventory", ADMIN, request));
        Assertions.assertThat(created.get("category").asText()).isEqualTo("OTHER");
        Assertions.assertThat(created.get("aircraftTypes").get(0).asText()).isEqualTo("Winde");
        String grease = created.get("id").asText();
        String cleaner = item("Reiniger", "CONSUMABLE", "COUNT", 5, null);

        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + task(winch) + "/materials", USER, usage(grease, 1)).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        String gliderTask = task(glider);
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + gliderTask + "/materials", USER, usage(grease, 1)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        // a consumable without category fits everything
        Assertions.assertThat(call(HttpMethod.POST, "tasks/" + gliderTask + "/materials", USER, usage(cleaner, 1)).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        Assertions.assertThat(stock(grease)).isEqualTo(4);

        // types only within a category: removing it drops them
        request.remove("category");
        JsonNode general = json(call(HttpMethod.PUT, "inventory/" + grease, ADMIN, request));
        Assertions.assertThat(general.get("category").isNull()).isTrue();
        Assertions.assertThat(general.get("aircraftTypes")).isEmpty();
    }

    @Test
    void testMaterialOfDefectIsLoggedAndBooked() throws Exception {
        String aircraft = create("aircraft", Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        String tube = item("Schlauch", "SPARE_PART", "COUNT", 4, List.of("ASK 21"));
        String defect = defect(aircraft);

        JsonNode detail = json(call(HttpMethod.POST, "defects/" + defect + "/materials", USER, usage(tube, 1)));
        Assertions.assertThat(detail.get("materials")).hasSize(1);
        JsonNode last = detail.get("events").get(detail.get("events").size() - 1);
        Assertions.assertThat(last.get("action").asText()).isEqualTo("MATERIAL_ADDED");
        Assertions.assertThat(last.get("content").asText()).isEqualTo("1 l Schlauch");
        Assertions.assertThat(stock(tube)).isEqualTo(3);

        String lineId = detail.get("materials").get(0).get("id").asText();
        detail = json(call(HttpMethod.PUT, "defects/" + defect + "/materials/" + lineId, USER, Map.of("quantity", 2)));
        Assertions.assertThat(detail.get("events").get(detail.get("events").size() - 1).get("action").asText()).isEqualTo("MATERIAL_CHANGED");
        Assertions.assertThat(stock(tube)).isEqualTo(2);
        Assertions.assertThat(stockHistory(tube).get(0)).isEqualTo("DEFECT_CONSUMED:2");

        detail = json(call(HttpMethod.DELETE, "defects/" + defect + "/materials/" + lineId, USER, null));
        Assertions.assertThat(detail.get("materials")).isEmpty();
        Assertions.assertThat(detail.get("events").get(detail.get("events").size() - 1).get("action").asText()).isEqualTo("MATERIAL_REMOVED");
        Assertions.assertThat(stock(tube)).isEqualTo(4);
        Assertions.assertThat(stockHistory(tube).get(0)).isEqualTo("DEFECT_RETURNED:4");

        // deleting the defect books its material back, deleting the item keeps the line
        call(HttpMethod.POST, "defects/" + defect + "/materials", USER, usage(tube, 3));
        Assertions.assertThat(call(HttpMethod.DELETE, "defects/" + defect, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(stock(tube)).isEqualTo(4);

        String other = defect(aircraft);
        call(HttpMethod.POST, "defects/" + other + "/materials", USER, usage(tube, 1));
        call(HttpMethod.DELETE, "inventory/" + tube, ADMIN, null);
        JsonNode kept = json(call(HttpMethod.GET, "defects/" + other, USER, null)).get("materials").get(0);
        Assertions.assertThat(kept.get("name").asText()).isEqualTo("Schlauch");
        Assertions.assertThat(kept.get("itemId").isNull()).isTrue();
        Assertions.assertThat(kept.get("counting").isNull()).isTrue();
    }
}
