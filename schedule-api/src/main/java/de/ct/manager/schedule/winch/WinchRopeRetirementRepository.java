package de.ct.manager.schedule.winch;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WinchRopeRetirementRepository extends JpaRepository<WinchRopeRetirement, String> {

    Optional<WinchRopeRetirement> findByRope(WinchRope rope);

    /** The retirements of ropes used in the period: retired in it or later, put into service before its end (or unknown). */
    @EntityGraph(attributePaths = { "retiredBy", "rope" })
    @Query("SELECT r FROM WinchRopeRetirement r WHERE r.usedTo >= :from AND (r.usedFrom IS NULL OR r.usedFrom <= :to) ORDER BY r.usedTo DESC, r.retiredAt DESC")
    List<WinchRopeRetirement> findUsedBetween(LocalDate from, LocalDate to);
}
