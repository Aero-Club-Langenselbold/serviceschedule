package de.ct.manager.schedule.maintenance;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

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

/**
 * Compound material: two items of the inventory that work together (e.g. nut A only with bolt B). The link is symmetric
 * and stored once, the item with the smaller id first ({@link InventoryCompatibility#link}); it is not transitive.
 */
@Entity
@Table(name = "maintenance_inventory_compatibility", uniqueConstraints = @UniqueConstraint(name = "uk_maintenance_inventory_compatibility",
        columnNames = { "item_id", "other_item_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceInventoryCompatibility extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceInventoryItem item;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "other_item_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceInventoryItem otherItem;
}
