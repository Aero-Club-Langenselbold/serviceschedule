package de.ct.manager.schedule.event;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import tools.jackson.databind.JsonNode;

/** Activities: their line to the meetings, types, organizers, cancelling, registrations and what everybody sees of them. */
class ActivityIntegrationTest extends AbstractEventIntegrationTest {

    @Autowired
    private EventDeletionJob job;

    /** anna organizes, ben and carl are members, dora has never signed in, otto is a member without account. */
    @BeforeEach
    void accounts() {
        List.of("anna", "ben", "carl").forEach(name -> account(name, false));
        account("dora", true);
        member("otto", "otto@test.com");
    }

    @AfterEach
    void forget() {
        forgetAccounts();
    }

    private JsonNode organize(String id, String... names) {
        return admin(HttpMethod.PUT, "events/" + id + "/organizers", Map.of("userIds", List.of(names).stream().map(name -> "n-" + name).toList()));
    }

    private JsonNode invite(String id, String... names) {
        return admin(HttpMethod.POST, "events/" + id + "/invitations", Map.of("participantIds", List.of(names)));
    }

    private static Map<String, Object> answer(String status, int companions) {
        return Map.of("status", status, "companions", companions);
    }

    private List<String> notified(String type) {
        return jdbcTemplate.queryForList("SELECT user_id FROM user_notification WHERE type = ? ORDER BY user_id", String.class, type);
    }

    private static List<String> names(JsonNode registrations) {
        return registrations.valueStream().map(row -> row.get("name").asString() + ":" + row.get("status").asString()).toList();
    }

    private Map<String, Object> request(JsonNode detail, Object... changes) {
        Map<String, Object> request = map("version", detail.at("/activity/management/version").asInt(), "name", detail.get("name").asString(), "startsAt", detail.get("startsAt").asString(),
                "kind", "ACTIVITY", "selfRegistration", true);
        request.putAll(map(changes));
        return request;
    }

    // --- kinds

    @Test
    void testAnActivityHasNothingOfAMeeting() {
        String id = "events/" + activity();
        for (String[] call : new String[][] { { "POST", "/start", null }, { "POST", "/end", null }, { "POST", "/code", null }, { "POST", "/join", null }, { "POST", "/leave", null },
                { "GET", "/protocol", null }, { "POST", "/protocol/saved", null }, { "POST", "/protocol/waive", null }, { "GET", "/attendees", null }, { "GET", "/candidates", null },
                { "POST", "/attendees", "{\"participantId\":\"anna\"}" }, { "POST", "/attendees/recheck", null }, { "PUT", "/youth-representative", "{}" }, { "GET", "/polls", null },
                { "POST", "/polls", "{\"question\":\"x\",\"type\":\"PUBLIC\",\"answerType\":\"YES_NO\"}" }, { "PUT", "/polls/order", "{\"pollIds\":[]}" },
                { "POST", "/motions", "{\"title\":\"x\",\"movers\":[]}" } }) {
            HttpHeaders headers = createHeadersWithToken(UserRole.ROLE_ADMIN);
            headers.setContentType(MediaType.APPLICATION_JSON);
            Assertions.assertThat(call(HttpMethod.valueOf(call[0]), id + call[1], headers, call[2]).getStatusCode()).as(call[1]).isEqualTo(HttpStatus.CONFLICT);
        }
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event WHERE join_code IS NOT NULL", Integer.class)).isZero();
        Assertions.assertThat(notified("EVENT_PUBLISHED")).as("members are invited instead").isEmpty();
    }

    @Test
    void testAMeetingHasNothingOfAnActivity() {
        String id = "events/" + event("CODE");
        for (Object[] call : new Object[][] { { "POST", "/cancel", null }, { "GET", "/organizer-candidates", null }, { "PUT", "/organizers", Map.of("userIds", List.of()) },
                { "GET", "/registrations", null }, { "GET", "/members", null }, { "POST", "/invitations", Map.of("everybody", true) }, { "POST", "/registrations", Map.of("participantId", "anna") },
                { "PUT", "/registrations/x", answer("MAYBE", 0) }, { "DELETE", "/registrations/x", null }, { "PUT", "/registrations/me", answer("MAYBE", 0) }, { "DELETE", "/registrations/me", null },
                { "GET", "/tasks", null }, { "POST", "/tasks", Map.of("title", "x") }, { "GET", "/tasks/x", null }, { "GET", "/task-templates", null },
                { "POST", "/import-templates", Map.of("templateIds", List.of("x")) } }) {
            expect(HttpStatus.CONFLICT, HttpMethod.valueOf((String) call[0]), id + call[1], UserRole.ROLE_ADMIN, call[2]);
        }
    }

