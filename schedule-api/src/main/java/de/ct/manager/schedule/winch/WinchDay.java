package de.ct.manager.schedule.winch;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.OptimisticLock;

import de.ct.manager.schedule.operations.OperationsDirection;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * The page of the winch book for one day, created with the first entry of that day. It holds the general remark of the
 * day and the winch drivers: everybody who wrote something into it on that day.
 */
@Entity
@Table(name = "winch_day",
        uniqueConstraints = @UniqueConstraint(name = "winch_day_date_unique", columnNames = { "tenant_id", "day_date" }))
@DynamicUpdate // the direction and the remark are written independently of each other
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchDay extends AbstractTenantEntity {

    @Column(name = "day_date", nullable = false)
    private LocalDate date;

    @Column(length = 4000)
    private String remark;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "remark_updated_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User remarkUpdatedBy;

    @Column
    private Instant remarkUpdatedAt;

    /**
     * The operating direction the winch driver set for the day; it goes before the one of the flight director for the
     * positions of the ropes. Null without, also once the direction was removed from the settings (the name stays).
     */
    @OptimisticLock(excluded = true)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "direction_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private OperationsDirection direction;

    @OptimisticLock(excluded = true)
    @Column(length = 20)
    private String directionName;

    @OptimisticLock(excluded = true)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "direction_set_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User directionSetBy;

    @OptimisticLock(excluded = true)
    @Column
    private Instant directionSetAt;

    // being a driver is no change of the remark, so it does not count for its optimistic locking
    @OptimisticLock(excluded = true)
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "winch_day_driver", joinColumns = @JoinColumn(name = "day_id"), inverseJoinColumns = @JoinColumn(name = "user_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<User> drivers = new HashSet<>();
}
