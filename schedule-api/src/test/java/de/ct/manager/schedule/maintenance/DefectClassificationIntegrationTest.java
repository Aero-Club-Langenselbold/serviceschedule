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

/** Classifications of defects: maintenance administrators keep them, every member chooses one, the priority stays the defect's own. */
@SuppressWarnings("null")
@Sql(statements = { "DELETE FROM user_achievement", "DELETE FROM maintenance_defect_event", "DELETE FROM maintenance_defect_assignee", "DELETE FROM maintenance_defect",
    "DELETE FROM maintenance_defect_classification", "DELETE FROM maintenance_aircraft" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class DefectClassificationIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private static Map<String, Object> classification(String id, String name, String priority) {
        Map<String, Object> classification = new HashMap<>();
        classification.put("id", id);
        classification.put("name", name);
        classification.put("priority", priority);
        return classification;
    }

    private ResponseEntity<String> save(UserRole role, List<Map<String, Object>> classifications) {
        return call(HttpMethod.PUT, "maintenance/defect-classifications", role, Map.of("classifications", classifications));
    }

    /** Name per id, in the order of the list. */
    private Map<String, String> saveThree() throws Exception {
        ResponseEntity<String> saved = save(ADMIN, List.of(classification(null, "Lackschäden", "LOW"), classification(null, "Unklar", "HIGH"),
                classification(null, "Piloteninfos", "NORMAL")));
        Assertions.assertThat(saved.getStatusCode()).as(saved.getBody()).isEqualTo(HttpStatus.OK);
        Map<String, String> ids = new HashMap<>();
        json(saved).forEach(row -> ids.put(row.get("name").asString(), row.get("id").asString()));
        return ids;
    }

    private String aircraft() throws Exception {
        return json(call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"))).get("id").asString();
    }

    private static Map<String, Object> defect(String title, String priority, String classificationId) {
        Map<String, Object> defect = new HashMap<>();
        defect.put("title", title);
        defect.put("priority", priority);
        defect.put("classificationId", classificationId);
        return defect;
    }

    private List<String> names() throws Exception {
        List<String> names = new ArrayList<>();
        json(call(HttpMethod.GET, "maintenance/defect-classifications", USER, null)).forEach(row -> names.add(row.get("name").asString() + ":" + row.get("priority").asString()));
        return names;
    }

    @Test
    void testMaintenanceAdministratorsKeepTheListEveryMemberReadsIt() throws Exception {
        Map<String, String> ids = saveThree();
        Assertions.assertThat(names()).containsExactly("Lackschäden:LOW", "Unklar:HIGH", "Piloteninfos:NORMAL");
        Assertions.assertThat(save(USER, List.of()).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // renamed, reordered, one new, one gone
        ResponseEntity<String> saved = save(ADMIN, List.of(classification(ids.get("Piloteninfos"), "Pilotenhinweise", "NORMAL"),
                classification(ids.get("Lackschäden"), "Lackschäden", "LOW"), classification(null, "Reifen", "HIGH")));
        Assertions.assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(names()).containsExactly("Pilotenhinweise:NORMAL", "Lackschäden:LOW", "Reifen:HIGH");
        Assertions.assertThat(json(saved).get(0).get("id").asString()).isEqualTo(ids.get("Piloteninfos"));
    }

    @Test
    void testInvalidListsChangeNothing() throws Exception {
        Map<String, String> ids = saveThree();
        Assertions.assertThat(save(ADMIN, List.of(classification(null, "Unklar", "HIGH"), classification(null, "unklar ", "LOW"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(save(ADMIN, List.of(classification(null, " ", "HIGH"))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(save(ADMIN, List.of(classification("unknown", "x", "HIGH"))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(save(ADMIN, List.of(classification(ids.get("Unklar"), "a", "HIGH"), classification(ids.get("Unklar"), "b", "LOW"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        // the lowest priority is gone
        Assertions.assertThat(save(ADMIN, List.of(classification(null, "x", "VERY_LOW"))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(names()).containsExactly("Lackschäden:LOW", "Unklar:HIGH", "Piloteninfos:NORMAL");
    }

    @Test
    void testADefectNamesItsClassificationAndKeepsItsOwnPriority() throws Exception {
        Map<String, String> ids = saveThree();
        String aircraft = aircraft();
        // the form presets the priority, the member may change it: the server keeps what is sent
        ResponseEntity<String> reported = call(HttpMethod.POST, "maintenance/aircraft/" + aircraft + "/defects", USER, defect("Kratzer", "NORMAL", ids.get("Lackschäden")));
        Assertions.assertThat(reported.getStatusCode()).as(reported.getBody()).isEqualTo(HttpStatus.CREATED);
        JsonNode defect = json(reported).get("defect");
        Assertions.assertThat(defect.get("priority").asString()).isEqualTo("NORMAL");
        Assertions.assertThat(defect.at("/classification/name").asString()).isEqualTo("Lackschäden");
        String id = defect.get("id").asString();

        Assertions.assertThat(call(HttpMethod.POST, "maintenance/aircraft/" + aircraft + "/defects", USER, defect("x", "LOW", "unknown")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "maintenance/aircraft/" + aircraft + "/defects", USER, defect("x", "VERY_LOW", null)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // editing replaces it; a change is logged
        JsonNode updated = json(call(HttpMethod.PUT, "maintenance/defects/" + id, USER, defect("Kratzer", "HIGH", ids.get("Unklar"))));
        Assertions.assertThat(updated.at("/defect/classification/name").asString()).isEqualTo("Unklar");
        Assertions.assertThat(updated.get("events").findValuesAsString("action")).contains("UPDATED");
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/defect-classifications", USER, null)).get(1).get("defectCount").asLong()).isOne();

        // deleting the classification keeps the defect without one
        Assertions.assertThat(save(ADMIN, List.of(classification(ids.get("Lackschäden"), "Lackschäden", "LOW"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode list = json(call(HttpMethod.GET, "maintenance/defects?aircraftId=" + aircraft, USER, null));
        Assertions.assertThat(list.get(0).get("classification").isNull()).isTrue();
        Assertions.assertThat(list.get(0).get("priority").asString()).isEqualTo("HIGH");
    }
}
