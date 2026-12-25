package de.ct.manager.schedule.logbook;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.ct.manager.schedule.flightops.FlightOpsDay;
import de.ct.manager.schedule.winch.WinchDay;

public interface LogbookEntryRepository extends JpaRepository<LogbookEntry, String> {

    // the casts tell PostgreSQL the type of a date that is only compared with NULL (else "could not determine data type")
    String FILTER = " FROM LogbookEntry e WHERE (:aircraftId IS NULL OR e.aircraft.id = :aircraftId) "
            + "AND (:withoutAircraft = false OR e.aircraft IS NULL) "
            + "AND (:kind IS NULL OR e.kind = :kind) "
            + "AND (CAST(:dateFrom AS LocalDate) IS NULL OR e.date >= :dateFrom) "
            + "AND (CAST(:dateTo AS LocalDate) IS NULL OR e.date <= :dateTo) "
            + "AND (:defectId IS NULL OR EXISTS (SELECT d.id FROM LogbookEntry l JOIN l.defects d WHERE l = e AND d.id = :defectId))";

    /** The logbook; every filter is optional, {@code withoutAircraft} keeps the entries without equipment only. */
    @EntityGraph(attributePaths = { "aircraft", "createdBy", "updatedBy" })
    @Query(value = "SELECT e" + FILTER, countQuery = "SELECT COUNT(e)" + FILTER)
    Page<LogbookEntry> search(String aircraftId, boolean withoutAircraft, LogbookKind kind, LocalDate dateFrom, LocalDate dateTo, String defectId, Pageable pageable);

    /** Whether an entry documents the defect. */
    boolean existsByDefectsId(String defectId);

    /** The entry of a day of the winch book. */
    Optional<LogbookEntry> findByWinchDay(WinchDay winchDay);

    Optional<LogbookEntry> findByFlightOpsDay(FlightOpsDay day);

    /** Every entry written by the winch book. */
    List<LogbookEntry> findAllByWinchDayIsNotNull();

    /** The ids of the winch book days that have an entry. */
    @Query("SELECT e.winchDay.id FROM LogbookEntry e WHERE e.winchDay IS NOT NULL")
    List<String> findWinchDayIds();

    // Native statements do not know the club (@TenantId): only pass ids of entities that were loaded before.

    /** Removes the links of a defect that is deleted (the database cascades too, the schema of the tests does not). */
    @Modifying
    @Query(value = "DELETE FROM maintenance_logbook_defect WHERE defect_id = :defectId", nativeQuery = true)
    void deleteDefectLinks(String defectId);

    /** The entries of an aircraft that is deleted, with everything that belongs to them (cascaded by the database). */
    @Modifying
    @Query(value = "DELETE FROM maintenance_logbook_entry WHERE aircraft_id = :aircraftId", nativeQuery = true)
    void deleteByAircraftId(String aircraftId);
}
