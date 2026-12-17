package de.ct.manager.schedule.event;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.event.ClubEventPoll.CloseReason;
import de.ct.manager.schedule.event.ClubEventPoll.Status;
import de.ct.manager.schedule.event.VoteStore.Voter;
import de.ct.manager.schedule.notification.NotificationService;

/** Closes polls and counts. The caller holds the locks of the event and of the poll, so no vote comes in between. */
@Component
class PollClosing {

    /** The votes there are in a poll: {@code outside}: only to be cast outside of the application. */
    record Entitled(int inside, int outside) {

        int all() {
            return inside + outside;
        }
    }

    private final ClubEventPollRepository polls;
    private final ClubEventAttendeeRepository attendees;
    private final VoteStore votes;
    private final EventChannels channels;
    private final NotificationService notifications;

    PollClosing(ClubEventPollRepository polls, ClubEventAttendeeRepository attendees, VoteStore votes, EventChannels channels,
            NotificationService notifications) {
        this.notifications = notifications;
        this.polls = polls;
        this.attendees = attendees;
        this.votes = votes;
        this.channels = channels;
    }

    static Instant now() {
        // as exact as the database keeps it
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /** Everybody with a vote who was there at any time while the poll was open and is not excluded from it. */
    Entitled entitled(ClubEventPoll poll, Set<Voter> voted, Instant until) {
        int inside = 0;
        int outside = 0;
        boolean youthCounted = false;
        for (ClubEventAttendee attendee : attendees.findByEventIdOrderByNameAscIdAsc(poll.getEvent().getId())) {
            if (poll.getExclusions().contains(attendee.getId()) || !attendee.wasPresent(poll.getOpenedAt(), until)) {
                continue;
            }
            List<Voter> may = new ArrayList<>();
            if (attendee.getVotingReason() == VotingRights.Reason.ELIGIBLE) {
                may.add(new Voter(attendee.getId(), false));
            }
            if (poll.isYouthVote() && attendee.isOf(poll.getEvent().getYouthRepresentative())) {
                may.add(new Voter(attendee.getId(), true));
                youthCounted = true;
            }
            for (Voter voter : may) {
                // whoever voted with their device and was entered by hand afterwards does not vote twice
                if (attendee.votesOutside(poll.getOpenedAt()) && !voted.contains(voter)) {
                    outside++;
                } else {
                    inside++;
                }
            }
        }
        if (!youthCounted && voted.stream().anyMatch(Voter::youth)) {
            inside++; // the representative is no longer in the member list
        }
        return new Entitled(inside, outside);
    }

    /** Without votes outside of the application the result is known at once. */
    void close(ClubEventPoll poll, CloseReason reason) {
        Instant now = now();
        boolean expired = poll.isExpired(now);
        Instant end = expired ? poll.getClosesAt() : now;
        Entitled entitled = entitled(poll, votes.voters(poll), end);
        poll.setStatus(Status.CLOSED);
        poll.setClosedAt(end);
        poll.setCloseReason(expired ? CloseReason.TIME_LIMIT : reason);
        poll.setEntitledVotes(entitled.all());
        poll.setExternalLimit(entitled.outside());
        if (entitled.outside() == 0) {
            establish(poll, 0, Map.of());
        }
        polls.saveAndFlush(poll);
        notifications.pollClosed(poll);
        channels.polls(poll.getEvent().getId());
    }

    /** {@code external}: votes outside of the application by answer. */
    void establish(ClubEventPoll poll, int externalBallots, Map<String, Integer> external) {
        Map<String, Integer> inside = votes.tally(poll);
        poll.setExternalBallots(externalBallots);
        poll.setBallots(votes.voters(poll).size() + externalBallots);
        poll.getOptions().replaceAll(option -> {
            int outside = external.getOrDefault(option.getId(), 0);
            return new PollOption(option.getId(), option.getKind(), option.getLabel(), inside.getOrDefault(option.getId(), 0) + outside,
                    poll.isAnonymous() || externalBallots == 0 ? null : (Integer) outside);
        });
        if (poll.getResultAt() == null) {
            poll.setResultAt(now());
        } else {
            poll.setCorrectedAt(now());
        }
    }

    /** When the event ends. {@code false}: a result still lacks the votes outside of the application. */
    boolean closeAll(String eventId) {
        polls.findOpenForUpdate(eventId).forEach(poll -> close(poll, CloseReason.EVENT_ENDED));
        return polls.findByEventIdOrderByPositionAscIdAsc(eventId).stream().allMatch(poll -> poll.getStatus() != Status.CLOSED || poll.getResultAt() != null);
    }
}
