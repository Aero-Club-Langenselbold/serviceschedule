package de.ct.manager.schedule.logbook;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.maintenance.MaintenanceInventoryItem;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Material of the inventory used for a logbook entry. Name and unit are kept, so the entry still reads after the item
 * was deleted (item null). {@code quantity} is set for items counted as COUNT and was booked out of the stock.
 */
@Entity
@Table(name = "maintenance_logbook_material")
@Data
@EqualsAndHashCode(callSuper = true)
public class LogbookMaterial extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entry_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private LogbookEntry entry;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceInventoryItem item;

    @Column(name = "item_name", length = 255, nullable = false)
    private String itemName;

    @Column(length = 30)
    private String unit;

    @Column
    private Integer quantity;

    @Column(nullable = false)
    private int position;
}
