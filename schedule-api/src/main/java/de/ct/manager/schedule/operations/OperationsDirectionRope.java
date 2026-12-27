package de.ct.manager.schedule.operations;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.winch.WinchRope;
import de.ct.manager.schedule.winch.WinchRopePosition;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Which rope gives the position its name in the direction (V4.45); only read while the names follow the direction. What is counted stays with {@code WinchRope#ropePosition}. */
@Entity
@Table(name = "operations_direction_rope", uniqueConstraints = {
    @UniqueConstraint(name = "operations_direction_rope_rope_unique", columnNames = { "direction_id", "rope_id" }),
    @UniqueConstraint(name = "operations_direction_rope_position_unique", columnNames = { "direction_id", "rope_position_id" }) })
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationsDirectionRope extends AbstractTenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "direction_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private OperationsDirection direction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rope_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchRope rope;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rope_position_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchRopePosition ropePosition;
}
