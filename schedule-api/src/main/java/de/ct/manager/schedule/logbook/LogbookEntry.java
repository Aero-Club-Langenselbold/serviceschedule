package de.ct.manager.schedule.logbook;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.flightops.FlightOpsDay;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.maintenance.MaintenanceDefect;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.winch.WinchDay;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * An entry of the logbook: a repair or maintenance work done on an aircraft or other equipment on a day, an incident
 * (with or without equipment, see {@link LogbookKind#allowsNoEquipment()}), a day of the winch book (written and kept up to date by the winch book, see {@link #winchDay}) or a record of the equipment that
 * was changed or deleted (written by {@link LogbookChanges}).
 */
@Entity
@Table(name = "maintenance_logbook_entry")
@Data
@EqualsAndHashCode(callSuper = true)
public class LogbookEntry extends AbstractTenantEntity {

    /** The equipment; null for entries without equipment (V4.42). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aircraft_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceAircraft aircraft;

    /**
     * The day of the winch book this entry shows; null for entries written in the logbook. Such an entry is written by
     * the winch book only and removed with the day.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "winch_day_id", unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchDay winchDay;

    /**
     * The day of the flight operations this entry shows; null for every other entry. Written by the flight operations
     * only, the UI shows the events of the day.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "flight_ops_day_id", unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private FlightOpsDay flightOpsDay;

    @Column(name = "entry_date", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private LogbookKind kind;

    /** What was done, in a few words. */
    @Column(length = 200, nullable = false)
    private String summary;

    @Column(columnDefinition = "TEXT")
    private String details;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User createdBy;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User updatedBy;

    @Column
    private Instant updatedAt;

    /** Written by the winch book: an incident of the day used material that does not work together. */
    @ColumnDefault("false")
    @Column(name = "incompatible_material", nullable = false)
    private boolean incompatibleMaterial;

    /** Entries of the kind {@link LogbookKind#CHANGE}: what happened; null for every other entry. */
    @Enumerated(EnumType.STRING)
    @Column(name = "change_action", length = 30)
    private LogbookChangeAction changeAction;

    /**
     * Entries of the kind {@link LogbookKind#CHANGE}: the lines of the change as JSON (a list of
     * {@link LogbookChanges.Line}), written and read by {@link LogbookChanges} only.
     */
    @Column(name = "change_lines", columnDefinition = "TEXT")
    private String changeLines;

    /** The people who did the work. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "maintenance_logbook_performer",
            joinColumns = @JoinColumn(name = "entry_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @BatchSize(size = 50)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<User> performers = new HashSet<>();

    /**
     * The defects the work was about, all of the same aircraft. The link rows of a deleted defect are removed by the
     * database (and explicitly by {@link LogbookEntryRepository#deleteDefectLinks}, for the schema Hibernate creates).
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "maintenance_logbook_defect",
            joinColumns = @JoinColumn(name = "entry_id"),
            inverseJoinColumns = @JoinColumn(name = "defect_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @BatchSize(size = 50)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<MaintenanceDefect> defects = new HashSet<>();

    @OneToMany(mappedBy = "entry", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @BatchSize(size = 50)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<LogbookMaterial> materials = new ArrayList<>();

    /** Written by the winch book, not in the logbook. */
    public boolean isFromWinchBook() {
        return winchDay != null;
    }

    /** Written by the flight operations, not in the logbook. */
    public boolean isFromFlightOps() {
        return flightOpsDay != null;
    }

    /** Written by the application when a record of the equipment was changed or deleted; nobody changes it. */
    public boolean isChangeRecord() {
        return kind == LogbookKind.CHANGE;
    }
}
