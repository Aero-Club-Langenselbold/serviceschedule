package de.ct.manager.schedule.flightops;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface FlightOpsDayRepository extends JpaRepository<FlightOpsDay, String> {

    Optional<FlightOpsDay> findByDate(LocalDate date);

    /** The day locked, so events of two devices get their order one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM FlightOpsDay d WHERE d.date = :date")
    Optional<FlightOpsDay> findForUpdate(LocalDate date);

    /** Days whose operations still run although the day is over. */
    List<FlightOpsDay> findByRunningTrueAndDateBefore(LocalDate date);
}
