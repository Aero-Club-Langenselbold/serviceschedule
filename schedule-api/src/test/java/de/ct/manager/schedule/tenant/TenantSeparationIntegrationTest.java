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

    @BeforeEach
    void anotherClub() {
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        jdbcTemplate.update("INSERT INTO maintenance_aircraft (id, version, tenant_id, category, registration, aircraft_type, created_at) "
                + "VALUES ('foreign', 0, ?, 'AIRCRAFT', 'D-1234', 'ASK 21', CURRENT_TIMESTAMP)", OTHER);
        jdbcTemplate.update("INSERT INTO winch_logbook_text (tenant_id, text_key, template) VALUES (?, 'ANSWER_YES', 'Oui')", OTHER);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM maintenance_aircraft");
        jdbcTemplate.update("DELETE FROM winch_logbook_text WHERE tenant_id = ?", OTHER);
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
}
