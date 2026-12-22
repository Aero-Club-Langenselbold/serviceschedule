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
 * A category of maintenance tasks, e.g. "Rumpf", "Tragflächen" or "Anhänger"; tasks and templates may name one. Not to be
 * confused with the {@link EquipmentCategory} of the aircraft/equipment a template applies to.
 */
@Entity
@Table(name = "maintenance_task_category", uniqueConstraints = @UniqueConstraint(name = "maintenance_task_category_name_unique", columnNames = { "tenant_id", "name" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceTaskCategory extends AbstractTenantEntity {

    @Column(length = 100, nullable = false)
    private String name;

    @Column(nullable = false)
    private int position;

    /** Tells the cards of the category apart on the board. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private TaskCategoryColor color = TaskCategoryColor.BLUE;
}
