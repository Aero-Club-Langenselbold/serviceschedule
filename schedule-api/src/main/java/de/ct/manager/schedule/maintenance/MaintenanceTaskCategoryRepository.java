package de.ct.manager.schedule.maintenance;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MaintenanceTaskCategoryRepository extends JpaRepository<MaintenanceTaskCategory, String> {

    List<MaintenanceTaskCategory> findAllByScopeOrderByPositionAscNameAsc(BoardScope scope);

    Optional<MaintenanceTaskCategory> findByIdAndScope(String id, BoardScope scope);

    /** How many tasks and templates name each category. */
    @Query("SELECT t.taskCategory.id AS categoryId, COUNT(t) AS total FROM MaintenanceTask t WHERE t.taskCategory IS NOT NULL GROUP BY t.taskCategory.id")
    List<Usage> countTasks();

    @Query("SELECT t.taskCategory.id AS categoryId, COUNT(t) AS total FROM MaintenanceTemplate t WHERE t.taskCategory IS NOT NULL GROUP BY t.taskCategory.id")
    List<Usage> countTemplates();

    /** The database sets null itself; the test schema of Hibernate does not know the ON DELETE of the migration. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE MaintenanceTask t SET t.taskCategory = null WHERE t.taskCategory = :category")
    void unlinkTasks(MaintenanceTaskCategory category);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE MaintenanceTemplate t SET t.taskCategory = null WHERE t.taskCategory = :category")
    void unlinkTemplates(MaintenanceTaskCategory category);

    interface Usage {
        String getCategoryId();

        long getTotal();
    }
}
