package de.ct.manager.schedule.tenant;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.fasterxml.jackson.annotation.JsonIgnore;
import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;

/**
 * An id of another club behaves exactly like an unknown one, in the path and inside of the request body, and nothing is
 * changed by trying. Both clubs get the same data; the calls are those of an administrator of the first club. A new endpoint
 * with an id in its path has to be added to {@link #PATHS} (the test fails otherwise), a reference in
 * a request body or a query parameter to {@link #BODIES}, {@link #PARTS} or {@link #FILTERS} (a missing one fails as well).
 */
class ForeignIdsIntegrationTest extends AbstractTwoClubsIntegrationTest {

    /** Every endpoint with ids in its path: the kind of each id in order and the body. */
    static final Map<String, Path> PATHS = new LinkedHashMap<>();
    /** Endpoints whose variables are no ids of a club (or of the bug list and the platform, which have rules of their own). */
    private static final Set<String> NO_IDS = Set.of(
            "PUT /achievements/{key}/seen", "GET /participant/fetchByMail/{email:.+}", "GET /settings/states/{countryId}",
            "GET /maintenance/winch/days/{date}", "GET /operations/flight/days/{date}", "GET /operations/flight/days/{date}/protocol", "PUT /maintenance/winch/days/{date}/remark", "POST /maintenance/winch/days/{date}/trainings",
            "POST /maintenance/winch/settings/{kind}", "PUT /maintenance/winch/settings/{kind}/order",
            "PUT /platform/tenants/{id}", "PUT /platform/tenants/{id}/status", "POST /platform/tenants/{id}/deletion", "DELETE /platform/tenants/{id}/deletion", "POST /platform/tenants/{id}/administrator",
            "POST /platform/tenants/{id}/modules/preview", "PUT /platform/tenants/{id}/modules", "POST /platform/tenants/{id}/impersonate",
            "PUT /platform/super-admins/{userId}", "DELETE /platform/super-admins/{userId}",
            // the own clubs of an account, ClubSignInIntegrationTest
            "POST /auth/switch-tenant/{id}", "GET /public/tenants/{slug}/branding", "GET /public/tenants/{slug}/branding/logo",
            "GET /public/tenants/{slug}/branding/favicon",
            // kinds of interfaces, the same for every club
            "PUT /flight-preparation/settings/{kind}", "DELETE /flight-preparation/settings/{kind}", "DELETE /flight-preparation/settings/{kind}/key",
            "POST /flight-preparation/settings/{kind}/check",
            "GET /request/fetch/{id}", "DELETE /request/delete/{id}", "PUT /request/{id}/status",
            "GET /request/{requestId}/comments", "POST /request/{requestId}/comments");

    record Path(String[] kinds, String body) {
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

        String route = "{\"name\":\"x\",\"shared\":true,\"version\":0,\"content\":{\"points\":[{\"name\":\"A\"},{\"name\":\"B\"}],\"legs\":[{}],\"aircraft\":{\"deviations\":[]}}}";
        path("GET /flight-preparation/routes/{id}", null, "route");
        path("PUT /flight-preparation/routes/{id}", route, "route");
        path("DELETE /flight-preparation/routes/{id}", null, "route");
        path("PUT /flight-preparation/aircraft/{id}", "{\"type\":\"ASK 21\",\"registration\":\"D-0021\",\"deviations\":[],\"version\":0}", "flightPrepAircraft");
        path("DELETE /flight-preparation/aircraft/{id}", null, "flightPrepAircraft");
        path("PUT /flight-preparation/club-aircraft/{aircraftId}", "{\"deviations\":[]}", "aircraft");

