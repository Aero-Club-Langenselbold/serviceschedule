package de.ct.manager.schedule.participant;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import de.ct.manager.schedule.plan.AvailabilityMatrix;
import de.ct.manager.schedule.plan.Plan;

public interface DateParticipantAvailabilityRepository extends JpaRepository<DateParticipantAvailability, String> {
    Optional<List<DateParticipantAvailability>> findByPlan(Plan plan);

    List<DateParticipantAvailability> findByPlanAndParticipantId(Plan plan, String participantId);

    /** The saved answers of a plan as ids only (no entities, no participants or services loaded). */
    @Query("SELECT new de.ct.manager.schedule.plan.AvailabilityMatrix$Answer(a.participant.id, a.date, s.id) "
            + "FROM DateParticipantAvailability a LEFT JOIN a.requestedService s WHERE a.plan = :plan")
    List<AvailabilityMatrix.Answer> findAnswersByPlan(@Param("plan") Plan plan);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM DateParticipantAvailability a WHERE a.plan = :plan AND a.participant.id IN :participantIds")
    int deleteByPlanAndParticipantIds(@Param("plan") Plan plan, @Param("participantIds") Collection<String> participantIds);

    void deleteByPlan(Plan plan);
}
