package de.ct.manager.schedule.maintenance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceInventoryPhotoContentRepository extends JpaRepository<MaintenanceInventoryPhotoContent, String> {

    /** The image alone (a list: empty without content). */
    @Query("SELECT c.data FROM MaintenanceInventoryPhotoContent c WHERE c.photo.id = :photoId")
    List<byte[]> findData(String photoId);

    /** The small version alone; the list holds null when there is none. */
    @Query("SELECT c.thumbnail FROM MaintenanceInventoryPhotoContent c WHERE c.photo.id = :photoId")
    List<byte[]> findThumbnail(String photoId);

    /** Before its photo is deleted (the photo row goes right after it, the unique item id needs it gone). */
    @Modifying
    @Query("DELETE FROM MaintenanceInventoryPhotoContent c WHERE c.photo = :photo")
    void deleteByPhoto(MaintenanceInventoryPhoto photo);
}
