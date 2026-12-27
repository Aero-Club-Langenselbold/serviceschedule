package de.ct.manager.schedule.winch;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Where a rope of the winch lies, e.g. "links" or "rechts" (V4.45): fixed ({@code WinchRope#ropePosition}), so launches
 * and incidents always belong to the position. The name shown there may follow the operating direction
 * ({@code OperationsDirectionRope}), see {@code RopePlaces}.
 */
@Entity
@Table(name = "winch_rope_position")
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchRopePosition extends AbstractTenantEntity {

    /** Unique ignoring case. */
    @Column(length = 50, nullable = false)
    private String name;

    @Column(nullable = false)
    private int position;
}
