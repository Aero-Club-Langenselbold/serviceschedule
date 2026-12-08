package de.ct.manager.schedule.winch;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.maintenance.InventoryCounting;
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
 * Material of the inventory used for an incident (e.g. a new weak link). Name and unit are kept, so the line still
 * reads after the item was deleted; quantity is set for items counted as COUNT and was booked out of the stock.
 */
@Entity
@Table(name = "winch_incident_material")
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchIncidentMaterial extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incident_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchIncident incident;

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

    /**
     * Compound material that does not work with another line of the incident, as found when it was recorded (see
     * {@link de.ct.manager.schedule.maintenance.InventoryCompatibility}).
     */
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean incompatible;

    /** Units booked out of the stock for this line (0 for LEVEL items and lines whose item was deleted). */
    public int booked() {
        return item != null && item.getCounting() == InventoryCounting.COUNT && quantity != null ? quantity : 0;
    }

    /** "3 Stk Sollbruchstelle", or just the name for items counted as LEVEL. */
    public String label() {
        return quantity == null ? itemName : quantity + (unit == null ? "" : " " + unit) + " " + itemName;
    }
}
