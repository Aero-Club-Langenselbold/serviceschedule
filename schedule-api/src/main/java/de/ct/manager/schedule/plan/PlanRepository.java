package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanRepository extends JpaRepository<Plan, String> {

    /** Newest plan first: by start, then end (both descending), then name. */
    List<Plan> findAllByOrderByDateFromDescDateUntilDescNameAsc();

    /** One row per entry of the published plans that started before {@code before}, except {@code plan} (history). */
    @Query("SELECT new de.ct.manager.schedule.plan.PlanHistory$Row(e.participant.id, p.id) FROM PlanEntry e JOIN e.plan p "
            + "WHERE e.participant IS NOT NULL AND p.published = true AND p.dateFrom < :before AND p <> :plan")
    List<PlanHistory.Row> findHistoryEntries(@Param("plan") Plan plan, @Param("before") LocalDate before);

    /** The members who answered for the published plans that started before {@code before}, except {@code plan}. */
    @Query("SELECT DISTINCT new de.ct.manager.schedule.plan.PlanHistory$Row(a.participant.id, p.id) FROM DateParticipantAvailability a "
            + "JOIN a.plan p WHERE p.published = true AND p.dateFrom < :before AND p <> :plan")
    List<PlanHistory.Row> findHistoryAnswers(@Param("plan") Plan plan, @Param("before") LocalDate before);
}
