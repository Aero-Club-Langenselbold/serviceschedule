package de.ct.manager.schedule.maintenance;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * The order of two tasks of the same aircraft or event: the task can only be worked on once the prerequisite is done, e.g.
 * "Sitzwanne einbauen" after "Sitzwanne ausbauen". The rules are in {@link TaskPrerequisites}.
 */
@Entity
@Table(name = "maintenance_task_prerequisite", uniqueConstraints = @UniqueConstraint(name = "uk_maintenance_task_prerequisite",
        columnNames = { "task_id", "prerequisite_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceTaskPrerequisite extends AbstractTenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceTask task;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prerequisite_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceTask prerequisite;
}
