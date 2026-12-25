package de.ct.manager.schedule.operations;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** A sector of the airspace a flight director gets released for the flight operations (V4.45). */
@Entity
@Table(name = "operations_sector")
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationsSector extends AbstractTenantEntity {

    /** Unique ignoring case. */
    @Column(length = 100, nullable = false)
    private String name;

    @Column(length = 500)
    private String description;

    /** Order in the settings and in the flight operations, from 0. */
    @Column(nullable = false)
    private int position;
}
