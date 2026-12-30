package de.ct.manager.schedule.tenant;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.assertj.core.api.Assertions;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import de.ct.manager.schedule.user.UserRole;

/**
 * What a club reads does not depend on the other ones: every GET endpoint answers the same, byte for byte, before and after
 * another club gets its data, also where only a number, an order or a name would tell about it. Both callers belong to the
 * other club too. A new endpoint is found by itself; one with variables that are no ids of {@link ForeignIdsIntegrationTest#PATHS}
 * has to be added to {@link #VARIABLES} or {@link #LEFT_OUT}.
 */
class ClubReadsIntegrationTest extends AbstractTwoClubsIntegrationTest {

    /** Endpoints with variables that are no ids. */
    private static final Map<String, String> VARIABLES = Map.ofEntries(
            Map.entry("/participant/fetchByMail/{email:.+}", "/participant/fetchByMail/student@test.com"),
            Map.entry("/maintenance/winch/days/{date}", "/maintenance/winch/days/today"),
            Map.entry("/operations/flight/days/{date}", "/operations/flight/days/today"),
            Map.entry("/operations/flight/days/{date}/protocol", "/operations/flight/days/today/protocol"),
            // required parameters
            Map.entry("/flight-preparation/forecast/wind", "/flight-preparation/forecast/wind?bbox=8,49,10,51&at=2026-12-30T12:00:00Z"),
            Map.entry("/flight-preparation/forecast/point", "/flight-preparation/forecast/point?lon=9&lat=50"),
            Map.entry("/flight-preparation/airport-weather", "/flight-preparation/airport-weather?lon=9&lat=50"),
            Map.entry("/flight-preparation/thermals/point", "/flight-preparation/thermals/point?lon=9&lat=50"));

    /** Not about the data of the current club. */
    private static final Set<String> LEFT_OUT = Set.of(
            // the clubs themselves
            "/public/tenants", "/public/tenants/{slug}/branding", "/public/tenants/{slug}/branding/logo", "/public/tenants/{slug}/branding/favicon",
            // made of the weather only, 404 without any (ThermalIntegrationTest)
            "/flight-preparation/thermals/tile",
            // the public holidays are the same for all
            "/settings/states/{countryId}",
            // only signals, and the answer takes minutes (EventAttendanceIntegrationTest)
            "/events/{id}/stream", "/operations/flight/stream",
            // the bug list belongs to the platform; the authors only get their own entries (RequestIntegrationTest)
            "/request/fetch/{id}", "/request/{requestId}/comments");

    /** Calls with parameters: searches, filters and the evaluation of a long period. */
    private static final List<String> WITH_PARAMETERS = List.of(
            "/participant/page?search=person", "/participant/page?search=test.com&size=1", "/participant/page?hideNoStatus=true",
            "/user/page?search=user", "/user/page?search=person", "/user/page?size=1", "/user/page?search=Two-Clubs",
            "/plan/mine?past=true", "/plan/mine/ics?past=true", "/plan/mine/ics?past=true&allDay=true",
            "/maintenance/logbook?from=2020-01-01&to=2030-12-31", "/maintenance/logbook?kind=REPAIR&size=1",
            "/maintenance/defects?aircraftId=<aircraft>", "/maintenance/workshop?aircraftId=<aircraft>",
            "/operations/checklists?search=D-9999", "/operations/checklists?from=2020-01-01&to=2030-12-31",
            "/events/<event>/candidates?search=person",
            "/flight-preparation/airspaces?bbox=8,49,10,51&below=3000&groups=CONTROLLED", "/flight-preparation/airfields?bbox=8,49,10,51",
            "/flight-preparation/reporting-points?bbox=8,49,10,51", "/flight-preparation/search?query=two-clubs",
            "/alarm/page?rfidId=KEY", "/alarm/page?from=2020-01-01T00:00:00&to=2030-12-31T00:00:00",
            "/tenant/current/audit-log?requests=true",
            "/statistics/winch?from=2025-01-01&to=2030-12-31", "/statistics/checklists?from=2025-01-01&to=2030-12-31",
            "/statistics/maintenance?from=2025-01-01&to=2030-12-31", "/statistics/defects?from=2025-01-01&to=2030-12-31",
            "/statistics/inventory?from=2025-01-01&to=2030-12-31", "/statistics/alarm?from=2025-01-01&to=2030-12-31",
            "/statistics/schedule?from=2025-01-01&to=2030-12-31&publishedOnly=false", "/statistics/schedule?planId=<plan>");

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    /** Only the own club; both callers are on its plans, under another name in each club. */
    @Override
    protected void fillTheOtherClub() {
        participant("a", "test@test.com", "Here");
        participant("a", "admin@test.de", "Here");
    }

