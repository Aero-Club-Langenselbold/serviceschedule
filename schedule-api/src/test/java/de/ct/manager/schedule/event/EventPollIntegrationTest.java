package de.ct.manager.schedule.event;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.PollDtos.VoteRequest;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.ClubExport;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import tools.jackson.databind.JsonNode;

/** Polls: drafts, voting by name and anonymously, time limit, votes outside of the application, the youth, § 34 BGB. */
@Timeout(180)
class EventPollIntegrationTest extends AbstractEventIntegrationTest {

    @Autowired
    protected PollService polls;
    @Autowired
    private ClubExport export;

    // --- helpers

    private static Map<String, Object> poll(String type, Object... changes) {
        Map<String, Object> poll = new HashMap<>(Map.of("question", "Entlastung?", "type", type, "answerType", "YES_NO"));
        for (int i = 0; i < changes.length; i += 2) {
            poll.put((String) changes[i], changes[i + 1]);
        }
        return poll;
    }

    private static Object[] custom(int maxChoices, String... answers) {
        return new Object[] { "answerType", "CUSTOM", "answers", List.of(answers), "abstention", true, "maxChoices", maxChoices };
    }

    private static JsonNode last(JsonNode list) {
        return list.get("polls").get(list.get("polls").size() - 1);
    }

    private JsonNode draft(String event, Map<String, Object> poll) {
        return last(admin(HttpMethod.POST, "events/" + event + "/polls", poll));
    }

    private static String path(String event, JsonNode poll) {
        return "events/" + event + "/polls/" + poll.get("id").asString();
    }

    protected JsonNode opened(String event, Map<String, Object> poll) {
        JsonNode draft = draft(event, poll);
        return last(admin(HttpMethod.POST, path(event, draft) + "/open", null));
    }

    /** The answer by its kind or label. */
    protected static String option(JsonNode poll, String name) {
        for (JsonNode option : poll.get("options")) {
            if (name.equals(option.get("kind").asString()) || name.equals(option.get("label").asString(null))) {
                return option.get("id").asString();
            }
        }
        throw new AssertionError("No answer " + name);
    }

    private static Map<String, Object> vote(JsonNode poll, boolean youth, String... names) {
        return Map.of("youth", youth, "optionIds", List.of(names).stream().map(name -> option(poll, name)).toList());
    }

    private static Map<String, Object> external(JsonNode poll, int ballots, int... votes) {
        List<Map<String, Object>> counts = new ArrayList<>();
        for (int i = 0; i < votes.length; i++) {
            counts.add(Map.of("optionId", poll.get("options").get(i).get("id").asString(), "votes", votes[i]));
        }
        return Map.of("ballots", ballots, "counts", counts);
    }

    private static List<Integer> votes(JsonNode poll) {
        List<Integer> votes = new ArrayList<>();
        poll.get("result").get("options").forEach(option -> votes.add(option.get("votes").asInt()));
        return votes;
    }

    protected JsonNode close(String event, JsonNode poll) {
        return last(admin(HttpMethod.POST, path(event, poll) + "/close", null));
    }

    private String enter(String event, String participant) {
        for (JsonNode attendee : admin(HttpMethod.POST, "events/" + event + "/attendees", Map.of("participantId", participant)).get("attendees")) {
            if (attendee.get("name").asString().startsWith(participant)) {
                return attendee.get("id").asString();
            }
        }
        throw new AssertionError(participant);
    }

    private void join(String event) {
        user(HttpMethod.POST, "events/" + event + "/join", null);
    }

    protected static UserDetailsImpl account(String email) {
        return new UserDetailsImpl(email, email, "", List.of());
    }

    /** Members with their own device, who only exist in the member list. */
    protected List<UserDetailsImpl> joined(String event, int number) {
        List<UserDetailsImpl> accounts = new ArrayList<>();
        for (int i = 0; i < number; i++) {
            String name = String.format("Voter%03d", i);
            member(name, name + "@test.com");
            accounts.add(account(name + "@test.com"));
            attendance.joinFromList(event, accounts.getLast());
        }
        return accounts;
    }

    protected static <T> List<Future<T>> atOnce(List<Callable<T>> calls) throws InterruptedException {
        try (var executor = Executors.newFixedThreadPool(8)) {
            return executor.invokeAll(calls.stream().map(call -> (Callable<T>) () -> {
                try (var club = TenantContext.enter(TestTenant.ID)) {
                    return call.call();
                }
            }).toList());
        }
    }

