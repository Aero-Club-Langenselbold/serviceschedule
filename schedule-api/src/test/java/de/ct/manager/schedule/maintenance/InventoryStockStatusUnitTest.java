package de.ct.manager.schedule.maintenance;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class InventoryStockStatusUnitTest {

    private static MaintenanceInventoryItem counted(int quantity, Integer minQuantity) {
        MaintenanceInventoryItem item = new MaintenanceInventoryItem();
        item.setCounting(InventoryCounting.COUNT);
        item.setQuantity(quantity);
        item.setMinQuantity(minQuantity);
        return item;
    }

    @Test
    void testAnItemIsOnlyLowBelowItsMinimum() {
        Assertions.assertThat(counted(1, 1).getStatus()).isEqualTo(InventoryStockStatus.OK);
        Assertions.assertThat(counted(5, 5).getStatus()).isEqualTo(InventoryStockStatus.OK);
        Assertions.assertThat(counted(4, 5).getStatus()).isEqualTo(InventoryStockStatus.LOW);
        Assertions.assertThat(counted(6, 5).getStatus()).isEqualTo(InventoryStockStatus.OK);
    }

    @Test
    void testEmptyAndNoMinimum() {
        Assertions.assertThat(counted(0, 1).getStatus()).isEqualTo(InventoryStockStatus.EMPTY);
        Assertions.assertThat(counted(0, null).getStatus()).isEqualTo(InventoryStockStatus.EMPTY);
        Assertions.assertThat(counted(1, null).getStatus()).isEqualTo(InventoryStockStatus.OK);
        Assertions.assertThat(counted(3, 0).getStatus()).isEqualTo(InventoryStockStatus.OK);
    }
}
