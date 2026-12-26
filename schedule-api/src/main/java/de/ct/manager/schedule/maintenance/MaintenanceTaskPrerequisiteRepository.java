package de.ct.manager.schedule.maintenance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceTaskPrerequisiteRepository extends JpaRepository<MaintenanceTaskPrerequisite, String> {

    /** What has to be done before the task. */
    @Query("SELECT p FROM MaintenanceTaskPrerequisite p JOIN FETCH p.prerequisite r WHERE p.task = :task ORDER BY r.title, r.id")
    List<MaintenanceTaskPrerequisite> findAllByTask(MaintenanceTask task);

    /** The order of all tasks of an aircraft, on whichever board they are. */
    @Query("SELECT p FROM MaintenanceTaskPrerequisite p JOIN FETCH p.prerequisite r WHERE p.task.aircraft = :aircraft ORDER BY r.title, r.id")
    List<MaintenanceTaskPrerequisite> findAllByAircraft(MaintenanceAircraft aircraft);

    /** Every link of a task, as the later or as the earlier one. */
    @Query("SELECT p FROM MaintenanceTaskPrerequisite p WHERE p.task = :task OR p.prerequisite = :task")
    List<MaintenanceTaskPrerequisite> findAllOf(MaintenanceTask task);
}