    @Test
    void testTheKindIsFixedAndEachHasItsOwnFields() {
        String type = admin(HttpMethod.PUT, "events/types", Map.of("types", List.of(Map.of("name", " Fest ")))).get(0).get("id").asString();
        Map<String, Object> meeting = map("name", "x", "startsAt", "2099-01-01T10:00");
        for (Object[] change : new Object[][] { { "typeId", type }, { "selfRegistration", true }, { "registrationUntil", "2098-12-01" }, { "maxParticipants", 5 } }) {
            Map<String, Object> request = new java.util.HashMap<>(meeting);
            request.putAll(map(change));
            expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events", UserRole.ROLE_ADMIN, request);
        }
        meeting.put("kind", "ACTIVITY");
        for (Object[] change : new Object[][] { { "quorumType", "COUNT", "quorumValue", 5 }, { "chairperson", "x" }, { "dulyConvened", true }, { "proceedings", "x" }, { "maxParticipants", 0 },
                { "registrationUntil", "2099-01-02" }, { "typeId", "unknown" }, { "endsAt", "2099-01-01T09:00" } }) {
            Map<String, Object> request = new java.util.HashMap<>(meeting);
            request.putAll(map(change));
            expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events", UserRole.ROLE_ADMIN, request);
        }
        String id = activity("typeId", type, "maxParticipants", 5, "registrationUntil", clock.today().plusDays(10).toString());
        JsonNode detail = admin(HttpMethod.GET, "events/" + id, null);
        Assertions.assertThat(detail.at("/activity/type/name").asString()).isEqualTo("Fest");
        Assertions.assertThat(detail.at("/activity/maxParticipants").asInt()).isEqualTo(5);
        expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, "events/" + id, UserRole.ROLE_ADMIN, request(detail, "kind", "MEETING", "selfRegistration", false));
        // the type is optional and goes with the list
        admin(HttpMethod.PUT, "events/types", Map.of("types", List.of()));
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id, null).at("/activity/type").isNull()).isTrue();
    }

    @Test
    void testTypes() {
        JsonNode types = admin(HttpMethod.PUT, "events/types", Map.of("types", List.of(Map.of("name", "Fest"), Map.of("name", "Fly-In"))));
        String first = types.get(0).get("id").asString();
        String second = types.get(1).get("id").asString();
        // names change places without getting in the way of each other
        types = admin(HttpMethod.PUT, "events/types", Map.of("types", List.of(Map.of("id", second, "name", "Fest"), Map.of("id", first, "name", "Fly-In"), Map.of("name", "Lager"))));
        Assertions.assertThat(types.valueStream().map(type -> type.get("name").asString()).toList()).containsExactly("Fest", "Fly-In", "Lager");
        Assertions.assertThat(types.get(0).get("id").asString()).isEqualTo(second);
        for (List<Map<String, Object>> invalid : List.of(List.of(map("name", " ")), List.of(map("name", "x".repeat(101))), List.of(map("name", "Fest"), map("name", "FEST")),
                List.of(map("id", "unknown", "name", "x")), List.of(map("id", first, "name", "x"), map("id", first, "name", "y")))) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, "events/types", UserRole.ROLE_ADMIN, Map.of("types", invalid));
        }
        Assertions.assertThat(as("ben", HttpMethod.GET, "events/types", null)).isEqualTo(types);
        expectAs("ben", HttpStatus.FORBIDDEN, HttpMethod.PUT, "events/types", Map.of("types", List.of()));
    }

    // --- status

    @Test
    void testTheStatusFollowsTheDates() {
        Map<String, String> status = new java.util.TreeMap<>();
        for (Object[] dates : new Object[][] { { "tomorrow", clock.today().plusDays(1) + "T00:00", null }, { "today without end", clock.today() + "T00:00", null },
                { "yesterday without end", clock.today().minusDays(1) + "T10:00", null }, { "camp", clock.today().minusDays(3) + "T10:00", clock.today().plusDays(3) + "T10:00" },
                { "over", clock.today().minusDays(3) + "T10:00", clock.today().minusDays(1) + "T10:00" } }) {
            JsonNode detail = admin(HttpMethod.GET, "events/" + activity("startsAt", dates[1], "endsAt", dates[2]), null);
            status.put((String) dates[0], detail.get("status").asString() + detail.at("/activity/registrationOpen").asBoolean());
        }
        Assertions.assertThat(status).containsExactlyInAnyOrderEntriesOf(Map.of("tomorrow", "PLANNEDtrue", "today without end", "RUNNINGfalse", "yesterday without end", "ENDEDfalse",
                "camp", "RUNNINGfalse", "over", "ENDEDfalse"));
    }

    @Test
    void testCancellingIsFinalAndTellsWhoDidNotDecline() {
        String id = activity();
        organize(id, "anna");
        invite(id, "anna", "ben", "carl", "dora", "otto");
        as("carl", HttpMethod.PUT, "events/" + id + "/registrations/me", answer("DECLINED", 0));
        as("ben", HttpMethod.PUT, "events/" + id + "/registrations/me", answer("MAYBE", 0));

        JsonNode cancelled = as("anna", HttpMethod.POST, "events/" + id + "/cancel", null);
        Assertions.assertThat(cancelled.at("/activity/cancelledAt").isNull()).isFalse();
        // not anna, who did it
        Assertions.assertThat(notified("EVENT_CANCELLED")).containsExactly("n-ben");
        Assertions.assertThat(notified("EVENT_INVITED")).as("nobody can answer any more").isEmpty();
        Assertions.assertThat(user(HttpMethod.GET, "events", null).get(0).get("cancelled").asBoolean()).isTrue();

        expectAs("anna", HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/cancel", null);
        expectAs("ben", HttpStatus.CONFLICT, HttpMethod.PUT, "events/" + id + "/registrations/me", answer("ACCEPTED", 0));
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/invitations", UserRole.ROLE_ADMIN, Map.of("everybody", true));
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/registrations", UserRole.ROLE_ADMIN, Map.of("participantId", "otto"));
        // the board and the details stay
        as("anna", HttpMethod.POST, "events/" + id + "/tasks", Map.of("title", "Abrechnung"));
        as("anna", HttpMethod.PUT, "events/" + id, request(cancelled, "description", "Abgesagt wegen Sturm"));

        String over = activity("startsAt", clock.today().minusDays(2) + "T10:00");
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + over + "/cancel", UserRole.ROLE_ADMIN, null);
    }

    @Test
    void testARunningActivityIsNotDeletedUnlessItIsCancelled() {
        String id = activity("startsAt", clock.today() + "T00:00");
        expect(HttpStatus.CONFLICT, HttpMethod.DELETE, "events/" + id, UserRole.ROLE_ADMIN, null);
        invite(id, "ben");
        admin(HttpMethod.POST, "events/" + id + "/tasks", map("title", "x", "checklist", List.of("a")));
        admin(HttpMethod.POST, "events/" + id + "/cancel", null);
        expect(HttpStatus.NO_CONTENT, HttpMethod.DELETE, "events/" + id, UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT (SELECT count(*) FROM club_event_registration) + (SELECT count(*) FROM maintenance_task)", Integer.class)).isZero();
    }

    // --- organizers

    @Test
    void testOrganizersManageOnlyTheirActivity() {
        String id = activity();
        String other = activity();
        String meeting = event("CODE");
        JsonNode detail = organize(id, "anna");
        Assertions.assertThat(notified("EVENT_ORGANIZER_ADDED")).containsExactly("n-anna");
        Assertions.assertThat(detail.at("/activity/organizers/0/name").asString()).isEqualTo("anna, Eva");

        JsonNode own = as("anna", HttpMethod.GET, "events/" + id, null);
        Assertions.assertThat(own.at("/activity/management").isNull()).isFalse();
        JsonNode changed = as("anna", HttpMethod.PUT, "events/" + id, request(own, "name", "Sommerlager"));
        Assertions.assertThat(changed.get("name").asString()).isEqualTo("Sommerlager");
        expectAs("anna", HttpStatus.CONFLICT, HttpMethod.PUT, "events/" + id, request(own));

        // nothing of the other one, of meetings and of what only event administrators do
        JsonNode foreign = as("anna", HttpMethod.GET, "events/" + other, null);
        Assertions.assertThat(foreign.at("/activity/management").isNull()).isTrue();
        for (Object[] call : new Object[][] { { "PUT", other, map("version", 0, "name", "x", "startsAt", "2099-01-01T10:00") }, { "POST", other + "/cancel", null },
                { "POST", other + "/invitations", Map.of("everybody", true) }, { "GET", other + "/registrations", null }, { "GET", other + "/members", null },
                { "POST", other + "/registrations", Map.of("participantId", "ben") }, { "PUT", other + "/registrations/x", answer("MAYBE", 0) }, { "DELETE", other + "/registrations/x", null },
                { "GET", other + "/tasks", null }, { "GET", other + "/task-templates", null },
                { "PUT", meeting, map("version", 0, "name", "x", "startsAt", "2099-01-01T10:00") }, { "POST", meeting + "/start", null },
                { "PUT", id + "/organizers", Map.of("userIds", List.of()) }, { "GET", id + "/organizer-candidates", null }, { "DELETE", id, null } }) {
            expectAs("anna", HttpStatus.FORBIDDEN, HttpMethod.valueOf((String) call[0]), "events/" + call[1], call[2]);
        }
        expectAs("anna", HttpStatus.FORBIDDEN, HttpMethod.POST, "events", map("kind", "ACTIVITY", "name", "x", "startsAt", "2099-01-01T10:00"));

        Map<String, Boolean> organizes = new java.util.HashMap<>();
        as("anna", HttpMethod.GET, "events", null).forEach(event -> organizes.put(event.get("id").asString(), event.get("organizes").asBoolean()));
        Assertions.assertThat(organizes).isEqualTo(Map.of(id, true, other, false, meeting, false));

        // no longer
        organize(id);
        Assertions.assertThat(notified("EVENT_ORGANIZER_ADDED")).isEmpty();
        expectAs("anna", HttpStatus.FORBIDDEN, HttpMethod.GET, "events/" + id + "/members", null);
    }

    @Test
    void testOnlyMembersWhoSignedInBeforeCanOrganize() {
        String id = activity();
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id + "/organizer-candidates", null).valueStream().map(person -> person.get("id").asString()).toList())
                .contains("n-anna", "n-ben", "n-carl").doesNotContain("n-dora");
        for (String unknown : List.of("dora", "nobody")) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, "events/" + id + "/organizers", UserRole.ROLE_ADMIN, Map.of("userIds", List.of("n-anna", "n-" + unknown)));
        }
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id, null).at("/activity/organizers").size()).isZero();
    }

    @Test
    void testTheEndOfAMembershipEndsOrganizingAndTasks() {
        String id = activity();
        organize(id, "anna", "ben");
        String task = admin(HttpMethod.POST, "events/" + id + "/tasks", map("title", "Zelt", "assigneeIds", List.of("n-anna", "n-ben"))).get("id").asString();

        Assertions.assertThat(call(HttpMethod.DELETE, "user/n-anna", createHeadersWithToken(UserRole.ROLE_ADMIN), null).getStatusCode().is2xxSuccessful()).isTrue();

        Assertions.assertThat(jdbcTemplate.queryForList("SELECT user_id FROM club_event_organizer", String.class)).containsExactly("n-ben");
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT user_id FROM maintenance_task_assignee WHERE task_id = ?", String.class, task)).containsExactly("n-ben");
    }

    @Test
    void testOrganizersFindMembersByNameOnly() {
        String id = activity();
        organize(id, "anna");
        invite(id, "ben");
        JsonNode found = as("anna", HttpMethod.GET, "events/" + id + "/members?search=eva be", null);
        Assertions.assertThat(found.size()).isOne();
        Assertions.assertThat(found.get(0).toString()).isEqualTo("{\"id\":\"ben\",\"name\":\"ben, Eva\",\"memberStatus\":null,\"present\":true}");
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id + "/members?search=ben", null).get(0).get("memberStatus").asString()).isEqualTo("Aktiv");
    }

    // --- registrations

    @Test
    void testInvitingByNameStatusOrEverybodyKeepsAnswers() {
        String id = activity("selfRegistration", false);
        jdbcTemplate.update("UPDATE participant SET member_status = 'Passiv' WHERE id = 'carl'");
        Assertions.assertThat(invite(id, "ben").toString()).isEqualTo("{\"invited\":1,\"unreachable\":0}");
        as("ben", HttpMethod.PUT, "events/" + id + "/registrations/me", answer("ACCEPTED", 2));

        JsonNode byStatus = admin(HttpMethod.POST, "events/" + id + "/invitations", Map.of("memberStatuses", List.of(" passiv")));
        Assertions.assertThat(byStatus.get("invited").asInt()).isOne();
        // anna, dora and otto are left, the last two never signed in
        Assertions.assertThat(admin(HttpMethod.POST, "events/" + id + "/invitations", Map.of("everybody", true)).toString()).isEqualTo("{\"invited\":3,\"unreachable\":2}");
        Assertions.assertThat(admin(HttpMethod.POST, "events/" + id + "/invitations", Map.of("everybody", true)).get("invited").asInt()).isZero();

        Assertions.assertThat(notified("EVENT_INVITED")).as("once each").containsExactly("n-anna", "n-ben", "n-carl");
        Assertions.assertThat(names(admin(HttpMethod.GET, "events/" + id + "/registrations", null)))
                .containsExactly("anna, Eva:INVITED", "ben, Eva:ACCEPTED", "carl, Eva:INVITED", "dora, Eva:INVITED", "otto, Eva:INVITED");
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events/" + id + "/invitations", UserRole.ROLE_ADMIN, Map.of());
        expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events/" + id + "/invitations", UserRole.ROLE_ADMIN, Map.of("participantIds", List.of("anna", "unknown")));
    }

    @Test
    void testAnsweringAndRegisteringByOneself() {
        String id = activity("selfRegistration", false);
        String me = "events/" + id + "/registrations/me";
        expectAs("ben", HttpStatus.FORBIDDEN, HttpMethod.PUT, me, answer("ACCEPTED", 0));
        invite(id, "ben");
        expectAs("ben", HttpStatus.BAD_REQUEST, HttpMethod.PUT, me, answer("INVITED", 0));
        expectAs("ben", HttpStatus.BAD_REQUEST, HttpMethod.PUT, me, answer("ACCEPTED", 21));
        JsonNode answered = as("ben", HttpMethod.PUT, me, answer("ACCEPTED", 2));
        Assertions.assertThat(answered.at("/activity/own").toString()).isEqualTo("{\"status\":\"ACCEPTED\",\"companions\":2,\"invited\":true}");
        Assertions.assertThat(answered.at("/activity/companions").asInt()).isEqualTo(2);
        // who does not come brings nobody
        Assertions.assertThat(as("ben", HttpMethod.PUT, me, answer("DECLINED", 2)).at("/activity/own/companions").asInt()).isZero();
        expectAs("ben", HttpStatus.CONFLICT, HttpMethod.DELETE, me, null);

        String open = "events/" + activity() + "/registrations/me";
        expectAs("carl", HttpStatus.NOT_FOUND, HttpMethod.DELETE, open, null);
        expectAs("carl", HttpStatus.BAD_REQUEST, HttpMethod.PUT, open, answer("DECLINED", 0));
        Assertions.assertThat(as("carl", HttpMethod.PUT, open, answer("MAYBE", 1)).at("/activity/own/invited").asBoolean()).isFalse();
        Assertions.assertThat(as("carl", HttpMethod.GET, "events", null).valueStream().map(event -> event.get("ownStatus").toString()).toList()).containsExactlyInAnyOrder("null", "\"MAYBE\"");
        Assertions.assertThat(as("carl", HttpMethod.DELETE, open, null).at("/activity/own").isNull()).isTrue();
        // the administrator of the tests is no member
        expect(HttpStatus.FORBIDDEN, HttpMethod.PUT, open, UserRole.ROLE_ADMIN, answer("ACCEPTED", 0));
    }

    @Test
    void testNobodyAnswersForSomebodyElse() {
        String path = "events/" + activity() + "/registrations/me";
        HttpHeaders impersonating = new HttpHeaders();
        impersonating.setBearerAuth(jwtUtils.generateImpersonationToken(new UserDetailsImpl("n-ben", "ben@test.com", "", List.of()), ADMIN, LoginMethod.LOCAL));
        Assertions.assertThat(call(HttpMethod.PUT, path, impersonating, answer("ACCEPTED", 0)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, path, impersonating, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void testAfterTheRegistrationClosedOnlyOrganizersCorrect() {
        String id = activity();
        organize(id, "anna");
        as("ben", HttpMethod.PUT, "events/" + id + "/registrations/me", answer("ACCEPTED", 0));
        // the last day still counts
        jdbcTemplate.update("UPDATE club_event SET registration_until = ? WHERE id = ?", clock.today(), id);
        as("ben", HttpMethod.PUT, "events/" + id + "/registrations/me", answer("ACCEPTED", 1));
        jdbcTemplate.update("UPDATE club_event SET registration_until = ? WHERE id = ?", clock.today().minusDays(1), id);
        expectAs("ben", HttpStatus.CONFLICT, HttpMethod.PUT, "events/" + id + "/registrations/me", answer("ACCEPTED", 0));
        expectAs("ben", HttpStatus.CONFLICT, HttpMethod.DELETE, "events/" + id + "/registrations/me", null);
        expectAs("carl", HttpStatus.CONFLICT, HttpMethod.PUT, "events/" + id + "/registrations/me", answer("ACCEPTED", 0));

        JsonNode list = as("anna", HttpMethod.POST, "events/" + id + "/registrations", Map.of("participantId", "otto", "companions", 3));
        Assertions.assertThat(names(list)).containsExactly("ben, Eva:ACCEPTED", "otto, Eva:ACCEPTED");
        Assertions.assertThat(list.valueStream().map(row -> row.get("reachable").asBoolean()).toList()).containsExactly(true, false);
        expectAs("anna", HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/registrations", Map.of("participantId", "otto"));
        String ben = list.get(0).get("id").asString();
        Assertions.assertThat(names(as("anna", HttpMethod.PUT, "events/" + id + "/registrations/" + ben, answer("DECLINED", 0)))).containsExactly("ben, Eva:DECLINED", "otto, Eva:ACCEPTED");
        Assertions.assertThat(names(as("anna", HttpMethod.DELETE, "events/" + id + "/registrations/" + ben, null))).containsExactly("otto, Eva:ACCEPTED");
        expectAs("anna", HttpStatus.NOT_FOUND, HttpMethod.DELETE, "events/" + id + "/registrations/" + ben, null);
    }

    @Test
    void testAWithdrawnInvitationIsNoNews() {
        String id = activity();
        invite(id, "ben");
        String registration = admin(HttpMethod.GET, "events/" + id + "/registrations", null).get(0).get("id").asString();
        admin(HttpMethod.DELETE, "events/" + id + "/registrations/" + registration, null);
        Assertions.assertThat(notified("EVENT_INVITED")).isEmpty();
    }

    @Test
    void testTheMaximumCountsCompanions() {
        String id = activity("maxParticipants", 3);
        String me = "events/" + id + "/registrations/me";
        as("ben", HttpMethod.PUT, me, answer("ACCEPTED", 1));
        expectAs("carl", HttpStatus.CONFLICT, HttpMethod.PUT, me, answer("ACCEPTED", 1));
        Assertions.assertThat(names(admin(HttpMethod.GET, "events/" + id + "/registrations", null))).as("a refused answer changes nothing").containsExactly("ben, Eva:ACCEPTED");
        as("carl", HttpMethod.PUT, me, answer("MAYBE", 5));
        as("carl", HttpMethod.PUT, me, answer("ACCEPTED", 0));
        expectAs("ben", HttpStatus.CONFLICT, HttpMethod.PUT, me, answer("ACCEPTED", 2));
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/registrations", UserRole.ROLE_ADMIN, Map.of("participantId", "otto"));
        // a lowered maximum puts nobody out, giving places back always works
        JsonNode detail = admin(HttpMethod.GET, "events/" + id, null);
        admin(HttpMethod.PUT, "events/" + id, request(detail, "maxParticipants", 1));
        as("ben", HttpMethod.PUT, me, answer("ACCEPTED", 0));
        expectAs("ben", HttpStatus.CONFLICT, HttpMethod.PUT, me, answer("ACCEPTED", 1));
    }

    @Test
    void testOnlyWhoComesAndOrganizersSeeNames() {
        String id = activity();
        organize(id, "anna");
        invite(id, "ben", "carl", "otto");
        String path = "events/" + id + "/registrations";
        expectAs("ben", HttpStatus.FORBIDDEN, HttpMethod.GET, path, null);
        as("ben", HttpMethod.PUT, path + "/me", answer("DECLINED", 0));
        expectAs("ben", HttpStatus.FORBIDDEN, HttpMethod.GET, path, null);
        expect(HttpStatus.FORBIDDEN, HttpMethod.GET, path, UserRole.ROLE_USER, null);

        as("carl", HttpMethod.PUT, path + "/me", answer("MAYBE", 0));
        JsonNode seen = as("carl", HttpMethod.GET, path, null);
        Assertions.assertThat(names(seen)).as("neither who declined nor who did not answer").containsExactly("carl, Eva:MAYBE");
        Assertions.assertThat(seen.get(0).get("invited").isNull() && seen.get(0).get("answeredAt").isNull() && seen.get(0).get("reachable").isNull()).isTrue();
        Assertions.assertThat(as("anna", HttpMethod.GET, path, null).size()).isEqualTo(3);

        // everybody: the details and how many come, no names except the organizers'
        String detail = user(HttpMethod.GET, "events/" + id, null).toString();
        Assertions.assertThat(detail).contains("Zelte mitbringen", "anna, Eva", "\"accepted\":0", "\"maybe\":1", "\"namesVisible\":false", "\"management\":null").doesNotContain("ben", "carl", "otto", "@test.com");
        Assertions.assertThat(user(HttpMethod.GET, "events", null).toString()).doesNotContain("anna", "ben", "carl", "Zelte");
    }

    // --- deletion

    @Test
    void testActivitiesHaveAPeriodOfTheirOwn() {
        String id = activity("startsAt", clock.today().minusDays(60) + "T10:00");
        jdbcTemplate.update("UPDATE club_event SET last_activity_at = ?", java.sql.Timestamp.from(clock.today().minusDays(31).atTime(12, 0).atZone(clock.zone()).toInstant()));
        job.deleteDueEvents();
        Assertions.assertThat(notified("EVENT_NOT_ENDED")).isEmpty();
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id, null).at("/activity/management/deletionDate").isNull()).as("never by default").isTrue();

        settings("activityRetentionDays", 40);
        Assertions.assertThat(admin(HttpMethod.GET, "events/settings", null).get("activityRetentionDays").asInt()).isEqualTo(40);
        job.deleteDueEvents();
        Assertions.assertThat(notified("EVENT_DELETION_DUE")).containsExactly("5678");
        // a change of the board keeps it longer and takes the reminder back
        admin(HttpMethod.POST, "events/" + id + "/tasks", Map.of("title", "Abrechnung"));
        Assertions.assertThat(notified("EVENT_DELETION_DUE")).isEmpty();
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id, null).at("/activity/management/deletionDate").asString()).isEqualTo(clock.today().plusDays(40).toString());

        jdbcTemplate.update("UPDATE club_event SET last_activity_at = ?", java.sql.Timestamp.from(clock.today().minusDays(41).atTime(12, 0).atZone(clock.zone()).toInstant()));
        job.deleteDueEvents();
        expect(HttpStatus.NOT_FOUND, HttpMethod.GET, "events/" + id, UserRole.ROLE_ADMIN, null);
        expect(HttpStatus.BAD_REQUEST, HttpMethod.PUT, "events/settings", UserRole.ROLE_ADMIN,
                Map.of("votingStatuses", List.of(), "waitingMonths", 0, "youthVote", "JOINT", "activityRetentionDays", 0));
    }

    @Test
    void testKioskSessionsDoNotGetHere() {
        String id = activity();
        HttpHeaders kiosk = new HttpHeaders();
        kiosk.setBearerAuth(jwtUtils.generateKioskToken(new UserDetailsImpl("n-ben", "ben@test.com", "", List.of())));
        for (String path : Set.of("events", "events/" + id, "events/types", "events/" + id + "/registrations", "events/" + id + "/tasks")) {
            Assertions.assertThat(call(HttpMethod.GET, path, kiosk, null).getStatusCode()).as(path).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }
}
