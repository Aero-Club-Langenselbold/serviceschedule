package de.ct.manager.schedule.event;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.participant.MemberStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Requests and responses of the events. */
public final class EventDtos {

    private EventDtos() {
    }

    /**
     * What every member may know about an event. Only for activities: {@code type} (perhaps none), {@code cancelled},
     * {@code ownStatus} (the own invitation or answer, {@code null} without) and {@code organizes} (whether the caller manages it as its organizer).
     */
    public record EventSummary(String id, EventKind kind, String name, LocalDateTime startsAt, LocalDateTime endsAt, String location, EventStatus status,
            EventTypeRef type, boolean cancelled, RegistrationStatus ownStatus, boolean organizes) {
    }

    /**
     * {@code joinFromList}: members can join without code. {@code participation}: only for who takes or took part,
     * {@code management}: only for event administrators; both of meetings only. {@code activity}: of activities only.
     */
    public record EventDetail(String id, EventKind kind, String name, LocalDateTime startsAt, LocalDateTime endsAt, String location, EventStatus status, boolean joinFromList,
            Participation participation, EventManagement management, ActivityDetail activity) {
    }

    public record EventTypeRef(String id, String name) {
    }

    /** {@code id} {@code null}: a new type. */
    public record EventTypeInput(@Size(max = 36) String id, String name) {
    }

    /** All types in their order; the ones left out are deleted. */
    public record EventTypesRequest(@NotNull @Size(max = 100) List<@Valid @NotNull EventTypeInput> types) {
    }

    /**
     * What every member sees of an activity. {@code accepted}, {@code maybe}: members; {@code companions}: people the accepted
     * ones bring, together they take the {@code maxParticipants} places. {@code registrationOpen}: members can answer now.
     * {@code namesVisible}: the caller may see who takes part. {@code management}: only for who organizes it.
     */
    public record ActivityDetail(EventTypeRef type, String description, Instant cancelledAt, List<Person> organizers, boolean selfRegistration, LocalDate registrationUntil,
            Integer maxParticipants, int accepted, int maybe, int companions, boolean registrationOpen, boolean namesVisible, OwnRegistration own,
            ActivityManagement management) {
    }

    /** {@code invited} {@code false}: registered by oneself, so it can be withdrawn. */
    public record OwnRegistration(RegistrationStatus status, int companions, boolean invited) {
    }

    /** {@code memberStatuses}: names to invite by. {@code deletionDate}: the last day it is kept, {@code null}: not deleted by itself. */
    public record ActivityManagement(Integer version, LocalDate deletionDate, List<String> memberStatuses) {
    }

    /** {@code invited}, {@code answeredAt}, {@code reachable} (has signed in before, so gets messages): only for who organizes it. */
    public record RegistrationResponse(String id, String name, RegistrationStatus status, int companions, Boolean invited, Instant answeredAt, Boolean reachable) {
    }

    public record AnswerRequest(@NotNull RegistrationStatus status, @Min(0) @Max(ClubEventRegistration.MAX_COMPANIONS) int companions) {
    }

    public record RegistrationRequest(@NotBlank String participantId, @Min(0) @Max(ClubEventRegistration.MAX_COMPANIONS) int companions) {
    }

    /** Members, everybody of these statuses or simply everybody; at least one of them. */
    public record InvitationRequest(@Size(max = 5000) Set<@NotBlank @Size(max = 36) String> participantIds,
            @Size(max = 100) Set<@NotBlank @Size(max = MemberStatus.NAME_LENGTH) String> memberStatuses, boolean everybody) {
    }

    /** {@code invited}: how many were not on the list before, {@code unreachable}: how many of them never signed in and get no message. */
    public record InvitationResponse(int invited, int unreachable) {
    }

    /** All organizers; the ones left out no longer are. */
    public record OrganizersRequest(@NotNull @Size(max = 100) Set<@NotBlank @Size(max = 36) String> userIds) {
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

    /**
     * {@code version}: the one loaded, not needed for a new event. {@code kind} {@code null}: {@code MEETING} for a new one, it
     * can not be changed later. {@code joinMode} {@code null}: {@code CODE}. The fields from {@code typeId} on are for activities
     * only, quorum and minutes for meetings only.
     */
    public record EventRequest(Integer version, @NotBlank @Size(max = ClubEvent.NAME_LENGTH) String name, @Size(max = ClubEvent.DESCRIPTION_LENGTH) String description,
            @NotNull LocalDateTime startsAt, LocalDateTime endsAt, @Size(max = ClubEvent.LOCATION_LENGTH) String location, JoinMode joinMode,
            QuorumType quorumType, @Min(1) @Max(100000) Integer quorumValue,
            @Size(max = ClubEvent.PERSON_LENGTH) String chairperson, @Size(max = ClubEvent.PERSON_LENGTH) String minuteTaker,
            @Size(max = ClubEvent.CONVOCATION_LENGTH) String convocation, boolean dulyConvened, boolean agendaAnnounced,
            @Size(max = ClubEvent.PROCEEDINGS_LENGTH) String proceedings,
            EventKind kind, @Size(max = 36) String typeId, boolean selfRegistration, LocalDate registrationUntil, @Min(1) @Max(100000) Integer maxParticipants) {
    }

    /** A member status of the settings or of members, with the number of members having it. */
    public record VotingStatus(String name, long members, boolean voting) {
    }

    /**
     * {@code votes}: the votes there are today. {@code withoutEntryDate}: who would have one if their entry date was known,
     * only with a waiting period.
     */
    public record EventSettings(List<VotingStatus> statuses, int waitingMonths, Integer youthAge, YouthVote youthVote, Integer retentionDays, Integer activityRetentionDays, String privacyUrl,
            int votes, List<String> withoutEntryDate) {
    }

    /** {@code youthAge} {@code null}: no rule for the youth, {@code retentionDays} (meetings) and {@code activityRetentionDays} {@code null}: never deleted. */
    public record EventSettingsRequest(@NotNull @Size(max = 100) List<@NotBlank @Size(max = MemberStatus.NAME_LENGTH) String> votingStatuses,
            @NotNull @Min(0) @Max(120) Integer waitingMonths, @Min(1) @Max(99) Integer youthAge, @NotNull YouthVote youthVote,
            @Min(1) @Max(3650) Integer retentionDays, @Min(1) @Max(3650) Integer activityRetentionDays, @Size(max = 2000) String privacyUrl) {
    }
}
