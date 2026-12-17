package de.ct.manager.schedule.event;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import de.ct.manager.schedule.participant.MemberStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Requests and responses of the events. */
public final class EventDtos {

    private EventDtos() {
    }

    /** What every member may know about an event. */
    public record EventSummary(String id, String name, LocalDateTime startsAt, LocalDateTime endsAt, String location, EventStatus status) {
    }

    /**
     * {@code joinFromList}: members can join without code. {@code participation}: only for who takes or took part,
     * {@code management}: only for event administrators.
     */
    public record EventDetail(String id, String name, LocalDateTime startsAt, LocalDateTime endsAt, String location, EventStatus status, boolean joinFromList,
            Participation participation, EventManagement management) {
    }

    /**
     * What participants see, also after they left or the event ended. {@code present}: how many are there.
     * {@code youthVote}: whether the youth has a common vote, {@code youthRepresentative}: who casts it.
     */
    public record Participation(Instant joinedAt, Instant leftAt, String description, int present, VotingRights.Reason votingReason, LocalDate eligibleFrom,
            YouthVote youthVote, String youthRepresentative, boolean representsYouth) {
    }

    /** What to know before joining any event: how the club processes personal data, {@code null} while it names no page. */
    public record JoinInfo(String privacyUrl) {
    }

    public record JoinRequest(@NotBlank @Size(max = 50) String code) {
    }

    /** {@code addedBy}: the event administrator who entered the member. {@code leftAt} {@code null}: present. {@code removable}: entered by mistake. */
    public record Attendee(String id, String name, String memberStatus, VotingRights.Reason votingReason, LocalDate eligibleFrom, Instant joinedAt, Instant leftAt,
            boolean selfJoined, String addedBy, boolean representsYouth, boolean removable) {
    }

    public record YouthRepresentative(String id, String name, boolean present) {
    }

    /**
     * {@code presentVotes} of the {@code votes} there are; {@code quorum}: how many have to be present. {@code youthVote}: one
     * of them belongs to the youth together.
     */
    public record Attendance(List<Attendee> attendees, int present, int presentVotes, int votes, Integer quorum, boolean youthVote,
            YouthRepresentative youthRepresentative) {
    }

    /** A member of the member list. */
    public record Candidate(String id, String name, String memberStatus, boolean present) {
    }

    public record AttendeeRequest(@NotBlank String participantId) {
    }

    public record LeftRequest(@NotNull Boolean left) {
    }

    /** {@code null}: nobody represents the youth. */
    public record YouthRepresentativeRequest(String participantId) {
    }

    /**
     * {@code votes}: the votes there are on the day of the event by the settings and the member list of now; {@code quorum}:
     * how many of them have to be present, {@code null} without one; both are kept when the event ends.
     * {@code noVotingStatus} and {@code noPrivacyUrl} are what the settings still lack. {@code deletionDate}: the last day the
     * event is kept, {@code null} while it runs or if events are never deleted; an ended one also has to have its minutes
     * saved or waived.
     */
    public record EventManagement(Integer version, String description, JoinMode joinMode, String joinCode, QuorumType quorumType, Integer quorumValue, int votes, Integer quorum,
            String chairperson, String minuteTaker, String convocation, boolean dulyConvened, boolean agendaAnnounced, String proceedings,
            Instant startedAt, Instant endedAt, boolean noVotingStatus, boolean noPrivacyUrl,
            Instant protocolSavedAt, Instant protocolWaivedAt, LocalDate deletionDate) {
    }

    /** {@code version}: the one loaded, not needed for a new event. {@code joinMode} {@code null}: {@code CODE}. */
    public record EventRequest(Integer version, @NotBlank @Size(max = ClubEvent.NAME_LENGTH) String name, @Size(max = ClubEvent.DESCRIPTION_LENGTH) String description,
            @NotNull LocalDateTime startsAt, LocalDateTime endsAt, @Size(max = ClubEvent.LOCATION_LENGTH) String location, JoinMode joinMode,
            QuorumType quorumType, @Min(1) @Max(100000) Integer quorumValue,
            @Size(max = ClubEvent.PERSON_LENGTH) String chairperson, @Size(max = ClubEvent.PERSON_LENGTH) String minuteTaker,
            @Size(max = ClubEvent.CONVOCATION_LENGTH) String convocation, boolean dulyConvened, boolean agendaAnnounced,
            @Size(max = ClubEvent.PROCEEDINGS_LENGTH) String proceedings) {
    }

    /** A member status of the settings or of members, with the number of members having it. */
    public record VotingStatus(String name, long members, boolean voting) {
    }

    /**
     * {@code votes}: the votes there are today. {@code withoutEntryDate}: who would have one if their entry date was known,
     * only with a waiting period.
     */
    public record EventSettings(List<VotingStatus> statuses, int waitingMonths, Integer youthAge, YouthVote youthVote, Integer retentionDays, String privacyUrl,
            int votes, List<String> withoutEntryDate) {
    }

    /** {@code youthAge} {@code null}: no rule for the youth, {@code retentionDays} {@code null}: events are never deleted. */
    public record EventSettingsRequest(@NotNull @Size(max = 100) List<@NotBlank @Size(max = MemberStatus.NAME_LENGTH) String> votingStatuses,
            @NotNull @Min(0) @Max(120) Integer waitingMonths, @Min(1) @Max(99) Integer youthAge, @NotNull YouthVote youthVote,
            @Min(1) @Max(3650) Integer retentionDays, @Size(max = 2000) String privacyUrl) {
    }
}
