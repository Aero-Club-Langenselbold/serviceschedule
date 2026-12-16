package de.ct.manager.schedule.tenant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.platform.ModuleService;
import de.ct.manager.schedule.platform.ModuleService.RevokedRight;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.ClubClock;
import tools.jackson.databind.JsonNode;

/** Clubs that do not use every module: closed endpoints, rights, references between modules and what switching changes. */
class ModulesIntegrationTest extends AbstractIntegrationTest {

    private static final String MEMBER = "1234";
    private static final Set<ClubModule> ALL = EnumSet.allOf(ClubModule.class);

    /** Controllers every club has; a new one belongs here or gets {@link RequiresModule}. */
    private static final Set<String> NO_MODULE = new TreeSet<>(Set.of("ClubAuditController", "AdminAccessController", "AuthController", "KioskAuthController", "MemberStatusController",
            "NotificationController", "ParticipantController", "PlatformController", "PublicTenantController", "RequestCommentController", "RequestController", "SuperAdminController", "TenantController",
            "UserController", "VFApiKeyController",
            // only its endpoints of the service plans belong to a module
            "SettingsController"));

    /** An endpoint of every module that answers an administrator without any data. */
    private static final Map<ClubModule, List<String>> ENDPOINTS = new EnumMap<>(Map.of(
            ClubModule.SCHEDULE, List.of("plan/list", "plan/mine", "settings/schedule", "settings/countries", "statistics/schedule"),
            ClubModule.MAINTENANCE, List.of("maintenance/templates", "maintenance/workshop", "maintenance/aircraft/a1/tasks", "statistics/maintenance"),
            ClubModule.DEFECTS, List.of("maintenance/defects", "statistics/defects"),
            ClubModule.INVENTORY, List.of("maintenance/inventory", "statistics/inventory"),
            ClubModule.LOGBOOK, List.of("maintenance/logbook"),
            ClubModule.CHECKLISTS, List.of("operations/overview", "statistics/checklists"),
            ClubModule.WINCH, List.of("maintenance/winch/days/today", "maintenance/winch/access", "winch-training", "statistics/winch"),
            ClubModule.ALARM, List.of("alarm/page", "statistics/alarm"),
            ClubModule.ACHIEVEMENTS, List.of("achievements", "achievements/unseen", "achievements/leaderboard", "achievements/users/" + MEMBER),
            ClubModule.STATISTICS, List.of("statistics/winch", "statistics/defects", "statistics/schedule")));

    /** Still without endpoints (docs/veranstaltungen-plan.md, phase 2): its first controller fails the test until it is moved to {@link #ENDPOINTS}. */
    private static final Set<ClubModule> NO_ENDPOINTS = EnumSet.of(ClubModule.EVENTS);

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private ApplicationContext context;
    @Autowired
    private ModuleService moduleService;
    @Autowired
    private Tenants tenants;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private ClubClock clock;

    private final List<String> emptyBefore = new ArrayList<>();
    private Set<ClubModule> modulesBefore;

    @BeforeEach
    void aircraft() {
        modulesBefore = tenants.modules(TestTenant.ID);
        tenants.setModules(TestTenant.ID, ALL);
        emptyBefore.clear();
        jdbcTemplate.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = 'PUBLIC' AND table_type = 'BASE TABLE'", String.class).stream()
                .filter(table -> jdbcTemplate.queryForObject("SELECT count(*) FROM \"" + table + "\"", Integer.class) == 0).forEach(emptyBefore::add);
        jdbcTemplate.update("INSERT INTO maintenance_aircraft (id, version, tenant_id, category, registration, aircraft_type, created_at) "
                + "VALUES ('a1', 0, ?, 'OTHER', 'Winde', 'Skylaunch', CURRENT_TIMESTAMP)", TestTenant.ID);
    }

