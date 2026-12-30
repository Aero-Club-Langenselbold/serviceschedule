package de.ct.manager.schedule.tenant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.ClubClock;

/**
 * Two clubs with the same data of every module: the first one ({@link TestTenant#ID}, ids in {@link #own}) and another one
 * (ids in {@link #foreign}). The administrator works in both, {@code a-user} and {@code b-user} are members of one of them.
 */
abstract class AbstractTwoClubsIntegrationTest extends AbstractIntegrationTest {

    protected static final String OTHER = "other-club";
    protected static final byte[] PDF = "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    protected static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, (byte) 0xFF, (byte) 0xD9 };

    protected static final String TASK = "{\"title\":\"x\",\"level\":\"BEGINNER\",\"checklist\":[\"a\"]%s}";
    protected static final String DEFECT = "{\"title\":\"x\",\"priority\":\"LOW\"%s}";
    protected static final String ITEM = "{\"name\":\"x\",\"kind\":\"CONSUMABLE\",\"counting\":\"COUNT\",\"quantity\":1%s}";
    protected static final String LOGBOOK = "{\"aircraftId\":\"%s\",\"date\":\"2026-01-01\",\"kind\":\"REPAIR\",\"summary\":\"x\",\"performerIds\":[\"%s\"]%s}";
    protected static final String TEMPLATE = "{\"title\":\"x\",\"level\":\"BEGINNER\",\"category\":\"AIRCRAFT\",\"documents\":[{\"url\":\"https://example.com/x\"}]}";
    protected static final String AIRCRAFT = "{\"category\":\"AIRCRAFT\",\"type\":\"LS 4\",\"registration\":\"D-9999\"}";
    protected static final String SCHEMA = "{\"engine\":\"NONE\",\"tail\":\"T\",\"wingPosition\":\"MID\",\"wingSpan\":\"LONG\",\"seats\":\"SINGLE\","
            + "\"landingGear\":\"CENTRAL\",\"winglets\":false,\"flaps\":false,\"airbrakes\":true,\"wingStruts\":false}";
    protected static final String LOCATION = "{\"view\":\"TOP\",\"zone\":\"WING_LEFT\",\"u\":0.5,\"v\":0.2}";
    protected static final String SLOT = "{\"aircraftId\":\"%s\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-02\"}";
    protected static final String POLL = "{\"question\":\"x\",\"type\":\"PUBLIC\",\"answerType\":\"YES_NO\",\"version\":0}";
    protected static final String MOTION = "{\"title\":\"x\",\"version\":0,\"movers\":[]}";
    protected static final String EVENT = "{\"name\":\"x\",\"startsAt\":\"2026-01-03T19:00:00\",\"version\":0}";
    protected static final String EVENT_TASK = "{\"title\":\"x\",\"checklist\":[\"a\"]%s}";
    protected static final String EVENT_TEMPLATE = "{\"title\":\"x\"%s}";
    protected static final String MATERIAL = "{\"itemId\":\"%s\",\"quantity\":1}";

    @Autowired
    protected JdbcTemplate jdbcTemplate;
    @Autowired
    protected ClubClock clock;

    protected final List<String> emptyBefore = new ArrayList<>();
    /** The modules that are off for the first club by default, on for these tests. */
    private final List<String> switchedOn = new ArrayList<>();
    protected Map<String, String> own;
    protected Map<String, String> foreign;

    // --- both clubs with the same data

    @BeforeEach
    void twoClubs() {
        emptyBefore.clear();
        emptyBefore.addAll(tables().stream().filter(table -> jdbcTemplate.queryForObject("SELECT count(*) FROM \"" + table + "\"", Integer.class) == 0).toList());
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        List<String> before = jdbcTemplate.queryForList("SELECT module FROM tenant_module WHERE tenant_id = ?", String.class, TestTenant.ID);
        switchedOn.clear();
        Arrays.stream(ClubModule.values()).map(Enum::name).filter(module -> !before.contains(module)).forEach(switchedOn::add);
        switchedOn.forEach(module -> jdbcTemplate.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, ?)", TestTenant.ID, module));
        jdbcTemplate.update("INSERT INTO tenant_module (tenant_id, module) SELECT ?, module FROM tenant_module WHERE tenant_id = ?", OTHER, TestTenant.ID);
        // the administrator works in both clubs, two accounts are only members of one of them
        try (var club = TenantContext.enter(OTHER)) {
            jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('m-other', 0, ?, '5678')", OTHER);
            jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-other', 'ROLE_ADMIN')");
        }
        own = fill(TestTenant.ID, "a");
        fillTheOtherClub();
    }

