package de.ct.manager.schedule.winch;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WinchDayRepository extends JpaRepository<WinchDay, String> {

    @EntityGraph(attributePaths = { "remarkUpdatedBy", "drivers" })
    Optional<WinchDay> findByDate(LocalDate date);
}
