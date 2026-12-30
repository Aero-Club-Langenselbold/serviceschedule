package de.ct.manager.schedule.achievement;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

import de.ct.manager.schedule.flightops.FlightOpsDtos.MomentRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.StartRequest;
import de.ct.manager.schedule.flightops.FlightOpsService;
import de.ct.manager.schedule.logbook.LogbookDtos.LogbookEntryRequest;
import de.ct.manager.schedule.logbook.LogbookDtos.MaterialRequest;
import de.ct.manager.schedule.logbook.LogbookKind;
import de.ct.manager.schedule.logbook.LogbookService;
import de.ct.manager.schedule.maintenance.DefectPriority;
import de.ct.manager.schedule.maintenance.DefectStatus;
import de.ct.manager.schedule.maintenance.EquipmentCategory;
import de.ct.manager.schedule.maintenance.InventoryCounting;
import de.ct.manager.schedule.maintenance.InventoryKind;
import de.ct.manager.schedule.maintenance.MaintenanceAircraftService;
import de.ct.manager.schedule.maintenance.MaintenanceDefectService;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryItemRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateImportRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateRequest;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryService;
import de.ct.manager.schedule.maintenance.MaintenanceTaskService;
import de.ct.manager.schedule.maintenance.MaintenanceTemplateService;
import de.ct.manager.schedule.maintenance.SkillLevel;
import de.ct.manager.schedule.maintenance.TaskStatus;
import de.ct.manager.schedule.operations.ChecklistItemResult;
import de.ct.manager.schedule.operations.ChecklistKind;
import de.ct.manager.schedule.operations.OperationsChecklistService;
import de.ct.manager.schedule.operations.OperationsDtos.ItemRequest;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.winch.WinchBookService;
import de.ct.manager.schedule.winch.WinchDtos.IncidentRequest;
import de.ct.manager.schedule.winch.WinchDtos.SettingsResponse;
import de.ct.manager.schedule.winch.WinchOptionKind;

