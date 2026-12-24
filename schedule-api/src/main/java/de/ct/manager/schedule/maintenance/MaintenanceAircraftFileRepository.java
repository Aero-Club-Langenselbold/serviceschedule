package de.ct.manager.schedule.maintenance;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MaintenanceAircraftFileRepository extends JpaRepository<MaintenanceAircraftFile, String> {

    Optional<MaintenanceAircraftFile> findByAircraftIdAndKind(String aircraftId, AircraftFileKind kind);

    /** Every file of the club with its aircraft id (no content). */
    List<MaintenanceAircraftFile> findAllBy();
}
