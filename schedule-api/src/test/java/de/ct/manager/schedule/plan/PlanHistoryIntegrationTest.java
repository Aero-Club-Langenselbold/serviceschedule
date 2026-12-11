package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The queries the history of a generation reads ({@link PlanHistory}): published plans before the plan, not the plan itself. */
@SuppressWarnings("null")
class PlanHistoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlanRepository planRepository;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO service (id, version, servicename, add_at_import) VALUES ('h-sv', 0, 'Startleiter', false)");
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth) VALUES "
            + "('h-a', 0, 'Anna', 'Alt', 'anna@example.org', '1980-01-01'), ('h-b', 0, 'Bert', 'Neu', 'bert@example.org', '1980-01-01')");
        jdbcTemplate.update("INSERT INTO plan (id, version, name, date_from, date_until, published) VALUES "
            + "('h-old', 0, 'Saison 2025', '2025-03-01 00:00:00', '2025-10-31 00:00:00', true), "
            + "('h-draft', 0, 'Entwurf 2025', '2025-03-01 00:00:00', '2025-10-31 00:00:00', false), "
            + "('h-now', 0, 'Saison 2026', '2026-03-01 00:00:00', '2026-10-31 00:00:00', true), "
            + "('h-next', 0, 'Saison 2027', '2027-03-01 00:00:00', '2027-10-31 00:00:00', true)");
        // Anna: two services in 2025, one in the draft, one in this plan and one in the next
        jdbcTemplate.update("INSERT INTO plan_entry (id, version, start_time, end_time, service_id, participant_id, plan_id) VALUES "
            + "('h-e1', 0, '2025-05-03 09:00:00', '2025-05-03 18:00:00', 'h-sv', 'h-a', 'h-old'), "
            + "('h-e2', 0, '2025-06-07 09:00:00', '2025-06-07 18:00:00', 'h-sv', 'h-a', 'h-old'), "
            + "('h-e3', 0, '2025-06-08 09:00:00', '2025-06-08 18:00:00', 'h-sv', 'h-a', 'h-draft'), "
            + "('h-e4', 0, '2026-05-02 09:00:00', '2026-05-02 18:00:00', 'h-sv', 'h-a', 'h-now'), "
            + "('h-e5', 0, '2027-05-01 09:00:00', '2027-05-01 18:00:00', 'h-sv', 'h-a', 'h-next')");
        // Bert answered for 2025 (two days), but got nothing
        jdbcTemplate.update("INSERT INTO date_participant_availability (id, version, date, requested_service_id, participant_id, plan_id) VALUES "
            + "('h-a1', 0, '2025-05-03', null, 'h-b', 'h-old'), ('h-a2', 0, '2025-06-07', null, 'h-b', 'h-old'), "
            + "('h-a3', 0, '2026-05-02', null, 'h-b', 'h-now')");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM date_participant_availability");
        jdbcTemplate.update("DELETE FROM plan_entry");
        jdbcTemplate.update("DELETE FROM plan");
        jdbcTemplate.update("DELETE FROM participant");
        jdbcTemplate.update("DELETE FROM service");
    }

    @Test
    void testOnlyPublishedPlansBeforeThePlanCount() {
        Plan now = planRepository.findById("h-now").orElseThrow();
        Date before = Date.from(LocalDate.of(2026, 3, 1).atStartOfDay(ZoneId.systemDefault()).toInstant());

        Assertions.assertThat(planRepository.findHistoryEntries(now, before))
            .containsExactlyInAnyOrder(new PlanHistory.Row("h-a", "h-old"), new PlanHistory.Row("h-a", "h-old"));
        Assertions.assertThat(planRepository.findHistoryAnswers(now, before))
            .containsExactly(new PlanHistory.Row("h-b", "h-old"));

        PlanHistory history = PlanHistory.of(planRepository.findHistoryEntries(now, before), planRepository.findHistoryAnswers(now, before));
        Assertions.assertThat(history.average("h-a")).isEqualTo(2.0);
        Assertions.assertThat(history.average("h-b")).isZero();
    }
}
