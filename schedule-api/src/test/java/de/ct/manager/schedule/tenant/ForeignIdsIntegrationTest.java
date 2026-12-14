package de.ct.manager.schedule.tenant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.assertj.core.api.SoftAssertions;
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
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.ClubClock;

/**
 * An id of another club behaves exactly like an unknown one, in the path and inside of the request body, and nothing is
 * changed by trying. Both clubs get the same data; the calls are those of an administrator of the first club. A new endpoint
 * with an id in its path has to be added to {@link #PATHS} (the test fails otherwise), one with ids in its body to
 * {@link #BODIES}.
 */
class ForeignIdsIntegrationTest extends AbstractIntegrationTest {

    private static final String OTHER = "other-club";
    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, (byte) 0xFF, (byte) 0xD9 };

    private static final String TASK = "{\"title\":\"x\",\"level\":\"BEGINNER\",\"checklist\":[\"a\"]%s}";
    private static final String DEFECT = "{\"title\":\"x\",\"priority\":\"LOW\"%s}";
    private static final String ITEM = "{\"name\":\"x\",\"kind\":\"CONSUMABLE\",\"counting\":\"COUNT\",\"quantity\":1%s}";
    private static final String LOGBOOK = "{\"aircraftId\":\"%s\",\"date\":\"2026-01-01\",\"kind\":\"REPAIR\",\"summary\":\"x\",\"performerIds\":[\"%s\"]%s}";
    private static final String TEMPLATE = "{\"title\":\"x\",\"level\":\"BEGINNER\",\"category\":\"AIRCRAFT\"}";
    private static final String AIRCRAFT = "{\"category\":\"AIRCRAFT\",\"type\":\"LS 4\",\"registration\":\"D-9999\"}";
    private static final String SLOT = "{\"aircraftId\":\"%s\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-02\"}";
    private static final String MATERIAL = "{\"itemId\":\"%s\",\"quantity\":1}";

    /** Every endpoint with ids in its path: the kind of each id in order and the body. */
    private static final Map<String, Path> PATHS = new LinkedHashMap<>();
    /** Endpoints whose variables are no ids of a club (or of the bug list and the platform, which have rules of their own). */
    private static final Set<String> NO_IDS = Set.of(
            "PUT /achievements/{key}/seen", "GET /participant/fetchByMail/{email:.+}", "GET /settings/states/{countryId}",
            "GET /maintenance/winch/days/{date}", "PUT /maintenance/winch/days/{date}/remark", "POST /maintenance/winch/days/{date}/trainings",
            "POST /maintenance/winch/settings/{kind}", "PUT /maintenance/winch/settings/{kind}/order",
            "PUT /platform/tenants/{id}", "PUT /platform/tenants/{id}/status", "POST /platform/tenants/{id}/deletion", "DELETE /platform/tenants/{id}/deletion", "POST /platform/tenants/{id}/administrator",
            "POST /platform/tenants/{id}/modules/preview", "PUT /platform/tenants/{id}/modules", "POST /platform/tenants/{id}/impersonate",
            "PUT /platform/super-admins/{userId}", "DELETE /platform/super-admins/{userId}",
            // the own clubs of an account, ClubSignInIntegrationTest
            "POST /auth/switch-tenant/{id}", "GET /public/tenants/{slug}/branding", "GET /public/tenants/{slug}/branding/logo",
            "GET /public/tenants/{slug}/branding/favicon",
            "GET /request/fetch/{id}", "DELETE /request/delete/{id}", "PUT /request/{id}/status",
            "GET /request/{requestId}/comments", "POST /request/{requestId}/comments");

    private record Path(String[] kinds, String body) {
    }

    private static void path(String endpoint, String body, String... kinds) {
        PATHS.put(endpoint, new Path(kinds, body));
    }

    static {
        path("GET /achievements/users/{userId}", null, "user");
        path("PUT /achievements/users/{userId}/{key}", null, "user", "=DEFECT_REPORTED");
        path("DELETE /achievements/users/{userId}/{key}", null, "user", "=DEFECT_REPORTED");
        path("PUT /notifications/{id}/read", null, "notification");
        path("PUT /user/{id}/permissions", "[]", "user");
        path("PUT /user/{id}/roles", "[]", "user");
        path("POST /user/{id}/impersonate", null, "user");
        path("POST /user/{id}/admin-invitation", null, "user");
        path("DELETE /user/{id}", null, "user");
        path("PUT /winch-training/members/{participantId}/roles", "{\"instructor\":false,\"student\":true}", "student");
        path("PUT /winch-training/students/{participantId}/totals", "{\"launches\":5,\"days\":1}", "student");

        path("GET /participant/fetch/{id}", null, "student");
        path("DELETE /participant/delete/{id}", null, "student");
        path("GET /service/fetch/{id}", null, "service");
        path("DELETE /service/delete/{id}", null, "service");
        path("GET /settings/holidays/{planId}", null, "plan");
        path("GET /plan/fetch/{id}", null, "plan");
        path("POST /plan/generate/{id}", null, "plan");
        path("GET /plan/unfilled/{id}", null, "plan");
        path("POST /plan/updatePlanEntry/{id}", "[]", "plan");
        path("GET /plan/download/pdf/{id}", null, "plan");
        path("GET /plan/download/csv/{planId}/{serviceId}", null, "plan", "service");
        path("GET /plan/{planId}/day-comments", null, "plan");
        path("PUT /plan/{planId}/day-comments/{date}", "{\"comment\":\"x\"}", "plan", "=2026-01-03");
        path("DELETE /plan/delete/{id}", null, "plan");
        path("POST /plan/serviceDates/save/{id}", "[]", "plan");
        path("DELETE /plan/serviceDates/delete/{id}", null, "serviceDate");
        path("POST /plan/participantAvailability/save/{id}", "[]", "plan");
        path("GET /plan/participantAvailability/fetch/{planId}/{userId}", null, "plan", "student");
        path("GET /plan/participantAvailability/fetch/{planId}", null, "plan");
        path("GET /plan/participantAvailability/fetch/{planId}/{serviceId}/{date}", null, "plan", "service", "=2026-01-03");
        path("GET /plan/availabilities/{planId}", null, "plan");
        path("GET /plan/availableServices/{planId}/{date}", null, "plan", "=2026-01-03");

        path("GET /maintenance/aircraft/{id}", null, "aircraft");
        path("PUT /maintenance/aircraft/{id}", AIRCRAFT, "aircraft");
        path("DELETE /maintenance/aircraft/{id}", null, "aircraft");
        path("POST /maintenance/aircraft/{id}/import-templates", "{\"templateIds\":[\"x\"]}", "aircraft");
        path("GET /maintenance/aircraft/{aircraftId}/tasks", null, "aircraft");
        path("POST /maintenance/aircraft/{aircraftId}/tasks", TASK.formatted(""), "aircraft");
        path("GET /maintenance/aircraft/{aircraftId}/defects", null, "aircraft");
        path("POST /maintenance/aircraft/{aircraftId}/defects", DEFECT.formatted(""), "aircraft");
        path("GET /maintenance/tasks/{id}", null, "task");
        path("PUT /maintenance/tasks/{id}", TASK.formatted(""), "task");
        path("DELETE /maintenance/tasks/{id}", null, "task");
        path("POST /maintenance/tasks/{id}/duplicate", "{}", "task");
        for (String action : List.of("start", "reset", "finish", "reopen", "sign")) {
            path("POST /maintenance/tasks/{id}/" + action, null, "task");
        }
        path("DELETE /maintenance/tasks/{id}/sign", null, "task");
        path("PUT /maintenance/tasks/{id}/status", "{\"status\":\"DONE\"}", "task");
        path("PUT /maintenance/tasks/{id}/checklist/{itemId}", "{\"done\":true}", "task", "taskStep");
        path("POST /maintenance/tasks/{id}/notes", "{\"content\":\"x\"}", "task");
        path("DELETE /maintenance/tasks/{id}/notes/{noteId}", null, "task", "taskNote");
        path("POST /maintenance/tasks/{id}/materials", MATERIAL.formatted("x"), "task");
        path("PUT /maintenance/tasks/{id}/materials/{materialId}", "{\"quantity\":1}", "task", "taskMaterial");
        path("DELETE /maintenance/tasks/{id}/materials/{materialId}", null, "task", "taskMaterial");
        path("GET /maintenance/defects/{id}", null, "defect");
        path("PUT /maintenance/defects/{id}", DEFECT.formatted(""), "defect");
        path("DELETE /maintenance/defects/{id}", null, "defect");
        path("PUT /maintenance/defects/{id}/status", "{\"status\":\"DONE\"}", "defect");
        path("POST /maintenance/defects/{id}/comments", "{\"content\":\"x\"}", "defect");
        path("DELETE /maintenance/defects/{id}/comments/{commentId}", null, "defect", "defectComment");
        path("POST /maintenance/defects/{id}/sign", null, "defect");
        path("DELETE /maintenance/defects/{id}/sign", null, "defect");
        path("POST /maintenance/defects/{id}/materials", MATERIAL.formatted("x"), "defect");
        path("PUT /maintenance/defects/{id}/materials/{materialId}", "{\"quantity\":1}", "defect", "defectMaterial");
        path("DELETE /maintenance/defects/{id}/materials/{materialId}", null, "defect", "defectMaterial");
        path("PUT /maintenance/templates/{id}", TEMPLATE, "template");
        path("DELETE /maintenance/templates/{id}", null, "template");
        path("PUT /maintenance/workshop/{id}", null, "slot");
        path("DELETE /maintenance/workshop/{id}", null, "slot");
        path("GET /maintenance/inventory/{id}/history", null, "item");
        path("POST /maintenance/inventory/{id}/receipt", "{\"quantity\":1}", "item");
        path("POST /maintenance/inventory/{id}/duplicate", "{}", "item");
        path("PUT /maintenance/inventory/{id}", ITEM.formatted(""), "item");
        path("DELETE /maintenance/inventory/{id}", null, "item");

        path("GET /maintenance/logbook/{id}", null, "logbookEntry");
        path("PUT /maintenance/logbook/{id}", null, "logbookEntry");
        path("DELETE /maintenance/logbook/{id}", null, "logbookEntry");
        path("POST /maintenance/logbook/{id}/photos", "photo", "logbookEntry");
        path("GET /maintenance/logbook/photos/{id}", null, "logbookPhoto");
        path("DELETE /maintenance/logbook/photos/{id}", null, "logbookPhoto");

        path("POST /maintenance/winch/settings/ropes/{id}/retire", "{}", "rope");
        path("PUT /maintenance/winch/settings/ropes/{id}/launch-total", "{\"launchTotal\":1}", "rope");
        path("PUT /maintenance/winch/settings/incident-types/{id}/questions", "{\"questions\":[]}", "incidentType");
        path("PUT /maintenance/winch/settings/incident-types/{id}/materials", "{\"itemIds\":[]}", "incidentType");
        path("PUT /maintenance/winch/settings/{kind}/{id}", "{\"name\":\"x\",\"active\":true}", "=ropes", "rope");
        path("DELETE /maintenance/winch/settings/{kind}/{id}", null, "=incident-types", "incidentType");
        path("PUT /maintenance/winch/days/{date}/ropes/{ropeId}/remark", "{\"text\":\"x\"}", "=today", "rope");
        path("PUT /maintenance/winch/days/{date}/ropes/{ropeId}/launches", "{\"launches\":3}", "=today", "rope");
        path("POST /maintenance/winch/ropes/{ropeId}/launches", null, "rope");
        path("POST /maintenance/winch/ropes/{ropeId}/photos", "photo", "rope");
        path("PUT /maintenance/winch/trainings/{id}", "{\"launches\":2}", "training");
        path("DELETE /maintenance/winch/trainings/{id}", null, "training");
        path("DELETE /maintenance/winch/incidents/{id}", null, "incident");
        path("GET /maintenance/winch/photos/{id}", null, "winchPhoto");
        path("DELETE /maintenance/winch/photos/{id}", null, "winchPhoto");

        path("GET /operations/aircraft/{aircraftId}/templates/{kind}", null, "aircraft", "=START");
        path("PUT /operations/aircraft/{aircraftId}/templates/{kind}", "{\"items\":[\"x\"]}", "aircraft", "=START");
        path("POST /operations/aircraft/{aircraftId}/templates/{kind}/duplicate", null, "aircraft", "=START");
        path("DELETE /operations/aircraft/{aircraftId}/templates/{kind}", null, "aircraft", "=START");
        path("GET /operations/aircraft/{aircraftId}/checklists/{kind}/today", null, "aircraft", "=START");
        path("POST /operations/aircraft/{aircraftId}/checklists/{kind}/today", null, "aircraft", "=START");
        path("GET /operations/checklists/{id}", null, "checklist");
        path("PUT /operations/checklists/{id}/items/{itemId}", "{\"result\":\"OK\"}", "checklist", "checklistItem");
        path("POST /operations/checklists/{id}/items/{itemId}/defect", DEFECT.formatted(""), "checklist", "checklistItem");
        for (String action : List.of("submit", "approve", "reopen")) {
            path("POST /operations/checklists/{id}/" + action, null, "checklist");
        }
    }

    /** Requests about the own club with one id of another one: {@code <kind>} is an own id, {@code >kind<} the foreign one. */
    private static final List<String[]> BODIES = List.of(
            new String[] { "POST", "maintenance/aircraft/<aircraft>/tasks", TASK.formatted(",\"defectId\":\">defect<\"") },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/tasks", TASK.formatted(",\"workshopId\":\">slot<\"") },
            new String[] { "PUT", "maintenance/tasks/<task>", TASK.formatted(",\"defectId\":\">defect<\"") },
            new String[] { "GET", "maintenance/aircraft/<aircraft>/tasks?workshopId=>slot<", null },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/import-templates", "{\"templateIds\":[\">template<\"]}" },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/import-templates", "{\"workshopId\":\">slot<\",\"templateIds\":[\"<template>\"]}" },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/defects", DEFECT.formatted(",\"assigneeIds\":[\">user<\"]") },
            new String[] { "PUT", "maintenance/defects/<defect>", DEFECT.formatted(",\"assigneeIds\":[\">user<\"]") },
            new String[] { "POST", "maintenance/workshop", SLOT.formatted(">aircraft<") },
            new String[] { "PUT", "maintenance/workshop/<slot>", SLOT.formatted(">aircraft<") },
            new String[] { "POST", "maintenance/tasks/<task>/materials", MATERIAL.formatted(">item<") },
            new String[] { "POST", "maintenance/defects/<defect>/materials", MATERIAL.formatted(">item<") },
            new String[] { "POST", "maintenance/inventory", ITEM.formatted(",\"compatibleItemIds\":[\">item<\"]") },
            new String[] { "PUT", "maintenance/inventory/<item>", ITEM.formatted(",\"compatibleItemIds\":[\">otherItem<\"]") },
            new String[] { "POST", "maintenance/inventory/stocktaking", "{\"counts\":[{\"itemId\":\">item<\",\"quantity\":3}]}" },
            new String[] { "POST", "maintenance/logbook", LOGBOOK.formatted(">aircraft<", "5678", "") },
            new String[] { "POST", "maintenance/logbook", LOGBOOK.formatted("<aircraft>", ">user<", "") },
            new String[] { "POST", "maintenance/logbook", LOGBOOK.formatted("<aircraft>", "5678", ",\"defectIds\":[\">defect<\"]") },
            new String[] { "POST", "maintenance/logbook", LOGBOOK.formatted("<aircraft>", "5678", ",\"materials\":[{\"itemId\":\">item<\",\"quantity\":1}]") },
            new String[] { "PUT", "maintenance/winch/settings/defect-aircraft", "{\"aircraftId\":\">aircraft<\"}" },
            new String[] { "PUT", "maintenance/winch/settings/winch-driver-service", "{\"serviceId\":\">service<\"}" },
            new String[] { "PUT", "maintenance/winch/settings/ropes/order", "{\"ids\":[\">rope<\"]}" },
            new String[] { "PUT", "maintenance/winch/settings/incident-types/<incidentType>/materials", "{\"itemIds\":[\">item<\"]}" },
            new String[] { "PUT", "maintenance/winch/settings/incident-types/<incidentType>/questions",
                    "{\"questions\":[{\"id\":\">question<\",\"question\":\"x\",\"answerType\":\"TEXT\"}]}" },
            new String[] { "POST", "maintenance/winch/incidents", "{\"ropeId\":\">rope<\",\"typeId\":\"<incidentType>\"}" },
            new String[] { "POST", "maintenance/winch/incidents", "{\"ropeId\":\"<rope>\",\"typeId\":\">incidentType<\"}" },
            new String[] { "POST", "maintenance/winch/incidents", "{\"ropeId\":\"<rope>\",\"typeId\":\"<incidentType>\",\"materials\":[" + MATERIAL.formatted(">item<") + "]}" },
            new String[] { "POST", "maintenance/winch/incidents",
                    "{\"ropeId\":\"<rope>\",\"typeId\":\"<incidentType>\",\"answers\":[{\"questionId\":\">question<\",\"answer\":\"x\"}]}" },
            new String[] { "POST", "maintenance/winch/days/today/trainings", "{\"studentId\":\">student<\",\"instructorId\":\"<instructor>\",\"launches\":1}" },
            new String[] { "POST", "maintenance/winch/days/today/trainings", "{\"studentId\":\"<student>\",\"instructorId\":\">instructor<\",\"launches\":1}" },
            new String[] { "POST", "operations/aircraft/<aircraft>/templates/START/duplicate", "{\"aircraftId\":\">aircraft<\",\"kind\":\"END\"}" },
            new String[] { "PUT", "participant/service-range", "{\"serviceId\":\">service<\",\"minAssignments\":1}" },
            new String[] { "POST", "participant/save", "{\"id\":\"\",\"firstname\":\"A\",\"lastname\":\"B\",\"email\":\"new@x.de\",\"dateOfBirth\":\"1990-01-01\","
                    + "\"participantServices\":[{\"service\":{\"id\":\">service<\",\"servicename\":\"x\"},\"minAssignments\":0}]}" },
            new String[] { "POST", "participant/save", "{\"id\":\">student<\",\"version\":0,\"firstname\":\"A\",\"lastname\":\"B\",\"email\":\"new@x.de\",\"dateOfBirth\":\"1990-01-01\"}" },
            new String[] { "POST", "participant/import/accept", "{\"participants\":[{\"firstname\":\"A\",\"lastname\":\"B\",\"email\":\"import@x.de\",\"dateOfBirth\":\"1990-01-01\",\"serviceIds\":[\">service<\"]}]}" },
            new String[] { "POST", "service/save", "{\"id\":\">service<\",\"version\":0,\"servicename\":\"x\"}" },
            new String[] { "POST", "settings/common-settings", "[{\"id\":\">setting<\",\"version\":0,\"settingKey\":\"alarm_password\",\"settingValue\":\"x\"}]" },
            new String[] { "POST", "plan/save", "{\"id\":\">plan<\",\"version\":0,\"name\":\"x\",\"dateFrom\":\"2026-01-01\",\"dateUntil\":\"2026-02-01\"}" },
            new String[] { "POST", "plan/save", "{\"id\":\"\",\"name\":\"x\",\"dateFrom\":\"2026-01-01\",\"dateUntil\":\"2026-02-01\",\"entries\":[" + entry("<service>", ">student<") + "]}" },
            new String[] { "POST", "plan/updatePlanEntry/<plan>", "[" + entry(">service<", "<student>") + "]" },
            new String[] { "POST", "plan/updatePlanEntry/<plan>", "[" + entry("<service>", ">student<") + "]" },
            new String[] { "POST", "plan/serviceDates/save/<plan>", "[{\"id\":\"\",\"date\":\"2026-01-03\",\"startTime\":\"09:00:00\",\"endTime\":\"12:00:00\","
                    + "\"mandatoryAssignees\":1,\"service\":{\"id\":\">service<\",\"servicename\":\"x\"}}]" },
            new String[] { "POST", "plan/participantAvailability/save/<plan>", answer(">student<", "<service>") },
            new String[] { "POST", "plan/participantAvailability/save/<plan>", answer("<student>", ">service<") },
            new String[] { "GET", "plan/download/csv/<plan>/>service<", null },
            new String[] { "GET", "statistics/schedule?planId=>plan<", null },
            // a part of another club below an own parent
            new String[] { "PUT", "maintenance/tasks/<task>/checklist/>taskStep<", "{\"done\":true}" },
            new String[] { "DELETE", "maintenance/tasks/<task>/notes/>taskNote<", null },
            new String[] { "DELETE", "maintenance/tasks/<task>/materials/>taskMaterial<", null },
            new String[] { "DELETE", "maintenance/defects/<defect>/comments/>defectComment<", null },
            new String[] { "DELETE", "maintenance/defects/<defect>/materials/>defectMaterial<", null },
            new String[] { "PUT", "operations/checklists/<checklist>/items/>checklistItem<", "{\"result\":\"OK\"}" });

    private static String entry(String service, String participant) {
        return "{\"startTime\":\"2026-01-03T09:00:00\",\"endTime\":\"2026-01-03T12:00:00\",\"service\":{\"id\":\"" + service
                + "\",\"version\":0,\"servicename\":\"x\"},\"participant\":{\"id\":\"" + participant + "\",\"version\":0,\"firstname\":\"A\",\"lastname\":\"B\"}}";
    }

    private static String answer(String participant, String service) {
        return "[{\"date\":\"2026-01-03\",\"participant\":{\"id\":\"" + participant + "\"},\"requestedService\":{\"id\":\"" + service + "\",\"servicename\":\"x\"}}]";
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;
    @Autowired
    private ClubClock clock;

    private final List<String> emptyBefore = new ArrayList<>();
    private Map<String, String> own;
    private Map<String, String> foreign;

    // --- both clubs with the same data

    @BeforeEach
    void twoClubs() {
        emptyBefore.clear();
        emptyBefore.addAll(tables().stream().filter(table -> jdbcTemplate.queryForObject("SELECT count(*) FROM \"" + table + "\"", Integer.class) == 0).toList());
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        jdbcTemplate.update("INSERT INTO tenant_module (tenant_id, module) SELECT ?, module FROM tenant_module WHERE tenant_id = ?", OTHER, TestTenant.ID);
        // the administrator works in both clubs, two accounts are only members of one of them
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES ('m-other', 0, ?, '5678')", OTHER);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-other', 'ROLE_ADMIN')");
        own = fill(TestTenant.ID, "a");
        foreign = fill(OTHER, "b");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
        emptyBefore.forEach(table -> jdbcTemplate.update("DELETE FROM \"" + table + "\""));
        jdbcTemplate.update("DELETE FROM winch_logbook_text WHERE tenant_id = ?", OTHER);
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id IN ('m-other', 'a-member', 'b-member')");
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id IN ('m-other', 'a-member', 'b-member')");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id IN ('a-user', 'b-user')");
        jdbcTemplate.update("DELETE FROM tenant_module WHERE tenant_id = ?", OTHER);
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }

    private List<String> tables() {
        return jdbcTemplate.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = 'PUBLIC' AND table_type = 'BASE TABLE' ORDER BY table_name", String.class);
    }

    private Map<String, String> fill(String tenantId, String p) {
        Map<String, String> ids = new HashMap<>();
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", p + "-user", p + "-user@test.com");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES (?, 0, ?, ?)", p + "-member", tenantId, p + "-user");
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_USER')", p + "-member");
        ids.put("user", p + "-user");
        jdbcTemplate.update("INSERT INTO service (id, version, tenant_id, servicename, add_at_import, minimum_age) VALUES (?, 0, ?, 'Winde', false, 18)", p + "-service", tenantId);
        ids.put("service", p + "-service");
        for (String person : List.of("student", "instructor")) {
            jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth) VALUES (?, 0, ?, 'Paul', 'Person', ?, '1990-01-01')",
                    p + "-" + person, tenantId, person + "@test.com");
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
        jdbcTemplate.update("INSERT INTO user_notification (id, version, tenant_id, user_id, type, created_at) VALUES (?, 0, ?, '5678', 'CHECKLIST_SUBMITTED', CURRENT_TIMESTAMP)", p + "-note", tenantId);
        ids.put("notification", p + "-note");

        HttpHeaders admin;
        try (var club = TenantContext.enter(tenantId)) {
            admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        }
        create(admin, "POST", "maintenance/aircraft", AIRCRAFT);
        ids.put("aircraft", id("maintenance_aircraft", tenantId));
        create(admin, "POST", "maintenance/inventory", ITEM.formatted("").replace("\"quantity\":1", "\"quantity\":50"));
        ids.put("item", id("maintenance_inventory_item", tenantId));
        create(admin, "POST", "maintenance/inventory", ITEM.formatted(""));
        ids.put("otherItem", id("maintenance_inventory_item", tenantId, "id <> '" + ids.get("item") + "'"));
        create(admin, "POST", "maintenance/templates", TEMPLATE);
        ids.put("template", id("maintenance_template", tenantId));
        create(admin, "POST", "maintenance/workshop", SLOT.formatted(ids.get("aircraft")).replace("2027", "2028"));
        ids.put("slot", id("maintenance_workshop_slot", tenantId));
        create(admin, "POST", "maintenance/aircraft/" + ids.get("aircraft") + "/defects", DEFECT.formatted(""));
        String defect = id("maintenance_defect", tenantId);
        ids.put("defect", defect);
        create(admin, "POST", "maintenance/defects/" + defect + "/comments", "{\"content\":\"x\"}");
        ids.put("defectComment", id("maintenance_defect_event", tenantId, "action = 'COMMENTED'"));
        create(admin, "POST", "maintenance/defects/" + defect + "/materials", MATERIAL.formatted(ids.get("item")));
        ids.put("defectMaterial", id("maintenance_material_usage", tenantId, "defect_id IS NOT NULL"));
        create(admin, "POST", "maintenance/aircraft/" + ids.get("aircraft") + "/tasks", TASK.formatted(""));
        String task = id("maintenance_task", tenantId);
        ids.put("task", task);
        ids.put("taskStep", id("maintenance_task_checklist_item", tenantId));
        create(admin, "POST", "maintenance/tasks/" + task + "/notes", "{\"content\":\"x\"}");
        ids.put("taskNote", id("maintenance_task_note", tenantId));
        create(admin, "POST", "maintenance/tasks/" + task + "/materials", MATERIAL.formatted(ids.get("item")));
        ids.put("taskMaterial", id("maintenance_material_usage", tenantId, "task_id IS NOT NULL"));
        create(admin, "POST", "maintenance/logbook", LOGBOOK.formatted(ids.get("aircraft"), "5678", ""));
        ids.put("logbookEntry", id("maintenance_logbook_entry", tenantId));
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
        create(admin, "POST", "operations/aircraft/" + ids.get("aircraft") + "/checklists/START/today", null);
        ids.put("checklist", id("operations_checklist", tenantId));
        ids.put("checklistItem", id("operations_checklist_item", tenantId));
        return ids;
    }

    private void create(HttpHeaders admin, String method, String path, String body) {
        ResponseEntity<String> response = send(admin, method, path, body);
        Assertions.assertThat(response.getStatusCode().is2xxSuccessful()).as(method + " " + path + ": " + response).isTrue();
    }

    private String id(String table, String tenantId) {
        return id(table, tenantId, "1 = 1");
    }

    private String id(String table, String tenantId, String condition) {
        return jdbcTemplate.queryForList("SELECT id FROM " + table + " WHERE tenant_id = ? AND " + condition, String.class, tenantId).getFirst();
    }

    private ResponseEntity<String> send(HttpHeaders admin, String method, String path, String body) {
        HttpEntity<?> entity = new HttpEntity<>(body, admin);
        if ("photo".equals(body)) {
            HttpHeaders headers = new HttpHeaders();
            headers.addAll(admin);
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
            HttpHeaders part = new HttpHeaders();
            part.setContentType(MediaType.IMAGE_JPEG);
            form.add("file", new HttpEntity<>(new ByteArrayResource(JPEG) {
                @Override
                public String getFilename() {
                    return "photo.jpg";
                }
            }, part));
            entity = new HttpEntity<>(form, headers);
        }
        return restTemplate.exchange(createURLWithPort(path), HttpMethod.valueOf(method), entity, String.class);
    }

    /** Every row of both clubs. */
    private Map<String, Set<String>> everything() {
        Map<String, Set<String>> rows = new TreeMap<>();
        for (String table : tables()) {
            Set<String> content = new TreeSet<>();
            jdbcTemplate.query("SELECT * FROM \"" + table + "\"", (org.springframework.jdbc.core.RowCallbackHandler) row -> {
                StringBuilder line = new StringBuilder();
                for (int i = 1; i <= row.getMetaData().getColumnCount(); i++) {
                    line.append(row.getString(i)).append('|');
                }
                content.add(line.toString());
            });
            rows.put(table, content);
        }
        return rows;
    }

    private void assertUnchanged(SoftAssertions softly, Map<String, Set<String>> before) {
        everything().forEach((table, rows) -> softly.assertThat(rows).as("rows of " + table).containsExactlyInAnyOrderElementsOf(before.get(table)));
    }

    // --- tests

    @Test
    void testIdsInThePath() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        Map<String, Set<String>> before = everything();
        SoftAssertions softly = new SoftAssertions();
        PATHS.forEach((endpoint, path) -> {
            String method = endpoint.substring(0, endpoint.indexOf(' '));
            String pattern = endpoint.substring(endpoint.indexOf(' ') + 2);
            String url = pattern;
            String unknownUrl = pattern;
            for (String kind : path.kinds()) {
                boolean fixed = kind.startsWith("=");
                String value = fixed ? kind.substring(1).replace("today", clock.today().toString()) : foreign.get(kind);
                Assertions.assertThat(value).as(kind).isNotNull();
                url = url.replaceFirst("\\{[^}]+}", Matcher.quoteReplacement(value));
                unknownUrl = unknownUrl.replaceFirst("\\{[^}]+}", Matcher.quoteReplacement(fixed ? value : UUID.randomUUID().toString()));
            }
            // these need references of the own club to get as far as the id in the path
            String body = switch (endpoint) {
                case "PUT /maintenance/workshop/{id}" -> SLOT.formatted(own.get("aircraft"));
                case "PUT /maintenance/logbook/{id}" -> LOGBOOK.formatted(own.get("aircraft"), "5678", "");
                case "POST /operations/aircraft/{aircraftId}/templates/{kind}/duplicate" -> "{\"aircraftId\":\"" + own.get("aircraft") + "\",\"kind\":\"END\"}";
                default -> path.body();
            };
            ResponseEntity<String> response = send(admin, method, url, body);
            ResponseEntity<String> unknown = send(admin, method, unknownUrl, body);
            softly.assertThat(response.getStatusCode()).as(endpoint + " " + response.getBody()).isEqualTo(HttpStatus.NOT_FOUND);
            softly.assertThat(response.getBody()).as(endpoint).isEqualTo(unknown.getBody());
            softly.assertThat(response.getStatusCode()).as(endpoint).isEqualTo(unknown.getStatusCode());
        });
        assertUnchanged(softly, before);
        softly.assertAll();
    }

    @Test
    void testIdsInTheBody() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        Map<String, Set<String>> before = everything();
        SoftAssertions softly = new SoftAssertions();
        for (String[] call : BODIES) {
            String name = String.join(" ", call[0], call[1], call[2]);
            ResponseEntity<String> response = send(admin, call[0], resolve(call[1], foreign), resolve(call[2], foreign));
            ResponseEntity<String> unknown = send(admin, call[0], resolve(call[1], null), resolve(call[2], null));
            softly.assertThat(response.getStatusCode()).as(name + " " + response.getBody()).isIn(HttpStatus.NOT_FOUND, HttpStatus.BAD_REQUEST);
            softly.assertThat(response.getStatusCode()).as(name).isEqualTo(unknown.getStatusCode());
        }
        assertUnchanged(softly, before);
        softly.assertAll();
    }

    /** The same requests with ids of the own club work, so the ones above fail because of the foreign id and nothing else. */
    @Test
    void testTheSameRequestsWorkWithOwnIds() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        SoftAssertions softly = new SoftAssertions();
        for (String[] call : BODIES) {
            ResponseEntity<String> response = send(admin, call[0], resolve(call[1], own), resolve(call[2], own));
            // 409: in conflict with one of the requests before, so the id was found
            softly.assertThat(response.getStatusCode().is2xxSuccessful() || response.getStatusCode() == HttpStatus.CONFLICT)
                    .as(String.join(" ", call[0], call[1], call[2]) + " " + response.getStatusCode() + " " + response.getBody()).isTrue();
        }
        softly.assertAll();
    }

    /** Own ids for {@code <kind>}, the given ones (null: unknown ones) for {@code >kind<}. */
    private String resolve(String text, Map<String, String> others) {
        if (text == null) {
            return null;
        }
        String result = Pattern.compile("<(\\w+)>").matcher(text).replaceAll(match -> own.get(match.group(1)));
        result = Pattern.compile(">(\\w+)<").matcher(result).replaceAll(match -> others == null ? UUID.randomUUID().toString() : others.get(match.group(1)));
        return result.replace("/today/", "/" + clock.today() + "/");
    }

    @Test
    void testEveryEndpointWithAnIdIsCovered() {
        Set<String> endpoints = new TreeSet<>();
        for (RequestMappingInfo info : requestMappingHandlerMapping.getHandlerMethods().keySet()) {
            for (String pattern : info.getPatternValues()) {
                if (pattern.contains("{")) {
                    info.getMethodsCondition().getMethods().forEach(method -> endpoints.add(method + " " + pattern));
                }
            }
        }
        Set<String> covered = new TreeSet<>(PATHS.keySet());
        covered.addAll(NO_IDS);
        Assertions.assertThat(endpoints).containsExactlyInAnyOrderElementsOf(covered);
    }
}
