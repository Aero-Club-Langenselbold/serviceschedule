package de.ct.manager.schedule.event;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import tools.jackson.databind.JsonNode;

/** Who hears of published events, opened polls and forgotten events, and when it is no news any more. */
class EventNotificationIntegrationTest extends AbstractEventIntegrationTest {

    @Autowired
    private EventDeletionJob job;
    @Autowired
    private PollClosingJob closingJob;

    /** Somebody else with an account, so the administrator of the tests is not the only one. */
    @BeforeEach
    void accounts() {
        account("n-anna", "anna@test.com", false);
        account("n-ben", "Ben@test.com", false);
        account("n-new", "new@test.com", true);
    }

    @AfterEach
    void removeAccounts() {
        for (String sql : List.of("DELETE FROM user_notification", "DELETE FROM tenant_membership_permission", "DELETE FROM tenant_membership WHERE id LIKE 'n-%'",
                "DELETE FROM auth_user WHERE id LIKE 'n-%'")) {
            jdbcTemplate.update(sql);
        }
    }

    private void account(String id, String email, boolean pending) {
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", id, email);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id, pending) VALUES (?, 0, ?, ?, ?)", id, TestTenant.ID, id, pending);
    }

    private List<String> recipients(String type) {
        return jdbcTemplate.queryForList("SELECT user_id FROM user_notification WHERE type = ? ORDER BY user_id", String.class, type);
    }

    private List<String> types() {
        return jdbcTemplate.queryForList("SELECT DISTINCT type FROM user_notification ORDER BY type", String.class);
    }

    private JsonNode poll(String event, Object... changes) {
        Map<String, Object> poll = new HashMap<>(Map.of("question", "Entlastung?", "type", "ANONYMOUS", "answerType", "YES_NO"));
        for (int i = 0; i < changes.length; i += 2) {
            poll.put((String) changes[i], changes[i + 1]);
        }
        JsonNode polls = admin(HttpMethod.POST, "events/" + event + "/polls", poll).get("polls");
        return polls.get(polls.size() - 1);
    }

    private String open(String event, JsonNode poll) {
        String path = "events/" + event + "/polls/" + poll.get("id").asString();
        admin(HttpMethod.POST, path + "/open", null);
        return path;
    }

    @Test
    void testPublishingTellsEverybodyWhoSignedInBefore() {
        String id = event("CODE");
        Assertions.assertThat(types()).isEmpty();
        admin(HttpMethod.POST, "events/" + id + "/publish", null);
        // neither who published it nor who never signed in
        Assertions.assertThat(recipients("EVENT_PUBLISHED")).containsExactly("1234", "n-anna", "n-ben");

        JsonNode item = user(HttpMethod.GET, "notifications", null).get("items").get(0);
        Assertions.assertThat(item.get("type").asString()).isEqualTo("EVENT_PUBLISHED");
        Assertions.assertThat(item.at("/event/id").asString()).isEqualTo(id);
        Assertions.assertThat(item.at("/event/name").asString()).isEqualTo("Versammlung");
        Assertions.assertThat(item.at("/event/startsAt").asString()).startsWith(clock.today() + "T19:00");
        Assertions.assertThat(item.at("/event/question").isNull()).isTrue();
        // no more than other members may see
        Assertions.assertThat(item.get("event").size()).isEqualTo(4);

        call(HttpMethod.PUT, "notifications/" + item.get("id").asString() + "/read", createHeadersWithToken(UserRole.ROLE_USER), null);
        admin(HttpMethod.POST, "events/" + id + "/start", null);
        admin(HttpMethod.POST, "events/" + id + "/end", null);
        Assertions.assertThat(recipients("EVENT_PUBLISHED")).containsExactly("1234");
        expect(HttpStatus.NO_CONTENT, HttpMethod.DELETE, "events/" + id, UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(types()).isEmpty();
    }

    @Test
    void testAPollOnlyTellsWhoCanVoteInTheApplication() {
        member("Ute", USER);
        member("Anna", "Anna@Test.com"); // written differently in the member list
        member("Ben", "ben@test.com");
        member("Carl", "carl@test.com"); // without account
        member("Dora", "dora@test.com");
        account("n-dora", "dora@test.com", false);
        member("Emil", "emil@test.com", LocalDate.of(1980, 1, 1), clock.today()); // waiting period
        account("n-emil", "emil@test.com", false);
        settings("waitingMonths", 3);
        String id = running("LIST");
        for (String email : List.of(USER, "anna@test.com", "carl@test.com", "dora@test.com", "emil@test.com")) {
            attendance.joinFromList(id, EventPollIntegrationTest.account(email));
        }
        admin(HttpMethod.POST, "events/" + id + "/attendees", Map.of("participantId", "Ben")); // votes in the room
        attendance.leave(id, EventPollIntegrationTest.account("dora@test.com"));

        JsonNode draft = poll(id);
        Assertions.assertThat(recipients("EVENT_POLL_OPENED")).isEmpty();
        String path = open(id, draft);
        Assertions.assertThat(recipients("EVENT_POLL_OPENED")).containsExactly("1234", "n-anna");
        JsonNode items = user(HttpMethod.GET, "notifications", null).get("items");
        JsonNode item = items.get(0).get("type").asString().equals("EVENT_POLL_OPENED") ? items.get(0) : items.get(1);
        Assertions.assertThat(item.at("/event/id").asString()).isEqualTo(id);
        Assertions.assertThat(item.at("/event/question").asString()).isEqualTo("Entlastung?");

        // voting leaves no trace there
        List<Map<String, Object>> before = jdbcTemplate.queryForList("SELECT * FROM user_notification ORDER BY id");
        user(HttpMethod.PUT, path + "/vote", Map.of("optionIds", List.of(draft.get("options").get(0).get("id").asString())));
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT * FROM user_notification ORDER BY id")).isEqualTo(before);

        // only the closed one goes
        JsonNode second = poll(id);
        for (JsonNode attendee : admin(HttpMethod.GET, "events/" + id + "/attendees", null).get("attendees")) {
            if (attendee.get("name").asString().startsWith("Anna")) {
                admin(HttpMethod.PUT, "events/" + id + "/polls/" + second.get("id").asString() + "/exclusions", Map.of("attendeeIds", List.of(attendee.get("id").asString())));
            }
        }
        open(id, second);
        Assertions.assertThat(recipients("EVENT_POLL_OPENED")).containsExactly("1234", "1234", "n-anna");
        admin(HttpMethod.POST, path + "/close", null);
        Assertions.assertThat(recipients("EVENT_POLL_OPENED")).containsExactly("1234");
    }

    @Test
    void testTheTimeLimitRemovesTheNotificationsToo() {
        member("Ute", USER);
        String id = running("LIST");
        user(HttpMethod.POST, "events/" + id + "/join", null);
        open(id, poll(id, "durationSeconds", 60));
        Assertions.assertThat(recipients("EVENT_POLL_OPENED")).containsExactly("1234");
        jdbcTemplate.update("UPDATE club_event_poll SET closes_at = ?", Timestamp.from(Instant.now().minusSeconds(1)));
        closingJob.closeDuePolls();
        Assertions.assertThat(recipients("EVENT_POLL_OPENED")).isEmpty();
    }

    @Test
    void testTheRepresentativeOfTheYouthHearsOfItWithoutAVoteOfTheirOwn() {
        member("Ute", USER, LocalDate.of(1980, 1, 1), clock.today());
        settings("waitingMonths", 3, "youthAge", 18);
        member("Kim", "kim@test.com", clock.today().minusYears(15), LocalDate.of(2000, 1, 1));
        String id = running("LIST");
        user(HttpMethod.POST, "events/" + id + "/join", null);
        open(id, poll(id));
        Assertions.assertThat(recipients("EVENT_POLL_OPENED")).isEmpty();
        admin(HttpMethod.POST, "events/" + id + "/end", null);

        String second = running("LIST");
        user(HttpMethod.POST, "events/" + second + "/join", null);
        admin(HttpMethod.PUT, "events/" + second + "/youth-representative", Map.of("participantId", "Ute"));
        open(second, poll(second));
        Assertions.assertThat(recipients("EVENT_POLL_OPENED")).containsExactly("1234");
    }

    // --- reminders of the event administrators

    private void ended(String id, int daysAgo) {
        jdbcTemplate.update("UPDATE club_event SET ended_at = ? WHERE id = ?", Timestamp.from(clock.today().minusDays(daysAgo).atTime(12, 0).atZone(clock.zone()).toInstant()), id);
    }

    /** The administrators and holders of the right reminded tonight. */
    private List<String> remindedTonight() {
        jdbcTemplate.update("DELETE FROM user_notification");
        job.deleteDueEvents();
        List<String> reminders = new ArrayList<>();
        jdbcTemplate.query("SELECT type, user_id FROM user_notification ORDER BY user_id", row -> {
            reminders.add(row.getString(1) + " " + row.getString(2));
        });
        return reminders;
    }

    private void daysLater(int days) {
        jdbcTemplate.update("UPDATE club_event SET reminded_on = ?", clock.today().minusDays(days));
    }

    @Test
    void testTheDeletionIsAnnouncedTwoWeeksBefore() {
        jdbcTemplate.update("INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('n-anna', 'PERMISSION_EVENT_MANAGE')");
        String id = event("CODE", "publish", "start", "end");
        admin(HttpMethod.POST, "events/" + id + "/protocol/saved", null);
        ended(id, 75);
        Assertions.assertThat(remindedTonight()).isEmpty();
        ended(id, 76);
        Assertions.assertThat(remindedTonight()).containsExactly("EVENT_DELETION_DUE 5678", "EVENT_DELETION_DUE n-anna");
        Assertions.assertThat(admin(HttpMethod.GET, "notifications", null).at("/items/0/event/id").asString()).isEqualTo(id);
        // once, and not again the night before
        Assertions.assertThat(remindedTonight()).isEmpty();
        daysLater(13);
        ended(id, 89);
        Assertions.assertThat(remindedTonight()).isEmpty();

        settings("retentionDays", null);
        daysLater(100);
        Assertions.assertThat(remindedTonight()).isEmpty();
    }

    @Test
    void testMissingMinutesAreRemindedOfUntilSomebodyTakesCare() {
        String id = event("CODE", "publish", "start", "end");
        ended(id, 4000);
        Assertions.assertThat(remindedTonight()).containsExactly("EVENT_PROTOCOL_MISSING 5678");
        Assertions.assertThat(remindedTonight()).isEmpty();
        daysLater(14);
        // the former one is replaced, also when it was read
        jdbcTemplate.update("INSERT INTO user_notification (id, version, tenant_id, user_id, type, event_id, created_at, read_at) VALUES ('old', 0, ?, '5678', 'EVENT_PROTOCOL_MISSING', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                TestTenant.ID, id);
        job.deleteDueEvents();
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM user_notification", String.class)).hasSize(1).doesNotContain("old");

        ended(id, 80);
        admin(HttpMethod.POST, "events/" + id + "/protocol/waive", null);
        Assertions.assertThat(types()).isEmpty();
        // now it really goes
        Assertions.assertThat(remindedTonight()).containsExactly("EVENT_DELETION_DUE 5678");
        // downloading the minutes later is no reason to say so again
        admin(HttpMethod.POST, "events/" + id + "/protocol/waive", null);
        Assertions.assertThat(remindedTonight()).isEmpty();
    }

    @Test
    void testAForgottenEventIsRemindedOfWhateverTheClubChoseForTheDeletion() {
        settings("retentionDays", null);
        String id = running("CODE");
        Assertions.assertThat(remindedTonight()).isEmpty();
        Instant yesterday = clock.today().minusDays(1).atTime(12, 0).atZone(clock.zone()).toInstant();
        jdbcTemplate.update("UPDATE club_event SET starts_at = ?", clock.today().minusDays(1).atTime(19, 0));
        // somebody joined today
        Assertions.assertThat(remindedTonight()).isEmpty();
        jdbcTemplate.update("UPDATE club_event SET last_activity_at = ?", Timestamp.from(yesterday));
        Assertions.assertThat(remindedTonight()).containsExactly("EVENT_NOT_ENDED 5678");
        admin(HttpMethod.POST, "events/" + id + "/end", null);
        Assertions.assertThat(types()).isEmpty();
    }

    @Test
    void testPlannedEventsAreOnlyAnnouncedAfterTheirDate() {
        settings("retentionDays", 7);
        String id = event("CODE", "publish");
        Timestamp longAgo = Timestamp.from(clock.today().minusDays(50).atTime(12, 0).atZone(clock.zone()).toInstant());
        jdbcTemplate.update("UPDATE club_event SET last_activity_at = ?", longAgo);
        Assertions.assertThat(remindedTonight()).isEmpty();
        jdbcTemplate.update("UPDATE club_event SET starts_at = ?", clock.today().minusDays(1).atTime(19, 0));
        Assertions.assertThat(remindedTonight()).containsExactly("EVENT_DELETION_DUE 5678");

        // postponed: no news any more, and the next time from the beginning
        JsonNode event = admin(HttpMethod.GET, "events/" + id, null);
        admin(HttpMethod.PUT, "events/" + id, Map.of("version", event.at("/management/version").asInt(), "name", "Versammlung", "startsAt", clock.today().plusDays(30) + "T19:00"));
        Assertions.assertThat(types()).isEmpty();
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT id FROM club_event WHERE reminded_on IS NULL", String.class)).containsExactly(id);
    }

    @Test
    void testNobodyIsRemindedWithoutTheModule() {
        ended(event("CODE", "publish", "start", "end"), 4000);
        tenants.setModules(TestTenant.ID, Set.of(ClubModule.SCHEDULE));
        Assertions.assertThat(remindedTonight()).isEmpty();
    }
}
