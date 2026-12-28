package de.ct.manager.schedule.maintenance;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MaintenanceTemplateRepository extends JpaRepository<MaintenanceTemplate, String> {

    List<MaintenanceTemplate> findAllByScopeOrderByLevelAscTitleAscIdAsc(BoardScope scope);

    Optional<MaintenanceTemplate> findByIdAndScope(String id, BoardScope scope);

    List<MaintenanceTemplate> findAllByIdInAndScope(Collection<String> ids, BoardScope scope);
}