    @AfterEach
    void cleanUp() {
        tenants.setModules(TestTenant.ID, modulesBefore);
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
        emptyBefore.forEach(table -> jdbcTemplate.update("DELETE FROM \"" + table + "\""));
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }

    private static Set<ClubModule> without(ClubModule... modules) {
        Set<ClubModule> rest = EnumSet.allOf(ClubModule.class);
        Arrays.asList(modules).forEach(rest::remove);
        return rest;
    }

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, String body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private ResponseEntity<String> admin(HttpMethod method, String path, String body) {
        return call(method, path, UserRole.ROLE_ADMIN, body);
    }

    private HttpStatus get(String path) {
        return HttpStatus.valueOf(admin(HttpMethod.GET, path, null).getStatusCode().value());
    }

    private JsonNode created(String path, String body) {
        ResponseEntity<String> response = admin(HttpMethod.POST, path, body);
        Assertions.assertThat(response.getStatusCode().is2xxSuccessful()).as(path + ": " + response).isTrue();
        return objectMapper.readTree(response.getBody());
    }

    // --- endpoints

    @Test
    void testEveryControllerBelongsToAModuleOrToTheBase() {
        Set<String> open = new TreeSet<>();
        context.getBeansWithAnnotation(RestController.class).values().stream().map(ClassUtils::getUserClass)
                .filter(type -> type.getPackageName().startsWith("de.ct"))
                .filter(type -> !AnnotatedElementUtils.hasAnnotation(type, RequiresModule.class))
                .forEach(type -> open.add(type.getSimpleName()));
        Assertions.assertThat(open).isEqualTo(NO_MODULE);
    }

    @Test
    void testTheEndpointsOfAModuleAreClosedWithoutIt() {
        Set<ClubModule> withEndpoints = EnumSet.noneOf(ClubModule.class);
        context.getBeansWithAnnotation(RestController.class).values().stream()
                .map(controller -> AnnotatedElementUtils.findMergedAnnotation(ClassUtils.getUserClass(controller), RequiresModule.class)).filter(Objects::nonNull)
                .forEach(required -> withEndpoints.addAll(List.of(required.value())));
        Assertions.assertThat(withEndpoints).doesNotContainAnyElementsOf(NO_ENDPOINTS);
        Assertions.assertThat(ENDPOINTS.keySet()).isEqualTo(EnumSet.complementOf(EnumSet.copyOf(NO_ENDPOINTS)));
        ENDPOINTS.values().stream().flatMap(List::stream).distinct().forEach(path -> Assertions.assertThat(get(path)).as(path).isEqualTo(HttpStatus.OK));

        ENDPOINTS.forEach((module, paths) -> {
            tenants.setModules(TestTenant.ID, without(module));
            paths.forEach(path -> Assertions.assertThat(get(path)).as(path + " without " + module).isEqualTo(HttpStatus.NOT_FOUND));
            ENDPOINTS.forEach((other, others) -> others.stream().filter(path -> other != ClubModule.STATISTICS && !path.startsWith("statistics/") && !paths.contains(path))
                    .forEach(path -> Assertions.assertThat(get(path)).as(path + " without " + module).isEqualTo(HttpStatus.OK)));
        });
    }

