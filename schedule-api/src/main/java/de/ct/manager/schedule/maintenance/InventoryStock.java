package de.ct.manager.schedule.maintenance;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The stock of an inventory item in one storage location. For items counted in units the locations add up to the
 * stock of the item; fill levels only name their locations (quantity 0).
 */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InventoryStock {

    @Column(length = 255, nullable = false)
    private String location;

    @Column(nullable = false)
    private int quantity;
}
