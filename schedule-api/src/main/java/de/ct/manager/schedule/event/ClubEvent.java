package de.ct.manager.schedule.event;

import java.time.Instant;
import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** An event of the club, e.g. a general meeting. */
@Entity
@Table(name = "club_event")
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEvent extends AbstractTenantEntity {

    public static final int NAME_LENGTH = 150;
    public static final int DESCRIPTION_LENGTH = 5000;
    public static final int LOCATION_LENGTH = 200;
    public static final int PERSON_LENGTH = 150;
    public static final int CONVOCATION_LENGTH = 500;
    public static final int PROCEEDINGS_LENGTH = 10000;

    @Column(length = NAME_LENGTH, nullable = false)
    private String name;

    /** E.g. the agenda; only for participants and event administrators. */
    @Column(length = DESCRIPTION_LENGTH)
    private String description;

    /** Wall clock time of the club, as {@link #endsAt}. */
    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at")
    private LocalDateTime endsAt;

    @Column(length = LOCATION_LENGTH)
    private String location;

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'DRAFT'")
    @Column(length = 10, nullable = false)
    private EventStatus status = EventStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'CODE'")
    @Column(name = "join_mode", length = 10, nullable = false)
    private JoinMode joinMode = JoinMode.CODE;

    /** {@code null}, as {@link #quorumValue}: the event has no quorum. */
    @Enumerated(EnumType.STRING)
    @Column(name = "quorum_type", length = 10)
    private QuorumType quorumType;

    @Column(name = "quorum_value")
    private Integer quorumValue;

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

    /** The last change, for the deletion of events that were never ended. */
    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt = Instant.now();
}
