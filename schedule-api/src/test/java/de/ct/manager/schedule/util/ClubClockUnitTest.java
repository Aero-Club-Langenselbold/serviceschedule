package de.ct.manager.schedule.util;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class ClubClockUnitTest {

    @Test
    void testTheDayIsTheOneOfTheClubNotOfTheServer() {
        ClubClock clock = new ClubClock(Clock.fixed(Instant.parse("2026-06-30T22:30:00Z"), ZoneId.of("Europe/Berlin")));

        Assertions.assertThat(clock.today()).isEqualTo(LocalDate.of(2026, 7, 1));
        Assertions.assertThat(clock.now()).isEqualTo(LocalDateTime.of(2026, 7, 1, 0, 30));
        Assertions.assertThat(clock.zone()).isEqualTo(ZoneId.of("Europe/Berlin"));
    }

    @Test
    void testTheConfiguredZoneIsUsed() {
        Assertions.assertThat(new ClubClock("Pacific/Honolulu").zone()).isEqualTo(ZoneId.of("Pacific/Honolulu"));
        Assertions.assertThatThrownBy(() -> new ClubClock("Nowhere/Land")).isInstanceOf(java.time.DateTimeException.class);
    }
}
