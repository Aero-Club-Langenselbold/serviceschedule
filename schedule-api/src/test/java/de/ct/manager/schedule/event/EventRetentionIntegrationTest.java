package de.ct.manager.schedule.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.TestTenant;
import tools.jackson.databind.JsonNode;

/** Which events the nightly job deletes (90 days in the settings of the tests) and, more important, which ones it does not. */
class EventRetentionIntegrationTest extends AbstractEventIntegrationTest {

    @Autowired
    private EventDeletionJob job;

    private Instant noon(LocalDate day) {
        return day.atTime(12, 0).atZone(clock.zone()).toInstant();
    }

    private String ended(int daysAgo) {
        String id = event("CODE", "publish", "start", "end");
        jdbcTemplate.update("UPDATE club_event SET ended_at = ? WHERE id = ?", java.sql.Timestamp.from(noon(clock.today().minusDays(daysAgo))), id);
        return id;
    }

    private JsonNode management(String id) {
        return admin(HttpMethod.GET, "events/" + id, null).get("management");
    }

    private boolean isLeft(String id) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM club_event WHERE id = ?", Integer.class, id) == 1;
    }

    private void expectDeleted(boolean deleted, String id) {
        job.deleteDueEvents();
        Assertions.assertThat(isLeft(id)).isEqualTo(!deleted);
    }

    @Test
    void testAnEndedEventStaysUntilItsMinutesAreSavedOrWaived() {
        String saved = ended(91);
        String waived = ended(91);
        String untouched = ended(4000);
        Assertions.assertThat(management(saved).get("deletionDate").asString()).isEqualTo(clock.today().minusDays(1).toString());
        Assertions.assertThat(management(saved).get("protocolSavedAt").isNull()).isTrue();
        expectDeleted(false, saved);

        // the download alone does not count, it may have failed
        restTemplate.exchange(createURLWithPort("events/" + saved + "/protocol"), HttpMethod.GET, new org.springframework.http.HttpEntity<>(
                createHeadersWithToken(de.ct.manager.schedule.user.UserRole.ROLE_ADMIN)), byte[].class);
        expectDeleted(false, saved);

        JsonNode after = admin(HttpMethod.POST, "events/" + saved + "/protocol/saved", null).get("management");
        Assertions.assertThat(after.get("protocolSavedAt").isNull()).isFalse();
        Assertions.assertThat(after.get("protocolWaivedAt").isNull()).isTrue();
        // only the first time counts, and there is nothing left to waive
        JsonNode again = admin(HttpMethod.POST, "events/" + saved + "/protocol/saved", null).get("management");
        Assertions.assertThat(Instant.parse(again.get("protocolSavedAt").asString())).isCloseTo(Instant.parse(after.get("protocolSavedAt").asString()), Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));
        Assertions.assertThat(admin(HttpMethod.POST, "events/" + saved + "/protocol/waive", null).get("management").get("protocolWaivedAt").isNull()).isTrue();
        Assertions.assertThat(admin(HttpMethod.POST, "events/" + waived + "/protocol/waive", null).get("management").get("protocolWaivedAt").isNull()).isFalse();
        expectDeleted(true, saved);
        Assertions.assertThat(isLeft(waived)).isFalse();
        Assertions.assertThat(isLeft(untouched)).isTrue();
    }

    @Test
    void testTheLastDayIsStillKept() {
        String today = ended(90);
        admin(HttpMethod.POST, "events/" + today + "/protocol/saved", null);
        Assertions.assertThat(management(today).get("deletionDate").asString()).isEqualTo(clock.today().toString());
        expectDeleted(false, today);

        settings("retentionDays", null);
        Assertions.assertThat(management(today).get("deletionDate").isNull()).isTrue();
        jdbcTemplate.update("UPDATE club_event SET ended_at = ? WHERE id = ?", java.sql.Timestamp.from(noon(clock.today().minusDays(4000))), today);
        expectDeleted(false, today);

        settings("retentionDays", 3650);
        expectDeleted(true, today);
    }

    @Test
    void testEventsThatNeverTookPlaceCountFromTheirDateOrTheLastChange() {
        LocalDate today = clock.today();
        String id = event("CODE", "publish");
        Object[][] cases = { // starts, ends, last change, deleted
                { -91, null, -91, true }, { -90, null, -200, false }, { -200, null, -90, false }, { -100, -90, -200, false }, { 300, null, -4000, false } };
        for (Object[] row : cases) {
            jdbcTemplate.update("UPDATE club_event SET starts_at = ?, ends_at = ?, last_activity_at = ? WHERE id = ?", today.plusDays((int) row[0]).atTime(19, 0),
                    row[1] == null ? null : today.plusDays((int) row[1]).atTime(19, 0), java.sql.Timestamp.from(noon(today.plusDays((int) row[2]))), id);
            expectDeleted((boolean) row[3], id);
            id = (boolean) row[3] ? event("CODE") : id;
        }
        Assertions.assertThat(management(id).get("deletionDate").asString()).isEqualTo(today.plusDays(390).toString());
    }

    /** It may hold decisions without minutes: somebody has to end it first. */
    @Test
    void testARunningEventIsNeverDeleted() {
        String id = running("CODE");
        jdbcTemplate.update("UPDATE club_event SET starts_at = '2020-01-01 19:00:00', last_activity_at = '2020-01-01 19:00:00+00'");
        Assertions.assertThat(management(id).get("deletionDate").isNull()).isTrue();
        expectDeleted(false, id);
    }

    @Test
    void testAlsoWithoutTheModule() {
        String id = ended(91);
        admin(HttpMethod.POST, "events/" + id + "/protocol/waive", null);
        tenants.setModules(TestTenant.ID, java.util.Set.of(ClubModule.SCHEDULE));
        expectDeleted(true, id);
    }

    @Test
    void testTheVotesOfTheClubAreKeptWhenTheEventEnds() {
        member("Ute", USER);
        member("Anna", "anna@test.com");
        String id = event("CODE", "publish", "start", "end");
        for (String name : List.of("Later1", "Later2", "Later3")) {
            member(name, name + "@test.com");
        }
        Assertions.assertThat(management(id).get("votes").asInt()).isEqualTo(2);
        Assertions.assertThat(management(id).get("quorum").asInt()).isEqualTo(1);
        JsonNode attendance = admin(HttpMethod.GET, "events/" + id + "/attendees", null);
        Assertions.assertThat(attendance.get("votes").asInt()).isEqualTo(2);
        Assertions.assertThat(attendance.get("quorum").asInt()).isEqualTo(1);
    }
}