    /** Overridden where the other club is filled later. */
    protected void fillTheOtherClub() {
        foreign = fill(OTHER, "b");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
        emptyBefore.forEach(table -> jdbcTemplate.update("DELETE FROM \"" + table + "\""));
        jdbcTemplate.update("DELETE FROM winch_logbook_text WHERE tenant_id = ?", OTHER);
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id IN ('m-other', 'a-member', 'b-member')");
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id IN ('m-other', 'a-member', 'b-member', 'a-pilot', 'b-pilot')");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id IN ('a-user', 'b-user', 'a-pilot', 'b-pilot')");
        jdbcTemplate.update("DELETE FROM tenant_module WHERE tenant_id = ?", OTHER);
        switchedOn.forEach(module -> jdbcTemplate.update("DELETE FROM tenant_module WHERE tenant_id = ? AND module = ?", TestTenant.ID, module));
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }

    protected List<String> tables() {
        return jdbcTemplate.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = 'PUBLIC' AND table_type = 'BASE TABLE' ORDER BY table_name", String.class);
    }

    /** Data of every module; the ids start with {@code p}, the people have names only this club knows. */
    protected Map<String, String> fill(String tenantId, String p) {
        // the club of the connection, for the columns filled by default and the row level security of PostgreSQL
        try (var club = TenantContext.enter(tenantId)) {
            return fillCurrentClub(tenantId, p);
        }
    }

    private Map<String, String> fillCurrentClub(String tenantId, String p) {
        Map<String, String> ids = new HashMap<>();
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", p + "-user", p + "-user@test.com");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES (?, 0, ?, ?)", p + "-member", tenantId, p + "-user");
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_USER')", p + "-member");
        ids.put("user", p + "-user");
        jdbcTemplate.update("INSERT INTO service (id, version, tenant_id, servicename, add_at_import, minimum_age) VALUES (?, 0, ?, 'Winde', false, 18)", p + "-service", tenantId);
        ids.put("service", p + "-service");
        for (String person : List.of("student", "instructor")) {
            jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth, registration_key) VALUES (?, 0, ?, 'Paul', ?, ?, '1990-01-01', ?)",
                    p + "-" + person, tenantId, "Person-" + p, person + "@test.com", "key-of-" + p + "-" + person);
            jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id, tenant_id) VALUES (?, ?, ?)", p + "-" + person, p + "-service", tenantId);
            ids.put(person, p + "-" + person);
        }
        jdbcTemplate.update("INSERT INTO plan (id, version, tenant_id, name, date_from, date_until, published) VALUES (?, 0, ?, 'Plan', '2026-01-01', '2026-06-30', true)", p + "-plan", tenantId);
        ids.put("plan", p + "-plan");
        jdbcTemplate.update("INSERT INTO service_date (id, version, tenant_id, plan_id, service_id, date, start_time, end_time, mandatory_assignees) "
                + "VALUES (?, 0, ?, ?, ?, '2026-01-03', '09:00:00', '12:00:00', 1)", p + "-date", tenantId, p + "-plan", p + "-service");
        ids.put("serviceDate", p + "-date");
        jdbcTemplate.update("INSERT INTO common_settings (id, version, tenant_id, setting_key, setting_value) VALUES (?, 0, ?, 'min_participation_count', '0')", p + "-min", tenantId);
        jdbcTemplate.update("INSERT INTO common_settings (id, version, tenant_id, setting_key, setting_value) VALUES (?, 0, ?, 'alarm_password', ?)", p + "-setting", tenantId, p);
        ids.put("setting", p + "-setting");
        ids.put("planSetting", p + "-min");
        jdbcTemplate.update("INSERT INTO user_notification (id, version, tenant_id, user_id, type, created_at) VALUES (?, 0, ?, '5678', 'CHECKLIST_SUBMITTED', CURRENT_TIMESTAMP)", p + "-note", tenantId);
        ids.put("notification", p + "-note");
        jdbcTemplate.update("INSERT INTO flight_prep_interface (id, version, tenant_id, kind, address, enabled, data_loaded_at) VALUES (?, 0, ?, 'OPENAIP', ?, true, CURRENT_TIMESTAMP)",
                p + "-openaip", tenantId, "https://" + p + ".example.com/api/");
        // no test may ask the real ones
        for (String kind : List.of("OPEN_METEO", "AVIATION_WEATHER")) {
            jdbcTemplate.update("INSERT INTO flight_prep_interface (id, version, tenant_id, kind, enabled) VALUES (?, 0, ?, ?, false)", p + "-" + kind, tenantId, kind);
        }
        jdbcTemplate.update("INSERT INTO flight_prep_airspace (tenant_id, id, name, country, airspace_type, airspace_class, airspace_group, lower_value, lower_unit, lower_datum, "
                + "upper_value, upper_unit, upper_datum, lower_metres, on_demand, on_request, by_notam, min_lon, min_lat, max_lon, max_lat, geometry) "
                + "VALUES (?, ?, 'Two-Clubs', 'DE', 'CTR', 'D', 'CONTROLLED', 0, 'FT', 'GND', 2500, 'FT', 'MSL', 0, false, false, false, 9, 50, 9.1, 50.1, ?)",
                tenantId, p + "-airspace", "{\"type\":\"Polygon\",\"coordinates\":[[[9,50],[9.1,50],[9.1,50.1],[9,50]]]}");
        jdbcTemplate.update("INSERT INTO flight_prep_airfield (tenant_id, id, name, country, airfield_type, lon, lat, runways, ppr, winch_only) "
                + "VALUES (?, ?, 'Two-Clubs', 'DE', 'GLIDER_SITE', 9, 50, '[]', false, false)", tenantId, p + "-airfield");
        jdbcTemplate.update("INSERT INTO flight_prep_reporting_point (tenant_id, id, name, country, lon, lat, compulsory) VALUES (?, ?, 'Two-Clubs W', 'DE', 9, 50, true)", tenantId, p + "-point");
        jdbcTemplate.update("INSERT INTO flight_prep_aircraft (id, version, tenant_id, aircraft_type, registration, deviations) VALUES (?, 0, ?, 'ASK 21', ?, '[]')", p + "-glider", tenantId, "D-" + p);
        ids.put("flightPrepAircraft", p + "-glider");
        jdbcTemplate.update("INSERT INTO flight_prep_route (id, version, tenant_id, user_id, name, shared, updated_at, content) VALUES (?, 0, ?, '5678', 'Two-Clubs', true, CURRENT_TIMESTAMP, ?)", p + "-route",
                tenantId, "{\"points\":[{\"name\":\"A\"},{\"name\":\"B\"}],\"legs\":[{}],\"aircraft\":{\"deviations\":[]}}");
        ids.put("route", p + "-route");

        jdbcTemplate.update("INSERT INTO plan_entry (id, version, tenant_id, plan_id, service_id, participant_id, start_time, end_time) "
                + "VALUES (?, 0, ?, ?, ?, ?, '2026-01-03 09:00:00', '2026-01-03 12:00:00')", p + "-entry", tenantId, p + "-plan", p + "-service", p + "-student");
        jdbcTemplate.update("INSERT INTO date_participant_availability (id, version, tenant_id, plan_id, participant_id, date) VALUES (?, 0, ?, ?, ?, '2026-01-03')",
                p + "-answer", tenantId, p + "-plan", p + "-student");
        ids.put("entry", p + "-entry");
        ids.put("answer", p + "-answer");
        jdbcTemplate.update("INSERT INTO service_settings (id, version, tenant_id, service_id, range_from, range_to, mandatory_assignees, saturdays, sundays, public_holidays, "
                + "start_time, end_time) VALUES (?, 0, ?, ?, '04-01', '10-31', 1, true, false, false, '09:00:00', '12:00:00')", p + "-range", tenantId, p + "-service");
        ids.put("range", p + "-range");
        jdbcTemplate.update("INSERT INTO alarm (id, version, tenant_id, alarm_timestamp, system_timestamp, rfid_id, status, armed, disarmed, sabotage, fault, alarm, "
                + "zone1, zone2, zone3, zone4, zone5, zone6, zone7, zone8) VALUES (?, 0, ?, '2026-01-03 09:00:00', '2026-01-03 09:00:00', ?, 0, true, false, false, false, "
                + "true, true, false, false, false, false, false, false, false)", p + "-alarm", tenantId, "KEY-" + p);
        jdbcTemplate.update("INSERT INTO club_event (id, version, tenant_id, name, starts_at, status, join_mode, join_code, duly_convened, agenda_announced, last_activity_at) "
                + "VALUES (?, 0, ?, ?, '2026-01-03 19:00:00', 'RUNNING', 'LIST', ?, false, false, CURRENT_TIMESTAMP)", p + "-event", tenantId, "Meeting " + p, "CODE-" + p);
        ids.put("event", p + "-event");
        jdbcTemplate.update("INSERT INTO club_event_attendee (id, version, tenant_id, event_id, participant_id, name, voting_reason, joined_at, self_joined) "
                + "VALUES (?, 0, ?, ?, ?, ?, 'ELIGIBLE', CURRENT_TIMESTAMP, true)", p + "-attendee", tenantId, p + "-event", p + "-student", "Person-" + p);
        ids.put("attendee", p + "-attendee");
        // a draft, an open poll, one that lacks the votes outside of the application and one with its result
        for (String poll : List.of("draft", "open", "pending", "done")) {
            boolean closed = List.of("pending", "done").contains(poll);
            jdbcTemplate.update("INSERT INTO club_event_poll (id, version, tenant_id, event_id, position, question, type, answer_type, max_choices, status, youth_vote, opened_at, closed_at, "
                    + "close_reason, entitled_votes, external_limit, external_ballots, ballots, result_at) VALUES (?, 0, ?, ?, 0, ?, 'PUBLIC', 'YES_NO', 1, ?, false, "
                    + (poll.equals("draft") ? "NULL, " : "CURRENT_TIMESTAMP, ") + (closed ? "CURRENT_TIMESTAMP, 'MANUAL', 2, " : "NULL, NULL, NULL, ")
                    + (poll.equals("pending") ? "1, " : closed ? "0, " : "NULL, ") + (poll.equals("done") ? "0, 1, CURRENT_TIMESTAMP)" : "NULL, NULL, NULL)"),
                    p + "-poll-" + poll, tenantId, p + "-event", "Question " + p, closed ? "CLOSED" : poll.toUpperCase(java.util.Locale.ROOT));
            jdbcTemplate.update("INSERT INTO club_event_poll_option (id, poll_id, position, kind, votes) VALUES (?, ?, 0, 'YES', ?)",
                    p + "-option-" + poll, p + "-poll-" + poll, poll.equals("done") ? 1 : null);
            ids.put(poll + "Poll", p + "-poll-" + poll);
            ids.put(poll + "Option", p + "-option-" + poll);
        }
        jdbcTemplate.update("INSERT INTO club_event_public_vote (tenant_id, poll_id, attendee_id, youth, option_id) VALUES (?, ?, ?, false, ?)", tenantId, p + "-poll-done", p + "-attendee",
                p + "-option-done");
        // a motion with its file, brought in by a member, which the draft decides on
        jdbcTemplate.update("INSERT INTO club_event_motion (id, version, tenant_id, event_id, position, title, url, file_name, content_type, size_bytes, created_at) "
                + "VALUES (?, 0, ?, ?, 0, ?, 'https://example.com/a', 'a.jpg', 'image/jpeg', ?, CURRENT_TIMESTAMP)", p + "-motion", tenantId, p + "-event", "Motion " + p, JPEG.length);
        jdbcTemplate.update("INSERT INTO club_event_motion_mover (motion_id, position, participant_id, name) VALUES (?, 0, ?, ?)", p + "-motion", p + "-student", "Person-" + p);
        jdbcTemplate.update("INSERT INTO club_event_motion_file (id, version, tenant_id, motion_id, data) VALUES (?, 0, ?, ?, ?)", p + "-motion-file", tenantId, p + "-motion", JPEG);
        jdbcTemplate.update("UPDATE club_event_poll SET motion_id = ? WHERE id = ?", p + "-motion", p + "-poll-draft");
        ids.put("motion", p + "-motion");
        jdbcTemplate.update("INSERT INTO club_event_setting (id, version, tenant_id, retention_days, waiting_months, youth_age, youth_vote) VALUES (?, 0, ?, 30, 6, 18, 'JOINT')", p + "-event-setting", tenantId);
        jdbcTemplate.update("INSERT INTO club_event_voting_status (setting_id, name) VALUES (?, ?)", p + "-event-setting", "Status " + p);
        jdbcTemplate.update("INSERT INTO request (id, version, tenant_id, headline, description, type, status, author_user_id, author_name, created_at) "
                + "VALUES (?, 0, ?, ?, 'x', 'BUG', 'OPEN', ?, 'Paul', CURRENT_TIMESTAMP)", p + "-request", tenantId, "Wish " + p, p + "-user");

        HttpHeaders admin;
        try (var club = TenantContext.enter(tenantId)) {
            admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        }
        create(admin, "POST", "maintenance/aircraft", AIRCRAFT);
        ids.put("aircraft", id("maintenance_aircraft", tenantId));
        create(admin, "PUT", "maintenance/aircraft/" + ids.get("aircraft") + "/photo", "photo");
        create(admin, "PUT", "maintenance/aircraft/" + ids.get("aircraft") + "/manual", "pdf");
        create(admin, "PUT", "maintenance/aircraft/" + ids.get("aircraft") + "/schema", SCHEMA);
        create(admin, "POST", "maintenance/inventory", ITEM.formatted("").replace("\"quantity\":1", "\"quantity\":50"));
        ids.put("item", id("maintenance_inventory_item", tenantId));
        create(admin, "PUT", "maintenance/inventory/" + ids.get("item") + "/photo", "photo");
        create(admin, "POST", "maintenance/inventory", ITEM.formatted(""));
        ids.put("otherItem", id("maintenance_inventory_item", tenantId, "id <> '" + ids.get("item") + "'"));
        create(admin, "POST", "maintenance/task-categories", "{\"name\":\"Rumpf\"}");
        ids.put("taskCategory", id("maintenance_task_category", tenantId));
        create(admin, "PUT", "maintenance/defect-classifications", "{\"classifications\":[{\"name\":\"Unklar\",\"priority\":\"HIGH\"}]}");
        ids.put("defectClassification", id("maintenance_defect_classification", tenantId));
        create(admin, "POST", "maintenance/templates", TEMPLATE.replace("}]}", "}],\"taskCategoryId\":\"" + ids.get("taskCategory") + "\"}"));
        ids.put("template", id("maintenance_template", tenantId));
        create(admin, "POST", "maintenance/templates", TEMPLATE.replace("}]}", "}],\"prerequisiteIds\":[\"" + ids.get("template") + "\"]}"));
        ids.put("laterTemplate", id("maintenance_template", tenantId, "id <> '" + ids.get("template") + "'"));
        create(admin, "POST", "maintenance/workshop", SLOT.formatted(ids.get("aircraft")).replace("2027", "2028"));
        ids.put("slot", id("maintenance_workshop_slot", tenantId));
        create(admin, "POST", "maintenance/aircraft/" + ids.get("aircraft") + "/defects", DEFECT.formatted(""));
        String defect = id("maintenance_defect", tenantId);
        ids.put("defect", defect);
        create(admin, "PUT", "maintenance/defects/" + defect + "/location", LOCATION);
        create(admin, "POST", "maintenance/defects/" + defect + "/comments", "{\"content\":\"x\"}");
        ids.put("defectComment", id("maintenance_defect_event", tenantId, "action = 'COMMENTED'"));
        create(admin, "POST", "maintenance/defects/" + defect + "/materials", MATERIAL.formatted(ids.get("item")));
        create(admin, "POST", "maintenance/defects/" + defect + "/photos", "photo");
        ids.put("defectPhoto", id("maintenance_defect_photo", tenantId));
        ids.put("defectMaterial", id("maintenance_material_usage", tenantId, "defect_id IS NOT NULL"));
        create(admin, "POST", "maintenance/aircraft/" + ids.get("aircraft") + "/tasks", TASK.formatted(""));
        String task = id("maintenance_task", tenantId);
        ids.put("task", task);
        ids.put("taskStep", id("maintenance_task_checklist_item", tenantId));
        create(admin, "POST", "maintenance/tasks/" + task + "/notes", "{\"content\":\"x\"}");
        ids.put("taskNote", id("maintenance_task_note", tenantId));
        create(admin, "POST", "maintenance/tasks/" + task + "/materials", MATERIAL.formatted(ids.get("item")));
        ids.put("taskMaterial", id("maintenance_material_usage", tenantId, "task_id IS NOT NULL"));
        create(admin, "POST", "maintenance/aircraft/" + ids.get("aircraft") + "/tasks", TASK.formatted(",\"prerequisiteIds\":[\"" + task + "\"]"));
        ids.put("laterTask", id("maintenance_task", tenantId, "id <> '" + task + "'"));
        create(admin, "POST", "maintenance/logbook", LOGBOOK.formatted(ids.get("aircraft"), "5678", ",\"materials\":[" + MATERIAL.formatted(ids.get("item")) + "]"));
        ids.put("logbookEntry", id("maintenance_logbook_entry", tenantId));
        ids.put("logbookMaterial", id("maintenance_logbook_material", tenantId));
        create(admin, "POST", "maintenance/logbook/" + ids.get("logbookEntry") + "/photos", "photo");
        ids.put("logbookPhoto", id("maintenance_logbook_photo", tenantId));

        create(admin, "PUT", "maintenance/winch/settings/winch-driver-service", "{\"serviceId\":\"" + p + "-service\"}");
        create(admin, "POST", "maintenance/winch/settings/ropes", "{\"name\":\"Seil 1\"}");
        ids.put("rope", id("winch_rope", tenantId));
        create(admin, "POST", "maintenance/winch/settings/incident-types", "{\"name\":\"Seilriss\"}");
        ids.put("incidentType", id("winch_incident_type", tenantId));
        create(admin, "PUT", "maintenance/winch/settings/incident-types/" + ids.get("incidentType") + "/questions", "{\"questions\":[{\"question\":\"x\",\"answerType\":\"TEXT\"}]}");
        ids.put("question", id("winch_incident_question", tenantId));
        create(admin, "POST", "maintenance/winch/incidents", "{\"ropeId\":\"" + ids.get("rope") + "\",\"typeId\":\"" + ids.get("incidentType") + "\"}");
        ids.put("incident", id("winch_incident", tenantId));
        create(admin, "POST", "maintenance/winch/ropes/" + ids.get("rope") + "/photos", "photo");
        ids.put("winchPhoto", id("winch_photo", tenantId));
        create(admin, "PUT", "winch-training/members/" + p + "-student/roles", "{\"instructor\":false,\"student\":true}");
        create(admin, "PUT", "winch-training/members/" + p + "-instructor/roles", "{\"instructor\":true,\"student\":false}");
        create(admin, "POST", "maintenance/winch/days/" + clock.today() + "/trainings",
                "{\"studentId\":\"" + p + "-student\",\"instructorId\":\"" + p + "-instructor\",\"launches\":1}");
        ids.put("training", id("winch_training", tenantId));
        create(admin, "PUT", "operations/aircraft/" + ids.get("aircraft") + "/templates/START", "{\"items\":[\"x\"]}");
        create(admin, "PUT", "operations/aircraft/" + ids.get("aircraft") + "/checklists/START/today/items/0", "{\"comment\":\"x\"}");
        ids.put("checklist", id("operations_checklist", tenantId));
        ids.put("checklistItem", id("operations_checklist_item", tenantId));
        create(admin, "PUT", "operations/settings/directions", "{\"directions\":[{\"name\":\"25\"}]}");
        ids.put("direction", id("operations_direction", tenantId));
        create(admin, "PUT", "maintenance/winch/direction", "{\"directionId\":\"" + ids.get("direction") + "\"}");
        create(admin, "PUT", "operations/settings/sectors", "{\"sectors\":[{\"name\":\"Sektor " + p + "\"}]}");
        ids.put("sector", id("operations_sector", tenantId));
        create(admin, "PUT", "operations/settings/contacts", "{\"contacts\":[{\"kind\":\"EMERGENCY\",\"name\":\"Notruf\",\"phone\":\"112\"}]}");
        ids.put("contact", id("operations_contact", tenantId));
        create(admin, "PUT", "operations/settings/rope-positions", "{\"positions\":[{\"name\":\"links\"}]}");
        ids.put("ropePosition", id("winch_rope_position", tenantId));
        create(admin, "PUT", "operations/settings/rope-assignment", "{\"followDirection\":true,\"fixed\":[],\"directions\":[{\"directionId\":\"" + ids.get("direction")
                + "\",\"ropes\":[{\"ropeId\":\"" + ids.get("rope") + "\",\"positionId\":\"" + ids.get("ropePosition") + "\"}]}]}");
        create(admin, "POST", "operations/settings/documents", "document");
        // the account of the club and another one are flight instructors
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", p + "-pilot", p + "-pilot@test.com");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES (?, 0, ?, ?)", p + "-pilot", tenantId, p + "-pilot");
        ids.put("pilot", p + "-pilot");
        jdbcTemplate.update("INSERT INTO service (id, version, tenant_id, servicename, add_at_import, minimum_age) VALUES (?, 0, ?, 'Fluglehrer', false, 18)", p + "-flight", tenantId);
        for (String person : List.of("user", "pilot")) {
            jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth) VALUES (?, 0, ?, 'Frida', ?, ?, '1990-01-01')",
                    p + "-flight-" + person, tenantId, "Person-" + p, p + "-" + person + "@test.com");
            jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id, tenant_id) VALUES (?, ?, ?)", p + "-flight-" + person, p + "-flight", tenantId);
        }
        create(admin, "PUT", "operations/settings/roles", "{\"flightDirectorServiceIds\":[],\"flightInstructorServiceIds\":[\"" + p + "-flight\"]}");
        create(admin, "POST", "operations/flight/today/start", "{\"directionId\":\"" + ids.get("direction") + "\",\"instructorId\":\"" + ids.get("pilot") + "\"}");
        ids.put("flightInstructor", id("flight_ops_event", tenantId, "type = 'INSTRUCTOR_SET'"));
        ids.put("flightDirection", id("flight_ops_event", tenantId, "type = 'DIRECTION_SET'"));
        create(admin, "POST", "operations/flight/today/releases", "{\"sectorId\":\"" + ids.get("sector") + "\",\"upper\":{\"value\":70,\"unit\":\"FL\"},\"contact\":\"Langen\"}");
        ids.put("flightGrant", id("flight_ops_event", tenantId, "type = 'SECTOR_GRANTED'"));
        ids.put("document", id("operations_document", tenantId));
        activity(tenantId, p, ids, admin);
        return ids;
    }

    /** An activity of the events with organizer, registration, board and templates; the event above is a meeting. */
    private void activity(String tenantId, String p, Map<String, String> ids, HttpHeaders admin) {
        create(admin, "PUT", "events/types", "{\"types\":[{\"name\":\"Fest " + p + "\"}]}");
        ids.put("eventType", id("club_event_type", tenantId));
        create(admin, "POST", "events", "{\"name\":\"Party " + p + "\",\"startsAt\":\"2099-01-03T19:00:00\",\"kind\":\"ACTIVITY\",\"typeId\":\"" + ids.get("eventType") + "\"}");
        String activity = id("club_event", tenantId, "kind = 'ACTIVITY'");
        ids.put("activity", activity);
        create(admin, "PUT", "events/" + activity + "/organizers", "{\"userIds\":[\"" + p + "-user\"]}");
        create(admin, "POST", "events/" + activity + "/registrations", "{\"participantId\":\"" + p + "-student\",\"companions\":1}");
        ids.put("registration", id("club_event_registration", tenantId));
        create(admin, "POST", "events/task-categories", "{\"name\":\"Verpflegung\"}");
        ids.put("eventTaskCategory", id("maintenance_task_category", tenantId, "scope = 'EVENT'"));
        create(admin, "POST", "events/task-templates", EVENT_TEMPLATE.formatted(",\"typeIds\":[\"" + ids.get("eventType") + "\"],\"taskCategoryId\":\"" + ids.get("eventTaskCategory") + "\""));
        ids.put("eventTemplate", id("maintenance_template", tenantId, "scope = 'EVENT'"));
        create(admin, "POST", "events/task-templates", EVENT_TEMPLATE.formatted(",\"prerequisiteIds\":[\"" + ids.get("eventTemplate") + "\"]"));
        ids.put("laterEventTemplate", id("maintenance_template", tenantId, "scope = 'EVENT' AND id <> '" + ids.get("eventTemplate") + "'"));
        create(admin, "POST", "events/" + activity + "/tasks", EVENT_TASK.formatted(",\"assigneeIds\":[\"" + p + "-user\"]"));
        String task = id("maintenance_task", tenantId, "event_id IS NOT NULL");
        ids.put("eventTask", task);
        ids.put("eventTaskStep", id("maintenance_task_checklist_item", tenantId, "task_id = '" + task + "'"));
        create(admin, "POST", "events/" + activity + "/tasks/" + task + "/notes", "{\"content\":\"x\"}");
        ids.put("eventTaskNote", id("maintenance_task_note", tenantId, "task_id = '" + task + "'"));
        create(admin, "POST", "events/" + activity + "/tasks", EVENT_TASK.formatted(",\"prerequisiteIds\":[\"" + task + "\"]"));
        ids.put("laterEventTask", id("maintenance_task", tenantId, "event_id IS NOT NULL AND id <> '" + task + "'"));
    }

    protected void create(HttpHeaders admin, String method, String path, String body) {
        ResponseEntity<String> response = send(admin, method, path, body);
        Assertions.assertThat(response.getStatusCode().is2xxSuccessful()).as(method + " " + path + ": " + response).isTrue();
    }

    protected String id(String table, String tenantId) {
        return id(table, tenantId, "1 = 1");
    }

    protected String id(String table, String tenantId, String condition) {
        return jdbcTemplate.queryForList("SELECT id FROM " + table + " WHERE tenant_id = ? AND " + condition, String.class, tenantId).getFirst();
    }

    protected ResponseEntity<String> send(HttpHeaders admin, String method, String path, String body) {
        HttpEntity<?> entity = new HttpEntity<>(body, admin);
        if ("photo".equals(body) || "pdf".equals(body) || "document".equals(body)) {
            boolean pdf = !"photo".equals(body);
            HttpHeaders headers = new HttpHeaders();
            headers.addAll(admin);
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
            HttpHeaders part = new HttpHeaders();
            part.setContentType(pdf ? MediaType.APPLICATION_PDF : MediaType.IMAGE_JPEG);
            form.add("file", new HttpEntity<>(new ByteArrayResource(pdf ? PDF : JPEG) {
                @Override
                public String getFilename() {
                    return pdf ? "manual.pdf" : "photo.jpg";
                }
            }, part));
            if ("document".equals(body)) {
                form.add("title", "Handbuch");
            }
            entity = new HttpEntity<>(form, headers);
        }
        return restTemplate.exchange(createURLWithPort(path), HttpMethod.valueOf(method), entity, String.class);
    }
}
