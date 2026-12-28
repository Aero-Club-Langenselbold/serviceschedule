package de.ct.manager.schedule.event;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.event.PollDtos.VoteRequest;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.PostgresApplication;
import tools.jackson.databind.JsonNode;

/** {@link EventPollIntegrationTest} with the locks of the production, and that nothing in the database leads from a person to their anonymous vote. */
@Tag("postgres")
class EventPollPostgresTest extends EventPollIntegrationTest {

    private static final PostgreSQLContainer POSTGRES = PostgresApplication.start();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresApplication.register(registry, POSTGRES);
    }

    @Autowired
    private EventDeletionJob deletion;

    private List<String> strings(String sql, Object... parameters) {
        return jdbcTemplate.queryForList(sql, String.class, parameters);
    }

    @Test
    void testABallotHasNothingOfAPerson() {
        Assertions.assertThat(strings("SELECT column_name FROM information_schema.columns WHERE table_name = 'club_event_ballot'"))
                .containsExactlyInAnyOrder("id", "tenant_id", "poll_id", "option_id");
        Assertions.assertThat(strings("SELECT column_name FROM information_schema.columns WHERE table_name = 'club_event_poll_participation'"))
                .containsExactlyInAnyOrder("tenant_id", "poll_id", "attendee_id", "youth");
        Assertions.assertThat(strings("SELECT confrelid::regclass::text FROM pg_constraint WHERE conrelid = 'club_event_ballot'::regclass AND contype = 'f'"))
                .containsExactlyInAnyOrder("tenant", "club_event_poll", "club_event_poll_option");

        String id = running("LIST");
        List<UserDetailsImpl> accounts = joined(id, 20);
        JsonNode poll = opened(id, Map.of("question", "Wahl", "type", "ANONYMOUS", "answerType", "YES_NO"));
        String pollId = poll.get("id").asString();
        Set<String> everyId = new HashSet<>();
        Set<String> orders = new TreeSet<>();
        for (int i = 0; i < accounts.size(); i++) {
            String choice = option(poll, i < 10 ? "YES" : "NO"); // in order, which must not be found again
            polls.vote(id, pollId, new VoteRequest(List.of(choice), false), accounts.get(i));
            List<String> ids = strings("SELECT id FROM club_event_ballot");
            Assertions.assertThat(ids).hasSize(i + 1);
            Assertions.assertThat(everyId.addAll(ids)).isTrue();
            Assertions.assertThat(everyId).as("every ballot gets a new id with every vote").hasSize((i + 1) * (i + 2) / 2);
            // all of one transaction, the one of the last vote: the earlier participations share it with no ballot
            List<String> transactions = strings("SELECT DISTINCT xmin::text FROM club_event_ballot");
            Assertions.assertThat(transactions).hasSize(1);
            Assertions.assertThat(strings("SELECT attendee_id FROM club_event_poll_participation WHERE xmin::text = ?", transactions.getFirst())).hasSize(1);
        }
        orders.add(String.join("", strings("SELECT option_id FROM club_event_ballot ORDER BY ctid")));
        Assertions.assertThat(orders).as("order of writing").doesNotContain(option(poll, "YES").repeat(10) + option(poll, "NO").repeat(10));
        // nor does the poll itself change with a vote
        Assertions.assertThat(strings("SELECT DISTINCT xmin::text FROM club_event_ballot")).doesNotContainAnyElementsOf(strings("SELECT xmin::text FROM club_event_poll"));
        close(id, poll);
        Assertions.assertThat(strings("SELECT votes::text FROM club_event_poll_option ORDER BY position")).containsExactly("10", "10", "0");
    }

    @Test
    void testTheDeletionJobLeavesNoRowOfADueEvent() {
        member("Ute", USER);
        String id = running("LIST");
        user(HttpMethod.POST, "events/" + id + "/join", null);
        joined(id, 1);
        String attendee = strings("SELECT id FROM club_event_attendee WHERE name LIKE 'Voter%'").getFirst();
        for (String type : List.of("PUBLIC", "ANONYMOUS")) {
            String path = "events/" + id + "/polls";
            JsonNode created = admin(HttpMethod.POST, path, Map.of("question", "x", "type", type, "answerType", "YES_NO")).get("polls");
            JsonNode poll = created.get(created.size() - 1);
            path += "/" + poll.get("id").asString();
            admin(HttpMethod.PUT, path + "/exclusions", Map.of("attendeeIds", List.of(attendee)));
            admin(HttpMethod.POST, path + "/open", null);
            user(HttpMethod.PUT, path + "/vote", Map.of("optionIds", List.of(option(poll, "YES"))));
        }
        String motion = admin(HttpMethod.POST, "events/" + id + "/motions", Map.of("title", "Antrag", "movers", List.of(Map.of("participantId", "Ute"))))
                .get("motions").get(0).get("id").asString();
        jdbcTemplate.update("INSERT INTO club_event_motion_file (id, version, motion_id, data) VALUES ('file', 0, ?, ?)", motion, new byte[] { 1 });
        jdbcTemplate.update("UPDATE club_event_poll SET motion_id = ?", motion);
        List<String> tables = strings("SELECT table_name FROM information_schema.columns WHERE column_name = 'tenant_id' AND table_name LIKE 'club_event%'").stream()
                // the settings stay, activities have their own test
                .filter(table -> !List.of("club_event_setting", "club_event_voting_status", "club_event_type", "club_event_organizer", "club_event_registration").contains(table)).toList();
        Assertions.assertThat(tables).hasSize(11);
        Assertions.assertThat(tables).allSatisfy(table -> Assertions.assertThat(rows(table)).as(table).isPositive());
        // of publishing and of the polls, also once it was read
        Assertions.assertThat(rows("user_notification")).isEqualTo(3);
        call(HttpMethod.PUT, "notifications/read-all", createHeadersWithToken(UserRole.ROLE_USER), null);
        admin(HttpMethod.POST, "events/" + id + "/end", null);
        String kept = event("CODE");
        admin(HttpMethod.POST, "events/" + id + "/protocol/saved", null);
        jdbcTemplate.update("UPDATE club_event SET ended_at = now() - interval '92 days' WHERE id = ?", id);
        deletion.deleteDueEvents();
        Assertions.assertThat(strings("SELECT id FROM club_event")).containsExactly(kept);
        // only the one of the new event is left
        Assertions.assertThat(strings("SELECT event_id FROM user_notification")).containsExactly(kept);
        expect(HttpStatus.NO_CONTENT, HttpMethod.DELETE, "events/" + kept, UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(tables).allSatisfy(table -> Assertions.assertThat(rows(table)).as(table).isZero());
    }
}
