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
 * The order of two templates: a task created from the template waits for the one created from the prerequisite on the same
 * board. The rules are in {@link TemplatePrerequisites}.
 */
@Entity
@Table(name = "maintenance_template_prerequisite", uniqueConstraints = @UniqueConstraint(name = "uk_maintenance_template_prerequisite",
        columnNames = { "template_id", "prerequisite_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceTemplatePrerequisite extends AbstractTenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceTemplate template;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prerequisite_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceTemplate prerequisite;
}
