package de.ct.manager.schedule.maintenance;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** A consumable or spare part in the workshop stock. */
@Entity
@Table(name = "maintenance_inventory_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceInventoryItem extends AbstractTenantEntity {

    @Column(length = 255, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private InventoryKind kind = InventoryKind.CONSUMABLE;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private InventoryCounting counting = InventoryCounting.COUNT;

    /** The whole stock: for items counted in units the sum of {@link #stocks} (if there are any), else the fill level. */
    @Column(nullable = false)
    private int quantity;

    /**
     * Storage locations in the order the administrators gave them (names unique ignoring case). Empty: the stock has
     * no location. Booking out takes from the first location that has stock, booking back goes to the first one.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "maintenance_inventory_stock", joinColumns = @JoinColumn(name = "item_id"))
    @OrderColumn(name = "position")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private List<InventoryStock> stocks = new ArrayList<>();

    @Column
    private Integer minQuantity;

    @Column(length = 30)
    private String unit;

    @Column(columnDefinition = "TEXT")
    private String comment;

    // master data ("Artikelstamm"): where the item is ordered and what it costs

    @Column(length = 255)
    private String supplier;

    @Column(name = "supplier_phone", length = 50)
    private String supplierPhone;

    /** Always http(s) (normalised by the service), so the UI may link it. */
    @Column(name = "supplier_website", length = 500)
    private String supplierWebsite;

    @Column(name = "article_number", length = 100)
    private String articleNumber;

    /** Price of one unit (or one container of a fill level) in euro. */
    @Column(precision = 10, scale = 2)
    private BigDecimal price;

    /** Category of the aircraft/equipment the item fits; required for spare parts, null = a consumable for everything. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EquipmentCategory category;

    /** Types of the category the item fits, empty means every aircraft/equipment of the category. Always empty without category. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "maintenance_inventory_item_aircraft_type", joinColumns = @JoinColumn(name = "item_id"))
    @Column(name = "aircraft_type", length = 100, nullable = false)
    private Set<String> aircraftTypes = new HashSet<>();

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /**
     * Whether the item may be used on the aircraft/equipment: consumables without category always, others of their category
     * and types; without equipment (null) only consumables without category.
     */
    public boolean fits(MaintenanceAircraft aircraft) {
        return category == null && kind != InventoryKind.SPARE_PART
                || aircraft != null && category == aircraft.getCategory() && (aircraftTypes.isEmpty() || aircraftTypes.contains(aircraft.getType()));
    }

    /** Whether the stock is kept per location: items counted in units with at least one location. */
    public boolean hasLocatedStock() {
        return counting == InventoryCounting.COUNT && !stocks.isEmpty();
    }

    /** The location of that name (ignoring case and surrounding spaces), or null. */
    public InventoryStock stockAt(String location) {
        if (location == null) {
            return null;
        }
        String wanted = location.strip();
        return stocks.stream().filter(stock -> stock.getLocation().equalsIgnoreCase(wanted)).findFirst().orElse(null);
    }

    /** Sets the whole stock to the sum of the locations (items counted in units with locations). */
    public void sumUpStocks() {
        if (hasLocatedStock()) {
            quantity = stocks.stream().mapToInt(InventoryStock::getQuantity).sum();
        }
    }

    public InventoryStockStatus getStatus() {
        if (quantity == 0) {
            return InventoryStockStatus.EMPTY;
        }
        if (counting == InventoryCounting.LEVEL) {
            return quantity == InventoryCounting.LEVEL_LOW ? InventoryStockStatus.LOW : InventoryStockStatus.OK;
        }
        return minQuantity != null && quantity < minQuantity ? InventoryStockStatus.LOW : InventoryStockStatus.OK;
    }
}