    @Test
    void testAClosedEndpointDoesNotTellAboutRights() {
        Assertions.assertThat(call(HttpMethod.GET, "alarm/page", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        tenants.setModules(TestTenant.ID, without(ClubModule.ALARM));
        Assertions.assertThat(call(HttpMethod.GET, "alarm/page", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void testAircraftAndServicesStayWhileAModuleNeedsThem() {
        for (ClubModule module : List.of(ClubModule.MAINTENANCE, ClubModule.DEFECTS, ClubModule.LOGBOOK, ClubModule.CHECKLISTS, ClubModule.WINCH)) {
            tenants.setModules(TestTenant.ID, EnumSet.of(module));
            Assertions.assertThat(get("maintenance/aircraft")).as(module.name()).isEqualTo(HttpStatus.OK);
        }
        Assertions.assertThat(get("service/list")).as("the service of the winch drivers").isEqualTo(HttpStatus.OK);

        tenants.setModules(TestTenant.ID, EnumSet.of(ClubModule.INVENTORY, ClubModule.ALARM));
        Assertions.assertThat(get("maintenance/aircraft")).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(get("service/list")).isEqualTo(HttpStatus.NOT_FOUND);

        tenants.setModules(TestTenant.ID, EnumSet.noneOf(ClubModule.class));
        for (String base : List.of("participant/page", "user/page", "settings/common-settings", "settings/member-statuses", "notifications", "request/page", "user/me/settings")) {
            Assertions.assertThat(get(base)).as(base).isEqualTo(HttpStatus.OK);
        }
    }

    @Test
    void testOperationsAdministratorsMaintainAircraftToo() {
        String body = "{\"category\":\"AIRCRAFT\",\"registration\":\"D-9999\",\"type\":\"LS 4\"}";
        Assertions.assertThat(call(HttpMethod.POST, "maintenance/aircraft", UserRole.ROLE_USER, body).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        admin(HttpMethod.PUT, "user/" + MEMBER + "/permissions", "[\"PERMISSION_OPERATIONS_MANAGE\"]");
        Assertions.assertThat(call(HttpMethod.POST, "maintenance/aircraft", UserRole.ROLE_USER, body).getStatusCode().is2xxSuccessful()).isTrue();
        Assertions.assertThat(call(HttpMethod.POST, "maintenance/aircraft/a1/import-templates", UserRole.ROLE_USER, "{\"templateIds\":[\"x\"]}").getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void testTheCurrentClubTellsItsModules() {
        tenants.setModules(TestTenant.ID, EnumSet.of(ClubModule.WINCH, ClubModule.SCHEDULE));
        JsonNode club = objectMapper.readTree(call(HttpMethod.GET, "tenant/current", UserRole.ROLE_USER, null).getBody());
        Assertions.assertThat(club.get("name").asString()).isEqualTo("Aero-Club Langenselbold");
        Assertions.assertThat(club.get("primaryColor").asString()).isEqualTo("teal");
        Assertions.assertThat(club.get("modules").toString()).isEqualTo("[\"SCHEDULE\",\"WINCH\"]");

        HttpHeaders kiosk = new HttpHeaders();
        kiosk.setBearerAuth(jwtUtils.generateKioskToken(new UserDetailsImpl(MEMBER, "test@test.com", "", List.of())));
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("tenant/current"), HttpMethod.GET, new HttpEntity<>(kiosk), String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.GET, "tenant/current", null, null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // --- rights

    @Test
    void testOnlyRightsOfActiveModulesAreGranted() {
        tenants.setModules(TestTenant.ID, EnumSet.of(ClubModule.SCHEDULE, ClubModule.DEFECTS));
        Assertions.assertThat(admin(HttpMethod.GET, "user/permissions", null).getBody())
                .isEqualTo("[\"PERMISSION_SCHEDULE_MANAGE\",\"PERMISSION_MAINTENANCE_MANAGE\",\"PERMISSION_MEMBER_MANAGE\"]");

        ResponseEntity<String> refused = admin(HttpMethod.PUT, "user/" + MEMBER + "/permissions", "[\"PERMISSION_SCHEDULE_MANAGE\",\"PERMISSION_OPERATIONS_MANAGE\"]");
        Assertions.assertThat(refused.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(permissions()).isEmpty();
        Assertions.assertThat(admin(HttpMethod.PUT, "user/" + MEMBER + "/permissions", "[\"PERMISSION_MAINTENANCE_MANAGE\",\"PERMISSION_MEMBER_MANAGE\"]").getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    private List<String> permissions() {
        return jdbcTemplate.queryForList("SELECT permission FROM tenant_membership_permission ORDER BY permission", String.class);
    }

    @Test
    void testSwitchingOffTakesAwayTheRightsWithoutModule() {
        admin(HttpMethod.PUT, "user/" + MEMBER + "/permissions", "[\"PERMISSION_OPERATIONS_MANAGE\",\"PERMISSION_ALARM_MANAGE\",\"PERMISSION_MEMBER_MANAGE\"]");

        Assertions.assertThat(moduleService.setModules(without(ClubModule.CHECKLISTS))).as("the winch book is left for the operations administrators").isEmpty();
        Assertions.assertThat(moduleService.setModules(without(ClubModule.CHECKLISTS, ClubModule.WINCH, ClubModule.ALARM)))
                .containsExactlyInAnyOrder(new RevokedRight(MEMBER, UserPermission.PERMISSION_OPERATIONS_MANAGE), new RevokedRight(MEMBER, UserPermission.PERMISSION_ALARM_MANAGE));
        Assertions.assertThat(permissions()).containsExactly("PERMISSION_MEMBER_MANAGE");
        Assertions.assertThat(tenants.modules(TestTenant.ID)).isEqualTo(without(ClubModule.CHECKLISTS, ClubModule.WINCH, ClubModule.ALARM));

        // granted anew by the administrators of the club, not by itself
        Assertions.assertThat(moduleService.setModules(ALL)).isEmpty();
        Assertions.assertThat(permissions()).containsExactly("PERMISSION_MEMBER_MANAGE");
    }

    @Test
    void testTheRightForEventsComesAndGoesWithTheirModule() {
        String right = "[\"PERMISSION_EVENT_MANAGE\"]";
        tenants.setModules(TestTenant.ID, without(ClubModule.EVENTS));
        Assertions.assertThat(admin(HttpMethod.GET, "user/permissions", null).getBody()).doesNotContain("PERMISSION_EVENT_MANAGE");
        Assertions.assertThat(admin(HttpMethod.PUT, "user/" + MEMBER + "/permissions", right).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        moduleService.setModules(ALL);
        Assertions.assertThat(admin(HttpMethod.GET, "user/permissions", null).getBody()).contains("PERMISSION_EVENT_MANAGE");
        Assertions.assertThat(admin(HttpMethod.PUT, "user/" + MEMBER + "/permissions", right).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(permissions()).containsExactly("PERMISSION_EVENT_MANAGE");

        Assertions.assertThat(moduleService.setModules(without(ClubModule.EVENTS))).containsExactly(new RevokedRight(MEMBER, UserPermission.PERMISSION_EVENT_MANAGE));
        Assertions.assertThat(permissions()).isEmpty();
    }

    @Test
    void testSwitchingOffRemovesTheUnreadNotificationsOfTheModule() {
        for (String[] row : new String[][] { { "n-defect", "DEFECT_ASSIGNED", null }, { "n-read", "DEFECT_ASSIGNED", "2026-01-01 00:00:00+00" }, { "n-checklist", "CHECKLIST_SUBMITTED", null } }) {
            jdbcTemplate.update("INSERT INTO user_notification (id, version, tenant_id, user_id, type, created_at, read_at) VALUES (?, 0, ?, ?, ?, CURRENT_TIMESTAMP, CAST(? AS TIMESTAMP WITH TIME ZONE))",
                    row[0], TestTenant.ID, MEMBER, row[1], row[2]);
        }
        moduleService.setModules(without(ClubModule.DEFECTS));
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM user_notification ORDER BY id", String.class)).containsExactly("n-checklist", "n-read");
    }

    // --- references between modules

    private static final String TASK = "{\"title\":\"x\",\"level\":\"BEGINNER\",\"defectId\":%s}";
    private static final String LOGBOOK = "{\"aircraftId\":\"a1\",\"date\":\"2026-01-01\",\"kind\":\"REPAIR\",\"summary\":\"x\",\"performerIds\":[\"5678\"],\"defectIds\":[%s],\"materials\":[%s],"
            + "\"markDefectsDone\":%s,\"version\":%s}";

    @Test
    void testDefectsAreNoLongerLinkedWithoutTheDefectBook() {
        created("maintenance/aircraft/a1/defects", "{\"title\":\"x\",\"priority\":\"LOW\"}");
        String defect = jdbcTemplate.queryForObject("SELECT id FROM maintenance_defect", String.class);
        String quoted = "\"" + defect + "\"";
        created("maintenance/aircraft/a1/tasks", TASK.formatted(quoted));
        String task = jdbcTemplate.queryForObject("SELECT id FROM maintenance_task", String.class);
        JsonNode entry = created("maintenance/logbook", LOGBOOK.formatted(quoted, "", false, 0));
        String entryPath = "maintenance/logbook/" + entry.get("id").asString();

        tenants.setModules(TestTenant.ID, without(ClubModule.DEFECTS));
        // links of before stay when the task or entry is saved
        Assertions.assertThat(admin(HttpMethod.PUT, "maintenance/tasks/" + task, TASK.formatted(quoted)).getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<String> saved = admin(HttpMethod.PUT, entryPath, LOGBOOK.formatted(quoted, "", false, entry.get("version")));
        Assertions.assertThat(saved.getStatusCode()).as(saved.getBody()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(saved.getBody()).get("defects")).hasSize(1);

        JsonNode version = objectMapper.readTree(saved.getBody()).get("version");
        Assertions.assertThat(admin(HttpMethod.PUT, entryPath, LOGBOOK.formatted(quoted, "", true, version)).getStatusCode()).as("reported as done").isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(admin(HttpMethod.POST, "maintenance/logbook", LOGBOOK.formatted(quoted, "", false, 0)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        jdbcTemplate.update("UPDATE maintenance_task SET defect_id = NULL");
        Assertions.assertThat(admin(HttpMethod.POST, "maintenance/aircraft/a1/tasks", TASK.formatted(quoted)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(admin(HttpMethod.POST, "maintenance/aircraft/a1/tasks", TASK.formatted("null")).getStatusCode().is2xxSuccessful()).isTrue();
    }

    @Test
    void testNoMaterialIsUsedWithoutTheInventory() {
        created("maintenance/inventory", "{\"name\":\"x\",\"kind\":\"CONSUMABLE\",\"counting\":\"COUNT\",\"quantity\":5}");
        String material = "{\"itemId\":\"" + jdbcTemplate.queryForObject("SELECT id FROM maintenance_inventory_item", String.class) + "\",\"quantity\":1}";
        created("maintenance/winch/settings/ropes", "{\"name\":\"Seil 1\"}");
        created("maintenance/winch/settings/incident-types", "{\"name\":\"Seilriss\"}");
        created("maintenance/aircraft/a1/tasks", TASK.formatted("null"));
        String task = jdbcTemplate.queryForObject("SELECT id FROM maintenance_task", String.class);
        String incident = "{\"ropeId\":\"" + jdbcTemplate.queryForObject("SELECT id FROM winch_rope", String.class) + "\",\"typeId\":\""
                + jdbcTemplate.queryForObject("SELECT id FROM winch_incident_type", String.class) + "\",\"materials\":[%s]}";

        tenants.setModules(TestTenant.ID, without(ClubModule.INVENTORY));
        Assertions.assertThat(admin(HttpMethod.POST, "maintenance/tasks/" + task + "/materials", material).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(admin(HttpMethod.POST, "maintenance/logbook", LOGBOOK.formatted("", material, false, 0)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(admin(HttpMethod.POST, "maintenance/winch/incidents", incident.formatted(material)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(admin(HttpMethod.POST, "maintenance/winch/incidents", incident.formatted("")).getStatusCode().is2xxSuccessful()).isTrue();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT quantity FROM maintenance_inventory_item", Integer.class)).isEqualTo(5);
    }

    private List<String> winchEntries() {
        return jdbcTemplate.queryForList("SELECT summary FROM maintenance_logbook_entry WHERE kind = 'WINCH_BOOK'", String.class);
    }

    @Test
    void testTheLogbookCatchesUpWithTheWinchBook() {
        admin(HttpMethod.PUT, "maintenance/winch/settings/defect-aircraft", "{\"aircraftId\":\"a1\"}");
        created("maintenance/winch/settings/ropes", "{\"name\":\"Seil 1\"}");
        String launches = "maintenance/winch/days/" + clock.today() + "/ropes/" + jdbcTemplate.queryForObject("SELECT id FROM winch_rope", String.class) + "/launches";
        admin(HttpMethod.PUT, launches, "{\"launches\":3}");
        String written = jdbcTemplate.queryForObject("SELECT id FROM maintenance_logbook_entry", String.class);
        Assertions.assertThat(winchEntries()).singleElement().asString().contains("3");

        moduleService.setModules(without(ClubModule.LOGBOOK));
        admin(HttpMethod.PUT, launches, "{\"launches\":7}");
        Assertions.assertThat(winchEntries()).as("nothing is written without the logbook").singleElement().asString().contains("3");
        jdbcTemplate.update("INSERT INTO winch_day (id, version, tenant_id, day_date, remark) VALUES ('earlier', 0, ?, '2026-01-01', 'x')", TestTenant.ID);

        moduleService.setModules(ALL);
        Assertions.assertThat(winchEntries()).hasSize(2).anyMatch(summary -> summary.contains("7"));
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM maintenance_logbook_entry", String.class)).as("the former entry stays the same one").contains(written);
    }

    // --- trophies

    @Test
    void testTrophiesOfOtherModulesAreHiddenAndDoNotCount() {
        for (String key : List.of("DEFECT_REPORTED", "KIOSK_PIN_SET")) {
            jdbcTemplate.update("INSERT INTO user_achievement (id, version, tenant_id, user_id, achievement_key, unlocked_at) VALUES (?, 0, ?, '5678', ?, CURRENT_TIMESTAMP)",
                    key, TestTenant.ID, key);
        }
        JsonNode before = objectMapper.readTree(admin(HttpMethod.GET, "achievements", null).getBody());
        Assertions.assertThat(before.get("unlocked").asInt()).isEqualTo(2);

        tenants.setModules(TestTenant.ID, without(ClubModule.DEFECTS));
        JsonNode after = objectMapper.readTree(admin(HttpMethod.GET, "achievements", null).getBody());
        Assertions.assertThat(after.get("unlocked").asInt()).isEqualTo(1);
        Assertions.assertThat(after.get("points").asInt()).isLessThan(before.get("points").asInt());
        Assertions.assertThat(after.get("total").asInt()).isEqualTo(before.get("total").asInt() - 4);
        Assertions.assertThat(admin(HttpMethod.GET, "achievements/unseen", null).getBody()).contains("KIOSK_PIN_SET").doesNotContain("DEFECT_REPORTED");
        Assertions.assertThat(admin(HttpMethod.PUT, "achievements/users/" + MEMBER + "/DEFECT_REPORTED", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM user_achievement", Integer.class)).as("kept for later").isEqualTo(2);
    }

    @Test
    void testNoTrophiesAreAwardedWithoutThem() {
        tenants.setModules(TestTenant.ID, without(ClubModule.ACHIEVEMENTS));
        created("maintenance/aircraft/a1/defects", "{\"title\":\"x\",\"priority\":\"LOW\"}");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM user_achievement", Integer.class)).isZero();
        tenants.setModules(TestTenant.ID, ALL);
        created("maintenance/aircraft/a1/defects", "{\"title\":\"x\",\"priority\":\"LOW\"}");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM user_achievement", Integer.class)).isEqualTo(1);
    }
}
