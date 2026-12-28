package de.ct.manager.schedule.event;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.OptimisticLock;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * An event of the club, e.g. a general meeting. What changes along with the attendance is left out of the optimistic
 * locking, so nobody editing the event gets a conflict when a member joins; therefore only changed columns are written.
 */
@Entity
@DynamicUpdate
@Table(name = "club_event", uniqueConstraints = @UniqueConstraint(name = "club_event_join_code_unique", columnNames = { "tenant_id", "join_code" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEvent extends AbstractTenantEntity {

    public static final int NAME_LENGTH = 150;
    public static final int DESCRIPTION_LENGTH = 5000;
    public static final int LOCATION_LENGTH = 200;
    public static final int PERSON_LENGTH = 150;
    public static final int CONVOCATION_LENGTH = 500;
    public static final int PROCEEDINGS_LENGTH = 10000;

    /** Never changes. */
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'MEETING'")
    @Column(length = 10, nullable = false, updatable = false)
    private EventKind kind = EventKind.MEETING;

    @Column(length = NAME_LENGTH, nullable = false)
    private String name;

    /** E.g. the agenda of a meeting, only for participants and event administrators; the one of an activity is for every member. */
    @Column(length = DESCRIPTION_LENGTH)
    private String description;

    /** Wall clock time of the club, as {@link #endsAt}. */
    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at")
    private LocalDateTime endsAt;

    @Column(length = LOCATION_LENGTH)
    private String location;

    /** Of a meeting; the one of an activity follows its dates ({@link EventAccess#status}) and this stays PLANNED. */
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'PLANNED'")
    @Column(length = 10, nullable = false)
    private EventStatus status = EventStatus.PLANNED;

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'CODE'")
    @Column(name = "join_mode", length = 10, nullable = false)
    private JoinMode joinMode = JoinMode.CODE;

    /** See {@link JoinCode}; {@code null} once the event has ended. */
    @Column(name = "join_code", length = JoinCode.LENGTH)
    private String joinCode;

    /** Casts the common vote of the youth; any member, also a grown-up one. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "youth_representative_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @OptimisticLock(excluded = true)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Participant youthRepresentative;

    /** {@code null}, as {@link #quorumValue}: the event has no quorum. */
    @Enumerated(EnumType.STRING)
    @Column(name = "quorum_type", length = 10)
    private QuorumType quorumType;

    @Column(name = "quorum_value")
    private Integer quorumValue;

    // --- activities only

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "type_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ClubEventType type;

    /** Final: registrations are closed, the board stays. */
    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    /** Members register without invitation. */
    @ColumnDefault("false")
    @Column(name = "self_registration", nullable = false)
    private boolean selfRegistration;

    /** The last day members answer or register; {@code null}: until the start. */
    @Column(name = "registration_until")
    private LocalDate registrationUntil;

    /** With the people they bring; {@code null}: no limit. */
    @Column(name = "max_participants")
    private Integer maxParticipants;

    /** Accounts that manage this activity without the right to manage events. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "club_event_organizer", joinColumns = @JoinColumn(name = "event_id"), inverseJoinColumns = @JoinColumn(name = "user_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @OptimisticLock(excluded = true)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<User> organizers = new HashSet<>();

    // --- for the minutes

    @Column(length = PERSON_LENGTH)
    private String chairperson;

    @Column(name = "minute_taker", length = PERSON_LENGTH)
    private String minuteTaker;

    /** How and when the members were invited. */
    @Column(length = CONVOCATION_LENGTH)
    private String convocation;

    /** The meeting was convened as the bylaws ask for. */
    @ColumnDefault("false")
    @Column(name = "duly_convened", nullable = false)
    private boolean dulyConvened;

    /** The agenda was part of the invitation. */
    @ColumnDefault("false")
    @Column(name = "agenda_announced", nullable = false)
    private boolean agendaAnnounced;

    /** What happened besides the votes. */
    @Column(length = PROCEEDINGS_LENGTH)
    private String proceedings;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    // --- kept on ending

    /** The votes of the club on that day, see {@link VotingRights#votes}. */
    @Column(name = "final_votes")
    private Integer finalVotes;

    /** How many of them had to be present; {@code null}: the event had no quorum. */
    @Column(name = "final_quorum")
    private Integer finalQuorum;

    // --- afterwards; without one of them an ended event is never deleted by itself

    /** The final minutes were downloaded for the first time. */
    @OptimisticLock(excluded = true)
    @Column(name = "protocol_saved_at")
    private Instant protocolSavedAt;

    /** An event administrator decided to do without them. */
    @OptimisticLock(excluded = true)
    @Column(name = "protocol_waived_at")
    private Instant protocolWaivedAt;

    /** See {@link EventReminders}; {@code null}: not since the last change. */
    @OptimisticLock(excluded = true)
    @Column(name = "reminded_on")
    private LocalDate remindedOn;

    /** The last change, for the deletion of events that were never ended. */
    @OptimisticLock(excluded = true)
    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt = Instant.now();

    public boolean isActivity() {
        return kind == EventKind.ACTIVITY;
    }
}
