package de.ct.manager.schedule.logbook;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The logbook: who writes and changes entries, the links to defects, the material booked from the inventory and photos. */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class LogbookIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;
    private static final String USER_ID = "1234";
    private static final String ADMIN_ID = "5678";
    private static final String OTHER_ID = "9999";
    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, (byte) 0xFF, (byte) 0xD9 };

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Done here rather than with @Sql on the class, which would hide the users seeded by the base class.
    @BeforeEach
    void addOtherUsers() {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('9999', 0, 'other@test.com', 'x')");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES ('9999', 0, '9999')");
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password, deleted_at) "
                + "VALUES ('8888', 0, '8888@deleted.invalid', 'x', CURRENT_TIMESTAMP)");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id, display_name, deleted_at) "
                + "VALUES ('8888', 0, '8888', 'Ehemaliges Mitglied', CURRENT_TIMESTAMP)");
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("maintenance_logbook_photo_content", "maintenance_logbook_photo", "maintenance_logbook_material",
                "maintenance_logbook_defect", "maintenance_logbook_performer", "maintenance_logbook_entry",
                "maintenance_inventory_history", "maintenance_inventory_item_aircraft_type", "maintenance_inventory_item",
                "user_notification", "maintenance_defect_event", "maintenance_defect_assignee", "maintenance_task", "maintenance_defect",
                "maintenance_aircraft", "tenant_membership_permission")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("DELETE FROM auth_user WHERE id IN ('9999', '8888')");
    }

    // --- helpers

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return call(method, path, createHeadersWithToken(role), body);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    /** A plain member besides test@test.com. */
    private HttpHeaders other() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(jwtUtils.generateJwtToken(new TestingAuthenticationToken(new UserDetailsImpl(OTHER_ID, "other@test.com", "x", List.of()), null)));
        return headers;
    }

    private HttpHeaders kiosk(String username) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(jwtUtils.generateKioskToken(new UserDetailsImpl("x", username, "x", List.of())));
        return headers;
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Europe/Berlin"));
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private static void expectStatus(ResponseEntity<String> response, HttpStatus status) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    private String createAircraft(String type, String registration) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", "AIRCRAFT", "type", type, "registration", registration));
        expectStatus(response, HttpStatus.CREATED);
        return json(response).get("id").asText();
    }

    private String reportDefect(String aircraftId, String title) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/aircraft/" + aircraftId + "/defects", USER,
                Map.of("title", title, "priority", "NORMAL"));
        expectStatus(response, HttpStatus.CREATED);
        return json(response).at("/defect/id").asText();
    }

    private JsonNode defect(String defectId) throws Exception {
        return json(call(HttpMethod.GET, "maintenance/defects/" + defectId, USER, null));
    }

    private static List<String> actions(JsonNode detail) {
        List<String> actions = new ArrayList<>();
        detail.get("events").forEach(event -> actions.add(event.get("action").asText()));
        return actions;
    }

    private String createItem(String name, String kind, String counting, int quantity, Set<String> aircraftTypes) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("kind", kind);
        body.put("counting", counting);
        body.put("quantity", quantity);
        body.put("unit", "COUNT".equals(counting) ? "Stk." : null);
        body.put("category", "SPARE_PART".equals(kind) ? "AIRCRAFT" : null);
        body.put("aircraftTypes", aircraftTypes);
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/inventory", ADMIN, body);
        expectStatus(response, HttpStatus.CREATED);
        return json(response).get("id").asText();
    }

    private int stock(String itemId) throws Exception {
        for (JsonNode item : json(call(HttpMethod.GET, "maintenance/inventory", USER, null))) {
            if (item.get("id").asText().equals(itemId)) {
                return item.get("quantity").asInt();
            }
        }
        throw new AssertionError("Item " + itemId + " not found");
    }

    private List<String> stockHistory(String itemId) throws Exception {
        List<String> history = new ArrayList<>();
        json(call(HttpMethod.GET, "maintenance/inventory/" + itemId + "/history", USER, null))
                .forEach(entry -> history.add(entry.get("action").asText() + ":" + entry.get("quantity").asInt()));
        return history;
    }

    private static Map<String, Object> entry(String aircraftId, LocalDate date, String kind, String summary, Set<String> performerIds) {
        Map<String, Object> body = new HashMap<>();
        body.put("aircraftId", aircraftId);
        body.put("date", date.toString());
        body.put("kind", kind);
        body.put("summary", summary);
        body.put("details", "Mit Drehmomentschlüssel");
        body.put("performerIds", performerIds);
        body.put("materials", List.of());
        body.put("defectIds", Set.of());
        return body;
    }

    private static Map<String, Object> material(String id, String itemId, Integer quantity) {
        Map<String, Object> line = new HashMap<>();
        line.put("id", id);
        line.put("itemId", itemId);
        line.put("quantity", quantity);
        return line;
    }

    private JsonNode create(HttpHeaders headers, Map<String, Object> body) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/logbook", headers, body);
        expectStatus(response, HttpStatus.CREATED);
        return json(response);
    }

    /** The body to save the entry again, with its version. */
    private static Map<String, Object> edit(JsonNode entry, Map<String, Object> changes) {
        Map<String, Object> body = entry(entry.get("aircraftId").asText(), LocalDate.parse(entry.get("date").asText()), entry.get("kind").asText(),
                entry.get("summary").asText(), Set.copyOf(entry.get("performers").findValuesAsString("id")));
        List<Map<String, Object>> materials = new ArrayList<>();
        entry.get("materials").forEach(line -> materials.add(material(line.get("id").asText(), null, line.get("quantity").isNull() ? null : line.get("quantity").asInt())));
        body.put("materials", materials);
        body.put("defectIds", Set.copyOf(entry.get("defects").findValuesAsString("id")));
        body.put("version", entry.get("version").asInt());
        body.putAll(changes);
        return body;
    }

    private ResponseEntity<String> upload(HttpHeaders auth, String entryId, byte[] content, String filename, MediaType type) {
        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(type);
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new HttpEntity<>(new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        }, partHeaders));
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(auth.getFirst(HttpHeaders.AUTHORIZATION).substring("Bearer ".length()));
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return restTemplate.exchange(createURLWithPort("maintenance/logbook/" + entryId + "/photos"), HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);
    }

    /** The ids of the entries of a page (findValuesAsText would also collect the ids of nested people). */
    private static List<String> ids(JsonNode page) {
        List<String> ids = new ArrayList<>();
        page.get("content").forEach(entry -> ids.add(entry.get("id").asText()));
        return ids;
    }

    // --- writing and reading

    @Test
    void testEveryMemberWritesEntriesAndEverybodyReadsTheLogbook() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        String winch = createAircraft("Winde", "Winde 1");

        JsonNode tyre = create(createHeadersWithToken(USER), entry(ask21, today().minusDays(10), "MAINTENANCE", " Reifen gewechselt ", Set.of(USER_ID)));
        Assertions.assertThat(tyre.get("summary").asText()).isEqualTo("Reifen gewechselt");
        Assertions.assertThat(tyre.get("details").asText()).isEqualTo("Mit Drehmomentschlüssel");
        Assertions.assertThat(tyre.get("aircraftLabel").asText()).isEqualTo("D-1234 · ASK 21");
        Assertions.assertThat(tyre.at("/createdBy/id").asText()).isEqualTo(USER_ID);
        Assertions.assertThat(tyre.get("performers").findValuesAsString("name")).containsExactly("test@test.com");
        Assertions.assertThat(tyre.get("editable").asBoolean()).isTrue();
        Assertions.assertThat(tyre.get("deletable").asBoolean()).isTrue();

        // past days may be filled in, the date of today too
        JsonNode rope = create(other(), entry(winch, today(), "REPAIR", "Seil gespleißt", Set.of(OTHER_ID, USER_ID)));
        JsonNode hood = create(other(), entry(ask21, today().minusDays(2), "REPAIR", "Haube geklebt", Set.of(OTHER_ID)));

        // latest day first, everybody reads every entry, but only changes their own
        JsonNode all = json(call(HttpMethod.GET, "maintenance/logbook", USER, null));
        Assertions.assertThat(all.get("totalElements").asInt()).isEqualTo(3);
        Assertions.assertThat(ids(all)).containsExactly(rope.get("id").asText(), hood.get("id").asText(), tyre.get("id").asText());
        List<Boolean> editable = new ArrayList<>();
        all.get("content").forEach(entry -> editable.add(entry.get("editable").asBoolean()));
        Assertions.assertThat(editable).containsExactly(true, false, true);

        // filtered by aircraft, kind and period
        Assertions.assertThat(ids(json(call(HttpMethod.GET, "maintenance/logbook?aircraftId=" + ask21, other(), null))))
                .containsExactly(hood.get("id").asText(), tyre.get("id").asText());
        Assertions.assertThat(ids(json(call(HttpMethod.GET, "maintenance/logbook?kind=REPAIR&aircraftId=" + ask21, USER, null))))
                .containsExactly(hood.get("id").asText());
        Assertions.assertThat(ids(json(call(HttpMethod.GET, "maintenance/logbook?from=" + today().minusDays(5) + "&to=" + today().minusDays(1), USER, null))))
                .containsExactly(hood.get("id").asText());

        expectStatus(call(HttpMethod.GET, "maintenance/logbook/" + tyre.get("id").asText(), other(), null), HttpStatus.OK);
        expectStatus(call(HttpMethod.GET, "maintenance/logbook/missing", USER, null), HttpStatus.NOT_FOUND);
        expectStatus(call(HttpMethod.GET, "maintenance/logbook", (UserRole) null, null), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void testEntriesAreValidated() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        HttpHeaders user = createHeadersWithToken(USER);

        // no future dates
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry(ask21, today().plusDays(1), "REPAIR", "Morgen", Set.of(USER_ID))),
                HttpStatus.BAD_REQUEST);
        // somebody did the work, people must exist and deleted users cannot be named anew
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry(ask21, today(), "REPAIR", "Niemand", Set.of())), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry(ask21, today(), "REPAIR", "Fremd", Set.of("unknown"))), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry(ask21, today(), "REPAIR", "Weg", Set.of("8888"))), HttpStatus.BAD_REQUEST);
        // the summary is short and required, the aircraft must exist
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry(ask21, today(), "REPAIR", " ", Set.of(USER_ID))), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry(ask21, today(), "REPAIR", "x".repeat(201), Set.of(USER_ID))),
                HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry("unknown", today(), "REPAIR", "Wo?", Set.of(USER_ID))), HttpStatus.BAD_REQUEST);
        Map<String, Object> noKind = entry(ask21, today(), "REPAIR", "Was?", Set.of(USER_ID));
        noKind.put("kind", "INSPECTION");
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, noKind), HttpStatus.BAD_REQUEST);

        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook", USER, null)).get("totalElements").asInt()).isZero();
    }

    @Test
    void testOnlyIncidentsAreWrittenWithoutEquipment() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        HttpHeaders user = createHeadersWithToken(USER);
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry(null, today(), "REPAIR", "Ohne Gerät", Set.of(USER_ID))), HttpStatus.BAD_REQUEST);
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, entry(null, today(), "MAINTENANCE", "Ohne Gerät", Set.of(USER_ID))), HttpStatus.BAD_REQUEST);

        JsonNode fence = create(user, entry(null, today(), "INCIDENT", "Zaun beschädigt", Set.of(USER_ID)));
        Assertions.assertThat(fence.get("aircraftId").isNull()).isTrue();
        Assertions.assertThat(fence.get("aircraftLabel").isNull()).isTrue();
        JsonNode bird = create(user, entry(ask21, today(), "INCIDENT", "Vogelschlag", Set.of(USER_ID)));

        // no defects without equipment, only material that fits everything
        Map<String, Object> withDefect = entry(null, today(), "INCIDENT", "Mit Mangel", Set.of(USER_ID));
        withDefect.put("defectIds", Set.of(reportDefect(ask21, "Reifen platt")));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, withDefect), HttpStatus.BAD_REQUEST);
        Map<String, Object> withPart = entry(null, today(), "INCIDENT", "Mit Ersatzteil", Set.of(USER_ID));
        withPart.put("materials", List.of(material(null, createItem("Reifen", "SPARE_PART", "COUNT", 3, Set.of()), 1)));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", user, withPart), HttpStatus.BAD_REQUEST);
        Map<String, Object> withTape = entry(null, today(), "INCIDENT", "Mit Klebeband", Set.of(USER_ID));
        String tape = createItem("Klebeband", "CONSUMABLE", "COUNT", 3, Set.of());
        withTape.put("materials", List.of(material(null, tape, 1)));
        create(user, withTape);
        Assertions.assertThat(stock(tape)).isEqualTo(2);

        // the filter "none" keeps the entries without equipment
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook?aircraftId=none", USER, null)).get("totalElements").asInt()).isEqualTo(2);
        Assertions.assertThat(ids(json(call(HttpMethod.GET, "maintenance/logbook?aircraftId=" + ask21, USER, null)))).containsExactly(bird.get("id").asText());
        Assertions.assertThat(ids(json(call(HttpMethod.GET, "maintenance/logbook?kind=INCIDENT", USER, null)))).hasSize(3).contains(fence.get("id").asText());
    }

    @Test
    void testCreatorPerformersAndMaintenanceAdministratorsChangeAnEntry() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        JsonNode entry = create(createHeadersWithToken(USER), entry(ask21, today(), "MAINTENANCE", "Ölwechsel", Set.of(USER_ID)));
        String id = entry.get("id").asText();

        // another member neither edits nor deletes it
        JsonNode seenByOther = json(call(HttpMethod.GET, "maintenance/logbook/" + id, other(), null));
        Assertions.assertThat(seenByOther.get("editable").asBoolean()).isFalse();
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + id, other(), edit(entry, Map.of("summary", "Fremd"))), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + id, other(), null), HttpStatus.FORBIDDEN);

        // the creator adds them as performer: from now on they change it too
        ResponseEntity<String> added = call(HttpMethod.PUT, "maintenance/logbook/" + id, USER, edit(entry, Map.of("performerIds", Set.of(USER_ID, OTHER_ID))));
        expectStatus(added, HttpStatus.OK);
        ResponseEntity<String> byPerformer = call(HttpMethod.PUT, "maintenance/logbook/" + id, other(), edit(json(added), Map.of("summary", "Ölwechsel und Filter")));
        expectStatus(byPerformer, HttpStatus.OK);
        Assertions.assertThat(json(byPerformer).get("summary").asText()).isEqualTo("Ölwechsel und Filter");
        Assertions.assertThat(json(byPerformer).at("/updatedBy/id").asText()).isEqualTo(OTHER_ID);
        Assertions.assertThat(json(byPerformer).at("/createdBy/id").asText()).isEqualTo(USER_ID);

        // the creator stays allowed even when no longer listed as performer
        ResponseEntity<String> withoutCreator = call(HttpMethod.PUT, "maintenance/logbook/" + id, other(), edit(json(byPerformer), Map.of("performerIds", Set.of(OTHER_ID))));
        expectStatus(withoutCreator, HttpStatus.OK);
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook/" + id, USER, null)).get("editable").asBoolean()).isTrue();

        // administrators and holders of the maintenance right change every entry
        ResponseEntity<String> byAdmin = call(HttpMethod.PUT, "maintenance/logbook/" + id, ADMIN, edit(json(withoutCreator), Map.of("kind", "REPAIR")));
        expectStatus(byAdmin, HttpStatus.OK);
        JsonNode adminEntry = create(createHeadersWithToken(ADMIN), entry(ask21, today(), "REPAIR", "Vom Admin", Set.of(ADMIN_ID)));
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + adminEntry.get("id").asText(), other(), null), HttpStatus.FORBIDDEN);
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, 'PERMISSION_MAINTENANCE_MANAGE')", OTHER_ID);
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook/" + adminEntry.get("id").asText(), other(), null)).get("deletable").asBoolean()).isTrue();
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + adminEntry.get("id").asText(), other(), null), HttpStatus.NO_CONTENT);

        // the creator deletes their own entry
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + id, USER, null), HttpStatus.NO_CONTENT);
        expectStatus(call(HttpMethod.GET, "maintenance/logbook/" + id, USER, null), HttpStatus.NOT_FOUND);
    }

    @Test
    void testAStaleVersionIsAConflict() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        JsonNode entry = create(createHeadersWithToken(USER), entry(ask21, today(), "MAINTENANCE", "Ölwechsel", Set.of(USER_ID)));
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + entry.get("id").asText(), USER, edit(entry, Map.of("summary", "Erste"))), HttpStatus.OK);
        // saved again with the version loaded before
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + entry.get("id").asText(), USER, edit(entry, Map.of("summary", "Zweite"))), HttpStatus.CONFLICT);
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook/" + entry.get("id").asText(), USER, null)).get("summary").asText()).isEqualTo("Erste");
    }

    @Test
    void testKioskSessionsWriteTheLogbookAsPlainMembers() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        JsonNode userEntry = create(createHeadersWithToken(USER), entry(ask21, today(), "MAINTENANCE", "Ölwechsel", Set.of(USER_ID)));

        // an administrator at the kiosk is a plain member: they write entries but cannot change those of others
        JsonNode kioskEntry = create(kiosk("admin@test.de"), entry(ask21, today(), "REPAIR", "Am Tablet", Set.of(ADMIN_ID)));
        Assertions.assertThat(kioskEntry.get("editable").asBoolean()).isTrue();
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook/" + userEntry.get("id").asText(), kiosk("admin@test.de"), null))
                .get("editable").asBoolean()).isFalse();
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + userEntry.get("id").asText(), kiosk("admin@test.de"), null), HttpStatus.FORBIDDEN);
        expectStatus(call(HttpMethod.GET, "maintenance/logbook/people", kiosk("test@test.com"), null), HttpStatus.OK);
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + userEntry.get("id").asText(), kiosk("test@test.com"), null), HttpStatus.NO_CONTENT);
    }

    @Test
    void testPeopleAreAllUsersThatAreNotDeleted() throws Exception {
        JsonNode people = json(call(HttpMethod.GET, "maintenance/logbook/people", other(), null));
        Assertions.assertThat(people.findValuesAsString("id")).contains(USER_ID, ADMIN_ID, OTHER_ID).doesNotContain("8888");
    }

    // --- defects

    @Test
    void testEntriesLinkDefectsOfTheirAircraft() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        String ls8 = createAircraft("LS 8", "D-5678");
        String crack = reportDefect(ask21, "Riss in der Haube");
        String tyre = reportDefect(ask21, "Reifen platt");
        String foreign = reportDefect(ls8, "Bremse quietscht");

        // only defects of the same aircraft, and only existing ones
        Map<String, Object> wrong = entry(ask21, today(), "REPAIR", "Haube geklebt", Set.of(USER_ID));
        wrong.put("defectIds", Set.of(crack, foreign));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", USER, wrong), HttpStatus.BAD_REQUEST);
        wrong.put("defectIds", Set.of("unknown"));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", USER, wrong), HttpStatus.BAD_REQUEST);

        // linking alone leaves the defect open and is noted in its activity log
        Map<String, Object> provisional = entry(ask21, today().minusDays(3), "REPAIR", "Haube provisorisch geklebt", Set.of(USER_ID));
        provisional.put("defectIds", Set.of(crack));
        JsonNode first = create(createHeadersWithToken(USER), provisional);
        Assertions.assertThat(first.get("defects").findValuesAsString("id")).containsExactly(crack);
        Assertions.assertThat(first.at("/defects/0/status").asText()).isEqualTo("OPEN");
        JsonNode crackDetail = defect(crack);
        Assertions.assertThat(crackDetail.at("/defect/status").asText()).isEqualTo("OPEN");
        Assertions.assertThat(actions(crackDetail)).containsExactly("REPORTED", "LOGBOOK_LINKED");
        Assertions.assertThat(crackDetail.at("/events/1/content").asText()).isEqualTo("Haube provisorisch geklebt");

        // a defect may be linked to several entries (n:m); "report as done" closes the linked open ones
        Map<String, Object> final_ = entry(ask21, today(), "REPAIR", "Haube neu verklebt", Set.of(OTHER_ID));
        final_.put("defectIds", Set.of(crack, tyre));
        final_.put("markDefectsDone", true);
        JsonNode second = create(other(), final_);
        Assertions.assertThat(second.get("defects").findValuesAsString("status")).containsOnly("DONE");
        crackDetail = defect(crack);
        Assertions.assertThat(crackDetail.at("/defect/status").asText()).isEqualTo("DONE");
        Assertions.assertThat(crackDetail.at("/defect/doneBy/id").asText()).isEqualTo(OTHER_ID);
        Assertions.assertThat(actions(crackDetail)).containsExactly("REPORTED", "LOGBOOK_LINKED", "LOGBOOK_LINKED", "DONE");

        // the entries of a defect
        Assertions.assertThat(ids(json(call(HttpMethod.GET, "maintenance/logbook?defectId=" + crack, USER, null))))
                .containsExactly(second.get("id").asText(), first.get("id").asText());
        Assertions.assertThat(ids(json(call(HttpMethod.GET, "maintenance/logbook?defectId=" + tyre, USER, null)))).containsExactly(second.get("id").asText());

        // signed off defects stay locked, yet can be linked, and "done" leaves them as they are
        expectStatus(call(HttpMethod.POST, "maintenance/defects/" + tyre + "/sign", ADMIN, null), HttpStatus.OK);
        Map<String, Object> later = entry(ask21, today(), "MAINTENANCE", "Reifen nachgeprüft", Set.of(USER_ID));
        later.put("defectIds", Set.of(tyre));
        later.put("markDefectsDone", true);
        JsonNode third = create(createHeadersWithToken(USER), later);
        Assertions.assertThat(third.at("/defects/0/signed").asBoolean()).isTrue();
        Assertions.assertThat(actions(defect(tyre))).endsWith("SIGNED", "LOGBOOK_LINKED");

        // unlinking and deleting the entry are noted as well
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + first.get("id").asText(), USER, edit(first, Map.of("defectIds", Set.of()))), HttpStatus.OK);
        Assertions.assertThat(actions(defect(crack))).endsWith("LOGBOOK_UNLINKED");
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + third.get("id").asText(), USER, null), HttpStatus.NO_CONTENT);
        Assertions.assertThat(actions(defect(tyre))).endsWith("LOGBOOK_LINKED", "LOGBOOK_UNLINKED");

        // moving the entry to another aircraft needs its defects to move along
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + second.get("id").asText(), other(), edit(second, Map.of("aircraftId", ls8))),
                HttpStatus.BAD_REQUEST);

        // deleting a defect only removes the link
        expectStatus(call(HttpMethod.DELETE, "maintenance/defects/" + crack, ADMIN, null), HttpStatus.NO_CONTENT);
        JsonNode afterDelete = json(call(HttpMethod.GET, "maintenance/logbook/" + second.get("id").asText(), USER, null));
        Assertions.assertThat(afterDelete.get("defects").findValuesAsString("id")).containsExactly(tyre);
    }

    // --- material

    @Test
    void testMaterialIsBookedOutOfTheInventoryAndBackIn() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        String oil = createItem("Motoröl", "CONSUMABLE", "COUNT", 10, Set.of());
        String grease = createItem("Mehrzweckfett", "CONSUMABLE", "LEVEL", 2, Set.of());
        String brake = createItem("Bremsbeläge LS 8", "SPARE_PART", "COUNT", 2, Set.of("LS 8"));
        String battery = createItem("Batterie", "SPARE_PART", "COUNT", 1, Set.of());

        // items counted in units need a quantity, every item is listed once, spare parts must fit the aircraft type
        Map<String, Object> body = entry(ask21, today(), "MAINTENANCE", "Ölwechsel", Set.of(USER_ID));
        body.put("materials", List.of(material(null, oil, null)));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", USER, body), HttpStatus.BAD_REQUEST);
        body.put("materials", List.of(material(null, oil, 1), material(null, oil, 2)));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", USER, body), HttpStatus.BAD_REQUEST);
        body.put("materials", List.of(material(null, brake, 1)));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", USER, body), HttpStatus.BAD_REQUEST);
        body.put("materials", List.of(material(null, "unknown", 1)));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", USER, body), HttpStatus.BAD_REQUEST);
        body.put("materials", List.of(material(null, oil, 0)));
        expectStatus(call(HttpMethod.POST, "maintenance/logbook", USER, body), HttpStatus.BAD_REQUEST);
        Assertions.assertThat(stock(oil)).isEqualTo(10);

        // a fill level is only noted, units are booked out of the stock
        body.put("materials", List.of(material(null, oil, 3), material(null, grease, 5), material(null, battery, 2)));
        JsonNode entry = create(createHeadersWithToken(USER), body);
        Assertions.assertThat(entry.get("materials").findValuesAsString("name")).containsExactly("Motoröl", "Mehrzweckfett", "Batterie");
        Assertions.assertThat(entry.at("/materials/0/quantity").asInt()).isEqualTo(3);
        Assertions.assertThat(entry.at("/materials/0/unit").asText()).isEqualTo("Stk.");
        Assertions.assertThat(entry.at("/materials/1/quantity").isNull()).isTrue();
        Assertions.assertThat(entry.at("/materials/1/counting").asText()).isEqualTo("LEVEL");
        Assertions.assertThat(stock(oil)).isEqualTo(7);
        Assertions.assertThat(stock(grease)).isEqualTo(2);
        // never below zero, the count may have been off
        Assertions.assertThat(stock(battery)).isZero();
        Assertions.assertThat(stockHistory(oil)).containsExactly("LOGBOOK_CONSUMED:7", "CREATED:10");

        // using more books the difference, a removed line goes back
        List<Map<String, Object>> lines = List.of(material(entry.at("/materials/0/id").asText(), null, 5), material(entry.at("/materials/1/id").asText(), null, null));
        ResponseEntity<String> more = call(HttpMethod.PUT, "maintenance/logbook/" + entry.get("id").asText(), USER, edit(entry, Map.of("materials", lines)));
        expectStatus(more, HttpStatus.OK);
        Assertions.assertThat(stock(oil)).isEqualTo(5);
        Assertions.assertThat(stock(battery)).isEqualTo(2);
        Assertions.assertThat(stockHistory(battery).get(0)).isEqualTo("LOGBOOK_RETURNED:2");

        // using less books it back
        entry = json(more);
        lines = List.of(material(entry.at("/materials/0/id").asText(), null, 1), material(entry.at("/materials/1/id").asText(), null, null));
        ResponseEntity<String> less = call(HttpMethod.PUT, "maintenance/logbook/" + entry.get("id").asText(), USER, edit(entry, Map.of("materials", lines)));
        expectStatus(less, HttpStatus.OK);
        Assertions.assertThat(stock(oil)).isEqualTo(9);
        entry = json(less);

        // a line whose item was deleted keeps its name and stays when the entry is saved again
        expectStatus(call(HttpMethod.DELETE, "maintenance/inventory/" + grease, ADMIN, null), HttpStatus.NO_CONTENT);
        entry = json(call(HttpMethod.GET, "maintenance/logbook/" + entry.get("id").asText(), USER, null));
        Assertions.assertThat(entry.at("/materials/1/name").asText()).isEqualTo("Mehrzweckfett");
        Assertions.assertThat(entry.at("/materials/1/itemId").isNull()).isTrue();
        Assertions.assertThat(entry.at("/materials/1/counting").isNull()).isTrue();
        ResponseEntity<String> again = call(HttpMethod.PUT, "maintenance/logbook/" + entry.get("id").asText(), USER, edit(entry, Map.of("summary", "Ölwechsel komplett")));
        expectStatus(again, HttpStatus.OK);
        Assertions.assertThat(json(again).get("materials").findValuesAsString("name")).containsExactly("Motoröl", "Mehrzweckfett");
        // a line of another entry is unknown
        expectStatus(call(HttpMethod.PUT, "maintenance/logbook/" + entry.get("id").asText(), USER,
                edit(json(again), Map.of("materials", List.of(material("unknown", null, 1))))), HttpStatus.BAD_REQUEST);

        // deleting the entry books everything back
        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/" + entry.get("id").asText(), USER, null), HttpStatus.NO_CONTENT);
        Assertions.assertThat(stock(oil)).isEqualTo(10);
    }

    // --- photos

    @Test
    void testPhotosAreAddedAndDeletedByWhoChangesTheEntry() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        JsonNode entry = create(createHeadersWithToken(USER), entry(ask21, today(), "REPAIR", "Haube geklebt", Set.of(USER_ID)));
        String id = entry.get("id").asText();

        expectStatus(upload(other(), id, JPEG, "haube.jpg", MediaType.IMAGE_JPEG), HttpStatus.FORBIDDEN);
        expectStatus(upload(createHeadersWithToken(USER), id, "kein Bild".getBytes(), "text.txt", MediaType.TEXT_PLAIN), HttpStatus.BAD_REQUEST);
        expectStatus(upload(createHeadersWithToken(USER), id, new byte[0], "leer.jpg", MediaType.IMAGE_JPEG), HttpStatus.BAD_REQUEST);

        ResponseEntity<String> uploaded = upload(createHeadersWithToken(USER), id, JPEG, "C:\\Fotos\\haube.jpg", MediaType.IMAGE_JPEG);
        expectStatus(uploaded, HttpStatus.CREATED);
        JsonNode photo = json(uploaded).at("/photos/0");
        Assertions.assertThat(photo.get("filename").asText()).isEqualTo("haube.jpg");
        Assertions.assertThat(photo.get("size").asInt()).isEqualTo(JPEG.length);
        Assertions.assertThat(photo.at("/uploadedBy/id").asText()).isEqualTo(USER_ID);
        Assertions.assertThat(photo.get("deletable").asBoolean()).isTrue();

        // everybody sees it, in the list too
        ResponseEntity<byte[]> image = restTemplate.exchange(createURLWithPort("maintenance/logbook/photos/" + photo.get("id").asText()), HttpMethod.GET,
                new HttpEntity<>(other()), byte[].class);
        Assertions.assertThat(image.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(image.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        Assertions.assertThat(image.getBody()).isEqualTo(JPEG);
        JsonNode listed = json(call(HttpMethod.GET, "maintenance/logbook", other(), null)).at("/content/0/photos/0");
        Assertions.assertThat(listed.get("id").asText()).isEqualTo(photo.get("id").asText());
        Assertions.assertThat(listed.get("deletable").asBoolean()).isFalse();

        expectStatus(call(HttpMethod.DELETE, "maintenance/logbook/photos/" + photo.get("id").asText(), other(), null), HttpStatus.FORBIDDEN);
        ResponseEntity<String> deleted = call(HttpMethod.DELETE, "maintenance/logbook/photos/" + photo.get("id").asText(), ADMIN, null);
        expectStatus(deleted, HttpStatus.OK);
        Assertions.assertThat(json(deleted).get("photos")).isEmpty();
        expectStatus(call(HttpMethod.GET, "maintenance/logbook/photos/" + photo.get("id").asText(), USER, null), HttpStatus.NOT_FOUND);
    }

    // --- aircraft

    @Test
    void testDeletingTheAircraftDeletesItsLogbook() throws Exception {
        String ask21 = createAircraft("ASK 21", "D-1234");
        String ls8 = createAircraft("LS 8", "D-5678");
        String oil = createItem("Motoröl", "CONSUMABLE", "COUNT", 10, Set.of());
        Map<String, Object> body = entry(ask21, today(), "REPAIR", "Haube geklebt", Set.of(USER_ID));
        body.put("defectIds", Set.of(reportDefect(ask21, "Riss in der Haube")));
        body.put("materials", List.of(material(null, oil, 2)));
        JsonNode entry = create(createHeadersWithToken(USER), body);
        expectStatus(upload(createHeadersWithToken(USER), entry.get("id").asText(), JPEG, "haube.jpg", MediaType.IMAGE_JPEG), HttpStatus.CREATED);
        create(createHeadersWithToken(USER), entry(ls8, today(), "MAINTENANCE", "Ölwechsel", Set.of(USER_ID)));

        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/aircraft/" + ask21, ADMIN, null).getStatusCode().is2xxSuccessful()).isTrue();
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/logbook", USER, null)).get("totalElements").asInt()).isEqualTo(1);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM maintenance_logbook_photo", Integer.class)).isZero();
        // the material was used, so it stays booked
        Assertions.assertThat(stock(oil)).isEqualTo(8);
    }
}
