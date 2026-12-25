package de.ct.manager.schedule.maintenance;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MaintenanceAircraftSchemaRepository extends JpaRepository<MaintenanceAircraftSchema, String> {

    Optional<MaintenanceAircraftSchema> findByAircraftId(String aircraftId);

    /** Every schema of the club (the lists of aircraft carry them). */
    List<MaintenanceAircraftSchema> findAllBy();
}
