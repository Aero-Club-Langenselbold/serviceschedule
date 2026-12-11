package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanDayCommentRepository extends JpaRepository<PlanDayComment, String> {

    List<PlanDayComment> findByPlanIdOrderByDateAsc(String planId);

    Optional<PlanDayComment> findByPlanIdAndDate(String planId, LocalDate date);
}
