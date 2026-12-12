package de.ct.manager.schedule.statistics;

import java.time.Instant;
import java.time.LocalDate;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.util.ClubClock;

class StatisticsPeriodUnitTest {

    private static final ClubClock BERLIN = new ClubClock("Europe/Berlin");

    @Test
    void testMissingBoundsAreTheYearOfTheOtherOne() {
        StatisticsPeriod period = StatisticsPeriod.of(null, LocalDate.of(2025, 4, 30), BERLIN);
        Assertions.assertThat(period.from()).isEqualTo(LocalDate.of(2025, 1, 1));
        Assertions.assertThat(StatisticsPeriod.of(LocalDate.of(2024, 2, 1), null, BERLIN).to()).isEqualTo(LocalDate.of(2024, 12, 31));
        LocalDate today = BERLIN.today();
        Assertions.assertThat(StatisticsPeriod.of(null, null, BERLIN).from()).isEqualTo(today.withDayOfYear(1));
    }

    @Test
    void testInvalidPeriodsAreRejected() {
        Assertions.assertThatThrownBy(() -> StatisticsPeriod.of(LocalDate.of(2025, 2, 1), LocalDate.of(2025, 1, 31), BERLIN))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        Assertions.assertThatThrownBy(() -> StatisticsPeriod.of(LocalDate.of(2010, 1, 1), LocalDate.of(2025, 1, 1), BERLIN))
                .isInstanceOf(ResponseStatusException.class);
        Assertions.assertThat(StatisticsPeriod.of(LocalDate.of(2025, 3, 3), LocalDate.of(2025, 3, 3), BERLIN).months()).containsExactly("2025-03");
    }

    @Test
    void testInstantsAreBoundedByTheLocalDays() {
        StatisticsPeriod period = StatisticsPeriod.of(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 31), BERLIN);
        Assertions.assertThat(period.contains(Instant.parse("2024-12-31T23:00:00Z"))).isTrue();
        Assertions.assertThat(period.contains(Instant.parse("2024-12-31T22:59:59Z"))).isFalse();
        Assertions.assertThat(period.contains(Instant.parse("2025-01-31T22:59:59Z"))).isTrue();
        Assertions.assertThat(period.contains(Instant.parse("2025-01-31T23:00:00Z"))).isFalse();
        Assertions.assertThat(period.months()).containsExactly("2025-01");
    }

    @Test
    void testOverlappingDaysAreCountedInclusively() {
        StatisticsPeriod period = StatisticsPeriod.of(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), BERLIN);
        Assertions.assertThat(period.overlapDays(LocalDate.of(2024, 12, 30), LocalDate.of(2025, 1, 2))).isEqualTo(2);
        Assertions.assertThat(period.overlapDays(LocalDate.of(2025, 3, 1), LocalDate.of(2025, 3, 1))).isEqualTo(1);
        Assertions.assertThat(period.overlapDays(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 5))).isZero();
    }

    @Test
    void testOpenDefectsAreBucketedByAge() {
        Assertions.assertThat(DefectInventoryStatisticsService.ageBucket(0)).isEqualTo("UNDER_7");
        Assertions.assertThat(DefectInventoryStatisticsService.ageBucket(7)).isEqualTo("UNDER_30");
        Assertions.assertThat(DefectInventoryStatisticsService.ageBucket(89)).isEqualTo("UNDER_90");
        Assertions.assertThat(DefectInventoryStatisticsService.ageBucket(90)).isEqualTo("OVER_90");
    }
}
