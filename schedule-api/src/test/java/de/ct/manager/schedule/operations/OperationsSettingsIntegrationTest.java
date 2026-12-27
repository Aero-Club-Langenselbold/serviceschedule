package de.ct.manager.schedule.operations;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/**
 * The settings of the flight operations: directions, sectors, contacts, documents and where the ropes lie. Operations
 * administrators keep them; documents are read by flight directors and operations administrators.
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class OperationsSettingsIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO winch_rope (id, version, name, position, active, launch_offset, retirement_key) VALUES "
                + "('os-fabric', 0, 'Stoffseil', 0, TRUE, 0, ''), ('os-steel', 0, 'Stahlseil', 1, TRUE, 0, '')");
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("operations_direction_rope", "operations_direction", "operations_sector", "operations_contact", "operations_document_content",
                "operations_document", "winch_rope_retirement_incident", "winch_rope_retirement", "winch_rope", "winch_rope_position",
                "operations_role_service", "participant_service", "participant", "service")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("UPDATE operations_setting SET rope_positions_follow_direction = FALSE");
    }

    // --- helpers

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode ok(HttpMethod method, String path, Object body) throws Exception {
        ResponseEntity<String> response = call(method, path, ADMIN, body);
        expectStatus(response, HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private static void expectStatus(ResponseEntity<?> response, HttpStatus status) {
        Assertions.assertThat(response.getStatusCode()).as(String.valueOf(response.getBody())).isEqualTo(status);
    }

    private static Map<String, Object> item(String id, String name) {
        Map<String, Object> item = new HashMap<>();
        item.put("id", id);
        item.put("name", name);
        return item;
    }

    private static List<String> names(JsonNode list) {
        return list.valueStream().map(node -> node.get("name").asString()).toList();
    }

    private ResponseEntity<String> upload(String title, byte[] content, String contentType, String name) {
        HttpHeaders headers = createHeadersWithToken(ADMIN);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        HttpHeaders part = new HttpHeaders();
        part.setContentType(MediaType.parseMediaType(contentType));
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("title", title);
        form.add("file", new HttpEntity<>(new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return name;
            }
        }, part));
        return restTemplate.exchange(createURLWithPort("operations/settings/documents"), HttpMethod.POST, new HttpEntity<>(form, headers), String.class);
    }

    // --- tests

    @Test
    void testOnlyOperationsAdministratorsKeepTheSettings() {
        expectStatus(call(HttpMethod.GET, "operations/settings", USER, null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "operations/settings/directions", USER, Map.of("directions", List.of(item(null, "25")))), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "operations/settings/sectors", USER, Map.of("sectors", List.of())), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "operations/settings/contacts", USER, Map.of("contacts", List.of())), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "operations/settings/rope-positions", USER, Map.of("positions", List.of())), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.PUT, "operations/settings/rope-assignment", USER, Map.of("followDirection", false, "fixed", List.of(), "directions", List.of())),
                HttpStatus.FORBIDDEN);
    }

    @Test
    void testListsAreReplacedKeepingTheirIds() throws Exception {
        JsonNode saved = ok(HttpMethod.PUT, "operations/settings/directions", Map.of("directions", List.of(item(null, "25"), item(null, "07"))));
        Assertions.assertThat(names(saved.get("directions"))).containsExactly("25", "07");
        String id25 = saved.at("/directions/0/id").asString();
        String id07 = saved.at("/directions/1/id").asString();

        // swapping the names of kept entries does not break the unique names
        saved = ok(HttpMethod.PUT, "operations/settings/directions", Map.of("directions", List.of(item(id25, "07"), item(id07, "25"), item(null, "34"))));
        Assertions.assertThat(names(saved.get("directions"))).containsExactly("07", "25", "34");
        Assertions.assertThat(saved.at("/directions/0/id").asString()).isEqualTo(id25);

        saved = ok(HttpMethod.PUT, "operations/settings/directions", Map.of("directions", List.of(item(id07, "25"))));
        Assertions.assertThat(names(saved.get("directions"))).containsExactly("25");

        expectStatus(call(HttpMethod.PUT, "operations/settings/directions", ADMIN, Map.of("directions", List.of(item(null, "25"), item(null, " 25 ")))),
                HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.PUT, "operations/settings/directions", ADMIN, Map.of("directions", List.of(item("unknown", "25")))), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.PUT, "operations/settings/directions", ADMIN, Map.of("directions", List.of(item(null, " ")))), HttpStatus.BAD_REQUEST);

        Map<String, Object> sector = item(null, "Sektor Nord");
        sector.put("description", "  bis FL 75  ");
        saved = ok(HttpMethod.PUT, "operations/settings/sectors", Map.of("sectors", List.of(sector, item(null, "Sektor Süd"))));
        Assertions.assertThat(names(saved.get("sectors"))).containsExactly("Sektor Nord", "Sektor Süd");
        Assertions.assertThat(saved.at("/sectors/0/description").asString()).isEqualTo("bis FL 75");

        Map<String, Object> tower = item(null, "Langen Information");
        tower.put("kind", "CONTACT");
        tower.put("phone", "+49 (0)6103 / 707-0");
        Map<String, Object> emergency = item(null, "Rettungsdienst");
        emergency.put("kind", "EMERGENCY");
        emergency.put("phone", "112");
        saved = ok(HttpMethod.PUT, "operations/settings/contacts", Map.of("contacts", List.of(emergency, tower)));
        Assertions.assertThat(names(saved.get("contacts"))).containsExactly("Rettungsdienst", "Langen Information");
        Assertions.assertThat(saved.at("/contacts/0/kind").asString()).isEqualTo("EMERGENCY");

        tower.put("phone", "call me");
        expectStatus(call(HttpMethod.PUT, "operations/settings/contacts", ADMIN, Map.of("contacts", List.of(tower))), HttpStatus.BAD_REQUEST);
    }

    @Test
    void testRopesLieWhereTheDirectionSays() throws Exception {
        JsonNode saved = ok(HttpMethod.PUT, "operations/settings/rope-positions", Map.of("positions", List.of(item(null, "links"), item(null, "rechts"))));
        String left = saved.at("/ropePositions/0/id").asString();
        String right = saved.at("/ropePositions/1/id").asString();
        saved = ok(HttpMethod.PUT, "operations/settings/directions", Map.of("directions", List.of(item(null, "25"), item(null, "07"))));
        String d25 = saved.at("/directions/0/id").asString();
        String d07 = saved.at("/directions/1/id").asString();

        Map<String, Object> request = Map.of("followDirection", true,
                "fixed", List.of(Map.of("ropeId", "os-fabric", "positionId", left), Map.of("ropeId", "os-steel", "positionId", right)),
                "directions", List.of(
                        Map.of("directionId", d25, "ropes", List.of(Map.of("ropeId", "os-fabric", "positionId", left), Map.of("ropeId", "os-steel", "positionId", right))),
                        Map.of("directionId", d07, "ropes", List.of(Map.of("ropeId", "os-fabric", "positionId", right), Map.of("ropeId", "os-steel", "positionId", left)))));
        saved = ok(HttpMethod.PUT, "operations/settings/rope-assignment", request);
        Assertions.assertThat(saved.get("ropePositionsFollowDirection").asBoolean()).isTrue();
        Assertions.assertThat(saved.at("/ropes/0/positionId").asString()).isEqualTo(left);
        // in the order of the positions
        Assertions.assertThat(saved.at("/directions/1/ropes/0/ropeId").asString()).isEqualTo("os-steel");
        Assertions.assertThat(saved.at("/directions/1/ropes/0/positionId").asString()).isEqualTo(left);

        // without positions of their own the ropes belong where the first direction has them, so their counters have a place
        Map<String, Object> withoutFixed = new java.util.HashMap<>(request);
        withoutFixed.put("fixed", List.of());
        saved = ok(HttpMethod.PUT, "operations/settings/rope-assignment", withoutFixed);
        Assertions.assertThat(saved.at("/ropes/0/positionId").asString()).isEqualTo(left);
        Assertions.assertThat(saved.at("/ropes/1/positionId").asString()).isEqualTo(right);

        // two ropes in one position, unknown ropes and directions
        expectStatus(call(HttpMethod.PUT, "operations/settings/rope-assignment", ADMIN, Map.of("followDirection", false,
                "fixed", List.of(Map.of("ropeId", "os-fabric", "positionId", left), Map.of("ropeId", "os-steel", "positionId", left)), "directions", List.of())),
                HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.PUT, "operations/settings/rope-assignment", ADMIN, Map.of("followDirection", false,
                "fixed", List.of(Map.of("ropeId", "unknown", "positionId", left)), "directions", List.of())), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.PUT, "operations/settings/rope-assignment", ADMIN, Map.of("followDirection", false,
                "fixed", List.of(), "directions", List.of(Map.of("directionId", "unknown", "ropes", List.of())))), HttpStatus.BAD_REQUEST);

        // a retired rope hands its places to the rope that takes its place
        expectStatus(call(HttpMethod.POST, "maintenance/winch/settings/ropes/os-fabric/retire", ADMIN, Map.of()), HttpStatus.OK);
        saved = ok(HttpMethod.GET, "operations/settings", null);
        JsonNode successor = saved.get("ropes").valueStream().filter(rope -> rope.get("name").asString().equals("Stoffseil")).findFirst().orElseThrow();
        Assertions.assertThat(successor.get("id").asString()).isNotEqualTo("os-fabric");
        Assertions.assertThat(successor.get("positionId").asString()).isEqualTo(left);
        Assertions.assertThat(saved.at("/directions/1/ropes/1/ropeId").asString()).isEqualTo(successor.get("id").asString());

        // removing a position frees its ropes
        saved = ok(HttpMethod.PUT, "operations/settings/rope-positions", Map.of("positions", List.of(item(right, "rechts"))));
        Assertions.assertThat(saved.get("ropes").valueStream().filter(rope -> rope.get("positionId").isNull()).count()).isEqualTo(1);
        Assertions.assertThat(saved.at("/directions/0/ropes").size()).isEqualTo(1);
    }

    @Test
    void testDocumentsAreReadByFlightDirectorsOnly() throws Exception {
        expectStatus(upload("Handbuch", "%PDF-1.4 x".getBytes(StandardCharsets.UTF_8), "application/pdf", "handbuch.pdf"), HttpStatus.CREATED);
        expectStatus(upload("Notizen", "Bitte lesen".getBytes(StandardCharsets.UTF_8), "text/plain", "notizen.txt"), HttpStatus.CREATED);
        expectStatus(upload(" ", "x".getBytes(StandardCharsets.UTF_8), "text/plain", "x.txt"), HttpStatus.BAD_REQUEST);
        expectStatus(upload("Programm", "MZ".getBytes(StandardCharsets.UTF_8), "application/x-msdownload", "x.exe"), HttpStatus.BAD_REQUEST);

        JsonNode saved = ok(HttpMethod.GET, "operations/settings", null);
        Assertions.assertThat(saved.get("documents").valueStream().map(document -> document.get("title").asString()).toList()).containsExactly("Handbuch", "Notizen");
        String manual = saved.at("/documents/0/id").asString();
        String notes = saved.at("/documents/1/id").asString();
        Assertions.assertThat(saved.at("/documents/0/uploadedBy/name").isMissingNode()).isFalse();

        saved = ok(HttpMethod.PUT, "operations/settings/documents/order", Map.of("ids", List.of(notes, manual)));
        Assertions.assertThat(saved.at("/documents/0/id").asString()).isEqualTo(notes);
        expectStatus(call(HttpMethod.PUT, "operations/settings/documents/order", ADMIN, Map.of("ids", List.of(notes))), HttpStatus.BAD_REQUEST);
        saved = ok(HttpMethod.PUT, "operations/settings/documents/" + manual, Map.of("title", "Betriebshandbuch"));
        Assertions.assertThat(saved.at("/documents/1/title").asString()).isEqualTo("Betriebshandbuch");

        ResponseEntity<byte[]> download = restTemplate.exchange(createURLWithPort("operations/documents/" + manual), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(ADMIN)), byte[].class);
        expectStatus(download, HttpStatus.OK);
        Assertions.assertThat(new String(download.getBody(), StandardCharsets.UTF_8)).isEqualTo("%PDF-1.4 x");
        Assertions.assertThat(download.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
        Assertions.assertThat(download.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");

        // a member without the role of a flight director
        expectStatus(call(HttpMethod.GET, "operations/documents/" + manual, USER, null), HttpStatus.FORBIDDEN);
        // ... and with it
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('os-bl', 0, 'Betriebsleiter', false)");
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES ('os-tina', 0, 'Tina', 'Test', 'test@test.com', '1990-01-01')");
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id) VALUES ('os-tina', 'os-bl')");
        ok(HttpMethod.PUT, "operations/settings/roles", Map.of("flightDirectorServiceIds", List.of("os-bl"), "flightInstructorServiceIds", List.of()));
        expectStatus(call(HttpMethod.GET, "operations/documents/" + manual, USER, null), HttpStatus.OK);

        saved = ok(HttpMethod.DELETE, "operations/settings/documents/" + manual, null);
        Assertions.assertThat(saved.get("documents").size()).isEqualTo(1);
        expectStatus(call(HttpMethod.GET, "operations/documents/" + manual, ADMIN, null), HttpStatus.NOT_FOUND);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM operations_document_content", Integer.class)).isEqualTo(1);
    }
}
