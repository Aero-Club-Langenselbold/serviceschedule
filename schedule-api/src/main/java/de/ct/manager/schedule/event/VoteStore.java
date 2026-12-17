package de.ct.manager.schedule.event;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import de.ct.manager.schedule.tenant.CurrentTenant;

/**
 * The votes, plain JDBC on purpose: a ballot of an anonymous poll never exists as an object next to a person. Every caller
 * that writes or counts for good holds the lock of the poll. Nothing here is ever logged.
 */
@Repository
class VoteStore {

    /** Who cast a ballot: for themselves or for the youth. */
    record Voter(String attendeeId, boolean youth) {
    }

    /** A choice of a public poll. */
    record PublicVote(String attendeeId, boolean youth, String optionId) {
    }

    private final JdbcTemplate jdbc;
    private final CurrentTenant tenant;
    private final SecureRandom random = new SecureRandom();

    VoteStore(JdbcTemplate jdbc, CurrentTenant tenant) {
        this.jdbc = jdbc;
        this.tenant = tenant;
    }

    /** Replaces the former vote; the youth has only one, whoever cast it. */
    void castPublic(String pollId, Voter voter, Collection<String> optionIds) {
        if (voter.youth()) {
            jdbc.update("DELETE FROM club_event_public_vote WHERE tenant_id = ? AND poll_id = ? AND youth = true", tenant.id(), pollId);
        } else {
            jdbc.update("DELETE FROM club_event_public_vote WHERE tenant_id = ? AND poll_id = ? AND youth = false AND attendee_id = ?", tenant.id(), pollId, voter.attendeeId());
        }
        jdbc.batchUpdate("INSERT INTO club_event_public_vote (tenant_id, poll_id, attendee_id, youth, option_id) VALUES (?, ?, ?, ?, ?)",
                optionIds.stream().map(option -> new Object[] { tenant.id(), pollId, voter.attendeeId(), voter.youth(), option }).toList());
    }

    /**
     * Notes that somebody voted and adds the choices without them; {@code false}: they, or somebody for the youth, voted
     * before. All ballots of the poll are written anew, mixed and with new ids: rows of one transaction carry the same
     * transaction id ({@code xmin}) and lie in the order of writing, which would otherwise lead from the participation to
     * the choice.
     */
    boolean castAnonymous(String pollId, Voter voter, Collection<String> optionIds) {
        Set<Voter> voters = anonymousVoters(pollId);
        if (voter.youth() ? voters.stream().anyMatch(Voter::youth) : voters.contains(voter)) {
            return false;
        }
        jdbc.update("INSERT INTO club_event_poll_participation (tenant_id, poll_id, attendee_id, youth) VALUES (?, ?, ?, ?)", tenant.id(), pollId, voter.attendeeId(), voter.youth());

        List<String> choices = new ArrayList<>(jdbc.queryForList("SELECT option_id FROM club_event_ballot WHERE tenant_id = ? AND poll_id = ?", String.class, tenant.id(), pollId));
        choices.addAll(optionIds);
        Collections.shuffle(choices, random);
        jdbc.update("DELETE FROM club_event_ballot WHERE tenant_id = ? AND poll_id = ?", tenant.id(), pollId);
        jdbc.batchUpdate("INSERT INTO club_event_ballot (id, tenant_id, poll_id, option_id) VALUES (?, ?, ?, ?)",
                choices.stream().map(option -> new Object[] { UUID.randomUUID().toString(), tenant.id(), pollId, option }).toList());
        return true;
    }

    private Set<Voter> anonymousVoters(String pollId) {
        return new HashSet<>(jdbc.query("SELECT attendee_id, youth FROM club_event_poll_participation WHERE tenant_id = ? AND poll_id = ?",
                (row, index) -> new Voter(row.getString(1), row.getBoolean(2)), tenant.id(), pollId));
    }

    /** Everybody who cast a ballot in the application. */
    Set<Voter> voters(ClubEventPoll poll) {
        if (poll.isAnonymous()) {
            return anonymousVoters(poll.getId());
        }
        return new HashSet<>(publicVotes(poll.getId()).stream().map(vote -> new Voter(vote.attendeeId(), vote.youth())).toList());
    }

    /** The votes cast in the application by answer. */
    Map<String, Integer> tally(ClubEventPoll poll) {
        Map<String, Integer> votes = new HashMap<>();
        jdbc.query("SELECT option_id, count(*) FROM " + (poll.isAnonymous() ? "club_event_ballot" : "club_event_public_vote") + " WHERE tenant_id = ? AND poll_id = ? GROUP BY option_id",
                row -> {
                    votes.put(row.getString(1), row.getInt(2));
                }, tenant.id(), poll.getId());
        return votes;
    }

    List<PublicVote> publicVotes(String pollId) {
        return jdbc.query("SELECT attendee_id, youth, option_id FROM club_event_public_vote WHERE tenant_id = ? AND poll_id = ?",
                (row, index) -> new PublicVote(row.getString(1), row.getBoolean(2), row.getString(3)), tenant.id(), pollId);
    }

    /** What an attendee cast for themselves and for the youth, by poll; the choices are empty for anonymous ones. */
    Map<String, Map<Voter, Set<String>>> castBy(String attendeeId) {
        Map<String, Map<Voter, Set<String>>> cast = new HashMap<>();
        jdbc.query("SELECT poll_id, youth, option_id FROM club_event_public_vote WHERE tenant_id = ? AND attendee_id = ? "
                + "UNION ALL SELECT poll_id, youth, NULL FROM club_event_poll_participation WHERE tenant_id = ? AND attendee_id = ?", row -> {
                    Set<String> options = cast.computeIfAbsent(row.getString(1), poll -> new HashMap<>()).computeIfAbsent(new Voter(attendeeId, row.getBoolean(2)), voter -> new HashSet<>());
                    if (row.getString(3) != null) {
                        options.add(row.getString(3));
                    }
                }, tenant.id(), attendeeId, tenant.id(), attendeeId);
        return cast;
    }
}
