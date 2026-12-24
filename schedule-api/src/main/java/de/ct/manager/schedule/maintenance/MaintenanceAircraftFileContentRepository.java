package de.ct.manager.schedule.maintenance;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceAircraftFileContentRepository extends JpaRepository<MaintenanceAircraftFileContent, String> {

    Optional<MaintenanceAircraftFileContent> findByFileId(String fileId);

    /** Before its file is deleted (the test schema of Hibernate does not cascade like the migration). */
    @Modifying
    @Query("DELETE FROM MaintenanceAircraftFileContent c WHERE c.file = :file")
    void deleteByFile(MaintenanceAircraftFile file);
}