    protected int rows(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    // --- drafts

    @Test
    void testDraftsAreOnlyForAdministrators() {
        member("Ute", USER);
        String id = event("LIST", "publish");
        String path = "events/" + id + "/polls";
        // prepared before the event starts
        JsonNode first = draft(id, poll("PUBLIC"));
        Assertions.assertThat(first.get("options")).hasSize(3);
        JsonNode second = draft(id, poll("ANONYMOUS", custom(2, " Anna ", "Ben", "Carl")));
        Assertions.assertThat(second.get("options").get(0).get("label").asString()).isEqualTo("Anna");
        Assertions.assertThat(second.get("options")).hasSize(4);
        expect(HttpStatus.CONFLICT, HttpMethod.POST, path(id, first) + "/open", UserRole.ROLE_ADMIN, null);

        for (Map<String, Object> invalid : List.of(poll("PUBLIC", "question", " "), poll("PUBLIC", "durationSeconds", 29), poll("PUBLIC", "durationSeconds", 86401),
                poll("PUBLIC", custom(1, "Anna")), poll("PUBLIC", custom(1, "Anna", "anna ")), poll("PUBLIC", custom(3, "Anna", "Ben")), poll("PUBLIC", custom(1, "Anna", " ")))) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, path, UserRole.ROLE_ADMIN, invalid);
        }

