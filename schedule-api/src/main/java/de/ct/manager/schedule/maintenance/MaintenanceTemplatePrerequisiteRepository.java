package de.ct.manager.schedule.maintenance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceTemplatePrerequisiteRepository extends JpaRepository<MaintenanceTemplatePrerequisite, String> {

    /** The order of all templates of the club. */
    @Query("SELECT p FROM MaintenanceTemplatePrerequisite p JOIN FETCH p.prerequisite r ORDER BY r.title, r.id")
    List<MaintenanceTemplatePrerequisite> findAllOrdered();

    /** Every link of a template, as the later or as the earlier one. */
    @Query("SELECT p FROM MaintenanceTemplatePrerequisite p WHERE p.template = :template OR p.prerequisite = :template")
    List<MaintenanceTemplatePrerequisite> findAllOf(MaintenanceTemplate template);
}
