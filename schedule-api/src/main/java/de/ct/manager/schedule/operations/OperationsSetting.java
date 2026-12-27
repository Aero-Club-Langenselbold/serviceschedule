package de.ct.manager.schedule.operations;

import org.hibernate.annotations.ColumnDefault;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** The operations settings of a club ("Betriebseinstellungen"), one row per club (V4.43, new-club.sql). */
@Entity
@Table(name = "operations_setting",
        uniqueConstraints = @UniqueConstraint(name = "operations_setting_tenant_unique", columnNames = { "tenant_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationsSetting extends AbstractTenantEntity {

    /** The names of the winch ropes at their positions ("links", "rechts") change with the operating direction; else every rope keeps its name. */
    @ColumnDefault("false")
    @Column(name = "rope_positions_follow_direction", nullable = false)
    private boolean ropePositionsFollowDirection;
}
