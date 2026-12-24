package de.ct.manager.schedule.maintenance;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceDefectPhotoContentRepository extends JpaRepository<MaintenanceDefectPhotoContent, String> {

    Optional<MaintenanceDefectPhotoContent> findByPhoto(MaintenanceDefectPhoto photo);

    /** Before its photo is deleted. */
    @Modifying
    @Query("DELETE FROM MaintenanceDefectPhotoContent c WHERE c.photo = :photo")
    void deleteByPhoto(MaintenanceDefectPhoto photo);
}
