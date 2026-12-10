package de.ct.manager.schedule.winch;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import de.ct.manager.schedule.user.User;
import org.springframework.data.jpa.repository.Query;

public interface WinchIncidentRepository extends JpaRepository<WinchIncident, String> {

    @EntityGraph(attributePaths = { "rope", "type", "driver" })
    List<WinchIncident> findAllByDayOrderByCreatedAt(WinchDay day);

    boolean existsByDay(WinchDay day);

    boolean existsByRope(WinchRope rope);

    boolean existsByType(WinchIncidentType type);

    @Query("SELECT DISTINCT i.rope.id FROM WinchIncident i")
    List<String> findUsedRopeIds();

    @Query("SELECT DISTINCT i.type.id FROM WinchIncident i")
    List<String> findUsedTypeIds();

    /** The incidents of a rope by type: rows of [type, count]. */
    @Query("SELECT i.type, COUNT(i) FROM WinchIncident i WHERE i.rope = :rope GROUP BY i.type")
    List<Object[]> countByTypeOfRope(WinchRope rope);

    @Query("SELECT DISTINCT i.day.date FROM WinchIncident i WHERE i.rope = :rope")
    List<java.time.LocalDate> findDatesOfRope(WinchRope rope);

    /** Incidents one driver recorded on a day (trophy for many in one day). */
    long countByDayAndDriver(WinchDay day, User driver);
}