        path("GET /participant/fetch/{id}", null, "student");
        path("DELETE /participant/delete/{id}", null, "student");
        path("GET /service/fetch/{id}", null, "service");
        path("DELETE /service/delete/{id}", null, "service");
        path("GET /settings/holidays/{planId}", null, "plan");
        path("GET /plan/fetch/{id}", null, "plan");
        path("POST /plan/generate/{id}", null, "plan");
        path("POST /plan/close/{id}", null, "plan");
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
        path("GET /maintenance/aircraft/{id}/photo", null, "aircraft");
        path("GET /maintenance/inventory/{id}/photo", null, "item");
        path("GET /maintenance/inventory/{id}/photo/thumbnail", null, "item");
        path("PUT /maintenance/inventory/{id}/photo", "photo", "item");
        path("DELETE /maintenance/inventory/{id}/photo", null, "item");
        path("PUT /maintenance/aircraft/{id}/photo", "photo", "aircraft");
        path("DELETE /maintenance/aircraft/{id}/photo", null, "aircraft");
        path("GET /maintenance/aircraft/{id}/manual", null, "aircraft");
        path("PUT /maintenance/aircraft/{id}/manual", "pdf", "aircraft");
        path("PUT /maintenance/aircraft/{id}/manual/link", "{\"url\":\"https://example.com/x.pdf\"}", "aircraft");
        path("DELETE /maintenance/aircraft/{id}/manual", null, "aircraft");
        path("PUT /maintenance/aircraft/{id}/schema", SCHEMA, "aircraft");
        path("DELETE /maintenance/aircraft/{id}/schema", null, "aircraft");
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
        path("PUT /maintenance/defects/{id}/location", LOCATION, "defect");
        path("DELETE /maintenance/defects/{id}/location", null, "defect");
        path("POST /maintenance/defects/{id}/comments", "{\"content\":\"x\"}", "defect");
        path("DELETE /maintenance/defects/{id}/comments/{commentId}", null, "defect", "defectComment");
        path("POST /maintenance/defects/{id}/sign", null, "defect");
        path("DELETE /maintenance/defects/{id}/sign", null, "defect");
        path("POST /maintenance/defects/{id}/materials", MATERIAL.formatted("x"), "defect");
        path("PUT /maintenance/defects/{id}/materials/{materialId}", "{\"quantity\":1}", "defect", "defectMaterial");
        path("DELETE /maintenance/defects/{id}/materials/{materialId}", null, "defect", "defectMaterial");
        path("PUT /maintenance/templates/{id}", TEMPLATE, "template");
        path("DELETE /maintenance/templates/{id}", null, "template");
        path("PUT /maintenance/task-categories/{id}", "{\"name\":\"Neu\"}", "taskCategory");
        path("DELETE /maintenance/task-categories/{id}", null, "taskCategory");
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
        path("POST /maintenance/defects/{id}/photos", "photo", "defect");
        path("GET /maintenance/defects/photos/{photoId}", null, "defectPhoto");
        path("DELETE /maintenance/defects/photos/{photoId}", null, "defectPhoto");
        path("POST /maintenance/logbook/{id}/photos", "photo", "logbookEntry");
        path("GET /maintenance/logbook/photos/{id}", null, "logbookPhoto");
        path("DELETE /maintenance/logbook/photos/{id}", null, "logbookPhoto");

        path("POST /maintenance/winch/settings/ropes/{id}/retire", "{}", "rope");
        path("PUT /operations/settings/documents/{id}", "{\"title\":\"x\"}", "document");
        path("DELETE /operations/settings/documents/{id}", null, "document");
        path("GET /operations/documents/{id}", null, "document");
        path("POST /operations/flight/today/releases/{grantId}/withdraw", "{\"contact\":\"x\"}", "flightGrant");
        path("POST /operations/flight/days/{date}/events/{eventId}/correct", "{\"comment\":\"x\"}", "=today", "flightGrant");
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
        path("PUT /operations/aircraft/{aircraftId}/checklists/{kind}/today/items/{position}", "{\"result\":\"OK\"}", "aircraft", "=START", "=0");
        path("POST /operations/aircraft/{aircraftId}/checklists/{kind}/today/items/{position}/defect", DEFECT.formatted(""), "aircraft", "=START", "=0");
        path("GET /operations/checklists/{id}", null, "checklist");
        path("PUT /operations/checklists/{id}/items/{itemId}", "{\"result\":\"OK\"}", "checklist", "checklistItem");
        path("POST /operations/checklists/{id}/items/{itemId}/defect", DEFECT.formatted(""), "checklist", "checklistItem");
        for (String action : List.of("submit", "approve", "reopen")) {
            path("POST /operations/checklists/{id}/" + action, null, "checklist");
        }

