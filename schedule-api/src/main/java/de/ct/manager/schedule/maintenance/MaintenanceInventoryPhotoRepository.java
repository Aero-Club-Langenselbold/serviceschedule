package de.ct.manager.schedule.maintenance;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceInventoryPhotoRepository extends JpaRepository<MaintenanceInventoryPhoto, String> {

    Optional<MaintenanceInventoryPhoto> findByItemId(String itemId);

    /** Item id and photo id of every photo of the club (no content). */
    @Query("SELECT p.item.id AS itemId, p.id AS photoId FROM MaintenanceInventoryPhoto p")
    List<PhotoOfItem> findAllPhotoIds();

    interface PhotoOfItem {

        String getItemId();

        String getPhotoId();
    }
}
