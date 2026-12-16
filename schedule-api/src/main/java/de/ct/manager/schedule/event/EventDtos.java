package de.ct.manager.schedule.event;

import java.time.Instant;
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

    /** {@code management}: only for event administrators. */
    public record EventDetail(String id, String name, LocalDateTime startsAt, LocalDateTime endsAt, String location, EventStatus status, EventManagement management) {
    }

    /**
     * {@code votes}: the votes there are on the day of the event by the settings and the member list of now; {@code quorum}:
     * how many of them have to be present, {@code null} without one. The last two are what the settings still lack.
     */
    public record EventManagement(Integer version, String description, JoinMode joinMode, QuorumType quorumType, Integer quorumValue, int votes, Integer quorum,
            String chairperson, String minuteTaker, String convocation, boolean dulyConvened, boolean agendaAnnounced, String proceedings,
            Instant startedAt, Instant endedAt, boolean noVotingStatus, boolean noPrivacyUrl) {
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
