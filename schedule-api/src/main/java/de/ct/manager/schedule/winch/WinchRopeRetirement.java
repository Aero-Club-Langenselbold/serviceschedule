package de.ct.manager.schedule.winch;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * The retirement of a rope ("Seil ausbuchen"): its totals as they were when it was taken out of service, for the
 * statistics. usedFrom: the day it was put into service, else its first day with launches or incidents (null if it never
 * had any); usedTo: the day of the retirement. successor: the new rope put in its place.
 */
@Entity
@Table(name = "winch_rope_retirement")
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchRopeRetirement extends AbstractPersistentEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rope_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchRope rope;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "successor_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchRope successor;

    @Column(name = "rope_name", length = 100, nullable = false)
    private String ropeName;

    private LocalDate usedFrom;

    @Column(nullable = false)
    private LocalDate usedTo;

    /** Days with launches or incidents of the rope. */
    @Column(nullable = false)
    private int days;

    /** The total of launches (offset included). */
    @Column(nullable = false)
    private int launches;

    @Column(length = 500)
    private String comment;

    @Column(nullable = false)
    private Instant retiredAt = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "retired_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User retiredBy;

    /** The incidents by type, in the order of the types. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "winch_rope_retirement_incident", joinColumns = @JoinColumn(name = "retirement_id"))
    @OrderColumn(name = "position")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private List<WinchRetiredIncidents> incidents = new ArrayList<>();
}
