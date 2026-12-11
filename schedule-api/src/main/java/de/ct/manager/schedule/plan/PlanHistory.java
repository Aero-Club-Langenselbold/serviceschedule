package de.ct.manager.schedule.plan;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How many services each member did on average per plan in earlier plans: all kinds of services together, divided by
 * the plans the member took part in (had an answer or an entry in it). Members who did less are preferred among
 * otherwise equal candidates of a new plan (generation and {@link PlanBalancer}); it never outweighs the even
 * distribution within a plan. Members without earlier plans count as the average of the others (neutral).
 */
public final class PlanHistory {

    /** One plan a member took part in ({@code participantId}, {@code planId}); one row per entry for entries. */
    public record Row(String participantId, String planId) {
    }

    /** No earlier plans: everybody is neutral. */
    public static final PlanHistory NONE = new PlanHistory(Map.of());

    private final Map<String, Double> averages;
    private final double neutral;

    PlanHistory(Map<String, Double> averages) {
        this.averages = Map.copyOf(averages);
        this.neutral = averages.values().stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }

    /**
     * @param entries one row per plan entry of an earlier plan
     * @param answers the plans a member answered for (or got the default answers of), any number of rows per plan
     */
    public static PlanHistory of(List<Row> entries, List<Row> answers) {
        Map<String, Integer> services = new HashMap<>();
        Map<String, Set<String>> plans = new HashMap<>();
        for (Row entry : entries) {
            services.merge(entry.participantId(), 1, Integer::sum);
            plans.computeIfAbsent(entry.participantId(), id -> new HashSet<>()).add(entry.planId());
        }
        for (Row answer : answers) {
            plans.computeIfAbsent(answer.participantId(), id -> new HashSet<>()).add(answer.planId());
        }
        Map<String, Double> averages = new HashMap<>();
        plans.forEach((participantId, ids) -> averages.put(participantId, (double) services.getOrDefault(participantId, 0) / ids.size()));
        return new PlanHistory(averages);
    }

    /** Services per plan of the member, the neutral value for members without earlier plans. */
    public double average(String participantId) {
        return averages.getOrDefault(participantId, neutral);
    }
}