        path("GET /events/{id}", null, "event");
        path("PUT /events/{id}", EVENT, "event");
        path("DELETE /events/{id}", null, "event");
        for (String action : List.of("start", "end", "code", "join", "leave", "attendees/recheck", "protocol/saved", "protocol/waive")) {
            path("POST /events/{id}/" + action, null, "event");
        }
        path("GET /events/{id}/stream", null, "event");
        path("POST /events/{id}/cancel", null, "activity");
        path("GET /events/{id}/organizer-candidates", null, "activity");
        path("PUT /events/{id}/organizers", "{\"userIds\":[]}", "activity");
        path("GET /events/{id}/registrations", null, "activity");
        path("PUT /events/{id}/registrations/me", "{\"status\":\"ACCEPTED\"}", "activity");
        path("DELETE /events/{id}/registrations/me", null, "activity");
        path("GET /events/{id}/members", null, "activity");
        path("POST /events/{id}/invitations", "{\"everybody\":true}", "activity");
        path("POST /events/{id}/registrations", "{\"participantId\":\"x\"}", "activity");
        path("PUT /events/{id}/registrations/{registrationId}", "{\"status\":\"MAYBE\"}", "activity", "registration");
        path("DELETE /events/{id}/registrations/{registrationId}", null, "activity", "registration");
        path("GET /events/{eventId}/tasks", null, "activity");
        path("POST /events/{eventId}/tasks", EVENT_TASK.formatted(""), "activity");
        path("GET /events/{eventId}/task-templates", null, "activity");
        path("POST /events/{eventId}/import-templates", "{\"templateIds\":[\"x\"]}", "activity");
        path("GET /events/{eventId}/tasks/{id}", null, "activity", "eventTask");
        path("PUT /events/{eventId}/tasks/{id}", EVENT_TASK.formatted(""), "activity", "eventTask");
        path("DELETE /events/{eventId}/tasks/{id}", null, "activity", "eventTask");
        path("POST /events/{eventId}/tasks/{id}/duplicate", "{}", "activity", "eventTask");
        path("PUT /events/{eventId}/tasks/{id}/status", "{\"status\":\"DONE\"}", "activity", "eventTask");
        path("POST /events/{eventId}/tasks/{id}/notes", "{\"content\":\"x\"}", "activity", "eventTask");
        for (String action : List.of("start", "reset", "finish", "reopen")) {
            path("POST /events/{eventId}/tasks/{id}/" + action, null, "activity", "eventTask");
        }
        path("PUT /events/{eventId}/tasks/{id}/checklist/{itemId}", "{\"done\":true}", "activity", "eventTask", "eventTaskStep");
        path("DELETE /events/{eventId}/tasks/{id}/notes/{noteId}", null, "activity", "eventTask", "eventTaskNote");
        path("PUT /events/task-templates/{templateId}", EVENT_TEMPLATE.formatted(""), "eventTemplate");
        path("DELETE /events/task-templates/{templateId}", null, "eventTemplate");
        path("PUT /events/task-categories/{categoryId}", "{\"name\":\"Neu\"}", "eventTaskCategory");
        path("DELETE /events/task-categories/{categoryId}", null, "eventTaskCategory");
        path("GET /events/{id}/protocol", null, "event");
        path("GET /events/{id}/attendees", null, "event");
        path("GET /events/{id}/candidates", null, "event");
        path("POST /events/{id}/attendees", "{\"participantId\":\"x\"}", "event");
        path("PUT /events/{id}/attendees/{attendeeId}/left", "{\"left\":true}", "event", "attendee");
        path("PUT /events/{id}/youth-representative", "{}", "event");
        path("DELETE /events/{id}/attendees/{attendeeId}", null, "event", "attendee");
        path("GET /events/{id}/polls", null, "event");
        path("POST /events/{id}/motions", MOTION, "event");
        path("PUT /events/{id}/motions/{motionId}", MOTION, "event", "motion");
        path("DELETE /events/{id}/motions/{motionId}", null, "event", "motion");
        path("GET /events/{id}/motions/{motionId}/file", null, "event", "motion");
        path("PUT /events/{id}/motions/{motionId}/file", "photo", "event", "motion");
        path("DELETE /events/{id}/motions/{motionId}/file", null, "event", "motion");
        path("POST /events/{id}/polls", POLL, "event");
        path("PUT /events/{id}/polls/order", "{\"pollIds\":[]}", "event");
        path("PUT /events/{id}/polls/{pollId}", POLL, "event", "draftPoll");
        path("DELETE /events/{id}/polls/{pollId}", null, "event", "draftPoll");
        path("GET /events/{id}/polls/{pollId}/votes", null, "event", "donePoll");
        path("PUT /events/{id}/polls/{pollId}/vote", "{\"optionIds\":[\"x\"]}", "event", "openPoll");
        path("PUT /events/{id}/polls/{pollId}/exclusions", "{\"attendeeIds\":[]}", "event", "draftPoll");
        path("PUT /events/{id}/polls/{pollId}/external-votes", "{\"ballots\":0,\"counts\":[]}", "event", "pendingPoll");
        path("POST /events/{id}/polls/{pollId}/open", null, "event", "draftPoll");
        path("POST /events/{id}/polls/{pollId}/extend", "{\"seconds\":60}", "event", "openPoll");
        path("POST /events/{id}/polls/{pollId}/close", null, "event", "openPoll");
    }