/**
 * Every achievement of the real catalog is awarded where it is earned, to the user who did it and only for what the
 * achievement asks for.
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class AchievementTriggerIntegrationTest extends AbstractIntegrationTest {

    private static final String MEMBER_ID = "1234";
    private static final String ADMIN_ID = "5678";
    private static final String OTHER_ID = "9999";
    private static final MockMultipartFile PHOTO = new MockMultipartFile("file", "foto.jpg", "image/jpeg", new byte[] { 1, 2, 3 });

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private AchievementTexts achievementTexts;
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private de.ct.manager.schedule.user.MembershipService memberships;
    @Autowired
    private MaintenanceAircraftService aircraftService;
    @Autowired
    private MaintenanceDefectService defectService;
    @Autowired
    private MaintenanceTaskService taskService;
    @Autowired
    private MaintenanceTemplateService templateService;
    @Autowired
    private MaintenanceInventoryService inventoryService;
    @Autowired
    private LogbookService logbookService;
    @Autowired
    private OperationsChecklistService checklistService;
    @Autowired
    private WinchBookService winchService;
    @Autowired
    private FlightOpsService flightOpsService;

    private UserDetailsImpl member;
    private UserDetailsImpl admin;
    private UserDetailsImpl other;
    private String aircraftId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, 'other@test.com', 'x')", OTHER_ID);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES (?, 0, ?)", OTHER_ID, OTHER_ID);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_USER')", OTHER_ID);
        member = details("test@test.com");
        admin = details("admin@test.de");
        other = details("other@test.com");
        aircraftId = aircraftService.create(new AircraftRequest(EquipmentCategory.AIRCRAFT, "ASK 21", "D-1234"), admin).id();
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("UPDATE maintenance_logbook_entry SET flight_ops_day_id = NULL");
        for (String table : List.of("user_achievement", "user_notification",
                "maintenance_logbook_photo_content", "maintenance_logbook_photo", "maintenance_logbook_material", "maintenance_logbook_defect",
                "maintenance_logbook_performer", "maintenance_logbook_entry", "flight_ops_event", "flight_ops_day", "maintenance_inventory_history",
                "maintenance_inventory_item_aircraft_type", "maintenance_inventory_item",
                "operations_checklist_item", "operations_checklist", "operations_checklist_template_item", "operations_checklist_template",
                "winch_book_setting", "winch_photo_content", "winch_photo", "winch_incident_answer", "winch_incident_material", "winch_incident",
                "winch_rope_day", "winch_launch_count", "winch_day_driver", "winch_day", "winch_rope", "winch_incident_question", "winch_incident_type",
                "maintenance_task_history", "maintenance_task_note", "maintenance_task_checklist_item", "maintenance_task",
                "maintenance_defect_event", "maintenance_defect_assignee", "maintenance_defect",
                "maintenance_template_checklist_item", "maintenance_template_aircraft_type", "maintenance_template", "maintenance_workshop_slot",
                "maintenance_aircraft", "request", "service_date", "date_participant_availability", "plan_entry", "participant_service",
                "participant", "service", "plan", "common_settings")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("UPDATE tenant_membership SET kiosk_pin = NULL");
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id = ?", OTHER_ID);
        jdbcTemplate.update("DELETE FROM auth_user WHERE id = ?", OTHER_ID);
    }


    private UserDetailsImpl details(String username) {
        return memberships.details(userRepository.findByUsername(username).orElseThrow());
    }

    private List<String> achievementsOf(String userId) {
        return jdbcTemplate.queryForList("SELECT achievement_key FROM user_achievement WHERE user_id = ? ORDER BY achievement_key", String.class, userId);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, String body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Europe/Berlin"));
    }

    private String defect(UserDetailsImpl reporter) {
        return defectService.create(aircraftId, new DefectRequest("Riss in der Haube", null, DefectPriority.NORMAL, null), reporter).defect().id();
    }

    private String task(SkillLevel level, List<String> checklist) {
        return taskService.create(aircraftId, new TaskRequest("Reifen prüfen", null, null, level, null, null, null, null, checklist, null, null), admin).id();
    }

    // --- catalog

    @Test
    void testTheCatalogHasEveryRequestedAchievement() {
        Assertions.assertThat(Achievements.ALL).hasSize(26);
        Assertions.assertThat(Achievements.ALL).allSatisfy(definition ->
                Assertions.assertThat(definition.icon()).startsWith("i-fluent-emoji-flat-"));
    }

    /** The migration holds name and description of every achievement in German and English (the real table, H2). */
    @Test
    void testTheMigrationHasTheTextsOfEveryAchievement() {
        Assertions.assertThat(achievementTexts.languages()).containsExactlyInAnyOrder("de", "en");
        Assertions.assertThat(achievementTexts.missingFallback()).isEmpty();
        for (String language : List.of("de", "en")) {
            List<String> keys = jdbcTemplate.queryForList("SELECT achievement_key FROM achievement_text WHERE language = ? "
                    + "AND name <> '' AND description <> ''", String.class, language);
            Assertions.assertThat(keys).as(language)
                    .containsExactlyInAnyOrderElementsOf(Achievements.ALL.stream().map(AchievementDefinition::key).toList());
        }
        Assertions.assertThat(achievementTexts.of(Achievements.DEFECT_REPORTED, "de").name()).isEqualTo("Hast du's kaputt gemacht?");
        Assertions.assertThat(achievementTexts.of(Achievements.DEFECT_REPORTED, "en").name()).isEqualTo("Did you break it?");
        Assertions.assertThat(achievementTexts.of(Achievements.DEFECT_REPORTED, "fr").name()).isEqualTo("Did you break it?");
    }

    // --- defect book

    @Test
    void testDefectTrophiesFollowTheWorkOnADefect() {
        String id = defect(member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.DEFECT_REPORTED);

        defectService.setStatus(id, DefectStatus.IN_PROGRESS, null, other);
        Assertions.assertThat(achievementsOf(OTHER_ID)).containsExactly(Achievements.DEFECT_STARTED);

        defectService.setStatus(id, DefectStatus.DONE, null, other);
        Assertions.assertThat(achievementsOf(OTHER_ID)).containsExactlyInAnyOrder(Achievements.DEFECT_STARTED, Achievements.DEFECT_DONE);

        // reopened by somebody else
        defectService.setStatus(id, DefectStatus.OPEN, null, member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactlyInAnyOrder(Achievements.DEFECT_REPORTED, Achievements.DEFECT_REOPENED);
        Assertions.assertThat(achievementsOf(OTHER_ID)).doesNotContain(Achievements.DEFECT_REOPENED);
    }

    @Test
    void testOnlyAClosedDefectCountsAsReopened() {
        String id = defect(member);
        defectService.setStatus(id, DefectStatus.IN_PROGRESS, null, other);
        // back to open from in progress is no reopening
        defectService.setStatus(id, DefectStatus.OPEN, null, other);
        Assertions.assertThat(achievementsOf(OTHER_ID)).containsExactly(Achievements.DEFECT_STARTED);

        // a rejection taken back reopens a closed defect
        defectService.setStatus(id, DefectStatus.REJECTED, "Kein Mangel", admin);
        defectService.setStatus(id, DefectStatus.OPEN, null, admin);
        Assertions.assertThat(achievementsOf(ADMIN_ID)).containsExactly(Achievements.DEFECT_REOPENED);
    }

    @Test
    void testDefectsReportedFromAChecklistCount() {
        checklistService.saveTemplate(aircraftId, ChecklistKind.START, new de.ct.manager.schedule.operations.OperationsDtos.TemplateRequest(List.of("Haube"), null), admin);
        checklistService.reportTodayDefect(aircraftId, ChecklistKind.START, 0, new DefectRequest("Haube gesprungen", null, DefectPriority.HIGH, null), member);

        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.DEFECT_REPORTED);
    }

    // --- maintenance tasks

    @Test
    void testTaskTrophiesForStartingAndFinishing() {
        String beginner = task(SkillLevel.BEGINNER, List.of());
        Assertions.assertThat(achievementsOf(ADMIN_ID)).containsExactly(Achievements.TASK_CREATED);

        taskService.start(beginner, member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.TASK_STARTED);
        taskService.finish(beginner, member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactlyInAnyOrder(Achievements.TASK_STARTED, Achievements.BEGINNER_TASK_DONE);

        // drag and drop from open to done: started and finished
        String experienced = task(SkillLevel.EXPERIENCED, List.of());
        taskService.moveTo(experienced, TaskStatus.DONE, other);
        Assertions.assertThat(achievementsOf(OTHER_ID)).containsExactlyInAnyOrder(Achievements.TASK_STARTED, Achievements.ADVANCED_TASK_DONE);
    }

    @Test
    void testTheChecklistStartsAndFinishesTasksToo() {
        String lead = task(SkillLevel.WORKSHOP_LEAD, List.of("Ventil prüfen"));
        String itemId = taskService.getTask(lead, member).checklist().get(0).id();

        taskService.toggleChecklistItem(lead, itemId, true, member);

        // the workshop lead's tasks count as tasks for experienced members
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactlyInAnyOrder(Achievements.TASK_STARTED, Achievements.ADVANCED_TASK_DONE);
    }

    @Test
    void testTasksFromTemplatesCountAsCreated() {
        String templateId = templateService.create(new TemplateRequest("Jahresnachprüfung", null, null, SkillLevel.BEGINNER, null, EquipmentCategory.AIRCRAFT, Set.of(), List.of(), null, null), admin).id();
        jdbcTemplate.update("DELETE FROM user_achievement");

        aircraftService.importTemplates(aircraftId, new TemplateImportRequest(null, List.of(templateId)), admin);

        Assertions.assertThat(achievementsOf(ADMIN_ID)).containsExactly(Achievements.TASK_CREATED);
    }

    // --- logbook, inventory and photos

    @Test
    void testLogbookEntryWithMaterialAndPhoto() {
        String itemId = inventoryService.create(new InventoryItemRequest("Politur", InventoryKind.CONSUMABLE, null, InventoryCounting.COUNT, 5, null,
                "Dosen", null, null, null, null, null, null, null, null, null), admin).id();

        String entryId = logbookService.create(new LogbookEntryRequest(aircraftId, today(), LogbookKind.REPAIR, "Haube poliert", null,
                Set.of(MEMBER_ID), List.of(new MaterialRequest(null, itemId, 1)), Set.of(), false, null), member).id();
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactlyInAnyOrder(Achievements.LOGBOOK_ENTRY_WRITTEN, Achievements.INVENTORY_USED);

        logbookService.addPhoto(entryId, PHOTO, member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).contains(Achievements.PHOTO_UPLOADED);
    }

    @Test
    void testALogbookEntryWithoutMaterialUsesNoInventory() {
        logbookService.create(new LogbookEntryRequest(aircraftId, today(), LogbookKind.MAINTENANCE, "Abgeschmiert", null, Set.of(MEMBER_ID), List.of(),
                Set.of(), false, null), member);

        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.LOGBOOK_ENTRY_WRITTEN);
    }

    @Test
    void testAGoodsReceiptIsNoUseOfInventory() {
        String received = inventoryService.create(new InventoryItemRequest("Klebeband", InventoryKind.CONSUMABLE, null, InventoryCounting.COUNT, 5, null,
                null, null, null, null, null, null, null, null, null, null), admin).id();

        inventoryService.receive(received, 3, null, member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).isEmpty();
    }

    // --- operations checklists

    @Test
    void testSubmittingAndApprovingAChecklist() {
        checklistService.saveTemplate(aircraftId, ChecklistKind.START, new de.ct.manager.schedule.operations.OperationsDtos.TemplateRequest(List.of("Haube"), null), admin);
        String id = checklistService.checkTodayItem(aircraftId, ChecklistKind.START, 0, new ItemRequest(ChecklistItemResult.OK, null), member).checklist().id();
        Assertions.assertThat(achievementsOf(MEMBER_ID)).isEmpty();

        checklistService.submit(id, null, member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.CHECKLIST_SUBMITTED);

        checklistService.approve(id, admin);
        Assertions.assertThat(achievementsOf(ADMIN_ID)).containsExactly(Achievements.CHECKLIST_APPROVED);
    }

    // --- flight operations

    @Test
    void testStartingTheFlightOperationsButNotTakingThemOver() {
        flightOpsService.start(new StartRequest(null, null, null), admin);
        Assertions.assertThat(achievementsOf(ADMIN_ID)).containsExactly(Achievements.FLIGHT_OPS_STARTED);

        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_ADMIN')", OTHER_ID);
        flightOpsService.takeOver(new MomentRequest(null), details("other@test.com"));
        Assertions.assertThat(achievementsOf(OTHER_ID)).isEmpty();
    }

    // --- winch book

    private String[] winchOptions() {
        winchService.createOption(WinchOptionKind.ROPES, "Seil 1", admin);
        SettingsResponse settings = winchService.createOption(WinchOptionKind.INCIDENT_TYPES, "Seilriss", admin);
        return new String[] { settings.ropes().get(0).id(), settings.incidentTypes().get(0).id() };
    }

    @Test
    void testWinchIncidentsAndTenOfThemADay() {
        String[] options = winchOptions();
        IncidentRequest incident = new IncidentRequest(options[0], options[1], null, null, null);

        // the incidents of somebody else do not add up for the member
        for (int i = 0; i < 9; i++) {
            winchService.addIncident(incident, other);
        }
        winchService.addIncident(incident, member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.WINCH_INCIDENT_REPORTED);
        Assertions.assertThat(achievementsOf(OTHER_ID)).containsExactly(Achievements.WINCH_INCIDENT_REPORTED);

        winchService.addIncident(incident, other);
        Assertions.assertThat(achievementsOf(OTHER_ID)).containsExactlyInAnyOrder(Achievements.WINCH_INCIDENT_REPORTED,
                Achievements.WINCH_TEN_INCIDENTS_A_DAY);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).doesNotContain(Achievements.WINCH_TEN_INCIDENTS_A_DAY);
    }

    @Test
    void testCountingWinchLaunches() {
        String rope = winchOptions()[0];
        jdbcTemplate.update("DELETE FROM user_achievement");

        winchService.countLaunch(rope, member);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.WINCH_LAUNCH_COUNTED);

        // correcting downwards counts nothing, upwards it does
        winchService.setLaunches(today(), rope, 0, other);
        Assertions.assertThat(achievementsOf(OTHER_ID)).isEmpty();
        winchService.setLaunches(today(), rope, 3, other);
        Assertions.assertThat(achievementsOf(OTHER_ID)).containsExactly(Achievements.WINCH_LAUNCH_COUNTED);
    }

    @Test
    void testWinchPhotosCountAsPhotos() {
        String rope = winchOptions()[0];

        winchService.addPhoto(rope, PHOTO, member);

        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.PHOTO_UPLOADED);
    }

    // --- endpoints: requests, service plans, personal settings and kiosk

    @Test
    void testReportingARequestButNotEditingOne() throws Exception {
        // the author of a request is the participant of the user; only the author edits it again
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES ('tp1', 0, 'Tina', 'Test', 'TEST@test.com', '1990-01-01')");
        String body = "{\"headline\":\"Kalender hakt\",\"description\":\"Bitte prüfen\",\"type\":\"BUG\",\"status\":\"OPEN\"}";
        ResponseEntity<String> created = call(HttpMethod.POST, "request/save", createHeadersWithToken(UserRole.ROLE_USER), body);
        Assertions.assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.REQUEST_REPORTED);

        String id = objectMapper.readTree(created.getBody()).get("id").asText();
        int version = objectMapper.readTree(created.getBody()).get("version").asInt();
        String update = "{\"id\":\"" + id + "\",\"version\":" + version + ",\"headline\":\"Kalender hakt\",\"description\":\"genauer\",\"type\":\"BUG\"}";
        Assertions.assertThat(call(HttpMethod.POST, "request/save", createHeadersWithToken(UserRole.ROLE_USER), update).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM request", Integer.class)).as("updated, not created").isEqualTo(1);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.REQUEST_REPORTED);
    }

    @Test
    void testSavingOwnAvailabilitiesButNotThoseOfOthers() {
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, availability_override, date_of_birth) "
                + "VALUES ('tp1', 0, 'Tina', 'Test', 'TEST@test.com', 'AVAILABLE', '1990-01-01'), "
                + "('tp2', 0, 'Kurt', 'Kollege', 'kurt@example.org', 'AVAILABLE', '1980-01-01')");
        jdbcTemplate.update("INSERT INTO plan (id, version, name, date_from, date_until, published) VALUES ('tplan', 0, 'Saison', '2099-03-01', '2099-10-31', false)");
        jdbcTemplate.update("INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('tset', 0, 'min_participation_count', '0')");

        // an administrator entering the availabilities of somebody else
        Assertions.assertThat(call(HttpMethod.POST, "plan/participantAvailability/save/tplan", createHeadersWithToken(UserRole.ROLE_ADMIN),
                "[{\"date\":\"2099-05-01\",\"participant\":{\"id\":\"tp2\"}}]").getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(achievementsOf(ADMIN_ID)).isEmpty();

        // the participant of the member (linked by e-mail, ignoring case)
        Assertions.assertThat(call(HttpMethod.POST, "plan/participantAvailability/save/tplan", createHeadersWithToken(UserRole.ROLE_USER),
                "[{\"date\":\"2099-05-01\",\"participant\":{\"id\":\"tp1\"}}]").getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.AVAILABILITIES_SAVED);
    }

    @Test
    void testOpeningThePrivacyPolicyWhileSignedIn() {
        HttpHeaders signedOut = new HttpHeaders();
        signedOut.setContentType(MediaType.APPLICATION_JSON);
        Assertions.assertThat(call(HttpMethod.POST, "achievements/privacy-policy", signedOut, null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        // a second click changes nothing
        for (int click = 0; click < 2; click++) {
            Assertions.assertThat(call(HttpMethod.POST, "achievements/privacy-policy", createHeadersWithToken(UserRole.ROLE_USER), null).getStatusCode())
                    .isEqualTo(HttpStatus.NO_CONTENT);
        }
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.PRIVACY_POLICY_OPENED);
    }

    /** Both happen in the browser, the page reports them. */
    @ParameterizedTest
    @CsvSource({ "wind-triangle, WIND_TRIANGLE_CALCULATED", "thermal-forecast, THERMAL_FORECAST_VIEWED" })
    void testReportsOfTheFlightPreparationInAClubThatUsesIt(String report, String achievement) {
        HttpHeaders member = createHeadersWithToken(UserRole.ROLE_USER);
        Assertions.assertThat(call(HttpMethod.POST, "achievements/" + report, member, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).isEmpty();

        jdbcTemplate.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'FLIGHT_PREPARATION')", TestTenant.ID);
        try {
            Assertions.assertThat(call(HttpMethod.POST, "achievements/" + report, member, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
            Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(achievement);
        } finally {
            jdbcTemplate.update("DELETE FROM tenant_module WHERE module = 'FLIGHT_PREPARATION'");
        }
    }

    @Test
    void testDownloadingTheOwnServicesAsIcs() {
        Assertions.assertThat(call(HttpMethod.GET, "plan/mine/ics", createHeadersWithToken(UserRole.ROLE_USER), null).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.ICS_DOWNLOADED);
    }

    @Test
    void testSettingAKioskPinAndSigningInToTheKiosk() {
        Assertions.assertThat(call(HttpMethod.PUT, "user/me/kiosk-pin", createHeadersWithToken(UserRole.ROLE_USER), "{\"pin\":\"123456\"}")
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.KIOSK_PIN_SET);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        // a wrong PIN earns nothing
        call(HttpMethod.POST, "auth/kiosk/signin", headers, "{\"username\":\"test@test.com\",\"pin\":\"654321\"}");
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactly(Achievements.KIOSK_PIN_SET);

        Assertions.assertThat(call(HttpMethod.POST, "auth/kiosk/signin", headers, "{\"username\":\"test@test.com\",\"pin\":\"123456\"}")
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(achievementsOf(MEMBER_ID)).containsExactlyInAnyOrder(Achievements.KIOSK_PIN_SET, Achievements.KIOSK_SIGNED_IN);
    }
}
