package de.ct.manager.schedule.flightops;

import java.time.Instant;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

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
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Something that happened in the flight operations of a day (V4.47). Events are only ever added, never changed or
 * deleted (the database refuses it to the application): a mistake is corrected by a {@link FlightOpsEventType#CORRECTED}
 * event that refers to the original. Names are kept as they were when it happened.
 */
@Entity
@Immutable
@Table(name = "flight_ops_event")
@Data
@EqualsAndHashCode(callSuper = true)
public class FlightOpsEvent extends AbstractTenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "day_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private FlightOpsDay day;

    /** The order of the events of the day, from 0. */
    @Column(nullable = false)
    private int seq;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private FlightOpsEventType type;

    /** When it happened, as the flight director says. */
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** When it was entered. */
    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    /** Null: written by the application. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User recordedBy;

    @Column(name = "recorded_by_name", length = 200)
    private String recordedByName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "director_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User director;

    @Column(name = "director_name", length = 200)
    private String directorName;

    /** Of INSTRUCTOR_SET and SECOND_INSTRUCTOR_SET; null: nobody any more. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "instructor_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User instructor;

    @Column(name = "instructor_name", length = 200)
    private String instructorName;

    @Column(name = "direction_id", length = 36)
    private String directionId;

    @Column(name = "direction_name", length = 20)
    private String directionName;

    @Column(name = "sector_id", length = 36)
    private String sectorId;

    @Column(name = "sector_name", length = 100)
    private String sectorName;

    /** Null: ground. */
    @Column(name = "lower_altitude")
    private Integer lowerAltitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "lower_unit", length = 10)
    private AltitudeUnit lowerUnit;

    @Column(name = "upper_altitude")
    private Integer upperAltitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "upper_unit", length = 10)
    private AltitudeUnit upperUnit;

    @Column(length = 200)
    private String contact;

    /** The release a withdrawal ends, the event a correction corrects. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refers_to_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private FlightOpsEvent refersTo;

    /** A correction that takes the event back. */
    @Column(nullable = false)
    private boolean voided;

    /** A release withdrawn by ending the operations or by the end of the day. */
    @Column(nullable = false)
    private boolean automatic;

    @Column(length = 500)
    private String comment;
}
