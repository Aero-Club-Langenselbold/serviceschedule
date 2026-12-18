package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * A poll of an event: DRAFT → OPEN → CLOSED, never back. The votes are not part of it, see {@link VoteStore}: whoever has a
 * poll at hand does not have the votes. Once closed, its result is established ({@link #resultAt}), at once or after the
 * votes outside of the application were entered; before that nobody sees any numbers.
 */
@Entity
@Table(name = "club_event_poll")
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEventPoll extends AbstractTenantEntity {

    public static final int QUESTION_LENGTH = 500;
    public static final int DESCRIPTION_LENGTH = 2000;
    public static final int MIN_SECONDS = 30;
    public static final int MAX_SECONDS = 24 * 60 * 60;

    public enum Type {
        /** By name; can be changed while the poll is open. */
        PUBLIC,
        /** Final, nobody can tell who chose what. */
        ANONYMOUS
    }

    public enum AnswerType {
        YES_NO, CUSTOM
    }

    public enum Status {
        DRAFT, OPEN, CLOSED
    }

    public enum CloseReason {
        MANUAL, TIME_LIMIT, EVENT_ENDED
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ClubEvent event;

    @Column(nullable = false)
    private int position;

    /** The motion it decides on; chosen while it is a draft. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "motion_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ClubEventMotion motion;

    @Column(length = QUESTION_LENGTH, nullable = false)
    private String question;

    @Column(length = DESCRIPTION_LENGTH)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(length = 10, nullable = false)
    private Type type;

    @Enumerated(EnumType.STRING)
    @Column(name = "answer_type", length = 10, nullable = false)
    private AnswerType answerType;

    @ElementCollection
    @CollectionTable(name = "club_event_poll_option", joinColumns = @JoinColumn(name = "poll_id"))
    @OrderColumn(name = "position")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<PollOption> options = new ArrayList<>();

    /** How many answers a ballot may choose. */
    @ColumnDefault("1")
    @Column(name = "max_choices", nullable = false)
    private int maxChoices = 1;

    /** {@code null}: open until it is closed by hand. */
    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    /** Attendees without a vote in this poll (§ 34 BGB). */
    @ElementCollection
    @CollectionTable(name = "club_event_poll_exclusion", joinColumns = @JoinColumn(name = "poll_id"))
    @Column(name = "attendee_id", length = 36, nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<String> exclusions = new HashSet<>();

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'DRAFT'")
    @Column(length = 10, nullable = false)
    private Status status = Status.DRAFT;

    // --- kept on opening

    /** The youth has one vote together in this poll. */
    @ColumnDefault("false")
    @Column(name = "youth_vote", nullable = false)
    private boolean youthVote;

    /** The votes that were present. */
    @Column(name = "quorum_votes")
    private Integer quorumVotes;

    /** {@code null}: the event has no quorum. */
    @Column(name = "quorum_needed")
    private Integer quorumNeeded;

    @Column(name = "opened_at")
    private Instant openedAt;

    /** Votes after it are refused, also before the job has closed the poll. */
    @Column(name = "closes_at")
    private Instant closesAt;

    // --- kept on closing

    @Column(name = "closed_at")
    private Instant closedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "close_reason", length = 15)
    private CloseReason closeReason;

    /** The votes there were while the poll was open. */
    @Column(name = "entitled_votes")
    private Integer entitledVotes;

    /** How many of them could only be cast outside of the application. */
    @Column(name = "external_limit")
    private Integer externalLimit;

    // --- the result

    @Column(name = "external_ballots")
    private Integer externalBallots;

    /** All ballots, the ones outside of the application included. */
    @Column(name = "ballots")
    private Integer ballots;

    /** {@code null}: nobody knows the result yet. */
    @Column(name = "result_at")
    private Instant resultAt;

    /** The votes outside of the application were entered anew afterwards. */
    @Column(name = "corrected_at")
    private Instant correctedAt;

    public boolean isAnonymous() {
        return type == Type.ANONYMOUS;
    }

    public boolean isExpired(Instant now) {
        return closesAt != null && !now.isBefore(closesAt);
    }
}
