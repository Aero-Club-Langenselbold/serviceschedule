package de.ct.manager.schedule.winch;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface WinchLaunchCountRepository extends JpaRepository<WinchLaunchCount, String> {

    @EntityGraph(attributePaths = { "rope", "updatedBy" })
    List<WinchLaunchCount> findAllByDay(WinchDay day);

    Optional<WinchLaunchCount> findByDayAndRope(WinchDay day, WinchRope rope);

    /** The count locked for writing, so launches counted at the same moment on two devices add up. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM WinchLaunchCount l WHERE l.day = :day AND l.rope = :rope")
    Optional<WinchLaunchCount> findForUpdate(WinchDay day, WinchRope rope);

    boolean existsByDay(WinchDay day);

    boolean existsByRope(WinchRope rope);

    @Query("SELECT DISTINCT l.rope.id FROM WinchLaunchCount l")
    List<String> findUsedRopeIds();

    /** The launches of every rope over all days (without the offset of the rope). */
    @Query("SELECT l.rope.id AS id, SUM(l.launches) AS total FROM WinchLaunchCount l GROUP BY l.rope.id")
    List<Total> sumByRope();

    @Query("SELECT COALESCE(SUM(l.launches), 0) FROM WinchLaunchCount l WHERE l.rope = :rope")
    long sumOfRope(WinchRope rope);

    @Query("SELECT l.day.id AS id, SUM(l.launches) AS total FROM WinchLaunchCount l WHERE l.day IN :days GROUP BY l.day.id")
    List<Total> sumByDay(Collection<WinchDay> days);

    interface Total {
        String getId();
        long getTotal();
    }
}
