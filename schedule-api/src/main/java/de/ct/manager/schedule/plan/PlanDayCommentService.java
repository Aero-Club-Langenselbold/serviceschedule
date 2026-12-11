package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Comments on single days of a plan: listed for everybody, set by schedule administrators (see the controller). */
@Service
public class PlanDayCommentService {

    /** One comment of a day, date as ISO day. */
    public record DayComment(LocalDate date, String comment) {
    }

    private final PlanRepository planRepository;
    private final PlanDayCommentRepository commentRepository;

    public PlanDayCommentService(PlanRepository planRepository, PlanDayCommentRepository commentRepository) {
        this.planRepository = planRepository;
        this.commentRepository = commentRepository;
    }

    /** The comments of a plan by date; {@code 404} for an unknown plan. */
    @Transactional(readOnly = true)
    public List<DayComment> list(String planId) {
        requirePlan(planId);
        return commentRepository.findByPlanIdOrderByDateAsc(planId).stream()
            .map(comment -> new DayComment(comment.getDate(), comment.getComment()))
            .toList();
    }

    /** The comments of a plan by date, for the PDF. */
    @Transactional(readOnly = true)
    public Map<LocalDate, String> byDate(String planId) {
        Map<LocalDate, String> comments = new LinkedHashMap<>();
        commentRepository.findByPlanIdOrderByDateAsc(planId).forEach(comment -> comments.put(comment.getDate(), comment.getComment()));
        return comments;
    }

    /**
     * Sets the comment of a day: a blank text removes it, longer than {@link PlanDayComment#MAX_LENGTH} is {@code 400}.
     * Answers all comments of the plan.
     */
    @Transactional
    public List<DayComment> set(String planId, LocalDate date, String text) {
        Plan plan = requirePlan(planId);
        if (!withinPlan(plan, date)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "date outside the plan");
        }
        String comment = text == null ? "" : text.strip();
        if (comment.length() > PlanDayComment.MAX_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "comment longer than " + PlanDayComment.MAX_LENGTH + " characters");
        }

        var existing = commentRepository.findByPlanIdAndDate(planId, date);
        if (comment.isEmpty()) {
            existing.ifPresent(commentRepository::delete);
        } else if (existing.isPresent()) {
            existing.get().setComment(comment);
        } else {
            commentRepository.save(new PlanDayComment(plan, date, comment));
        }
        commentRepository.flush();
        return list(planId);
    }

    /** Days of the plan as {@link Plan#getAllDates()} sees them (zone of the server), both bounds inclusive. */
    private static boolean withinPlan(Plan plan, LocalDate date) {
        LocalDate from = plan.getDateFrom().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate until = plan.getDateUntil().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        return !date.isBefore(from) && !date.isAfter(until);
    }

    private Plan requirePlan(String planId) {
        return planRepository.findById(planId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "plan not found"));
    }
}
