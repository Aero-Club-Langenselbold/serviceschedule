package de.ct.manager.schedule.maintenance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceAircraftRepository extends JpaRepository<MaintenanceAircraft, String> {

    List<MaintenanceAircraft> findAllByOrderByCategoryAscTypeAscRegistrationAsc();

    boolean existsByRegistrationIgnoreCase(String registration);

    boolean existsByRegistrationIgnoreCaseAndIdNot(String registration, String id);

    /** Distinct pairs of category and type, as {@code [EquipmentCategory, String]}. */
    @Query("SELECT DISTINCT a.category, a.type FROM MaintenanceAircraft a ORDER BY a.category, a.type")
    List<Object[]> findAllTypes();
}
