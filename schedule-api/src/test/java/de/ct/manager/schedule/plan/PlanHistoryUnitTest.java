package de.ct.manager.schedule.plan;

import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/** Services per plan of earlier plans (see {@link PlanHistory}). */
class PlanHistoryUnitTest {

    @Test
    void testTheAverageIsTheServicesPerPlanTheMemberTookPartIn() {
        PlanHistory history = PlanHistory.of(
            List.of(row("a", "p1"), row("a", "p1"), row("a", "p1"), row("a", "p2"), row("b", "p1")),
            // a answered for p3 without getting anything, b answered for p1 and p2
            List.of(row("a", "p3"), row("b", "p1"), row("b", "p2"), row("b", "p2")));

        Assertions.assertThat(history.average("a")).isEqualTo(4.0 / 3);
        Assertions.assertThat(history.average("b")).isEqualTo(0.5);
    }

    @Test
    void testAnsweringWithoutServicesCountsAsZero() {
        PlanHistory history = PlanHistory.of(List.of(row("a", "p1"), row("a", "p1")), List.of(row("b", "p1")));

        Assertions.assertThat(history.average("b")).isZero();
    }

    @Test
    void testMembersWithoutEarlierPlansAreNeutral() {
        PlanHistory history = PlanHistory.of(List.of(row("a", "p1"), row("a", "p1"), row("a", "p1"), row("a", "p1")),
            List.of(row("b", "p1")));

        // the average of the others: (4 + 0) / 2
        Assertions.assertThat(history.average("new")).isEqualTo(2.0);
        Assertions.assertThat(PlanHistory.NONE.average("new")).isZero();
    }

    private static PlanHistory.Row row(String participantId, String planId) {
        return new PlanHistory.Row(participantId, planId);
    }
}
