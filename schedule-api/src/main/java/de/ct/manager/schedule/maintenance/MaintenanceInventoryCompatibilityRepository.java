package de.ct.manager.schedule.maintenance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceInventoryCompatibilityRepository extends JpaRepository<MaintenanceInventoryCompatibility, String> {

    /** The links of an item, whichever side it is stored on. */
    @Query("SELECT c FROM MaintenanceInventoryCompatibility c WHERE c.item.id = :itemId OR c.otherItem.id = :itemId")
    List<MaintenanceInventoryCompatibility> findAllOf(String itemId);

    /** Every link as the pair of ids. */
    @Query("SELECT c.item.id AS itemId, c.otherItem.id AS otherItemId FROM MaintenanceInventoryCompatibility c")
    List<Pair> findAllPairs();

    interface Pair {
        String getItemId();

        String getOtherItemId();
    }
}