    private void participant(String p, String email, String lastname) {
        String id = p + "-" + email;
        jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth, member_status) VALUES (?, 0, ?, 'Two-Clubs', ?, ?, '1980-01-01', ?)",
                id, TenantContext.current(), lastname, email, "Status " + lastname);
        jdbcTemplate.update("INSERT INTO participant_service (participant_id, service_id, tenant_id) VALUES (?, ?, ?)", id, p + "-service", TenantContext.current());
        jdbcTemplate.update("INSERT INTO plan_entry (id, version, tenant_id, plan_id, service_id, participant_id, start_time, end_time) "
                + "VALUES (?, 0, ?, ?, ?, ?, '2026-01-04 09:00:00', '2026-01-04 12:00:00')", p + "-e-" + email, TenantContext.current(), p + "-plan", p + "-service", id);
    }

    protected void everythingInTheOtherClub() {
        foreign = fill(OTHER, "b");
        try (var club = TenantContext.enter(OTHER)) {
            participant("b", "test@test.com", "Elsewhere");
            participant("b", "admin@test.de", "Elsewhere");
            jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, display_name) VALUES ('b-member-too', 0, ?, '1234', 'Elsewhere')", OTHER);
            jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('b-member-too', 'ROLE_ADMIN')");
            jdbcTemplate.update("INSERT INTO user_notification (id, version, tenant_id, user_id, type, created_at) VALUES ('b-note-too', 0, ?, '1234', 'CHECKLIST_SUBMITTED', CURRENT_TIMESTAMP)", OTHER);
        }
    }

    @AfterEach
    @Override
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id = 'b-member-too'");
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id = 'b-member-too'");
        super.cleanUp();
    }

    private Set<String> urls() {
        Set<String> urls = new TreeSet<>(WITH_PARAMETERS);
        for (RequestMappingInfo info : requestMappingHandlerMapping.getHandlerMethods().keySet()) {
            if (!info.getMethodsCondition().getMethods().stream().map(Enum::name).toList().contains("GET")) {
                continue;
            }
            for (String pattern : info.getPatternValues()) {
                if (LEFT_OUT.contains(pattern)) {
                    continue;
                }
                String url = VARIABLES.getOrDefault(pattern, pattern);
                ForeignIdsIntegrationTest.Path path = ForeignIdsIntegrationTest.PATHS.get("GET " + pattern);
                for (String kind : path == null ? new String[0] : path.kinds()) {
                    url = url.replaceFirst("\\{[^}]+}", kind.startsWith("=") ? kind.substring(1) : "<" + kind + ">");
                }
                Assertions.assertThat(url).as("variables of a new endpoint, see VARIABLES").doesNotContain("{");
                urls.add(url);
            }
        }
        return urls;
    }

    private Map<String, String> readEverything() throws Exception {
        Map<String, String> answers = new TreeMap<>();
        for (UserRole role : List.of(UserRole.ROLE_ADMIN, UserRole.ROLE_USER)) {
            HttpHeaders headers = createHeadersWithToken(role);
            for (String url : urls()) {
                String path = url.replace("/days/today", "/days/" + clock.today());
                for (Map.Entry<String, String> id : own.entrySet()) {
                    path = path.replace("<" + id.getKey() + ">", id.getValue());
                }
                ResponseEntity<byte[]> response = restTemplate.exchange(createURLWithPort(path.substring(1)), HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
                answers.put(role + " " + url, response.getStatusCode().value() + " " + content(url, response.getBody()).replaceAll("\"serverTime\":\"[^\"]*\"", "")); // now
            }
        }
        return answers;
    }

    private static Object sorted(JsonNode node) {
        if (node.isArray()) {
            return node.valueStream().map(element -> sorted(element).toString()).sorted().toList();
        }
        if (node.isObject()) {
            Map<String, Object> fields = new TreeMap<>();
            node.forEachEntry((name, value) -> fields.put(name, sorted(value)));
            return fields;
        }
        return node;
    }

    /** Without the time of the answer. */
    private static String content(String url, byte[] body) throws Exception {
        if (body == null) {
            return "";
        }
        if (new String(body, StandardCharsets.UTF_8).contains("\"status\":403")) {
            return "Forbidden";
        }
        if ((url.startsWith("/plan/download/pdf") || url.endsWith("/protocol")) && body[0] == '%') {
            try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(body)))) {
                return PdfTextExtractor.getTextFromPage(pdf.getPage(1)).replaceAll("Erstellt am .*", "");
            }
        }
        if (url.endsWith("/export") && body[0] == 'P') {
            Map<String, String> files = new LinkedHashMap<>();
            ClubExportIntegrationTest.unzip(body).forEach((name, data) -> files.put(name, new String(data, StandardCharsets.ISO_8859_1)));
            files.remove("info.json");
            return new TreeMap<>(files).toString();
        }
        if (url.startsWith("/plan/") && (body[0] == '{' || body[0] == '[')) {
            return sorted(new JsonMapper().readTree(body)).toString(); // sets, in any order
        }
        if (url.equals("/settings/schedule")) {
            return new String(body, StandardCharsets.UTF_8).replaceAll("\"id\":\"[0-9a-f-]{36}\"", ""); // made up for settings not saved yet
        }
        return new String(body, StandardCharsets.UTF_8).replaceAll("DTSTAMP:\\S+", "DTSTAMP").replaceAll("\"timestamp\":\"[^\"]+\"", "");
    }

    @Test
    void testNothingAClubReadsDependsOnAnotherOne() throws Exception {
        readEverything(); // the first calls may award trophies
        Map<String, String> before = readEverything();
        // the comparison means something: administrators read everything but the platform
        SoftAssertions softly = new SoftAssertions();
        before.forEach((call, answer) -> {
            if (call.startsWith("ROLE_ADMIN")) {
                softly.assertThat(answer).as(call).startsWith(call.contains(" /platform/") ? "403 " : "200 ");
            }
        });
        Assertions.assertThat(before.get("ROLE_ADMIN /participant/list")).contains("Person-a", "Here");

        // with the key of a member anybody could register as them
        before.forEach((call, answer) -> {
            if (call.startsWith("ROLE_USER")) {
                softly.assertThat(answer).as(call).doesNotContain("key-of-");
            }
        });

        everythingInTheOtherClub();

        readEverything().forEach((call, answer) -> softly.assertThat(answer).as(call).isEqualTo(before.get(call)));
        softly.assertAll();
    }
}