    /** Requests about the own club with one id of another one: {@code <kind>} is an own id, {@code >kind<} the foreign one. */
    private static final List<String[]> BODIES = List.of(
            new String[] { "POST", "maintenance/aircraft/<aircraft>/tasks", TASK.formatted(",\"defectId\":\">defect<\"") },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/tasks", TASK.formatted(",\"workshopId\":\">slot<\"") },
            new String[] { "PUT", "maintenance/tasks/<task>", TASK.formatted(",\"defectId\":\">defect<\"") },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/tasks", TASK.formatted(",\"taskCategoryId\":\">taskCategory<\"") },
            new String[] { "PUT", "maintenance/tasks/<task>", TASK.formatted(",\"taskCategoryId\":\">taskCategory<\"") },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/tasks", TASK.formatted(",\"prerequisiteIds\":[\">task<\"]") },
            new String[] { "PUT", "maintenance/tasks/<laterTask>", TASK.formatted(",\"prerequisiteIds\":[\">task<\"]") },
            new String[] { "POST", "maintenance/templates", TEMPLATE.replace("}]}", "}],\"taskCategoryId\":\">taskCategory<\"}") },
            new String[] { "PUT", "maintenance/templates/<template>", TEMPLATE.replace("}]}", "}],\"taskCategoryId\":\">taskCategory<\"}") },
            new String[] { "PUT", "maintenance/task-categories/order", "{\"ids\":[\">taskCategory<\"]}" },
            new String[] { "GET", "maintenance/aircraft/<aircraft>/tasks?workshopId=>slot<", null },
            new String[] { "POST", "maintenance/templates", TEMPLATE.replace("}]}", "}],\"prerequisiteIds\":[\">template<\"]}") },
            new String[] { "PUT", "maintenance/templates/<laterTemplate>", TEMPLATE.replace("}]}", "}],\"prerequisiteIds\":[\">template<\"]}") },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/import-templates", "{\"templateIds\":[\">template<\"]}" },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/import-templates", "{\"workshopId\":\">slot<\",\"templateIds\":[\"<template>\"]}" },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/defects", DEFECT.formatted(",\"assigneeIds\":[\">user<\"]") },
            new String[] { "PUT", "maintenance/defects/<defect>", DEFECT.formatted(",\"assigneeIds\":[\">user<\"]") },
            new String[] { "POST", "maintenance/aircraft/<aircraft>/defects", DEFECT.formatted(",\"classificationId\":\">defectClassification<\"") },
            new String[] { "PUT", "maintenance/defects/<defect>", DEFECT.formatted(",\"classificationId\":\">defectClassification<\"") },
            new String[] { "POST", "operations/checklists/<checklist>/items/<checklistItem>/defect", DEFECT.formatted(",\"classificationId\":\">defectClassification<\"") },
            new String[] { "POST", "operations/aircraft/<aircraft>/checklists/START/today/items/0/defect", DEFECT.formatted(",\"classificationId\":\">defectClassification<\"") },
            new String[] { "PUT", "maintenance/defect-classifications", "{\"classifications\":[{\"id\":\">defectClassification<\",\"name\":\"x\",\"priority\":\"LOW\"}]}" },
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
            new String[] { "PUT", "maintenance/logbook/<logbookEntry>", LOGBOOK.formatted("<aircraft>", "5678", ",\"materials\":[{\"id\":\">logbookMaterial<\",\"quantity\":1}]") },
            new String[] { "PUT", "maintenance/logbook/<logbookEntry>", LOGBOOK.formatted(">aircraft<", "5678", "") },
            new String[] { "PUT", "maintenance/logbook/<logbookEntry>", LOGBOOK.formatted("<aircraft>", ">user<", "") },
            new String[] { "PUT", "maintenance/logbook/<logbookEntry>", LOGBOOK.formatted("<aircraft>", "5678", ",\"defectIds\":[\">defect<\"]") },
            new String[] { "PUT", "maintenance/logbook/<logbookEntry>", LOGBOOK.formatted("<aircraft>", "5678", ",\"materials\":[{\"itemId\":\">item<\",\"quantity\":1}]") },
            new String[] { "PUT", "maintenance/winch/settings/defect-aircraft", "{\"aircraftId\":\">aircraft<\"}" },
            new String[] { "PUT", "maintenance/winch/settings/winch-driver-service", "{\"serviceId\":\">service<\"}" },
            new String[] { "POST", "operations/flight/today/instructors", "{\"instructorId\":\"<pilot>\",\"secondInstructorId\":\">user<\"}" },
            new String[] { "POST", "operations/flight/today/start", "{\"instructorId\":\">user<\"}" },
            new String[] { "POST", "operations/flight/today/instructors", "{\"instructorId\":\">user<\"}" },
            new String[] { "POST", "operations/flight/days/today/events/<flightInstructor>/correct", "{\"comment\":\"x\",\"instructorId\":\">user<\"}" },
            new String[] { "POST", "operations/checklists/<checklist>/submit", "{\"instructorId\":\">user<\"}" },
            new String[] { "PUT", "operations/settings/roles", "{\"flightDirectorServiceIds\":[\">service<\"],\"flightInstructorServiceIds\":[]}" },
            new String[] { "PUT", "operations/settings/roles", "{\"flightDirectorServiceIds\":[],\"flightInstructorServiceIds\":[\">service<\"]}" },
            new String[] { "POST", "operations/flight/today/start", "{\"directionId\":\">direction<\"}" },
            new String[] { "POST", "operations/flight/today/direction", "{\"directionId\":\">direction<\"}" },
            new String[] { "POST", "operations/flight/today/releases", "{\"sectorId\":\">sector<\",\"upper\":{\"value\":70,\"unit\":\"FL\"},\"contact\":\"x\"}" },
            new String[] { "POST", "operations/flight/days/today/events/<flightDirection>/correct", "{\"comment\":\"x\",\"directionId\":\">direction<\"}" },
            new String[] { "PUT", "operations/settings/directions", "{\"directions\":[{\"id\":\">direction<\",\"name\":\"x\"}]}" },
            new String[] { "PUT", "operations/settings/sectors", "{\"sectors\":[{\"id\":\">sector<\",\"name\":\"x\"}]}" },
            new String[] { "PUT", "operations/settings/contacts", "{\"contacts\":[{\"id\":\">contact<\",\"kind\":\"CONTACT\",\"name\":\"x\"}]}" },
            new String[] { "PUT", "operations/settings/rope-positions", "{\"positions\":[{\"id\":\">ropePosition<\",\"name\":\"x\"}]}" },
            new String[] { "PUT", "operations/settings/documents/order", "{\"ids\":[\">document<\"]}" },
            new String[] { "PUT", "operations/settings/rope-assignment", "{\"followDirection\":false,\"fixed\":[{\"ropeId\":\">rope<\"}],\"directions\":[]}" },
            new String[] { "PUT", "operations/settings/rope-assignment", "{\"followDirection\":false,\"fixed\":[{\"ropeId\":\"<rope>\",\"positionId\":\">ropePosition<\"}],\"directions\":[]}" },
            new String[] { "PUT", "operations/settings/rope-assignment", "{\"followDirection\":false,\"fixed\":[],\"directions\":[{\"directionId\":\">direction<\",\"ropes\":[]}]}" },
            new String[] { "PUT", "operations/settings/rope-assignment", "{\"followDirection\":false,\"fixed\":[],\"directions\":[{\"directionId\":\"<direction>\",\"ropes\":[{\"ropeId\":\">rope<\"}]}]}" },
            new String[] { "PUT", "operations/settings/rope-assignment", "{\"followDirection\":false,\"fixed\":[],\"directions\":[{\"directionId\":\"<direction>\",\"ropes\":[{\"ropeId\":\"<rope>\",\"positionId\":\">ropePosition<\"}]}]}" },
            new String[] { "PUT", "maintenance/winch/settings/ropes/order", "{\"ids\":[\">rope<\"]}" },
            new String[] { "PUT", "maintenance/winch/settings/incident-types/<incidentType>/materials", "{\"itemIds\":[\">item<\"]}" },
            new String[] { "PUT", "maintenance/winch/settings/incident-types/<incidentType>/questions",
                    "{\"questions\":[{\"id\":\">question<\",\"question\":\"x\",\"answerType\":\"TEXT\"}]}" },
            new String[] { "PUT", "maintenance/winch/direction", "{\"directionId\":\">direction<\"}" },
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
            new String[] { "POST", "plan/save", "{\"id\":\"\",\"name\":\"x\",\"dateFrom\":\"2026-01-01\",\"dateUntil\":\"2026-02-01\",\"entries\":[" + entry(">service<", "<student>") + "]}" },
            new String[] { "POST", "plan/save", "{\"id\":\"\",\"name\":\"x\",\"dateFrom\":\"2026-01-01\",\"dateUntil\":\"2026-02-01\",\"serviceDates\":[" + serviceDate("\"id\":\"\"", ">service<") + "]}" },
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
            new String[] { "POST", "events", "{\"name\":\"x\",\"startsAt\":\"2099-01-03T19:00:00\",\"version\":0,\"kind\":\"ACTIVITY\",\"typeId\":\">eventType<\"}" },
            new String[] { "PUT", "events/<activity>", "{\"name\":\"x\",\"startsAt\":\"2099-01-03T19:00:00\",\"version\":0,\"kind\":\"ACTIVITY\",\"typeId\":\">eventType<\"}" },
            new String[] { "PUT", "events/types", "{\"types\":[{\"id\":\">eventType<\",\"name\":\"x\"}]}" },
            new String[] { "PUT", "events/<activity>/organizers", "{\"userIds\":[\">user<\"]}" },
            new String[] { "POST", "events/<activity>/invitations", "{\"participantIds\":[\">instructor<\"]}" },
            new String[] { "POST", "events/<activity>/registrations", "{\"participantId\":\">instructor<\"}" },
            new String[] { "PUT", "events/<activity>/registrations/>registration<", "{\"status\":\"MAYBE\"}" },
            new String[] { "POST", "events/<activity>/tasks", EVENT_TASK.formatted(",\"taskCategoryId\":\">eventTaskCategory<\"") },
            new String[] { "POST", "events/<activity>/tasks", EVENT_TASK.formatted(",\"prerequisiteIds\":[\">eventTask<\"]") },
            new String[] { "POST", "events/<activity>/tasks", EVENT_TASK.formatted(",\"assigneeIds\":[\">user<\"]") },
            new String[] { "PUT", "events/<activity>/tasks/<laterEventTask>", EVENT_TASK.formatted(",\"taskCategoryId\":\">eventTaskCategory<\"") },
            new String[] { "PUT", "events/<activity>/tasks/<laterEventTask>", EVENT_TASK.formatted(",\"prerequisiteIds\":[\">eventTask<\"]") },
            new String[] { "PUT", "events/<activity>/tasks/<laterEventTask>", EVENT_TASK.formatted(",\"assigneeIds\":[\">user<\"]") },
            new String[] { "GET", "events/<activity>/tasks/>eventTask<", null },
            new String[] { "POST", "events/task-templates", EVENT_TEMPLATE.formatted(",\"typeIds\":[\">eventType<\"]") },
            new String[] { "POST", "events/task-templates", EVENT_TEMPLATE.formatted(",\"taskCategoryId\":\">eventTaskCategory<\"") },
            new String[] { "POST", "events/task-templates", EVENT_TEMPLATE.formatted(",\"prerequisiteIds\":[\">eventTemplate<\"]") },
            new String[] { "PUT", "events/task-templates/<laterEventTemplate>", EVENT_TEMPLATE.formatted(",\"typeIds\":[\">eventType<\"]") },
            new String[] { "PUT", "events/task-templates/<laterEventTemplate>", EVENT_TEMPLATE.formatted(",\"taskCategoryId\":\">eventTaskCategory<\"") },
            new String[] { "PUT", "events/task-templates/<laterEventTemplate>", EVENT_TEMPLATE.formatted(",\"prerequisiteIds\":[\">eventTemplate<\"]") },
            new String[] { "POST", "events/<activity>/import-templates", "{\"templateIds\":[\">eventTemplate<\"]}" },
            new String[] { "PUT", "events/task-categories/order", "{\"ids\":[\">eventTaskCategory<\"]}" },
            new String[] { "PUT", "events/<event>/attendees/>attendee</left", "{\"left\":true}" },
            new String[] { "POST", "events/<event>/attendees", "{\"participantId\":\">student<\"}" },
            new String[] { "PUT", "events/<event>/youth-representative", "{\"participantId\":\">student<\"}" },
            new String[] { "POST", "events/<event>/motions", "{\"title\":\"x\",\"movers\":[{\"participantId\":\">student<\"}]}" },
            new String[] { "PUT", "events/<event>/motions/<motion>", "{\"title\":\"x\",\"version\":0,\"movers\":[{\"participantId\":\">student<\"}]}" },
            new String[] { "PUT", "events/<event>/motions/>motion<", "{\"title\":\"x\",\"version\":0,\"movers\":[]}" },
            new String[] { "PUT", "events/<event>/polls/<draftPoll>", "{\"question\":\"x\",\"type\":\"PUBLIC\",\"answerType\":\"YES_NO\",\"version\":0,\"motionId\":\">motion<\"}" },
            new String[] { "DELETE", "events/<event>/attendees/>attendee<", null },
            new String[] { "DELETE", "events/<event>/polls/>openPoll<", null },
            new String[] { "PUT", "events/<event>/polls/order", "{\"pollIds\":[\">draftPoll<\"]}" },
            new String[] { "PUT", "events/<event>/polls/<draftPoll>/exclusions", "{\"attendeeIds\":[\">attendee<\"]}" },
            new String[] { "PUT", "events/<event>/polls/<openPoll>/vote", "{\"optionIds\":[\">openOption<\"]}" },
            new String[] { "PUT", "events/<event>/polls/<pendingPoll>/external-votes", "{\"ballots\":1,\"counts\":[{\"optionId\":\">pendingOption<\",\"votes\":1}]}" },
            new String[] { "PUT", "operations/checklists/<checklist>/items/>checklistItem<", "{\"result\":\"OK\"}" },
            // last: a second draft would change the order of the drafts above
            new String[] { "POST", "events/<event>/polls", "{\"question\":\"x\",\"type\":\"PUBLIC\",\"answerType\":\"YES_NO\",\"motionId\":\">motion<\"}" });

    /** Ids of parts saved along with an own record: a foreign one is never touched nor taken over, the answer is the one for an unknown id. */
    private static final List<String[]> PARTS = new ArrayList<>();

    static {
        for (String version : List.of("", "\"version\":0,")) {
            String plan = "{\"id\":\"<plan>\",\"version\":0,\"name\":\"x\",\"dateFrom\":\"2026-01-01\",\"dateUntil\":\"2026-02-01\",%s}";
            PARTS.add(new String[] { "POST", "plan/save", plan.formatted("\"entries\":[" + entry("<service>", "<student>").replaceFirst("\\{", "{" + version + "\"id\":\">entry<\",") + "]") });
            PARTS.add(new String[] { "POST", "plan/save", plan.formatted("\"serviceDates\":[" + serviceDate(version + "\"id\":\">serviceDate<\"", "<service>") + "]") });
            PARTS.add(new String[] { "POST", "plan/updatePlanEntry/<plan>", "[" + entry("<service>", "<student>").replaceFirst("\\{", "{" + version + "\"id\":\">entry<\",") + "]" });
            PARTS.add(new String[] { "POST", "plan/serviceDates/save/<plan>", "[" + serviceDate(version + "\"id\":\">serviceDate<\"", "<service>") + "]" });
            PARTS.add(new String[] { "POST", "plan/participantAvailability/save/<plan>", answer("<student>", "<service>").replaceFirst("\\{", "{" + version + "\"id\":\">answer<\",") });
            PARTS.add(new String[] { "POST", "service/save", "{\"id\":\"<service>\",\"version\":0,\"servicename\":\"Winde\",\"settings\":[{" + version + "\"id\":\">range<\",\"rangeFrom\":\"05-01\","
                    + "\"rangeTo\":\"06-30\",\"mandatoryAssignees\":2,\"saturdays\":true,\"startTime\":\"09:00\",\"endTime\":\"10:00\"}]}" });
            PARTS.add(new String[] { "POST", "participant/save", "{\"id\":\"<student>\",\"version\":0,\"firstname\":\"A\",\"lastname\":\"B\",\"email\":\"student@test.com\",\"dateOfBirth\":\"1990-01-01\","
                    + "\"participantServices\":[{\"id\":{\"participantId\":\">student<\",\"serviceId\":\">service<\"},\"service\":{\"id\":\"<service>\"},\"minAssignments\":0}]}" });
            PARTS.add(new String[] { "PUT", "settings/schedule", "[{" + version + "\"id\":\">planSetting<\",\"settingKey\":\"min_participation_count\",\"settingValue\":\"7\"}]" });
            PARTS.add(new String[] { "PUT", "maintenance/tasks/<task>", TASK.formatted(",\"workshopId\":\">slot<\"") });
        }
    }

    /** Filters of lists: the answer is the one for an unknown id. */
    private static final List<String> FILTERS = List.of("maintenance/defects?aircraftId=", "maintenance/workshop?aircraftId=", "maintenance/logbook?aircraftId=",
            "maintenance/logbook?defectId=", "operations/checklists?aircraftId=");

    private static String serviceDate(String fields, String service) {
        return "{" + fields + ",\"date\":\"2026-01-03\",\"startTime\":\"09:00:00\",\"endTime\":\"12:00:00\",\"mandatoryAssignees\":1,"
                + "\"service\":{\"id\":\"" + service + "\",\"version\":0,\"servicename\":\"x\"}}";
    }

    private static String entry(String service, String participant) {
        return "{\"startTime\":\"2026-01-03T09:00:00\",\"endTime\":\"2026-01-03T12:00:00\",\"service\":{\"id\":\"" + service
                + "\",\"version\":0,\"servicename\":\"x\"},\"participant\":{\"id\":\"" + participant + "\",\"version\":0,\"firstname\":\"A\",\"lastname\":\"B\"}}";
    }

    private static String answer(String participant, String service) {
        return "[{\"date\":\"2026-01-03\",\"participant\":{\"id\":\"" + participant + "\"},\"requestedService\":{\"id\":\"" + service + "\",\"servicename\":\"x\"}}]";
    }

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    /** The caller takes part in the event with a vote. */
    @Override
    protected void fillTheOtherClub() {
        super.fillTheOtherClub();
        jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth) VALUES ('a-voter', 0, ?, 'Olaf', 'Voter', 'admin@test.de', '1980-01-01')", TestTenant.ID);
        jdbcTemplate.update("INSERT INTO club_event_attendee (id, version, tenant_id, event_id, participant_id, name, voting_reason, joined_at, self_joined) "
                + "VALUES ('a-voter', 0, ?, 'a-event', 'a-voter', 'Voter, Olaf', 'ELIGIBLE', CURRENT_TIMESTAMP, true)", TestTenant.ID);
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

    @Test
    void testIdsOfPartsNeverReachTheOtherClub() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        Map<String, Set<String>> before = rowsOfTheOtherClub();
        SoftAssertions softly = new SoftAssertions();
        for (String[] call : PARTS) {
            String name = String.join(" ", call);
            // the versions of the own records go up with every call
            jdbcTemplate.update("UPDATE plan SET version = 0");
            jdbcTemplate.update("UPDATE participant SET version = 0");
            jdbcTemplate.update("UPDATE service SET version = 0");
            ResponseEntity<String> response = send(admin, call[0], resolve(call[1], foreign), resolve(call[2], foreign));
            jdbcTemplate.update("UPDATE plan SET version = 0");
            jdbcTemplate.update("UPDATE participant SET version = 0");
            jdbcTemplate.update("UPDATE service SET version = 0");
            ResponseEntity<String> unknown = send(admin, call[0], resolve(call[1], null), resolve(call[2], null));
            softly.assertThat(response.getStatusCode()).as(name + " " + response.getBody()).isEqualTo(unknown.getStatusCode());
            softly.assertThat(response.getStatusCode().is5xxServerError()).as(name + " " + response.getBody()).isFalse();
        }
        rowsOfTheOtherClub().forEach((table, rows) -> softly.assertThat(rows).as("rows of " + table).isEqualTo(before.get(table)));
        everything().forEach((table, rows) -> rows.stream().filter(row -> row.contains(TestTenant.ID)).forEach(row -> foreign.values()
                .forEach(id -> softly.assertThat(row).as("row of " + table).doesNotContain(id + "|"))));
        softly.assertAll();
    }

    private Map<String, Set<String>> rowsOfTheOtherClub() {
        Map<String, Set<String>> rows = everything();
        rows.replaceAll((table, content) -> content.stream().filter(row -> row.contains(OTHER)).map(row -> {
            // only their versions are reset by this test
            return Set.of("PLAN", "PARTICIPANT", "SERVICE").contains(table) ? row.replaceAll("\\|\\d+\\|", "|") : row;
        }).collect(Collectors.toCollection(TreeSet::new)));
        return rows;
    }

    @Test
    void testFiltersWithIds() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        for (String filter : FILTERS) {
            String kind = filter.endsWith("defectId=") ? "defect" : "aircraft";
            ResponseEntity<String> response = send(admin, "GET", filter + foreign.get(kind), null);
            ResponseEntity<String> unknown = send(admin, "GET", filter + UUID.randomUUID(), null);
            Assertions.assertThat(response.getStatusCode()).as(filter).isEqualTo(unknown.getStatusCode());
            Assertions.assertThat(response.getBody()).as(filter).isEqualTo(unknown.getBody());
        }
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
        return result.replace("/days/today/", "/days/" + clock.today() + "/");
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

    // --- references in requests

    /** Fields that name no record of a club, or of the bug list (RequestIntegrationTest). */
    private static final Set<String> NO_REFERENCES = Set.of(
            // the chip of the alarm system
            "GET /alarm/page ?rfidId", "POST /alarm/save rfidId",
            "POST /request/save id",
            // always refused, also with own ids
            "POST /maintenance/logbook materials.id", "POST /operations/checklists/{id}/items/{itemId}/defect assigneeIds",
            "POST /operations/aircraft/{aircraftId}/checklists/{kind}/today/items/{position}/defect assigneeIds",
            // public holidays, the same for all clubs; the row itself is always a new one
            "POST /settings/selected-state country.id", "POST /settings/selected-state state.id", "POST /settings/selected-state id");

    /**
     * Every field that may name a record, found in the types of the request bodies and in the query parameters, has a call in
     * {@link #BODIES}, {@link #PARTS} or {@link #FILTERS}: fields called {@code …Id(s)} and the {@code id} of entities sent as they are (those saved along with
     * them, or only referred to).
     */
    @Test
    void testEveryReferenceInARequestIsCovered() {
        Set<String> references = new TreeSet<>();
        Map<String, Pattern> endpoints = new TreeMap<>();
        requestMappingHandlerMapping.getHandlerMethods().forEach((info, handler) -> {
            if (!handler.getBeanType().getPackageName().startsWith("de.ct")) {
                return;
            }
            for (String pattern : info.getPatternValues()) {
                info.getMethodsCondition().getMethods().forEach(method -> {
                    String endpoint = method + " " + pattern;
                    endpoints.put(endpoint, Pattern.compile(method + " " + pattern.replaceAll("\\{[^}]+}", "[^/]+")));
                    for (MethodParameter parameter : handler.getMethodParameters()) {
                        parameter.initParameterNameDiscovery(new DefaultParameterNameDiscoverer());
                        if (parameter.hasParameterAnnotation(RequestBody.class)) {
                            collect(ResolvableType.forMethodParameter(parameter), "", new HashSet<>(), field -> references.add(endpoint + " " + field));
                        } else if (parameter.hasParameterAnnotation(RequestParam.class) && isReference(parameter.getParameterName())) {
                            references.add(endpoint + " ?" + parameter.getParameterName());
                        }
                    }
                });
            }
        });

        Set<String> covered = new TreeSet<>(NO_REFERENCES);
        List<String[]> calls = new ArrayList<>(BODIES);
        calls.addAll(PARTS);
        FILTERS.forEach(filter -> calls.add(new String[] { "GET", filter, null }));
        for (String[] call : calls) {
            String[] url = call[1].split("\\?");
            String path = call[0] + " /" + url[0].replaceAll("[<>]", "");
            // a fixed segment wins over a variable
            String endpoint = endpoints.entrySet().stream().filter(entry -> entry.getValue().matcher(path).matches()).map(Map.Entry::getKey)
                    .min(Comparator.comparing(key -> key.chars().filter(c -> c == '{').count())).orElseThrow(() -> new AssertionError("No endpoint for " + path));
            if (url.length > 1) {
                covered.add(endpoint + " ?" + url[1].substring(0, url[1].indexOf('=')));
            }
            if (call[2] != null) {
                foreignFields(objectMapper.readTree(call[2]), "", field -> covered.add(endpoint + " " + field));
            }
        }
        references.removeAll(covered);
        Assertions.assertThat(references).as("references without a call in BODIES, PARTS or FILTERS").isEmpty();
    }

    private static boolean isReference(String name) {
        return name.equals("id") || name.equals("ids") || name.endsWith("Id") || name.endsWith("Ids");
    }

    private static void collect(ResolvableType type, String prefix, Set<Class<?>> above, Consumer<String> found) {
        ResolvableType element = type.asCollection() == ResolvableType.NONE ? type : type.asCollection().getGeneric();
        Class<?> raw = element.resolve(Object.class);
        if (!raw.getPackageName().startsWith("de.ct") || raw.isEnum() || !above.add(raw)) {
            return;
        }
        for (Class<?> level = raw; level != Object.class && level != null; level = level.getSuperclass()) {
            for (Field field : level.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.isAnnotationPresent(JsonIgnore.class)) {
                    continue;
                }
                ResolvableType fieldType = ResolvableType.forField(field, element);
                ResolvableType fieldElement = fieldType.asCollection() == ResolvableType.NONE ? fieldType : fieldType.asCollection().getGeneric();
                if (fieldElement.resolve() == String.class && isReference(field.getName())) {
                    found.accept(prefix + field.getName());
                } else if (field.isAnnotationPresent(ManyToOne.class) || field.isAnnotationPresent(OneToOne.class)) {
                    found.accept(prefix + field.getName() + ".id"); // only referred to, its own fields are not saved
                } else {
                    collect(fieldType, prefix + field.getName() + ".", new HashSet<>(above), found);
                }
            }
        }
    }

    private static void foreignFields(JsonNode node, String name, Consumer<String> found) {
        if (node.isArray()) {
            node.forEach(element -> foreignFields(element, name, found));
        } else if (node.isObject()) {
            node.forEachEntry((field, value) -> foreignFields(value, name.isEmpty() ? field : name + "." + field, found));
        } else if (node.isString() && node.asString().startsWith(">")) {
            found.accept(name);
        }
    }
}
