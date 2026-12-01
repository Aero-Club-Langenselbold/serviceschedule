package de.ct.manager.schedule.winch;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** The number of winch launches of a rope on a day; a rope without launches on a day has no row. */
@Entity
@Table(name = "winch_launch_count", uniqueConstraints = @UniqueConstraint(columnNames = { "day_id", "rope_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchLaunchCount extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "day_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchDay day;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rope_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchRope rope;

    @Column(nullable = false)
    private int launches;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User updatedBy;

    @Column
    private Instant updatedAt;
}
