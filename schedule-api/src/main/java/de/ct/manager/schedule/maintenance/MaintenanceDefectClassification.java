package de.ct.manager.schedule.maintenance;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * A classification of defects, e.g. "Lackschäden", "Unklar" or "Piloteninfos", kept by maintenance administrators. Choosing
 * one when reporting or editing a defect presets its {@link #priority} in the form; the priority of the defect stays its own.
 */
@Entity
@Table(name = "maintenance_defect_classification",
        uniqueConstraints = @UniqueConstraint(name = "maintenance_defect_classification_name_unique", columnNames = { "tenant_id", "name" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceDefectClassification extends AbstractTenantEntity {

    @Column(length = 100, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private DefectPriority priority = DefectPriority.NORMAL;

    @Column(nullable = false)
    private int position;
}
