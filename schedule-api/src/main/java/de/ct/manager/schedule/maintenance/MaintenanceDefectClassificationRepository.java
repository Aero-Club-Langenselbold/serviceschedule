package de.ct.manager.schedule.maintenance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceDefectClassificationRepository extends JpaRepository<MaintenanceDefectClassification, String> {

    List<MaintenanceDefectClassification> findAllByOrderByPositionAscNameAsc();

    /** Before a classification is deleted (the test schema of Hibernate does not set null like the migration). */
    @Modifying
    @Query("UPDATE MaintenanceDefect d SET d.classification = null WHERE d.classification = :classification")
    void unlinkDefects(MaintenanceDefectClassification classification);

    /** Defects per classification (only the ones that have any). */
    @Query("SELECT d.classification.id AS classificationId, COUNT(d) AS total FROM MaintenanceDefect d WHERE d.classification IS NOT NULL GROUP BY d.classification.id")
    List<DefectCount> countDefects();

    interface DefectCount {

        String getClassificationId();

        long getTotal();
    }
}
