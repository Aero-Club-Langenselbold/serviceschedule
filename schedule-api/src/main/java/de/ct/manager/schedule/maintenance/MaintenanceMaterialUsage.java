package de.ct.manager.schedule.maintenance;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.user.User;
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
 * Material of the inventory used for a task or a defect (exactly one of both). Name and unit are kept, so the line
 * still reads after the item was deleted (item null). {@code quantity} is set for items counted as COUNT and was booked
 * out of the stock.
 */
@Entity
@Table(name = "maintenance_material_usage")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceMaterialUsage extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceTask task;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "defect_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceDefect defect;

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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "used_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User usedBy;

    @Column(name = "used_at", nullable = false)
    private Instant usedAt = Instant.now();

    /** Units booked out of the stock for this line (0 for LEVEL items and lines whose item was deleted). */
    public int booked() {
        return item != null && item.getCounting() == InventoryCounting.COUNT && quantity != null ? quantity : 0;
    }

    /** "3 l Motoröl", or just the name for items counted as LEVEL; written into activity logs. */
    public String label() {
        return quantity == null ? itemName : quantity + (unit == null ? "" : " " + unit) + " " + itemName;
    }
}
