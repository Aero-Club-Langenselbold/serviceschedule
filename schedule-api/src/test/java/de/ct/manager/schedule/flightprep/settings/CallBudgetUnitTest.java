package de.ct.manager.schedule.flightprep.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.flightprep.settings.CallBudget.Limit;

class CallBudgetUnitTest {

    private Instant now = Instant.parse("2026-12-30T12:00:00Z");
    private final CallBudget budget = new CallBudget(() -> now, new Limit(Duration.ofMinutes(1), 10), new Limit(Duration.ofHours(1), 15));

    private InterfaceError refusal(double cost, double share) {
        InterfaceException refused = catchThrowableOfType(InterfaceException.class, () -> budget.take(cost, share));
        return refused == null ? null : refused.error();
    }

    @Test
    void testEveryLimitCounts() {
        assertThat(refusal(10, 1)).isNull();
        assertThat(refusal(1, 1)).isEqualTo(InterfaceError.RATE_LIMITED);
        now = now.plusSeconds(60);
        assertThat(refusal(5, 1)).isNull();
        now = now.plusSeconds(60);
        assertThat(refusal(1, 1)).as("the hour is used up").isEqualTo(InterfaceError.RATE_LIMITED);
        now = now.plus(Duration.ofHours(1));
        assertThat(refusal(10, 1)).isNull();
    }

    @Test
    void testWhatMattersLessLeavesSomething() {
        assertThat(refusal(7.5, 0.75)).isNull();
        assertThat(refusal(1, 0.75)).isEqualTo(InterfaceError.RATE_LIMITED);
        assertThat(refusal(2.5, 1)).isNull();
    }

    @Test
    void testARefusedRequestTakesLess() {
        assertThat(refusal(10, 1)).isNull();
        budget.giveBack(9);
        assertThat(refusal(9, 1)).isNull();
        assertThat(refusal(1, 1)).isEqualTo(InterfaceError.RATE_LIMITED);
    }

    @Test
    void testPausesAfterAFailure() {
        budget.failed(InterfaceError.INVALID);
        assertThatCode(() -> budget.take(1, 1)).doesNotThrowAnyException();
        budget.failed(InterfaceError.UNREACHABLE);
        assertThat(refusal(0, 1)).isEqualTo(InterfaceError.UNREACHABLE);
        now = now.plusSeconds(60);
        assertThat(refusal(1, 1)).isNull();
    }
}
