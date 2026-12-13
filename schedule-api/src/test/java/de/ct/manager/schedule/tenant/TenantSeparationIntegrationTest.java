package de.ct.manager.schedule.tenant;

import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import de.ct.manager.schedule.user.UserPermission;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.winch.WinchLogbookText;
import de.ct.manager.schedule.winch.WinchLogbookTexts;

/** Data of another club in the same tables is never found, and new data belongs to the current club. */
class TenantSeparationIntegrationTest extends AbstractIntegrationTest {

    private static final String OTHER = "other-club";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private WinchLogbookTexts logbookTexts;

    @Autowired
    private de.ct.manager.schedule.user.UserRepository userRepository;

    @Autowired
    private de.ct.manager.schedule.user.UserDetailsServiceImpl userDetailsService;

    @Autowired
    private de.ct.manager.schedule.maintenance.MaintenanceAccess access;

    @BeforeEach
    void anotherClub() {
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        jdbcTemplate.update("INSERT INTO maintenance_aircraft (id, version, tenant_id, category, registration, aircraft_type, created_at) "
                + "VALUES ('foreign', 0, ?, 'AIRCRAFT', 'D-1234', 'ASK 21', CURRENT_TIMESTAMP)", OTHER);
        // an account of the other club only, and the member test@test.com as administrator there
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('foreign-user', 0, 'foreign@test.com', 'x')");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, display_name) VALUES "
                + "('m-foreign', 0, ?, 'foreign-user', 'Foreign, Fritz'), ('m-shared', 0, ?, '1234', 'Other Name')", OTHER, OTHER);
        jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES ('m-foreign', 'ROLE_ADMIN'), ('m-shared', 'ROLE_ADMIN')");
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('m-foreign', 'PERMISSION_OPERATIONS_MANAGE')");
        jdbcTemplate.update("INSERT INTO winch_logbook_text (tenant_id, text_key, template) VALUES (?, 'ANSWER_YES', 'Oui')", OTHER);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM maintenance_aircraft");
        jdbcTemplate.update("DELETE FROM winch_logbook_text WHERE tenant_id = ?", OTHER);
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE tenant_id = ?", OTHER);
        jdbcTemplate.update("DELETE FROM auth_user WHERE id = 'foreign-user'");
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(UserRole.ROLE_ADMIN)), String.class);
    }

    @Test
    void testDataOfAnotherClubIsNotFound() throws Exception {
        Assertions.assertThat(objectMapper.readTree(call(HttpMethod.GET, "maintenance/aircraft", null).getBody())).isEmpty();
        Assertions.assertThat(call(HttpMethod.GET, "maintenance/aircraft/foreign/tasks", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/aircraft/foreign", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft", Integer.class)).isEqualTo(1);
    }

    @Test
    void testNewDataBelongsToTheCurrentClubAndMayRepeatWhatAnotherClubHas() {
        ResponseEntity<String> created = call(HttpMethod.POST, "maintenance/aircraft",
                Map.of("category", "AIRCRAFT", "registration", "D-1234", "type", "ASK 21"));

        Assertions.assertThat(created.getStatusCode().is2xxSuccessful()).as(created.getBody()).isTrue();
        Assertions.assertThat(created.getBody()).doesNotContain("tenantId");
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT tenant_id FROM maintenance_aircraft WHERE registration = 'D-1234'", String.class))
                .containsExactlyInAnyOrder(OTHER, CurrentTenant.LANGENSELBOLD);
    }

    @Test
    void testTheLogbookTextsAreTheOnesOfTheClub() {
        Assertions.assertThat(logbookTexts.templates()).containsEntry(WinchLogbookText.ANSWER_YES, "Ja").hasSize(WinchLogbookText.values().length);
    }

    @Test
    void testAccountsOfAnotherClubAreNoUsersHere() throws Exception {
        var users = objectMapper.readTree(call(HttpMethod.GET, "user/page", null).getBody()).get("content");
        Assertions.assertThat(users).extracting(user -> user.get("username").asText()).containsExactlyInAnyOrder("test@test.com", "admin@test.de");
        Assertions.assertThat(objectMapper.readTree(call(HttpMethod.GET, "user/page?search=foreign", null).getBody()).get("content")).isEmpty();
        for (String path : new String[] { "user/foreign-user/roles", "user/foreign-user/permissions" }) {
            Assertions.assertThat(call(HttpMethod.PUT, path, java.util.List.of()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }
        Assertions.assertThat(call(HttpMethod.DELETE, "user/foreign-user", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.POST, "user/foreign-user/impersonate", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.GET, "maintenance/logbook/people", null).getBody()).doesNotContain("foreign").doesNotContain("Foreign");
        Assertions.assertThat(call(HttpMethod.GET, "maintenance/defects/assignable-users", null).getBody()).doesNotContain("foreign");
    }

    @Test
    void testRolesOfAnotherClubGiveNoRightsHere() throws Exception {
        var shared = objectMapper.readTree(call(HttpMethod.GET, "user/page?search=test@test.com", null).getBody()).get("content").get(0);
        Assertions.assertThat(shared.get("roles")).extracting(role -> role.asText()).containsExactly("ROLE_USER");

        ResponseEntity<String> asMember = restTemplate.exchange(createURLWithPort("user/page"), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_USER)), String.class);
        Assertions.assertThat(asMember.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(userRepository.findMembersWithRole(UserRole.ROLE_ADMIN)).extracting(user -> user.getId()).containsExactly("5678");
        Assertions.assertThat(userRepository.findMembersWithPermission(UserPermission.PERMISSION_OPERATIONS_MANAGE)).isEmpty();
        Assertions.assertThat(userRepository.countMembers()).isEqualTo(2);
    }

    @Test
    void testAnAccountOfAnotherClubHasNoNameAndNoSessionHere() {
        var foreign = userRepository.findById("foreign-user").orElseThrow();
        Assertions.assertThat(access.names(java.util.List.of(foreign)).of(foreign).name()).isNull();
        Assertions.assertThatThrownBy(() -> userDetailsService.loadUserByUsername("foreign@test.com"))
                .isInstanceOf(org.springframework.security.core.userdetails.UsernameNotFoundException.class);
    }
}
