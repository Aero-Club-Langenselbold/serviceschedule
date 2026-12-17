package de.ct.manager.schedule.event;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.participant.MemberStatus;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * A member who takes or took part in an event. Name, status and right to vote are the ones of the moment of joining, so
 * the number of votes does not change later by itself; they stay when the member is deleted.
 */
@Entity
@Table(name = "club_event_attendee",
        uniqueConstraints = @UniqueConstraint(name = "club_event_attendee_unique", columnNames = { "event_id", "participant_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEventAttendee extends AbstractTenantEntity {

    public static final int NAME_LENGTH = 102;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ClubEvent event;

    /** {@code null} once the member is deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Participant participant;

    @Column(length = NAME_LENGTH, nullable = false)
    private String name;

    @Column(name = "member_status", length = MemberStatus.NAME_LENGTH)
    private String memberStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "voting_reason", length = 15, nullable = false)
    private VotingRights.Reason votingReason;

    /** Only within the waiting period. */
    @Column(name = "eligible_from")
    private LocalDate eligibleFrom;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt = Instant.now();

    /** With an own device; else an event administrator entered the member, who votes outside of the application. */
    @Column(name = "self_joined", nullable = false)
    private boolean selfJoined;

    /** At least once with an own device, so being on the list is no mistake of whoever entered them. */
    @ColumnDefault("false")
    @Column(name = "ever_self_joined", nullable = false)
    private boolean everSelfJoined;

    /** The last moment they were entered by an event administrator, before joining with an own device. */
    @Column(name = "outside_until")
    private Instant outsideUntil;

    /** The event administrator who entered the member. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "added_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User addedBy;

    /** {@code null}: present. */
    @Column(name = "left_at")
    private Instant leftAt;

    public boolean isPresent() {
        return leftAt == null;
    }

    /** At any time between two moments. Asked while the second one is now; only the last time of leaving is known. */
    public boolean wasPresent(Instant from, Instant until) {
        return !joinedAt.isAfter(until) && (leftAt == null || !leftAt.isBefore(from));
    }

    /** With the own device from now on, except in polls that are open already: there they may have voted by hand. */
    public void joinWithDevice() {
        if (!selfJoined && addedBy != null) {
            outsideUntil = isPresent() ? Instant.now() : leftAt;
        }
        selfJoined = true;
        everSelfJoined = true;
        leftAt = null;
    }

    /** Whether they vote outside of the application in a poll opened at that moment. */
    public boolean votesOutside(Instant openedAt) {
        return !selfJoined || (outsideUntil != null && outsideUntil.isAfter(openedAt));
    }

    /** Present and with a vote of their own. */
    public boolean mayVote() {
        return isPresent() && votingReason == VotingRights.Reason.ELIGIBLE;
    }

    public boolean isOf(Participant member) {
        return member != null && participant != null && participant.getId().equals(member.getId());
    }

    /** Keeps status and right to vote of the member as the rules say for that day. */
    public void check(Participant member, VotingRights rights, LocalDate day) {
        VotingRights.Result result = rights.of(member, day);
        memberStatus = member.getMemberStatus();
        votingReason = result.reason();
        eligibleFrom = result.eligibleFrom();
    }
}