        int version = first.get("management").get("version").asInt();
        JsonNode changed = admin(HttpMethod.PUT, path(id, first), poll("ANONYMOUS", "version", version, "question", "Neu?")).get("polls").get(0);
        Assertions.assertThat(changed.get("question").asString()).isEqualTo("Neu?");
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path(id, first), UserRole.ROLE_ADMIN, poll("PUBLIC", "version", version));
        // only another answer is a change too
        int versionOfSecond = second.get("management").get("version").asInt();
        admin(HttpMethod.PUT, path(id, second), poll("ANONYMOUS", "version", versionOfSecond, "answerType", "CUSTOM", "answers", List.of("Anna", "Ben", "Dora"), "abstention", true, "maxChoices", 2));
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path(id, second), UserRole.ROLE_ADMIN, poll("PUBLIC", "version", versionOfSecond));

        String a = first.get("id").asString();
        String b = second.get("id").asString();
        Assertions.assertThat(admin(HttpMethod.PUT, path + "/order", Map.of("pollIds", List.of(b, a))).get("polls").get(0).get("id").asString()).isEqualTo(b);
        expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path + "/order", UserRole.ROLE_ADMIN, Map.of("pollIds", List.of(b)));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path + "/order", UserRole.ROLE_ADMIN, Map.of("pollIds", List.of(b, b)));

        // participants only, and never the drafts
        expect(HttpStatus.FORBIDDEN, HttpMethod.GET, path, UserRole.ROLE_USER, null);
        admin(HttpMethod.POST, "events/" + id + "/start", null);
        join(id);
        Assertions.assertThat(user(HttpMethod.GET, path, null).get("polls")).isEmpty();
        expect(HttpStatus.NOT_FOUND, HttpMethod.PUT, path + "/" + a + "/vote", UserRole.ROLE_USER, vote(changed, false, "YES"));
        expect(HttpStatus.NOT_FOUND, HttpMethod.GET, path + "/" + a + "/votes", UserRole.ROLE_USER, null);
        for (String action : List.of("open", "close")) {
            expect(HttpStatus.FORBIDDEN, HttpMethod.POST, path + "/" + a + "/" + action, UserRole.ROLE_USER, null);
        }
        Assertions.assertThat(admin(HttpMethod.DELETE, path + "/" + a, null).get("polls")).hasSize(1);
        expect(HttpStatus.NOT_FOUND, HttpMethod.DELETE, path + "/" + a, UserRole.ROLE_ADMIN, null);
        // a poll below another event
        expect(HttpStatus.NOT_FOUND, HttpMethod.DELETE, "events/" + running("LIST") + "/polls/" + b, UserRole.ROLE_ADMIN, null);
    }

    // --- voting

    @Test
    void testAPublicPoll() {
        member("Ute", USER);
        member("Olaf", ADMIN);
        String id = running("LIST");
        join(id);
        admin(HttpMethod.POST, "events/" + id + "/join", null);
        joined(id, 2);
        JsonNode poll = opened(id, poll("PUBLIC"));
        Assertions.assertThat(poll.get("management").get("quorumVotes").asInt()).isEqualTo(4);
        Assertions.assertThat(poll.get("management").get("quorumNeeded").asInt()).isEqualTo(2);

        JsonNode mine = last(user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, false, "NO")));
        Assertions.assertThat(mine.get("own").get("optionIds").get(0).asString()).isEqualTo(option(poll, "NO"));
        Assertions.assertThat(mine.get("management").isNull()).isTrue();
        Assertions.assertThat(mine.get("youth").isNull()).isTrue();
        // changed as often as one likes
        user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, false, "YES"));
        polls.vote(id, poll.get("id").asString(), new VoteRequest(List.of(option(poll, "ABSTAIN")), false), account("Voter000@test.com"));
        for (Map<String, Object> invalid : List.of(vote(poll, false), vote(poll, false, "YES", "NO"), Map.<String, Object>of("optionIds", List.of("unknown")))) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path(id, poll) + "/vote", UserRole.ROLE_USER, invalid);
        }
        // nobody sees how it is going, only how many voted
        JsonNode open = last(admin(HttpMethod.GET, "events/" + id + "/polls", null));
        Assertions.assertThat(open.get("result").isNull()).isTrue();
        Assertions.assertThat(open.get("management").get("voted").asInt()).isEqualTo(2);
        Assertions.assertThat(open.get("management").get("entitled").asInt()).isEqualTo(4);
        expect(HttpStatus.CONFLICT, HttpMethod.GET, path(id, poll) + "/votes", UserRole.ROLE_ADMIN, null);
        expect(HttpStatus.CONFLICT, HttpMethod.DELETE, path(id, poll), UserRole.ROLE_ADMIN, null);

        JsonNode closed = close(id, poll);
        JsonNode result = closed.get("result");
        Assertions.assertThat(votes(closed)).containsExactly(1, 0, 1);
        Assertions.assertThat(result.get("ballots").asInt()).isEqualTo(2);
        Assertions.assertThat(result.get("entitled").asInt()).isEqualTo(4);
        Assertions.assertThat(result.get("percentBase").asInt()).as("without abstentions").isEqualTo(1);
        Assertions.assertThat(result.get("externalBallots").isNull()).isTrue();
        Assertions.assertThat(closed.get("closeReason").asString()).isEqualTo("MANUAL");
        JsonNode names = user(HttpMethod.GET, path(id, poll) + "/votes", null);
        Assertions.assertThat(names).hasSize(2);
        Assertions.assertThat(names.get(0).get("name").asString()).isEqualTo("Ute, Eva");
        Assertions.assertThat(names.get(0).get("optionIds").get(0).asString()).isEqualTo(option(poll, "YES"));

        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path(id, poll) + "/vote", UserRole.ROLE_USER, vote(poll, false, "NO"));
        for (String action : List.of("open", "close")) {
            expect(HttpStatus.CONFLICT, HttpMethod.POST, path(id, poll) + "/" + action, UserRole.ROLE_ADMIN, null);
        }
        // who left still sees the results, who never came does not
        user(HttpMethod.POST, "events/" + id + "/leave", null);
        Assertions.assertThat(last(user(HttpMethod.GET, "events/" + id + "/polls", null)).get("result").isNull()).isFalse();
    }

    @Test
    void testAnAnonymousPollWithSeveralChoices() {
        String id = running("LIST");
        member("Ute", USER);
        join(id);
        List<UserDetailsImpl> others = joined(id, 3);
        JsonNode poll = opened(id, poll("ANONYMOUS", custom(2, "Anna", "Ben", "Carl")));
        for (Map<String, Object> invalid : List.of(vote(poll, false, "Anna", "Ben", "Carl"), vote(poll, false, "Anna", "ABSTAIN"), vote(poll, false, "Anna", "Anna"))) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path(id, poll) + "/vote", UserRole.ROLE_USER, invalid);
        }
        JsonNode mine = last(user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, false, "Anna", "Ben")));
        Assertions.assertThat(mine.get("own").get("voted").asBoolean()).isTrue();
        Assertions.assertThat(mine.get("own").get("optionIds")).as("not even told to oneself").isEmpty();
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path(id, poll) + "/vote", UserRole.ROLE_USER, vote(poll, false, "Carl"));
        polls.vote(id, poll.get("id").asString(), new VoteRequest(List.of(option(poll, "Ben")), false), others.get(0));
        polls.vote(id, poll.get("id").asString(), new VoteRequest(List.of(option(poll, "ABSTAIN")), false), others.get(1));

        JsonNode closed = close(id, poll);
        Assertions.assertThat(votes(closed)).containsExactly(1, 2, 0, 1);
        Assertions.assertThat(closed.get("result").get("ballots").asInt()).isEqualTo(3);
        Assertions.assertThat(closed.get("result").get("percentBase").asInt()).isEqualTo(2);
        Assertions.assertThat(closed.get("result").get("entitled").asInt()).isEqualTo(4);
        expect(HttpStatus.CONFLICT, HttpMethod.GET, path(id, poll) + "/votes", UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(new VoteRequest(List.of("secret"), false).toString()).doesNotContain("secret");
    }

    @Test
    void testWhoHasNoVote() {
        member("Ute", USER);
        String id = running("LIST");
        JsonNode early = opened(id, poll("PUBLIC"));
        expect(HttpStatus.FORBIDDEN, HttpMethod.PUT, path(id, early) + "/vote", UserRole.ROLE_USER, vote(early, false, "YES"));
        // whoever joins while the poll is open votes
        join(id);
        expect(HttpStatus.FORBIDDEN, HttpMethod.PUT, path(id, early) + "/vote", UserRole.ROLE_USER, vote(early, true, "YES"));
        user(HttpMethod.POST, "events/" + id + "/leave", null);
        Assertions.assertThat(last(user(HttpMethod.GET, "events/" + id + "/polls", null)).get("own").get("blocked").asString()).isEqualTo("LEFT");
        expect(HttpStatus.FORBIDDEN, HttpMethod.PUT, path(id, early) + "/vote", UserRole.ROLE_USER, vote(early, false, "YES"));
        join(id);
        // nobody votes for somebody else
        HttpHeaders impersonating = new HttpHeaders();
        impersonating.setBearerAuth(jwtUtils.generateImpersonationToken(account(USER), ADMIN, LoginMethod.LOCAL));
        Assertions.assertThat(call(HttpMethod.PUT, path(id, early) + "/vote", impersonating, vote(early, false, "YES")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(rows("club_event_public_vote")).isZero();
        close(id, early);

        // § 34 BGB, only before the poll is opened
        String attendee = admin(HttpMethod.GET, "events/" + id + "/attendees", null).get("attendees").get(0).get("id").asString();
        JsonNode biased = draft(id, poll("PUBLIC"));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path(id, biased) + "/exclusions", UserRole.ROLE_ADMIN, Map.of("attendeeIds", List.of("unknown")));
        JsonNode excluded = last(admin(HttpMethod.PUT, path(id, biased) + "/exclusions", Map.of("attendeeIds", List.of(attendee))));
        Assertions.assertThat(excluded.get("management").get("exclusions")).hasSize(1);
        admin(HttpMethod.POST, path(id, biased) + "/open", null);
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path(id, biased) + "/exclusions", UserRole.ROLE_ADMIN, Map.of("attendeeIds", List.of()));
        Assertions.assertThat(last(user(HttpMethod.GET, "events/" + id + "/polls", null)).get("own").get("blocked").asString()).isEqualTo("EXCLUDED");
        expect(HttpStatus.FORBIDDEN, HttpMethod.PUT, path(id, biased) + "/vote", UserRole.ROLE_USER, vote(biased, false, "YES"));
        JsonNode result = close(id, biased).get("result");
        Assertions.assertThat(result.get("entitled").asInt()).isZero();
        Assertions.assertThat(result.get("percentBase").asInt()).isZero();
    }

    // --- time

    @Test
    void testTheTimeLimit() {
        member("Ute", USER);
        String id = running("LIST");
        join(id);
        JsonNode endless = opened(id, poll("PUBLIC"));
        expect(HttpStatus.CONFLICT, HttpMethod.POST, path(id, endless) + "/extend", UserRole.ROLE_ADMIN, Map.of("seconds", 60));
        close(id, endless);

        JsonNode poll = opened(id, poll("PUBLIC", "durationSeconds", 60));
        JsonNode extended = last(admin(HttpMethod.POST, path(id, poll) + "/extend", Map.of("seconds", 120)));
        Assertions.assertThat(Instant.parse(extended.get("closesAt").asString())).isEqualTo(Instant.parse(poll.get("openedAt").asString()).plusSeconds(180));
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, path(id, poll) + "/extend", UserRole.ROLE_ADMIN, Map.of("seconds", 86400));
        user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, false, "YES"));
        Assertions.assertThat(polls.due()).isEmpty();

        // the time is up, but the job has not been there yet
        jdbcTemplate.update("UPDATE club_event_poll SET closes_at = opened_at WHERE id = ?", poll.get("id").asString());
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path(id, poll) + "/vote", UserRole.ROLE_USER, vote(poll, false, "NO"));
        expect(HttpStatus.CONFLICT, HttpMethod.POST, path(id, poll) + "/extend", UserRole.ROLE_ADMIN, Map.of("seconds", 60));
        new PollClosingJob(polls, tenants).closeDuePolls();
        JsonNode closed = last(user(HttpMethod.GET, "events/" + id + "/polls", null));
        Assertions.assertThat(closed.get("closeReason").asString()).isEqualTo("TIME_LIMIT");
        Assertions.assertThat(closed.get("closedAt")).isEqualTo(closed.get("openedAt"));
        Assertions.assertThat(votes(closed)).containsExactly(1, 0, 0);
    }

    // --- outside of the application

    @Test
    void testVotesOutsideOfTheApplication() {
        member("Ute", USER);
        String id = running("LIST");
        join(id);
        for (String name : List.of("Max", "Mia", "Moritz")) {
            member(name, name + "@test.com");
            enter(id, name);
        }
        JsonNode poll = opened(id, poll("PUBLIC"));
        user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, false, "YES"));
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path(id, poll) + "/external-votes", UserRole.ROLE_ADMIN, external(poll, 1, 1, 0, 0));
        JsonNode closed = close(id, poll);
        Assertions.assertThat(closed.get("result").isNull()).as("first the votes by hand").isTrue();
        Assertions.assertThat(closed.get("management").get("external").asInt()).isEqualTo(3);
        Assertions.assertThat(closed.get("management").get("voted").isNull()).isTrue();
        expect(HttpStatus.CONFLICT, HttpMethod.GET, path(id, poll) + "/votes", UserRole.ROLE_ADMIN, null);
        // neither does the event end before
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/end", UserRole.ROLE_ADMIN, null);

        String path = path(id, poll) + "/external-votes";
        for (Map<String, Object> impossible : List.of(external(poll, 4, 4, 0, 0), external(poll, 2, 1, 0, 0), external(poll, 2, 2, 1, 0), external(poll, 1, 1, 0),
                external(poll, 1, 2, -1, 0))) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, impossible);
        }
        JsonNode result = last(admin(HttpMethod.PUT, path, external(poll, 3, 0, 2, 1)));
        Assertions.assertThat(votes(result)).containsExactly(1, 2, 1);
        Assertions.assertThat(result.get("result").get("ballots").asInt()).isEqualTo(4);
        Assertions.assertThat(result.get("result").get("externalBallots").asInt()).isEqualTo(3);
        Assertions.assertThat(result.get("result").get("options").get(1).get("externalVotes").asInt()).isEqualTo(2);
        Assertions.assertThat(result.get("result").get("correctedAt").isNull()).isTrue();
        // corrected until the end, which stays visible
        JsonNode corrected = last(admin(HttpMethod.PUT, path, external(poll, 2, 1, 1, 0)));
        Assertions.assertThat(votes(corrected)).containsExactly(2, 1, 0);
        Assertions.assertThat(corrected.get("result").get("correctedAt").isNull()).isFalse();
        Assertions.assertThat(corrected.get("result").get("establishedAt")).isEqualTo(result.get("result").get("establishedAt"));

        // several choices: no more than the ballots allow; an anonymous poll does not tell the sum of the few ballots
        JsonNode several = opened(id, poll("ANONYMOUS", custom(2, "Anna", "Ben", "Carl")));
        close(id, several);
        for (Map<String, Object> impossible : List.of(external(several, 2, 2, 2, 1, 0), external(several, 2, 1, 0, 0, 0), external(several, 2, 2, 0, 0, 1))) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, path(id, several) + "/external-votes", UserRole.ROLE_ADMIN, impossible);
        }
        JsonNode anonymous = last(admin(HttpMethod.PUT, path(id, several) + "/external-votes", external(several, 3, 2, 1, 0, 1)));
        Assertions.assertThat(votes(anonymous)).containsExactly(2, 1, 0, 1);
        Assertions.assertThat(anonymous.get("result").get("externalBallots").isNull()).isTrue();
        Assertions.assertThat(anonymous.get("result").get("options").get(0).get("externalVotes").isNull()).isTrue();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_poll_option WHERE external_votes IS NOT NULL", Integer.class)).isEqualTo(3);

        admin(HttpMethod.POST, "events/" + id + "/end", null);
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, external(poll, 2, 1, 1, 0));
    }

    @Test
    void testNobodyVotesTwiceByChangingTheWay() {
        member("Ute", USER);
        String id = running("LIST");
        String attendee = enter(id, "Ute");
        JsonNode first = opened(id, poll("PUBLIC"));
        // with their own device after all, but they may have raised their hand already
        join(id);
        Assertions.assertThat(last(user(HttpMethod.GET, "events/" + id + "/polls", null)).get("own").get("blocked").asString()).isEqualTo("OUTSIDE");
        expect(HttpStatus.FORBIDDEN, HttpMethod.PUT, path(id, first) + "/vote", UserRole.ROLE_USER, vote(first, false, "YES"));
        Assertions.assertThat(close(id, first).get("management").get("external").asInt()).isEqualTo(1);
        admin(HttpMethod.PUT, path(id, first) + "/external-votes", external(first, 0, 0, 0, 0));

        // from the next poll on in the application; entered by hand after voting there is no second vote
        JsonNode second = opened(id, poll("ANONYMOUS"));
        user(HttpMethod.PUT, path(id, second) + "/vote", vote(second, false, "YES"));
        admin(HttpMethod.PUT, "events/" + id + "/attendees/" + attendee + "/left", Map.of("left", true));
        enter(id, "Ute");
        JsonNode closed = close(id, second);
        Assertions.assertThat(closed.get("management").get("external").asInt()).isZero();
        Assertions.assertThat(closed.get("result").get("entitled").asInt()).isEqualTo(1);
        Assertions.assertThat(votes(closed)).containsExactly(1, 0, 0);

        // entered before voting: by hand only
        join(id);
        JsonNode third = opened(id, poll("PUBLIC"));
        admin(HttpMethod.PUT, "events/" + id + "/attendees/" + attendee + "/left", Map.of("left", true));
        enter(id, "Ute");
        expect(HttpStatus.FORBIDDEN, HttpMethod.PUT, path(id, third) + "/vote", UserRole.ROLE_USER, vote(third, false, "YES"));
        Assertions.assertThat(close(id, third).get("management").get("external").asInt()).isEqualTo(1);
    }

    /** Several exports during a poll would tell who chose what. */
    @Test
    void testTheExportOfTheClubTellsNothingBeforeTheResult() throws Exception {
        member("Ute", USER);
        member("Max", "max@test.com");
        String id = running("LIST");
        join(id);
        enter(id, "Max");
        JsonNode poll = opened(id, poll("PUBLIC"));
        user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, false, "YES"));
        Assertions.assertThat(exported("club_event_public_vote")).isEmpty();
        close(id, poll);
        Assertions.assertThat(exported("club_event_public_vote")).as("before the votes by hand").isEmpty();
        admin(HttpMethod.PUT, path(id, poll) + "/external-votes", external(poll, 0, 0, 0, 0));
        Assertions.assertThat(exported("club_event_public_vote")).hasSize(1);
        Assertions.assertThat(exported("club_event_ballot")).isNull();
        Assertions.assertThat(exported("club_event_poll_participation")).isNull();
    }

    private JsonNode exported(String table) throws Exception {
        Path file = export.write();
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry entry = zip.getEntry("data/" + table + ".json");
            return entry == null ? null : objectMapper.readTree(zip.getInputStream(entry).readAllBytes());
        } finally {
            export.delete(file);
        }
    }

    // --- the youth

    @Test
    void testTheYouthHasOneVote() {
        settings("youthAge", 18);
        member("Ute", USER); // a grown-up with a vote of their own
        member("Olaf", ADMIN);
        member("Jung", "jung@test.com", clock.today().minusYears(12), null);
        String id = running("LIST");
        String representative = "events/" + id + "/youth-representative";
        admin(HttpMethod.PUT, representative, Map.of("participantId", "Ute"));
        join(id);
        admin(HttpMethod.POST, "events/" + id + "/join", null);
        attendance.joinFromList(id, account("jung@test.com"));

        for (String type : List.of("PUBLIC", "ANONYMOUS")) {
            admin(HttpMethod.PUT, representative, Map.of("participantId", "Ute"));
            JsonNode poll = opened(id, poll(type));
            // the two votes may differ
            user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, false, "YES"));
            JsonNode both = last(user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, true, "NO")));
            Assertions.assertThat(both.get("own").get("voted").asBoolean() && both.get("youth").get("voted").asBoolean()).isTrue();
            Assertions.assertThatThrownBy(() -> polls.vote(id, poll.get("id").asString(), new VoteRequest(List.of(option(poll, "YES")), false), account("jung@test.com")))
                    .hasMessageContaining("No vote");

            // the representative does not change meanwhile, nor does anybody's right to vote
            expect(HttpStatus.CONFLICT, HttpMethod.PUT, representative, UserRole.ROLE_ADMIN, Map.of("participantId", "Olaf"));
            expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/attendees/recheck", UserRole.ROLE_ADMIN, null);
            // not even if the data said so
            jdbcTemplate.update("UPDATE club_event SET youth_representative_id = 'Olaf' WHERE id = ?", id);
            if (type.equals("ANONYMOUS")) {
                expect(HttpStatus.CONFLICT, HttpMethod.PUT, path(id, poll) + "/vote", UserRole.ROLE_ADMIN, vote(poll, true, "YES"));
            } else {
                admin(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, true, "NO"));
            }
            JsonNode closed = close(id, poll);
            Assertions.assertThat(votes(closed)).as(type).containsExactly(1, 1, 0);
            Assertions.assertThat(closed.get("result").get("ballots").asInt()).isEqualTo(2);
            Assertions.assertThat(closed.get("result").get("entitled").asInt()).isEqualTo(3);
        }
        JsonNode names = user(HttpMethod.GET, path(id, admin(HttpMethod.GET, "events/" + id + "/polls", null).get("polls").get(0)) + "/votes", null);
        Assertions.assertThat(names.toString()).contains("\"name\":\"Olaf, Eva\",\"youth\":true").contains("\"name\":\"Ute, Eva\",\"youth\":false");
    }

    @Test
    void testTheVoteOfTheYouthOutsideOfTheApplication() {
        settings("youthAge", 18);
        member("Jung", "jung@test.com", clock.today().minusYears(12), null);
        String id = running("LIST");
        String attendee = enter(id, "Jung");
        JsonNode none = close(id, opened(id, poll("PUBLIC")));
        Assertions.assertThat(none.get("result").get("entitled").asInt()).as("nobody represents the youth").isZero();
        admin(HttpMethod.PUT, "events/" + id + "/youth-representative", Map.of("participantId", "Jung"));
        JsonNode poll = opened(id, poll("PUBLIC"));
        Assertions.assertThat(close(id, poll).get("management").get("external").asInt()).isEqualTo(1);
        admin(HttpMethod.PUT, path(id, poll) + "/external-votes", external(poll, 1, 1, 0, 0));
        // excluded for both votes
        JsonNode biased = draft(id, poll("PUBLIC"));
        admin(HttpMethod.PUT, path(id, biased) + "/exclusions", Map.of("attendeeIds", List.of(attendee)));
        admin(HttpMethod.POST, path(id, biased) + "/open", null);
        Assertions.assertThat(close(id, biased).get("result").get("entitled").asInt()).isZero();
    }

    // --- the event around it

    @Test
    void testEndingTheEventClosesItsPolls() {
        member("Ute", USER);
        String id = running("LIST");
        join(id);
        JsonNode poll = opened(id, poll("PUBLIC"));
        user(HttpMethod.PUT, path(id, poll) + "/vote", vote(poll, false, "YES"));
        JsonNode draft = draft(id, poll("PUBLIC"));
        admin(HttpMethod.POST, "events/" + id + "/end", null);
        JsonNode closed = user(HttpMethod.GET, "events/" + id + "/polls", null).get("polls").get(0);
        Assertions.assertThat(closed.get("closeReason").asString()).isEqualTo("EVENT_ENDED");
        Assertions.assertThat(votes(closed)).containsExactly(1, 0, 0);
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/polls", UserRole.ROLE_ADMIN, poll("PUBLIC"));
        expect(HttpStatus.CONFLICT, HttpMethod.DELETE, path(id, draft), UserRole.ROLE_ADMIN, null);
        expect(HttpStatus.NO_CONTENT, HttpMethod.DELETE, "events/" + id, UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(rows("club_event_poll")).isZero();
    }

    @Test
    void testRemovingSomebodyEnteredByMistake() {
        member("Ute", USER);
        member("Max", "max@test.com");
        String id = running("LIST");
        String path = "events/" + id + "/attendees/";
        String max = enter(id, "Max");
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id + "/attendees", null).get("attendees").get(0).get("removable").asBoolean()).isTrue();
        expect(HttpStatus.FORBIDDEN, HttpMethod.DELETE, path + max, UserRole.ROLE_USER, null);
        // a draft that excludes them does not hold them back
        JsonNode draft = draft(id, poll("PUBLIC"));
        admin(HttpMethod.PUT, path(id, draft) + "/exclusions", Map.of("attendeeIds", List.of(max)));
        Assertions.assertThat(admin(HttpMethod.DELETE, path + max, null).get("attendees")).isEmpty();
        expect(HttpStatus.NOT_FOUND, HttpMethod.DELETE, path + max, UserRole.ROLE_ADMIN, null);

        // who was there with a device really was there, also entered by hand afterwards
        join(id);
        user(HttpMethod.POST, "events/" + id + "/leave", null);
        expect(HttpStatus.CONFLICT, HttpMethod.DELETE, path + enter(id, "Ute"), UserRole.ROLE_ADMIN, null);
        // and after a poll nobody goes any more
        String again = enter(id, "Max");
        admin(HttpMethod.POST, path(id, draft) + "/open", null);
        expect(HttpStatus.CONFLICT, HttpMethod.DELETE, path + again, UserRole.ROLE_ADMIN, null);
    }

    // --- at the same moment

    @Test
    void testVotesAtTheSameMomentCountOnce() throws Exception {
        String id = running("LIST");
        List<UserDetailsImpl> accounts = joined(id, 12);
        for (String type : List.of("PUBLIC", "ANONYMOUS")) {
            JsonNode poll = opened(id, poll(type));
            VoteRequest vote = new VoteRequest(List.of(option(poll, "YES")), false);
            List<Callable<Boolean>> calls = new ArrayList<>();
            for (int i = 0; i < accounts.size() * 3; i++) {
                UserDetailsImpl account = accounts.get(i % accounts.size());
                calls.add(() -> {
                    try {
                        polls.vote(id, poll.get("id").asString(), vote, account);
                        return true;
                    } catch (ResponseStatusException e) {
                        Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                        return false;
                    }
                });
            }
            int accepted = 0;
            for (Future<Boolean> call : atOnce(calls)) {
                accepted += call.get() ? 1 : 0;
            }
            Assertions.assertThat(accepted).isEqualTo(type.equals("PUBLIC") ? 36 : 12);
            Assertions.assertThat(votes(close(id, poll))).as(type).containsExactly(12, 0, 0);
        }
    }

    /** Whatever was accepted is in the result, also if the poll is closed in the middle of it. */
    @Test
    void testClosingWhileEverybodyVotes() throws Exception {
        String id = running("LIST");
        List<UserDetailsImpl> accounts = joined(id, 16);
        UserDetailsImpl manager = new UserDetailsImpl("admin", ADMIN, "", List.of(new SimpleGrantedAuthority("PERMISSION_EVENT_MANAGE")));
        for (String type : List.of("PUBLIC", "ANONYMOUS")) {
            JsonNode poll = opened(id, poll(type));
            String pollId = poll.get("id").asString();
            List<Callable<Integer>> calls = new ArrayList<>();
            for (UserDetailsImpl account : accounts) {
                calls.add(() -> {
                    try {
                        polls.vote(id, pollId, new VoteRequest(List.of(option(poll, "NO")), false), account);
                        return 1;
                    } catch (ResponseStatusException e) {
                        return 0;
                    }
                });
            }
            calls.add(8, () -> {
                polls.close(id, pollId, manager);
                return 0;
            });
            int accepted = 0;
            for (Future<Integer> call : atOnce(calls)) {
                accepted += call.get();
            }
            JsonNode closed = last(admin(HttpMethod.GET, "events/" + id + "/polls", null));
            Assertions.assertThat(votes(closed)).as(type).containsExactly(0, accepted, 0);
            Assertions.assertThat(closed.get("result").get("ballots").asInt()).isEqualTo(accepted);
        }
    }
}
