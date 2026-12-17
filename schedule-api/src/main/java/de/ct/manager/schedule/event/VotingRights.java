package de.ct.manager.schedule.event;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

import de.ct.manager.schedule.participant.MemberStatus;
import de.ct.manager.schedule.participant.Participant;

/** Who may vote on a day, by the rules of the club as they were read: youth, member status, waiting period. */
public final class VotingRights {

    public enum Reason {
        ELIGIBLE,
        /** Belongs to the youth, which has one vote together or none. */
        YOUTH,
        /** The member status has no right to vote. */
        STATUS,
        /** The club has a waiting period and the entry date is missing. */
        NO_ENTRY_DATE,
        /** Still within the waiting period. */
        WAITING
    }

    /** {@code eligibleFrom}: only for {@link Reason#WAITING}. */
    public record Result(Reason reason, LocalDate eligibleFrom) {

        public boolean eligible() {
            return reason == Reason.ELIGIBLE;
        }
    }

    private final Set<String> statuses;
    private final int waitingMonths;
    private final Integer youthAge;
    private final YouthVote youthVote;

    public VotingRights(ClubEventSetting setting) {
        this.statuses = setting.getVotingStatuses().stream().map(MemberStatus::key).collect(Collectors.toUnmodifiableSet());
        this.waitingMonths = setting.getWaitingMonths();
        this.youthAge = setting.getYouthAge();
        this.youthVote = setting.getYouthVote();
    }

    public Result of(Participant member, LocalDate day) {
        if (isYouth(member, day)) {
            return new Result(Reason.YOUTH, null);
        }
        if (member.getMemberStatus() == null || !statuses.contains(MemberStatus.key(member.getMemberStatus()))) {
            return new Result(Reason.STATUS, null);
        }
        if (waitingMonths > 0) {
            if (member.getMemberSince() == null) {
                return new Result(Reason.NO_ENTRY_DATE, null);
            }
            // the last day of a shorter month: 31 August + 6 months = end of February
            LocalDate eligibleFrom = member.getMemberSince().plusMonths(waitingMonths);
            if (day.isBefore(eligibleFrom)) {
                return new Result(Reason.WAITING, eligibleFrom);
            }
        }
        return new Result(Reason.ELIGIBLE, null);
    }

    /** Who reaches the age on that day no longer belongs to it. */
    public boolean isYouth(Participant member, LocalDate day) {
        return youthAge != null && member.getDateOfBirth() != null && member.getAgeAtDate(day) < youthAge;
    }

    /** The rules give the youth one vote together. */
    public boolean youthVotesTogether() {
        return youthAge != null && youthVote == YouthVote.JOINT;
    }

    /** The youth has one vote together, as long as anybody belongs to it on that day. */
    public boolean hasYouthVote(Collection<Participant> members, LocalDate day) {
        return youthVotesTogether() && members.stream().anyMatch(member -> isYouth(member, day));
    }

    /** The votes there are on a day, the base of the quorum: every member who may vote and one for the whole youth. */
    public int votes(Collection<Participant> members, LocalDate day) {
        int votes = (int) members.stream().filter(member -> of(member, day).eligible()).count();
        return hasYouthVote(members, day) ? votes + 1 : votes;
    }
}
