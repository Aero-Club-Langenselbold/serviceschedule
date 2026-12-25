package de.ct.manager.schedule.operations;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** An operating direction of the airfield (e.g. runway "25"), chosen for the flight operations of a day (V4.45). */
@Entity
@Table(name = "operations_direction")
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationsDirection extends AbstractTenantEntity {

    /** e.g. "25" or "07"; unique ignoring case. */
    @Column(length = 20, nullable = false)
    private String name;

    /** Order in the settings and in the flight operations, from 0. */
    @Column(nullable = false)
    private int position;
}
