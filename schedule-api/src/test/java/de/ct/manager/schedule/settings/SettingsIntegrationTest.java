package de.ct.manager.schedule.settings;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

@SuppressWarnings("null") // null warnings in assertions are false-positives
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
public class SettingsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ResponseEntity<String> exchange(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("settings/") + path, method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private String settingValue(String key) {
        return jdbcTemplate.queryForObject("SELECT setting_value FROM common_settings WHERE setting_key = ?", String.class, key);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-holidays.sql", statements = {
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-min', 0, 'min_participation_count', '4')",
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-alarm', 0, 'alarm_password', 'geheim')"
    }, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-holidays.sql", statements = { "DELETE FROM common_settings", "DELETE FROM tenant_membership_permission" },
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testScheduleManagersMaintainCountryStateAndTheSettingsOfTheServicePlans() throws Exception {
        // plain members: nothing
        for (String path : List.of("selected-state", "common-settings", "countries", "states/f47ac10b-58cc-4372-a567-0e02b2c3d479", "schedule")) {
            Assertions.assertThat(exchange(HttpMethod.GET, path, UserRole.ROLE_USER, null).getStatusCode()).as(path).isEqualTo(HttpStatus.FORBIDDEN);
        }

        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_SCHEDULE_MANAGE')");
        for (String path : List.of("selected-state", "countries", "states/f47ac10b-58cc-4372-a567-0e02b2c3d479", "holidays/6000")) {
            Assertions.assertThat(exchange(HttpMethod.GET, path, UserRole.ROLE_USER, null).getStatusCode()).as(path).isEqualTo(HttpStatus.OK);
        }
        // the other common settings stay with the administrators
        Assertions.assertThat(exchange(HttpMethod.GET, "common-settings", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(exchange(HttpMethod.POST, "common-settings", UserRole.ROLE_USER, List.of()).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<String> schedule = exchange(HttpMethod.GET, "schedule", UserRole.ROLE_USER, null);
        Assertions.assertThat(schedule.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(schedule.getBody()).findValuesAsString("settingKey"))
                .containsExactly("min_participation_count", "default_min_assignments", "default_max_assignments");

        ResponseEntity<String> saved = exchange(HttpMethod.PUT, "schedule", UserRole.ROLE_USER,
                List.of(Map.of("settingKey", "min_participation_count", "settingValue", " 6 ")));
        Assertions.assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(saved.getBody()).findValuesAsString("settingValue")).containsExactly("6", "2", "5");
        Assertions.assertThat(settingValue("min_participation_count")).isEqualTo("6");

        // no other setting through this endpoint, not even with the id of the setting; only numbers
        Assertions.assertThat(exchange(HttpMethod.PUT, "schedule", UserRole.ROLE_USER,
                List.of(Map.of("id", "cs-alarm", "settingKey", "alarm_password", "settingValue", "x"))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(exchange(HttpMethod.PUT, "schedule", UserRole.ROLE_USER,
                List.of(Map.of("id", "cs-alarm", "settingKey", "min_participation_count", "settingValue", "7"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(settingValue("alarm_password")).isEqualTo("geheim");
        Assertions.assertThat(settingValue("min_participation_count")).isEqualTo("7");
        for (String invalid : List.of("viele", "-1", "1000", "")) {
            Assertions.assertThat(exchange(HttpMethod.PUT, "schedule", UserRole.ROLE_USER,
                    List.of(Map.of("settingKey", "min_participation_count", "settingValue", invalid))).getStatusCode()).as(invalid).isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Test
    @Sql(statements = { "DELETE FROM common_settings", "DELETE FROM tenant_membership_permission" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testTheDefaultRangeOfServicesIsASettingOfTheServicePlans() throws Exception {
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_SCHEDULE_MANAGE')");
        // not saved yet: 2 to 5, as the former fixed values
        Assertions.assertThat(objectMapper.readTree(exchange(HttpMethod.GET, "schedule", UserRole.ROLE_USER, null).getBody()).findValuesAsString("settingValue"))
            .containsExactly("2", "5");
        Assertions.assertThat(objectMapper.readTree(restTemplate.exchange(createURLWithPort("participant/service-range/defaults"), HttpMethod.GET,
            new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_USER)), String.class).getBody()).toString())
            .isEqualTo("{\"minAssignments\":2,\"maxAssignments\":5}");

        Assertions.assertThat(exchange(HttpMethod.PUT, "schedule", UserRole.ROLE_USER, List.of(
            Map.of("settingKey", "default_min_assignments", "settingValue", " 3 "),
            Map.of("settingKey", "default_max_assignments", "settingValue", ""))).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(restTemplate.exchange(createURLWithPort("participant/service-range/defaults"), HttpMethod.GET,
            new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_USER)), String.class).getBody()).toString())
            .isEqualTo("{\"minAssignments\":3,\"maxAssignments\":null}");

        // the minimum never above the maximum, also against the stored value; only numbers up to 99
        Assertions.assertThat(exchange(HttpMethod.PUT, "schedule", UserRole.ROLE_USER, List.of(
            Map.of("settingKey", "default_max_assignments", "settingValue", "2"))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        for (String invalid : List.of("", "x", "-1", "100")) {
            Assertions.assertThat(exchange(HttpMethod.PUT, "schedule", UserRole.ROLE_USER, List.of(
                Map.of("settingKey", "default_min_assignments", "settingValue", invalid))).getStatusCode()).as(invalid).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        Assertions.assertThat(exchange(HttpMethod.PUT, "schedule", UserRole.ROLE_USER, List.of(
            Map.of("settingKey", "default_max_assignments", "settingValue", "100"))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(settingValue("default_min_assignments")).isEqualTo("3");
        Assertions.assertThat(settingValue("default_max_assignments")).isEmpty();
    }

    @Test
    @Sql(statements = {
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-question', 0, 'security_feature_question', 'Lieblingsfarbe?')",
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-answer', 0, 'security_feature_answer', 'Blau')",
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-alarm', 0, 'alarm_password', 'geheim')"
    }, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = "DELETE FROM common_settings", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testNoCommonSettingIsPublic() throws Exception {
        // the login page gets the security question from /auth/login-options (only with the Vereinsflieger sign in)
        for (String key : List.of("security_feature_question", "security_feature_answer", "alarm_password", "min_participation_count")) {
            ResponseEntity<String> anonymous = restTemplate.getForEntity(createURLWithPort("settings/common-setting/" + key), String.class);
            Assertions.assertThat(anonymous.getStatusCode()).as(key).isEqualTo(HttpStatus.UNAUTHORIZED);
            Assertions.assertThat(anonymous.getBody()).as(key).doesNotContain("Lieblingsfarbe", "Blau", "geheim");
        }
    }

    @Test
    @Sql(statements = {
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-question', 0, 'security_feature_question', 'Lieblingsfarbe?')",
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-answer', 0, 'security_feature_answer', 'Blau')",
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-alarm', 0, 'alarm_password', 'geheim')"
    }, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = "DELETE FROM common_settings", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testTheSecurityQuestionBelongsToTheVereinsfliegerSettings() throws Exception {
        // maintained with the API key (it is required with one), not with the other common settings
        ResponseEntity<String> common = exchange(HttpMethod.GET, "common-settings", UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(objectMapper.readTree(common.getBody()).findValuesAsString("settingKey")).containsExactly("alarm_password");
        for (String key : List.of("security_feature_question", "security_feature_answer")) {
            Assertions.assertThat(exchange(HttpMethod.POST, "common-settings", UserRole.ROLE_ADMIN,
                    List.of(Map.of("settingKey", key, "settingValue", ""))).getStatusCode()).as(key).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        Assertions.assertThat(exchange(HttpMethod.POST, "common-settings", UserRole.ROLE_ADMIN,
                List.of(Map.of("id", "cs-answer", "version", 0, "settingKey", "alarm_password", "settingValue", ""))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(settingValue("security_feature_answer")).isEqualTo("Blau");
    }

    @Test
    @Sql(statements = {
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-min', 0, 'min_participation_count', '4')",
            "INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('cs-alarm', 0, 'alarm_password', 'geheim')"
    }, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = "DELETE FROM common_settings", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testAdministratorsKeepTheOtherCommonSettings() throws Exception {
        ResponseEntity<String> common = exchange(HttpMethod.GET, "common-settings", UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(common.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(common.getBody()).findValuesAsString("settingKey")).containsExactly("alarm_password");

        // the setting of the service plans is saved in its own tab
        Assertions.assertThat(exchange(HttpMethod.POST, "common-settings", UserRole.ROLE_ADMIN,
                List.of(Map.of("settingKey", "min_participation_count", "settingValue", "9"))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(settingValue("min_participation_count")).isEqualTo("4");
        // administrators reach the tab of the service plans as well
        Assertions.assertThat(exchange(HttpMethod.GET, "schedule", UserRole.ROLE_ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-holidays.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-holidays.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testGetCountryList() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<List<Country>> response = restTemplate.exchange(
            createURLWithPort("settings/") + "countries",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Country>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).isNotEmpty();
        Assertions.assertThat(response.getBody()).hasSize(1);
        Assertions.assertThat(response.getBody().get(0).getName()).isEqualTo("Germany");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-holidays.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-holidays.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testGetStateList() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<List<State>> response = restTemplate.exchange(
            createURLWithPort("settings/") + "states/f47ac10b-58cc-4372-a567-0e02b2c3d479",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<State>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).isNotEmpty();
        Assertions.assertThat(response.getBody()).hasSize(16);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-holidays.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-holidays.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testGetHolidayDates() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<List<LocalDate>> response = restTemplate.exchange(
            createURLWithPort("settings/") + "holidays/6000",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<LocalDate>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).isNotEmpty();
        Assertions.assertThat(response.getBody()).hasSize(10);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-holidays.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-holidays.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testGetSelectedState() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<SelectedState> response = restTemplate.exchange(
            createURLWithPort("settings/") + "selected-state",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<SelectedState>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getCountry().getName()).isEqualTo("Germany");
        Assertions.assertThat(response.getBody().getState().getName()).isEqualTo("Hesse");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-holidays.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-holidays.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testSaveSelectedState() {
        // get countries
        HttpEntity<SelectedState> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<List<Country>> countries = restTemplate.exchange(
            createURLWithPort("settings/") + "countries",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Country>>() {});

        // get states
        ResponseEntity<List<State>> states = restTemplate.exchange(
            createURLWithPort("settings/") + "states/" + countries.getBody().get(0).getId(),
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<State>>() {});

        // create selected state
        SelectedState selectedState = new SelectedState();
        selectedState.setCountry(countries.getBody().get(0));
        selectedState.setState(states.getBody().stream()
            .filter(state -> "Bavaria".equals(state.getName()))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("State 'Bavaria' not found")));

        // save selected state
        entity = new HttpEntity<>(selectedState, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<SelectedState> response = restTemplate.exchange(
            createURLWithPort("settings/") + "selected-state",
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<SelectedState>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getCountry().getName()).isEqualTo("Germany");
        Assertions.assertThat(response.getBody().getState().getName()).isEqualTo("Bavaria");

        // get selected state
        entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        response = restTemplate.exchange(
            createURLWithPort("settings/") + "selected-state",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<SelectedState>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getCountry().getName()).isEqualTo("Germany");
        Assertions.assertThat(response.getBody().getState().getName()).isEqualTo("Bavaria");
    }
}
