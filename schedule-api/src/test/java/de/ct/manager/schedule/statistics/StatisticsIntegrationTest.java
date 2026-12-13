package de.ct.manager.schedule.statistics;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The statistics page: access per area and the evaluations of the data in test-statistics.sql (year 2025). */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class StatisticsIntegrationTest extends AbstractIntegrationTest {

    private static final String USER_ID = "1234";
    private static final String YEAR_2025 = "?from=2025-01-01&to=2025-12-31";
    private static final List<String> AREAS = List.of("winch", "checklists", "maintenance", "defects", "inventory", "alarm", "schedule");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private javax.sql.DataSource dataSource;

    // Done here rather than with @Sql on the class, which would hide the users seeded by the base class.
    @BeforeEach
    void seed() {
        new ResourceDatabasePopulator(new ClassPathResource("scripts/test-statistics.sql")).execute(dataSource);
    }

    @AfterEach
    void cleanUp() {
        new ResourceDatabasePopulator(new ClassPathResource("scripts/delete-statistics.sql")).execute(dataSource);
    }

    private ResponseEntity<String> get(String path, HttpHeaders headers) {
        return restTemplate.exchange(createURLWithPort("statistics/" + path), HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    private JsonNode fetch(String path) throws Exception {
        ResponseEntity<String> response = get(path, createHeadersWithToken(UserRole.ROLE_ADMIN));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private void grant(String permission) {
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES (?, ?)", USER_ID, permission);
    }

    /** The areas the plain member test@test.com may evaluate with their current rights. */
    private List<String> allowedAreas() {
        List<String> allowed = new ArrayList<>();
        for (String area : AREAS) {
            HttpStatus status = (HttpStatus) get(area + YEAR_2025, createHeadersWithToken(UserRole.ROLE_USER)).getStatusCode();
            Assertions.assertThat(status).isIn(HttpStatus.OK, HttpStatus.FORBIDDEN);
            if (status == HttpStatus.OK) {
                allowed.add(area);
            }
        }
        return allowed;
    }

    private static Map<String, Long> counts(JsonNode node) {
        Map<String, Long> counts = new java.util.LinkedHashMap<>();
        node.properties().forEach(entry -> counts.put(entry.getKey(), entry.getValue().asLong()));
        return counts;
    }

    private static JsonNode month(JsonNode months, String month) {
        for (JsonNode row : months) {
            if (row.get("month").asText().equals(month)) {
                return row;
            }
        }
        throw new AssertionError("no month " + month);
    }

    // --- access

    @Test
    void testEveryAreaIsRestrictedToItsAdministrators() {
        Assertions.assertThat(allowedAreas()).isEmpty();

        grant("PERMISSION_OPERATIONS_MANAGE");
        Assertions.assertThat(allowedAreas()).containsExactly("winch", "checklists", "defects", "inventory");

        jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        grant("PERMISSION_MAINTENANCE_MANAGE");
        Assertions.assertThat(allowedAreas()).containsExactly("maintenance", "defects", "inventory");

        jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        grant("PERMISSION_ALARM_MANAGE");
        Assertions.assertThat(allowedAreas()).containsExactly("alarm");

        jdbcTemplate.update("DELETE FROM tenant_membership_permission");
        grant("PERMISSION_SCHEDULE_MANAGE");
        Assertions.assertThat(allowedAreas()).containsExactly("schedule");

        for (String area : AREAS) {
            Assertions.assertThat(get(area, createHeadersWithToken(UserRole.ROLE_ADMIN)).getStatusCode()).as(area).isEqualTo(HttpStatus.OK);
            Assertions.assertThat(get(area, createHeadersWithToken(null)).getStatusCode()).as(area).isEqualTo(HttpStatus.UNAUTHORIZED);
        }
    }

    @Test
    void testKioskSessionsGetNoStatisticsEvenAsAdministrator() {
        HttpHeaders kiosk = new HttpHeaders();
        kiosk.setContentType(MediaType.APPLICATION_JSON);
        kiosk.setBearerAuth(jwtUtils.generateKioskToken(new UserDetailsImpl("5678", "admin@test.de", "x", List.of())));
        for (String area : AREAS) {
            Assertions.assertThat(get(area, kiosk).getStatusCode()).as(area).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void testThePeriodDefaultsToTheCurrentYearAndMustBeValid() throws Exception {
        JsonNode defaults = fetch("defects");
        LocalDate today = LocalDate.now(ZoneId.of("Europe/Berlin"));
        Assertions.assertThat(defaults.get("from").asText()).isEqualTo(today.withDayOfYear(1).toString());
        Assertions.assertThat(defaults.get("to").asText()).isEqualTo(today.withDayOfYear(today.lengthOfYear()).toString());
        Assertions.assertThat(defaults.get("months")).hasSize(12);

        JsonNode fromOnly = fetch("defects?from=2025-03-15");
        Assertions.assertThat(fromOnly.get("to").asText()).isEqualTo("2025-12-31");
        Assertions.assertThat(fromOnly.get("months")).hasSize(10);

        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        Assertions.assertThat(get("defects?from=2025-02-01&to=2025-01-01", admin).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(get("defects?from=2000-01-01&to=2025-01-01", admin).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(get("defects?from=yesterday", admin).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // --- operations

    @Test
    void testWinchIncidentsAndLaunchesPerRopeDriverAndMonth() throws Exception {
        JsonNode winch = fetch("winch" + YEAR_2025);

        Assertions.assertThat(winch.get("days").asLong()).isEqualTo(2);
        Assertions.assertThat(winch.get("launches").asLong()).isEqualTo(22);
        Assertions.assertThat(winch.get("incidentTypes").findValuesAsString("name")).containsExactly("Seilriss", "Schlaufe");
        Assertions.assertThat(counts(winch.get("incidents"))).containsExactly(Map.entry("st-t1", 2L), Map.entry("st-t2", 1L));

        // the inactive rope without entries is left out
        JsonNode ropes = winch.get("ropes");
        Assertions.assertThat(ropes.findValuesAsString("name")).containsExactly("Seil 1", "Seil 2");
        Assertions.assertThat(ropes.get(0).get("days").asLong()).isEqualTo(2);
        Assertions.assertThat(ropes.get(0).get("launches").asLong()).isEqualTo(17);
        Assertions.assertThat(counts(ropes.get(0).get("incidents"))).containsExactly(Map.entry("st-t1", 2L), Map.entry("st-t2", 0L));
        Assertions.assertThat(ropes.get(1).get("launches").asLong()).isEqualTo(5);
        Assertions.assertThat(counts(ropes.get(1).get("incidents"))).containsEntry("st-t2", 1L);

        // a driver gets the launches of the days they drove
        JsonNode drivers = winch.get("drivers");
        Assertions.assertThat(drivers).hasSize(2);
        Assertions.assertThat(drivers.get(0).at("/driver/name").asText()).isEqualTo("Test, Tina");
        Assertions.assertThat(drivers.get(0).get("days").asLong()).isEqualTo(2);
        Assertions.assertThat(drivers.get(0).get("launches").asLong()).isEqualTo(22);
        Assertions.assertThat(counts(drivers.get(0).get("incidents"))).containsEntry("st-t1", 2L);
        Assertions.assertThat(drivers.get(1).at("/driver/name").asText()).isEqualTo("admin@test.de");
        Assertions.assertThat(drivers.get(1).get("launches").asLong()).isEqualTo(15);
        Assertions.assertThat(counts(drivers.get(1).get("incidents"))).containsEntry("st-t2", 1L);

        Assertions.assertThat(winch.get("months")).hasSize(12);
        JsonNode may = month(winch.get("months"), "2025-05");
        Assertions.assertThat(may.get("days").asLong()).isEqualTo(1);
        Assertions.assertThat(may.get("launches").asLong()).isEqualTo(15);
        Assertions.assertThat(counts(may.get("incidents"))).containsExactly(Map.entry("st-t1", 1L), Map.entry("st-t2", 1L));
        Assertions.assertThat(month(winch.get("months"), "2025-06").get("launches").asLong()).isEqualTo(7);
    }

    @Test
    void testChecklistsWorkedOffPerAircraftAndPerson() throws Exception {
        JsonNode checklists = fetch("checklists" + YEAR_2025);

        Assertions.assertThat(checklists.get("total").asLong()).isEqualTo(3);
        Assertions.assertThat(checklists.get("completed").asLong()).isEqualTo(2);
        Assertions.assertThat(checklists.get("approved").asLong()).isEqualTo(1);
        Assertions.assertThat(checklists.get("inProgress").asLong()).isEqualTo(1);
        Assertions.assertThat(checklists.get("averageApprovalHours").asDouble()).isEqualTo(2.0);

        JsonNode aircraft = checklists.get("aircraft");
        Assertions.assertThat(aircraft.findValuesAsString("label")).containsExactly("D-1234 · ASK 21", "D-5678 · LS 8");
        Assertions.assertThat(aircraft.get(0).get("startCompleted").asLong()).isEqualTo(1);
        Assertions.assertThat(aircraft.get(0).get("endCompleted").asLong()).isEqualTo(1);
        Assertions.assertThat(aircraft.get(0).get("total").asLong()).isEqualTo(2);
        Assertions.assertThat(aircraft.get(0).get("notOkItems").asLong()).isEqualTo(1);
        Assertions.assertThat(aircraft.get(1).get("startCompleted").asLong()).isZero();
        Assertions.assertThat(aircraft.get(1).get("notOkItems").asLong()).isEqualTo(1);

        JsonNode people = checklists.get("people");
        Assertions.assertThat(people).hasSize(2);
        JsonNode tina = people.get(0).at("/person/name").asText().equals("Test, Tina") ? people.get(0) : people.get(1);
        JsonNode admin = tina == people.get(0) ? people.get(1) : people.get(0);
        Assertions.assertThat(List.of(tina.get("started").asLong(), tina.get("submitted").asLong(), tina.get("checkedItems").asLong(), tina.get("approved").asLong()))
                .containsExactly(2L, 1L, 2L, 0L);
        Assertions.assertThat(List.of(admin.get("started").asLong(), admin.get("submitted").asLong(), admin.get("checkedItems").asLong(), admin.get("approved").asLong()))
                .containsExactly(1L, 1L, 2L, 1L);

        Assertions.assertThat(checklists.get("notOkItems")).hasSize(2);
        Assertions.assertThat(checklists.get("notOkItems").findValuesAsString("text")).containsOnly("Reifendruck");
        Assertions.assertThat(checklists.get("notOkItems").get(0).get("count").asLong()).isEqualTo(1);

        Assertions.assertThat(counts(month(checklists.get("months"), "2025-05").get("counts"))).containsExactly(Map.entry("START", 1L), Map.entry("END", 1L));
    }

    // --- maintenance

    @Test
    void testWorkshopStaysTaskLeadTimesAndLogbook() throws Exception {
        JsonNode maintenance = fetch("maintenance" + YEAR_2025);

        JsonNode totals = maintenance.get("totals");
        Assertions.assertThat(totals.get("visits").asLong()).isEqualTo(2);
        Assertions.assertThat(totals.get("workshopDays").asLong()).isEqualTo(22); // 10 + 12 of the visit running into 2026
        Assertions.assertThat(totals.get("averagePlannedDays").asDouble()).isEqualTo(13.5);
        Assertions.assertThat(totals.get("averageActualDays").asDouble()).isEqualTo(7.0);
        Assertions.assertThat(totals.get("tasksDone").asLong()).isEqualTo(3);
        Assertions.assertThat(totals.get("averageTaskHours").asDouble()).isEqualTo(33.3); // (74 + 24 + 2) / 3
        Assertions.assertThat(totals.get("logbookRepairs").asLong()).isEqualTo(1);
        Assertions.assertThat(totals.get("logbookMaintenance").asLong()).isEqualTo(1);

        JsonNode visits = maintenance.get("visits");
        Assertions.assertThat(visits.findValuesAsString("id")).containsExactly("st-s2", "st-s1");
        JsonNode finished = visits.get(1);
        Assertions.assertThat(finished.get("plannedDays").asLong()).isEqualTo(10);
        Assertions.assertThat(finished.get("actualStart").asText()).isEqualTo("2025-03-02");
        Assertions.assertThat(finished.get("actualEnd").asText()).isEqualTo("2025-03-08");
        Assertions.assertThat(finished.get("actualDays").asLong()).isEqualTo(7);
        Assertions.assertThat(finished.get("doneCount").asInt()).isEqualTo(2);
        JsonNode running = visits.get(0);
        Assertions.assertThat(running.get("plannedDays").asLong()).isEqualTo(17);
        Assertions.assertThat(running.get("actualStart").asText()).isEqualTo("2025-12-21");
        Assertions.assertThat(running.get("actualEnd").isNull()).isTrue();
        Assertions.assertThat(running.get("actualDays").isNull()).isTrue();

        JsonNode aircraft = maintenance.get("aircraft");
        Assertions.assertThat(aircraft.findValuesAsString("label")).containsExactly("D-1234 · ASK 21", "D-5678 · LS 8");
        Assertions.assertThat(aircraft.get(0).get("workshopDays").asLong()).isEqualTo(10);
        Assertions.assertThat(aircraft.get(0).get("averageActualDays").asDouble()).isEqualTo(7.0);
        Assertions.assertThat(aircraft.get(0).get("tasksDone").asLong()).isEqualTo(2);
        Assertions.assertThat(aircraft.get(0).get("averageTaskHours").asDouble()).isEqualTo(49.0);
        Assertions.assertThat(aircraft.get(0).get("logbookMaintenance").asLong()).isEqualTo(1);
        Assertions.assertThat(aircraft.get(1).get("workshopDays").asLong()).isEqualTo(12);
        Assertions.assertThat(aircraft.get(1).get("averageActualDays").isNull()).isTrue();
        Assertions.assertThat(aircraft.get(1).get("averageTaskHours").asDouble()).isEqualTo(2.0);
        Assertions.assertThat(aircraft.get(1).get("logbookRepairs").asLong()).isEqualTo(1);

        Assertions.assertThat(maintenance.get("taskPeople").get(0).at("/person/name").asText()).isEqualTo("Test, Tina");
        Assertions.assertThat(maintenance.get("taskPeople").get(0).get("count").asLong()).isEqualTo(2);
        Assertions.assertThat(maintenance.get("logbookPeople").get(0).get("count").asLong()).isEqualTo(2);
        Assertions.assertThat(maintenance.get("logbookPeople").get(1).get("count").asLong()).isEqualTo(1);

        Assertions.assertThat(counts(month(maintenance.get("months"), "2025-03").get("counts")))
                .containsExactly(Map.entry("TASKS_DONE", 2L), Map.entry("REPAIR", 0L), Map.entry("MAINTENANCE", 1L), Map.entry("WORKSHOP_DAYS", 10L));
        Assertions.assertThat(counts(month(maintenance.get("months"), "2025-12").get("counts"))).containsEntry("WORKSHOP_DAYS", 12L);
    }

    // --- defects and inventory

    @Test
    void testDefectResolutionTimesAndOpenDefects() throws Exception {
        JsonNode defects = fetch("defects" + YEAR_2025);

        Assertions.assertThat(defects.get("reported").asLong()).isEqualTo(3);
        Assertions.assertThat(defects.get("resolved").asLong()).isEqualTo(2);
        Assertions.assertThat(defects.get("rejected").asLong()).isEqualTo(1);
        Assertions.assertThat(defects.get("signed").asLong()).isEqualTo(1);
        Assertions.assertThat(defects.get("openNow").asLong()).isEqualTo(2);
        Assertions.assertThat(defects.get("averageResolutionHours").asDouble()).isEqualTo(60.0);
        Assertions.assertThat(defects.get("averageSignOffHours").asDouble()).isEqualTo(72.0);
        Assertions.assertThat(counts(defects.get("reportedByPriority")))
                .containsExactly(Map.entry("VERY_LOW", 0L), Map.entry("LOW", 1L), Map.entry("NORMAL", 1L), Map.entry("HIGH", 1L));
        Assertions.assertThat(defects.at("/resolutionHoursByPriority/HIGH").asDouble()).isEqualTo(48.0);
        Assertions.assertThat(defects.at("/resolutionHoursByPriority/NORMAL").asDouble()).isEqualTo(72.0);
        Assertions.assertThat(defects.at("/resolutionHoursByPriority/LOW").isNull()).isTrue();

        JsonNode aircraft = defects.get("aircraft");
        Assertions.assertThat(aircraft.findValuesAsString("label")).containsExactly("D-1234 · ASK 21", "D-5678 · LS 8");
        Assertions.assertThat(aircraft.get(0).get("reported").asLong()).isEqualTo(2);
        Assertions.assertThat(aircraft.get(0).get("openNow").asLong()).isEqualTo(1);
        Assertions.assertThat(aircraft.get(0).get("averageResolutionHours").asDouble()).isEqualTo(48.0);
        Assertions.assertThat(aircraft.get(1).get("resolved").asLong()).isEqualTo(1);
        Assertions.assertThat(aircraft.get(1).get("averageResolutionHours").asDouble()).isEqualTo(72.0);

        Assertions.assertThat(counts(defects.get("openAges")))
                .containsExactly(Map.entry("UNDER_7", 1L), Map.entry("UNDER_30", 0L), Map.entry("UNDER_90", 0L), Map.entry("OVER_90", 1L));
        Assertions.assertThat(defects.get("oldestOpen").findValuesAsString("id")).containsExactly("st-f2", "st-f5");
        Assertions.assertThat(defects.get("oldestOpen").get(1).get("ageDays").asLong()).isEqualTo(3);

        Assertions.assertThat(counts(month(defects.get("months"), "2025-01").get("counts"))).containsExactly(Map.entry("REPORTED", 0L), Map.entry("RESOLVED", 1L));
        Assertions.assertThat(counts(month(defects.get("months"), "2025-04").get("counts"))).containsExactly(Map.entry("REPORTED", 1L), Map.entry("RESOLVED", 1L));
        Assertions.assertThat(defects.get("reporters").get(0).at("/person/name").asText()).isEqualTo("Test, Tina");
        Assertions.assertThat(defects.get("reporters").get(0).get("count").asLong()).isEqualTo(2);
        Assertions.assertThat(defects.get("resolvers")).hasSize(2);
    }

    @Test
    void testInventoryShortagesConsumptionAndCounters() throws Exception {
        JsonNode inventory = fetch("inventory" + YEAR_2025);

        Assertions.assertThat(inventory.get("items").asLong()).isEqualTo(3);
        Assertions.assertThat(counts(inventory.get("byStatus"))).containsExactly(Map.entry("OK", 1L), Map.entry("LOW", 1L), Map.entry("EMPTY", 1L));
        Assertions.assertThat(inventory.get("shortages").findValuesAsString("name")).containsExactly("Schrauben", "Öl");

        // Öl: 10 → 8 (−2) → 6 logbook (−2) → 7 logbook back (+1) → 12 (+5) → 3 (−9); Schrauben: created in 2025 with 4 → 0
        JsonNode consumption = inventory.get("consumption");
        Assertions.assertThat(consumption.findValuesAsString("name")).containsExactly("Öl", "Schrauben");
        Assertions.assertThat(consumption.get(0).get("consumed").asLong()).isEqualTo(12);
        Assertions.assertThat(consumption.get(0).get("consumedBooked").asLong()).isEqualTo(1);
        Assertions.assertThat(consumption.get(0).get("restocked").asLong()).isEqualTo(5);
        Assertions.assertThat(consumption.get(1).get("consumed").asLong()).isEqualTo(4);

        Assertions.assertThat(inventory.get("counters").get(0).at("/person/name").asText()).isEqualTo("Test, Tina");
        Assertions.assertThat(inventory.get("counters").get(0).get("count").asLong()).isEqualTo(3);
        Assertions.assertThat(inventory.get("counters").get(1).get("count").asLong()).isEqualTo(2);

        Assertions.assertThat(counts(month(inventory.get("months"), "2025-03").get("counts"))).containsExactly(Map.entry("COUNTED", 0L), Map.entry("CONSUMED", 1L));
        Assertions.assertThat(counts(month(inventory.get("months"), "2025-08").get("counts"))).containsExactly(Map.entry("COUNTED", 1L), Map.entry("CONSUMED", 9L));
    }

    // --- alarm

    @Test
    void testAlarmArmingsAlarmsKeysAndActivity() throws Exception {
        JsonNode alarm = fetch("alarm" + YEAR_2025);

        Assertions.assertThat(alarm.get("keyEvents").asLong()).isEqualTo(3);
        Assertions.assertThat(alarm.at("/keyEventsByStatus/AUTHORIZED_KEY").asLong()).isEqualTo(2);
        Assertions.assertThat(alarm.at("/keyEventsByStatus/UNAUTHORIZED_KEY").asLong()).isEqualTo(1);
        // the state reported again at 17:30 and the one armed before the period are no new armings
        Assertions.assertThat(alarm.get("armings").asLong()).isEqualTo(1);
        Assertions.assertThat(alarm.get("disarmings").asLong()).isEqualTo(2);
        Assertions.assertThat(alarm.get("alarms").asLong()).isEqualTo(1);
        Assertions.assertThat(alarm.get("sabotages").asLong()).isZero();
        Assertions.assertThat(alarm.at("/zoneAlarms/zone3").asLong()).isEqualTo(1);
        Assertions.assertThat(alarm.at("/zoneAlarms/zone1").asLong()).isZero();
        // 32 h from the start of the period (Berlin) to the first disarming, 14 h overnight
        Assertions.assertThat(alarm.get("armedHours").asDouble()).isEqualTo(46.0);

        Assertions.assertThat(counts(month(alarm.get("months"), "2025-01").get("counts")))
                .containsExactly(Map.entry("ARMED", 1L), Map.entry("DISARMED", 2L), Map.entry("ALARM", 1L), Map.entry("KEY", 3L));
        // Thursday 2 January, 08:xx in Berlin: one disarming and two keys
        Assertions.assertThat(alarm.get("activity").get(3).get(8).asLong()).isEqualTo(3);
        Assertions.assertThat(alarm.get("activity").get(3).get(18).asLong()).isEqualTo(1);

        JsonNode keys = alarm.get("keys");
        Assertions.assertThat(keys.findValuesAsString("key")).containsExactly("XXXXXF1234", "XXXXX99999");
        Assertions.assertThat(keys.get(0).get("total").asLong()).isEqualTo(2);
        Assertions.assertThat(keys.get(0).get("lastUsed").asText()).isEqualTo("2025-01-03T08:01:00");
        Assertions.assertThat(alarm.toString()).doesNotContain("ABCDEF1234");
    }

    // --- service schedules

    @Test
    void testServicesPerParticipantAcrossPublishedPlans() throws Exception {
        JsonNode schedule = fetch("schedule" + YEAR_2025);

        Assertions.assertThat(schedule.get("publishedOnly").asBoolean()).isTrue();
        Assertions.assertThat(schedule.get("services").findValuesAsString("name")).containsExactly("Flugleiter", "Windenfahrer");
        Assertions.assertThat(schedule.get("entries").asLong()).isEqualTo(5);
        Assertions.assertThat(schedule.get("activeParticipants").asLong()).isEqualTo(3);
        Assertions.assertThat(schedule.get("averagePerActiveParticipant").asDouble()).isEqualTo(1.0);

        JsonNode participants = schedule.get("participants");
        Assertions.assertThat(participants.findValuesAsString("name")).containsExactly("Test, Tina", "Inaktiv, Ina", "Kollege, Kurt", "Muster, Max", "Null, Nina");
        JsonNode tina = participants.get(0);
        Assertions.assertThat(tina.get("total").asLong()).isEqualTo(2);
        Assertions.assertThat(counts(tina.get("services"))).containsExactly(Map.entry("st-sv1", 2L), Map.entry("st-sv2", 0L));
        Assertions.assertThat(tina.get("first").asText()).isEqualTo("2025-05-03");
        Assertions.assertThat(tina.get("last").asText()).isEqualTo("2025-05-04");
        Assertions.assertThat(tina.get("availabilities").asLong()).isEqualTo(2);
        Assertions.assertThat(tina.get("deviation").asDouble()).isEqualTo(1.0);
        JsonNode inactive = participants.get(1);
        Assertions.assertThat(inactive.get("active").asBoolean()).isFalse();
        Assertions.assertThat(inactive.get("deviation").isNull()).isTrue();
        JsonNode removed = participants.get(3);
        Assertions.assertThat(removed.get("removed").asBoolean()).isTrue();
        Assertions.assertThat(removed.get("id").isNull()).isTrue();
        JsonNode none = participants.get(4);
        Assertions.assertThat(none.get("total").asLong()).isZero();
        Assertions.assertThat(none.get("deviation").asDouble()).isEqualTo(-1.0);

        Assertions.assertThat(schedule.get("planId").isNull()).isTrue();
        Assertions.assertThat(schedule.has("months")).isFalse();
        Assertions.assertThat(schedule.get("planOptions").findValuesAsString("name")).containsSubsequence("Entwurf 2025", "Saison 2025");

        JsonNode plans = schedule.get("plans");
        Assertions.assertThat(plans.findValuesAsString("name")).containsExactly("Saison 2025");
        Assertions.assertThat(List.of(plans.get(0).get("serviceDays").asLong(), plans.get(0).get("required").asLong(), plans.get(0).get("assigned").asLong(),
                plans.get(0).get("missing").asLong())).containsExactly(5L, 6L, 5L, 1L);
    }

    @Test
    void testPlansNotPublishedYetCanBeIncluded() throws Exception {
        JsonNode schedule = fetch("schedule" + YEAR_2025 + "&publishedOnly=false");

        Assertions.assertThat(schedule.get("publishedOnly").asBoolean()).isFalse();
        Assertions.assertThat(schedule.get("entries").asLong()).isEqualTo(6);
        Assertions.assertThat(schedule.get("plans").findValuesAsString("name")).containsExactly("Entwurf 2025", "Saison 2025");
        Assertions.assertThat(schedule.get("participants").get(0).get("total").asLong()).isEqualTo(2);
        Assertions.assertThat(schedule.get("participants").findValuesAsString("name")).startsWith("Kollege, Kurt", "Test, Tina");
    }

    @Test
    void testSinglePlanOverItsWholeRange() throws Exception {
        // the period and publishedOnly are ignored: the entry of 2024 belongs to the plan as well
        JsonNode schedule = fetch("schedule" + YEAR_2025 + "&planId=st-pl1");

        Assertions.assertThat(schedule.get("planId").asText()).isEqualTo("st-pl1");
        Assertions.assertThat(schedule.get("from").asText()).isEqualTo("2025-03-01");
        Assertions.assertThat(schedule.get("to").asText()).isEqualTo("2025-10-31");
        Assertions.assertThat(schedule.get("entries").asLong()).isEqualTo(6);
        JsonNode tina = schedule.get("participants").get(0);
        Assertions.assertThat(tina.get("name").asText()).isEqualTo("Test, Tina");
        Assertions.assertThat(counts(tina.get("services"))).containsExactly(Map.entry("st-sv1", 3L), Map.entry("st-sv2", 0L));
        Assertions.assertThat(schedule.get("plans").findValuesAsString("name")).containsExactly("Saison 2025");

        JsonNode draft = fetch("schedule?planId=st-pl2");
        Assertions.assertThat(draft.get("entries").asLong()).isEqualTo(1);
        Assertions.assertThat(draft.get("participants").get(0).get("name").asText()).isEqualTo("Kollege, Kurt");
        Assertions.assertThat(counts(draft.get("participants").get(0).get("services"))).containsExactly(Map.entry("st-sv1", 1L), Map.entry("st-sv2", 0L));
    }

    @Test
    void testUnknownPlanIsNotFound() {
        Assertions.assertThat(get("schedule?planId=unknown", createHeadersWithToken(UserRole.ROLE_ADMIN)).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
