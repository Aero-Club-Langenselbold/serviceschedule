package de.ct.manager.schedule.maintenance;

import java.util.ArrayList;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** Compound material of the inventory: links between items, set in one of them, valid for both. */
@SuppressWarnings("null") // null warnings in assertions are false-positives
@Sql(statements = {
    "DELETE FROM maintenance_inventory_compatibility", "DELETE FROM maintenance_inventory_history", "DELETE FROM maintenance_inventory_item_aircraft_type",
    "DELETE FROM maintenance_inventory_item"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class InventoryCompatibilityIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("maintenance/" + path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private static Map<String, Object> item(String name, List<String> compatible) {
        Map<String, Object> item = new HashMap<>();
        item.put("name", name);
        item.put("kind", "SPARE_PART");
        item.put("counting", "COUNT");
        item.put("quantity", 10);
        item.put("category", "OTHER");
        item.put("compatibleItemIds", compatible);
        return item;
    }

    private String create(String name, List<String> compatible) throws Exception {
        ResponseEntity<String> created = call(HttpMethod.POST, "inventory", ADMIN, item(name, compatible));
        Assertions.assertThat(created.getStatusCode()).as(created.getBody()).isEqualTo(HttpStatus.CREATED);
        return json(created).get("id").asText();
    }

    /** The items each item works with, as the list of the inventory shows them. */
    private Map<String, List<String>> links() throws Exception {
        Map<String, List<String>> links = new HashMap<>();
        for (JsonNode item : json(call(HttpMethod.GET, "inventory", USER, null))) {
            List<String> ids = new ArrayList<>();
            item.get("compatibleItemIds").forEach(id -> ids.add(id.asText()));
            links.put(item.get("id").asText(), ids);
        }
        return links;
    }

    @Test
    void testALinkSetInOneItemCountsForBoth() throws Exception {
        String nut = create("Mutter A", null);
        String bolt = create("Schraube B", List.of(nut));
        String washer = create("Scheibe C", List.of(bolt));

        Map<String, List<String>> links = links();
        Assertions.assertThat(links.get(nut)).containsExactly(bolt);
        Assertions.assertThat(links.get(bolt)).containsExactlyInAnyOrder(nut, washer);
        // not transitive: the nut and the washer were never linked
        Assertions.assertThat(links.get(washer)).containsExactly(bolt);
        // stored once per pair
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM maintenance_inventory_compatibility", Integer.class)).isEqualTo(2);

        // linking from the other side again changes nothing
        Map<String, Object> request = item("Mutter A", List.of(bolt));
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + nut, ADMIN, request).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM maintenance_inventory_compatibility", Integer.class)).isEqualTo(2);

        // without the list (null) the links stay, a list replaces them wherever they were set
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + washer, ADMIN, item("Scheibe C", null)).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(links().get(washer)).containsExactly(bolt);
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + bolt, ADMIN, item("Schraube B", List.of(washer))).getStatusCode()).isEqualTo(HttpStatus.OK);
        links = links();
        Assertions.assertThat(links.get(nut)).isEmpty();
        Assertions.assertThat(links.get(bolt)).containsExactly(washer);
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + washer, ADMIN, item("Scheibe C", List.of())).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(links().values()).allMatch(List::isEmpty);
    }

    @Test
    void testOnlyMaintenanceAdministratorsLinkKnownOtherItems() throws Exception {
        String nut = create("Mutter A", null);
        String bolt = create("Schraube B", null);

        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + nut, USER, item("Mutter A", List.of(bolt))).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + nut, ADMIN, item("Mutter A", List.of(nut))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "inventory/" + nut, ADMIN, item("Mutter A", List.of("unknown"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.POST, "inventory", ADMIN, item("Scheibe C", List.of("unknown"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(links().values()).allMatch(List::isEmpty);
    }

    @Test
    void testDeletingAnItemRemovesItsLinksAndACopyWorksWithTheSameMaterial() throws Exception {
        String nut = create("Mutter A", null);
        String bolt = create("Schraube B", List.of(nut));

        String copy = json(call(HttpMethod.POST, "inventory/" + nut + "/duplicate", ADMIN, Map.of("name", "Mutter A2"))).get("id").asText();
        Assertions.assertThat(links().get(copy)).containsExactly(bolt);
        Assertions.assertThat(links().get(bolt)).containsExactlyInAnyOrder(nut, copy);

        Assertions.assertThat(call(HttpMethod.DELETE, "inventory/" + nut, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(links().get(bolt)).containsExactly(copy);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM maintenance_inventory_compatibility", Integer.class)).isEqualTo(1);
    }
}
