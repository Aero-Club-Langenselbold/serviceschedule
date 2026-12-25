package de.ct.manager.schedule.operations;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.ct.manager.schedule.winch.WinchRope;

public interface OperationsDirectionRopeRepository extends JpaRepository<OperationsDirectionRope, String> {

    @EntityGraph(attributePaths = { "direction", "rope", "ropePosition" })
    List<OperationsDirectionRope> findAllBy();

    @EntityGraph(attributePaths = { "rope", "ropePosition" })
    List<OperationsDirectionRope> findAllByDirection(OperationsDirection direction);

    /** A retired rope hands its positions to the rope that takes its place. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE OperationsDirectionRope r SET r.rope = :successor WHERE r.rope = :rope")
    int handOver(WinchRope rope, WinchRope successor);
}
