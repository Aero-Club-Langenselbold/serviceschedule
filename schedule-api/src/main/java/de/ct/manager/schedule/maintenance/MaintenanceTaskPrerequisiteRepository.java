package de.ct.manager.schedule.maintenance;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import de.ct.manager.schedule.event.ClubEvent;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceTaskPrerequisiteRepository extends JpaRepository<MaintenanceTaskPrerequisite, String> {

    /** What has to be done before the task. */
    @Query("SELECT p FROM MaintenanceTaskPrerequisite p JOIN FETCH p.prerequisite r WHERE p.task = :task ORDER BY r.title, r.id")
    List<MaintenanceTaskPrerequisite> findAllByTask(MaintenanceTask task);

    /** What has to be done before any of the tasks; never call it with an empty list. */
    @Query("SELECT p FROM MaintenanceTaskPrerequisite p JOIN FETCH p.prerequisite r WHERE p.task IN :tasks ORDER BY r.title, r.id")
    List<MaintenanceTaskPrerequisite> findAllByTasks(Collection<MaintenanceTask> tasks);

    /** The order of all tasks of an aircraft, on whichever board they are. */
    @Query("SELECT p FROM MaintenanceTaskPrerequisite p JOIN FETCH p.prerequisite r WHERE p.task.aircraft = :aircraft ORDER BY r.title, r.id")
    List<MaintenanceTaskPrerequisite> findAllByAircraft(MaintenanceAircraft aircraft);

    /** The order of all tasks of an event. */
    @Query("SELECT p FROM MaintenanceTaskPrerequisite p JOIN FETCH p.prerequisite r WHERE p.task.event = :event ORDER BY r.title, r.id")
    List<MaintenanceTaskPrerequisite> findAllByEvent(ClubEvent event);

    /** Every link of a task, as the later or as the earlier one. */
    @Query("SELECT p FROM MaintenanceTaskPrerequisite p WHERE p.task = :task OR p.prerequisite = :task")
    List<MaintenanceTaskPrerequisite> findAllOf(MaintenanceTask task);
}
