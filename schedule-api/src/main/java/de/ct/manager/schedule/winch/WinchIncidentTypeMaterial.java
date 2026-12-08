package de.ct.manager.schedule.winch;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.maintenance.MaintenanceInventoryItem;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** An item of the inventory that may be used to fix an incident of a type; a type without any allows every item. */
@Entity
@Table(name = "winch_incident_type_material", uniqueConstraints = @UniqueConstraint(name = "uk_winch_incident_type_material",
        columnNames = { "type_id", "item_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchIncidentTypeMaterial extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "type_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchIncidentType type;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceInventoryItem item;
}
